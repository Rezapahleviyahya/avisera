package com.avisera

import com.sun.net.httpserver.HttpServer
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.test.web.server.LocalServerPort
import org.springframework.context.annotation.Import
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.test.context.DynamicPropertyRegistry
import org.springframework.test.context.DynamicPropertySource
import java.net.CookieManager
import java.net.InetSocketAddress
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.nio.file.Files
import java.nio.file.Path
import kotlin.io.path.createDirectories
import kotlin.io.path.exists
import kotlin.io.path.readText
import kotlin.io.path.writeText
import kotlin.test.assertContains
import kotlin.test.assertEquals

@Import(TestcontainersConfiguration::class)
@SpringBootTest(
    webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
    properties = [
        "avisera.password=test-password",
        "avisera.model.default-provider=ollama",
        "avisera.model.cloud.gemini.api-key=test-key",
        "avisera.model.cloud.gemini.models=gemini-helium",
        "avisera.design.provider=gemini",
        "avisera.design.model=gemini-helium",
    ],
)
class DesignTests(@Autowired val jdbc: JdbcTemplate) {
    @LocalServerPort
    var port = 0

    private val client = HttpClient.newBuilder().cookieHandler(CookieManager()).build()

    private fun call(method: String, path: String, body: String? = null): HttpResponse<String> = client.send(
        HttpRequest.newBuilder(URI.create("http://127.0.0.1:$port/api/v1$path"))
            .header("Content-Type", "application/json")
            .method(method, body?.let { HttpRequest.BodyPublishers.ofString(it) } ?: HttpRequest.BodyPublishers.noBody())
            .build(),
        HttpResponse.BodyHandlers.ofString(),
    )

    private fun await(version: Long, status: String) {
        repeat(100) {
            val current = jdbc.queryForObject("select status from design_versions where id = $version", String::class.java)
            if (current == status) return
            Thread.sleep(100)
        }
        error("Version $version never became $status")
    }

    private fun latest() = jdbc.queryForObject("select max(id) from design_versions", Long::class.java)!!

    @Test
    fun `writes, runs only on request, revises and exports into a Unity project`() {
        assertEquals(200, call("POST", "/auth/login", """{"password":"test-password"}""").statusCode())
        assertEquals(200, call("POST", "/designs", """{"name":"Tank","request":"a tank"}""").statusCode())
        val first = latest()
        await(first, "READY")
        assertEquals(false, ran.exists()) // nothing runs before the user asks
        assertEquals(409, call("POST", "/designs/versions/$first/export", """{"project":"game","name":"tank"}""").statusCode())

        assertEquals(200, call("POST", "/designs/versions/$first/run").statusCode())
        await(first, "RENDERED")
        listOf("--sandbox", "--unshare=network", "--die-with-parent").forEach { assertContains(ran.readText(), it) }
        assertEquals("PNG", call("GET", "/designs/versions/$first/preview").body())

        val design = jdbc.queryForObject("select id from designs", Long::class.java)
        call("POST", "/designs/$design/versions", """{"baseVersionId":$first,"request":"longer barrel"}""")
        await(latest(), "READY")
        assertContains(requestBody, "data:image/png;base64")
        assertContains(requestBody, "longer barrel")

        fun export(name: String, project: String = "game", overwrite: Boolean = false) = call(
            "POST", "/designs/versions/$first/export", """{"project":"$project","name":"$name","overwrite":$overwrite}""",
        ).statusCode()
        assertEquals(400, export("../escape"))
        assertEquals(400, export("tank", project = "plain"))
        assertEquals(200, export("tank"))
        assertEquals("FBX", projects.resolve("game/Assets/AviseraModels/tank.fbx").readText())
        assertEquals(409, export("tank"))
        assertEquals(200, export("tank", overwrite = true))

        assertEquals(200, call("DELETE", "/designs/$design").statusCode())
        assertEquals(false, workspace.resolve("$first").exists())
    }

    companion object {
        private val temp: Path = Files.createTempDirectory("avisera-design")
        private val projects = temp.resolve("projects")
        private val workspace = temp.resolve("workspace")
        private val ran = temp.resolve("ran.txt")

        @Volatile
        var requestBody = ""

        private val model = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
            createContext("/") { exchange ->
                requestBody = exchange.requestBody.readAllBytes().decodeToString()
                val bytes = """{"choices":[{"message":{"content":"```python\nprint(1)\n```"}}]}""".toByteArray()
                exchange.sendResponseHeaders(200, bytes.size.toLong())
                exchange.responseBody.use { it.write(bytes) }
            }
            start()
        }

        @JvmStatic
        @DynamicPropertySource
        fun settings(registry: DynamicPropertyRegistry) {
            listOf("game/.git", "game/Assets", "game/ProjectSettings", "plain/.git")
                .forEach { projects.resolve(it).createDirectories() }
            // Stands in for flatpak: records its arguments and writes the outputs next to the script.
            val fake = temp.resolve("flatpak")
            fake.writeText(
                "#!/bin/sh\necho \"\$*\" > $ran\nfor last; do :; done\nd=\$(dirname \"\$last\")\n" +
                    "printf PNG > \"\$d/preview.png\"\nprintf FBX > \"\$d/model.fbx\"\n",
            )
            fake.toFile().setExecutable(true)
            registry.add("avisera.design.flatpak") { fake.toString() }
            registry.add("avisera.design.workspace") { workspace.toString() }
            registry.add("avisera.projects-root") { projects.toString() }
            registry.add("avisera.model.cloud.gemini.base-url") { "http://127.0.0.1:${model.address.port}" }
        }
    }
}
