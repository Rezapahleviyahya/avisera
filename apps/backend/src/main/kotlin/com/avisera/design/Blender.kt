package com.avisera.design

import org.springframework.beans.factory.annotation.Value
import org.springframework.stereotype.Component
import java.nio.file.Files
import java.nio.file.LinkOption
import java.nio.file.Path
import java.util.concurrent.TimeUnit

const val PREVIEW = "preview.png"
const val MODEL = "model.fbx"

private const val TIMEOUT_MINUTES = 5L

/**
 * Runs a model-written script in Blender inside a Flatpak sandbox with no network and no access to files
 * other than the version's own folder. The sandbox flags are the security boundary; do not loosen them.
 */
@Component
class Blender(
    @Value("\${avisera.design.workspace}") workspace: String,
    @Value("\${avisera.design.flatpak}") private val flatpak: String,
) {
    private val root: Path = Path.of(workspace).toAbsolutePath()

    private fun folder(versionId: Long): Path = root.resolve(versionId.toString())

    /** An output file, or null. Links are refused: a script could point one at a private file. */
    fun output(versionId: Long, name: String): Path? =
        folder(versionId).resolve(name).takeIf { Files.isRegularFile(it, LinkOption.NOFOLLOW_LINKS) }

    /** Returns null on success, otherwise the end of Blender's output. */
    fun run(versionId: Long, script: String): String? {
        delete(versionId)
        val directory = Files.createDirectories(folder(versionId)).toRealPath()
        val file = Files.writeString(directory.resolve("script.py"), script)
        val log = Files.createTempFile("avisera-blender", ".log") // outside the sandbox's folder
        try {
            val process = ProcessBuilder(
                flatpak, "run", "--sandbox", "--die-with-parent", "--unshare=network", "--device=dri",
                "--filesystem=$directory", "org.blender.Blender",
                "--background", "--factory-startup", "--python-exit-code", "1", "--python", file.toString(),
            ).redirectErrorStream(true).redirectOutput(log.toFile()).start()
            if (!process.waitFor(TIMEOUT_MINUTES, TimeUnit.MINUTES)) {
                process.descendants().forEach { it.destroyForcibly() }
                process.destroyForcibly()
                return "Blender did not finish within $TIMEOUT_MINUTES minutes"
            }
            val finished = process.exitValue() == 0 &&
                output(versionId, PREVIEW) != null && output(versionId, MODEL) != null
            return if (finished) null else tail(log)
        } finally {
            Files.deleteIfExists(log)
        }
    }

    private fun tail(log: Path): String = Files.newInputStream(log).use { input ->
        input.skipNBytes((Files.size(log) - 4_000).coerceAtLeast(0))
        input.readAllBytes().decodeToString().ifBlank { "Blender failed without output" }
    }

    fun delete(versionId: Long) {
        val directory = folder(versionId)
        if (!Files.exists(directory, LinkOption.NOFOLLOW_LINKS)) return
        // Files.walk does not follow links, so only the folder's own entries are removed.
        Files.walk(directory).use { paths -> paths.sorted(Comparator.reverseOrder()).forEach(Files::delete) }
    }
}
