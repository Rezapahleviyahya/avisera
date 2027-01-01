package com.avisera.design

import com.avisera.model.AIMessage
import com.avisera.model.AIRequest
import com.avisera.model.AIRole
import com.avisera.model.ModelHttpException
import com.avisera.model.ModelRouter
import com.avisera.project.ProjectFiles
import kotlinx.coroutines.runBlocking
import org.slf4j.LoggerFactory
import org.springframework.beans.factory.annotation.Value
import org.springframework.boot.context.event.ApplicationReadyEvent
import org.springframework.context.event.EventListener
import org.springframework.core.io.ClassPathResource
import org.springframework.http.HttpStatus
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.stereotype.Service
import org.springframework.web.server.ResponseStatusException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.Base64

data class Version(
    val id: Long,
    val designId: Long,
    val request: String,
    val script: String,
    val status: String,
    val error: String,
)

data class Design(val id: Long, val name: String, val versions: List<Version>)

private val INSTRUCTIONS = """
    You write Blender 5.2 Python scripts that build low-poly game assets.
    The user gives you a working script as the style reference and a request. Reply with one complete script in a
    single python code block and nothing else.
    Keep its style: the helper functions, flat colour materials, chunky proportions, the front facing -Y, and the
    export and preview code. Change materials only if the request needs it.
    Rules: save model.blend, model.fbx and preview.png next to the script. Export movable parts as separate objects
    with sensible pivots. No part may float. Stay under 6000 triangles. The camera must frame the whole model.
    Import only math, os, bmesh, bpy and mathutils.
""".trimIndent()

private val CODE_BLOCK = Regex("```(?:python)?\\s*\\n(.*?)```", RegexOption.DOT_MATCHES_ALL)

@Service
class DesignService(
    private val db: JdbcClient,
    private val router: ModelRouter,
    private val blender: Blender,
    private val projects: ProjectFiles,
    @Value("\${avisera.design.provider}") private val providerId: String,
    @Value("\${avisera.design.model}") private val model: String,
) {
    private val log = LoggerFactory.getLogger(javaClass)
    private val template = ClassPathResource("design/template.py").getContentAsString(Charsets.UTF_8)

    /** Work that was in progress when the backend stopped will never finish. */
    @EventListener(ApplicationReadyEvent::class)
    fun failInterrupted() {
        db.sql("UPDATE design_versions SET status = 'FAILED', error = 'Interrupted by a restart' WHERE status IN ('WRITING', 'RUNNING')")
            .update()
    }

    fun list(): List<Design> {
        val versions = db.sql("SELECT * FROM design_versions ORDER BY id").query(Version::class.java).list().filterNotNull()
            .groupBy { it.designId }
        return db.sql("SELECT id, name FROM designs ORDER BY id DESC")
            .query { rs, _ -> Design(rs.getLong("id"), rs.getString("name"), versions[rs.getLong("id")].orEmpty()) }
            .list()
    }

    fun create(name: String, request: String, image: String?): Long {
        checkModel()
        val id = db.sql("INSERT INTO designs (name) VALUES (?) RETURNING id").param(name.trim())
            .query(Long::class.java).single()
        write(id, request, base = null, image)
        return id
    }

    /** A new version that changes [baseId] as asked. The model also sees that version's render or error. */
    fun revise(designId: Long, baseId: Long, request: String, image: String?): Long {
        checkModel()
        val base = version(baseId)
        if (base.designId != designId || base.script.isEmpty()) fail(HttpStatus.BAD_REQUEST, "Cannot build on that version")
        return write(designId, request, base, image)
    }

    private fun checkModel() {
        try {
            router.select(providerId, model)
        } catch (e: IllegalArgumentException) {
            fail(HttpStatus.BAD_REQUEST, "The design model $providerId/$model is not available: ${e.message}")
        }
    }

    private fun write(designId: Long, request: String, base: Version?, image: String?): Long {
        val id = db.sql("INSERT INTO design_versions (design_id, request, status) VALUES (?, ?, 'WRITING') RETURNING id")
            .param(designId).param(request.trim()).query(Long::class.java).single()
        val preview = base?.takeIf { it.status == "RENDERED" }?.let { blender.output(it.id, PREVIEW) }
            ?.let { "data:image/png;base64," + Base64.getEncoder().encodeToString(Files.readAllBytes(it)) }
        val text = buildString {
            append("Request: ").append(request.trim()).append('\n')
            if (preview != null) append("The first picture is how the script below currently renders.\n")
            if (image != null) append("The last picture is the user's reference for the look they want.\n")
            if (base?.error?.isNotEmpty() == true) append("The script below failed with:\n").append(base.error).append('\n')
            append("\n```python\n").append(base?.script ?: template).append("\n```")
        }
        val messages = listOf(
            AIMessage(AIRole.SYSTEM, INSTRUCTIONS),
            AIMessage(AIRole.USER, text, images = listOfNotNull(preview, image)),
        )
        Thread.startVirtualThread {
            try {
                val selection = router.select(providerId, model)
                val reply = runBlocking { selection.provider.complete(AIRequest(messages, selection.model), emptyList()) }.text
                val script = CODE_BLOCK.find(reply)?.groupValues?.get(1)
                checkNotNull(script) { "The model did not return a script" }
                db.sql("UPDATE design_versions SET script = ?, status = 'READY' WHERE id = ?").param(script).param(id).update()
            } catch (e: Exception) {
                log.warn("Writing design version {} failed", id, e)
                val reason = if ((e as? ModelHttpException)?.status == 429) {
                    "Your Gemini quota or rate limit is used up. Wait, then send the change again."
                } else {
                    "The model request failed: ${e.message}"
                }
                finish(id, "FAILED", reason)
            }
        }
        return id
    }

    /** Called only when the user has reviewed the script and pressed Run. */
    fun run(id: Long) {
        val started = db.sql("UPDATE design_versions SET status = 'RUNNING' WHERE id = ? AND status = 'READY'")
            .param(id).update()
        if (started == 0) fail(HttpStatus.CONFLICT, "This version is not ready to run")
        val script = version(id).script
        Thread.startVirtualThread {
            try {
                val error = blender.run(id, script)
                if (error == null) finish(id, "RENDERED", "") else finish(id, "FAILED", error)
            } catch (e: Exception) {
                log.warn("Running design version {} failed", id, e)
                finish(id, "FAILED", "Blender could not be run: ${e.message}")
            }
        }
    }

    private fun finish(id: Long, status: String, error: String) {
        db.sql("UPDATE design_versions SET status = ?, error = ? WHERE id = ?").param(status).param(error).param(id).update()
    }

    fun preview(id: Long): ByteArray =
        blender.output(id, PREVIEW)?.let(Files::readAllBytes) ?: fail(HttpStatus.NOT_FOUND, "No preview")

    /** Copies the chosen model into the Unity project, under Assets/AviseraModels. */
    fun export(id: Long, project: String, name: String, overwrite: Boolean): String {
        if (version(id).status != "RENDERED") fail(HttpStatus.CONFLICT, "Only a rendered version can be exported")
        val source = blender.output(id, MODEL) ?: fail(HttpStatus.NOT_FOUND, "The model file is missing")
        val root = projects.unityProject(project) ?: fail(HttpStatus.BAD_REQUEST, "Not a Unity project")
        val folder = Files.createDirectories(root.resolve("Assets/AviseraModels"))
        if (!folder.toRealPath().startsWith(root)) fail(HttpStatus.BAD_REQUEST, "The target folder leaves the project")
        val target = folder.resolve("$name.fbx")
        if (Files.isSymbolicLink(target)) fail(HttpStatus.BAD_REQUEST, "The target is a link")
        if (Files.exists(target) && !overwrite) fail(HttpStatus.CONFLICT, "$name.fbx already exists")
        // Replacing only the FBX keeps Unity's .meta file, so references in scenes stay intact.
        Files.copy(source, target, StandardCopyOption.REPLACE_EXISTING)
        return root.relativize(target).toString()
    }

    fun delete(designId: Long) {
        val versions = list().find { it.id == designId }?.versions.orEmpty()
        if (versions.any { it.status == "RUNNING" }) fail(HttpStatus.CONFLICT, "Wait for Blender to finish")
        db.sql("DELETE FROM designs WHERE id = ?").param(designId).update()
        versions.forEach { blender.delete(it.id) }
    }

    private fun version(id: Long): Version =
        db.sql("SELECT * FROM design_versions WHERE id = ?").param(id).query(Version::class.java).optional()
            .orElseThrow { ResponseStatusException(HttpStatus.NOT_FOUND, "Version not found") }

    private fun fail(status: HttpStatus, message: String): Nothing = throw ResponseStatusException(status, message)
}
