package com.avisera

import com.avisera.project.FileAccessException
import com.avisera.project.ProjectFiles
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Path
import kotlin.io.path.createDirectories
import kotlin.io.path.createSymbolicLinkPointingTo
import kotlin.io.path.writeText
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse

class ProjectFilesTests {
    @TempDir
    lateinit var root: Path

    @Test
    fun `reads project files but not secrets, ignored files or anything outside`() {
        val project = root.resolve("game").createDirectories()
        ProcessBuilder("git", "init", "-q").directory(project.toFile()).start().waitFor()
        project.resolve(".gitignore").writeText("build/\n")
        project.resolve("src").createDirectories().resolve("Tank.cs").writeText("class Tank {}\n// needle")
        project.resolve("build").createDirectories().resolve("out.txt").writeText("needle")
        listOf(".env", "server.pem", "secrets.json").forEach { project.resolve(it).writeText("needle") }
        root.resolve("outside.txt").writeText("needle")
        project.resolve("link.txt").createSymbolicLinkPointingTo(root.resolve("outside.txt"))
        project.resolve("alias.txt").createSymbolicLinkPointingTo(project.resolve(".env"))
        val files = ProjectFiles(root.toString())

        assertEquals(listOf("game"), files.projects())
        assertContains(files.read("game", "src/Tank.cs", 1, 1000), "1: class Tank {}")
        assertEquals("src/Tank.cs:2: // needle", files.search("game", "needle", 50))
        val listing = files.list("game", "", 50)
        assertContains(listing, "src/")
        listOf(".env", "server.pem", "secrets.json", "build").forEach { assertFalse(it in listing, it) }
        listOf(
            ".env", "server.pem", "secrets.json", "build/out.txt", "link.txt", "alias.txt",
            "../outside.txt", "/etc/passwd", "src/../.env", ".git/config",
        ).forEach { assertFailsWith<FileAccessException>(it) { files.read("game", it, 1, 1000) } }
        assertFailsWith<FileAccessException> { files.list("..", "", 50) }

        assertEquals("game/", files.list("*", "", 50))
        assertContains(files.list("*", "game/src", 50), "Tank.cs")
        assertContains(files.read("*", "game/src/Tank.cs", 1, 1000), "class Tank")
        assertEquals("game/src/Tank.cs:2: // needle", files.search("*", "needle", 50))
        listOf("game/.env", "outside.txt", "../outside.txt", "game/../outside.txt").forEach {
            assertFailsWith<FileAccessException>(it) { files.read("*", it, 1, 1000) }
        }
    }
}
