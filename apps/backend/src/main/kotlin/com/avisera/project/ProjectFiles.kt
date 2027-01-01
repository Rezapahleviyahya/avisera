package com.avisera.project

import org.springframework.beans.factory.annotation.Value
import org.springframework.stereotype.Component
import java.nio.file.Files
import java.nio.file.Path
import java.util.concurrent.TimeUnit
import kotlin.io.path.isDirectory
import kotlin.io.path.listDirectoryEntries
import kotlin.io.path.name

private const val MAX_FILE_BYTES = 1_000_000L
private const val NO_MATCHES = "No matches"

// A second line of defence for secrets that were not git-ignored. A name list cannot catch everything.
private val SECRET = Regex(
    """(\.env(?!\.example$)(\..*)?|.*\.env|\.npmrc|\.netrc|\.pypirc|\.git-credentials|\.ssh|\.aws|id_(rsa|dsa|ecdsa|ed25519).*|""" +
        """.*\.(pem|key|p12|pfx|jks|keystore|tfstate)|(credentials|secrets?|service-?account)[^/]*\.(json|ya?ml|properties|txt|xml|toml)|""" +
        """(local|keystore)\.properties|google-services\.json|application-secrets?\..*)""",
    RegexOption.IGNORE_CASE,
)

/** Scope covering every project. Paths then start with the project name. */
const val ALL_PROJECTS = "*"

/** A mistake the model can read and correct. */
class FileAccessException(message: String) : RuntimeException(message)

/**
 * Read-only access to Git projects directly inside the projects folder. Only files Git does not ignore
 * are visible, which keeps out build output, dependencies and ignored secrets.
 */
@Component
class ProjectFiles(@Value("\${avisera.projects-root}") root: String) {
    private val root: Path = Path.of(root)

    fun projects(): List<String> =
        if (!root.isDirectory()) emptyList()
        else root.listDirectoryEntries().filter { it.isDirectory() && it.resolve(".git").isDirectory() }
            .map { it.name }.sorted()

    /** The real path of a project that has Unity's folders, or null. */
    fun unityProject(project: String): Path? = project.takeIf { it in projects() }
        ?.let { root.resolve(it).toRealPath() }
        ?.takeIf { it.resolve("Assets").isDirectory() && it.resolve("ProjectSettings").isDirectory() }

    private fun directory(project: String): Path {
        if (project !in projects()) throw FileAccessException("Unknown project")
        return root.resolve(project).toRealPath()
    }

    private fun allowed(path: String) = path.split('/').none { it == ".git" || SECRET.matches(it) }

    private fun files(project: String): List<String> {
        // fsmonitor is switched off because a repository's config could otherwise run a program here.
        val process = ProcessBuilder(
            "git", "-c", "core.fsmonitor=false", "ls-files", "-z", "--cached", "--others", "--exclude-standard",
        ).directory(directory(project).toFile()).redirectError(ProcessBuilder.Redirect.DISCARD).start()
        val output = process.inputStream.readBytes().decodeToString()
        if (!process.waitFor(30, TimeUnit.SECONDS) || process.exitValue() != 0) throw FileAccessException("Git failed")
        return output.split('\u0000').filter { it.isNotEmpty() && allowed(it) }.sorted()
    }

    /** Null when the file must not or cannot be read as text. */
    private fun text(base: Path, file: String): String? {
        val real = runCatching { base.resolve(file).toRealPath() }.getOrNull() ?: return null
        // Checked again on the real path, so a symlink cannot lead outside or to a secret.
        if (!real.startsWith(base) || !allowed(base.relativize(real).toString())) return null
        if (!Files.isRegularFile(real) || Files.size(real) > MAX_FILE_BYTES) return null
        val bytes = Files.readAllBytes(real)
        return if (0.toByte() in bytes) null else bytes.decodeToString()
    }

    /** Splits "game/src/A.cs" into the project and the path inside it. */
    private fun split(path: String): Pair<String, String> {
        val clean = path.trim().removePrefix("./").trim('/')
        return clean.substringBefore('/') to clean.substringAfter('/', "")
    }

    fun list(scope: String, folder: String, limit: Int): String {
        if (scope != ALL_PROJECTS) return listIn(scope, folder, limit)
        val (project, rest) = split(folder)
        return if (project.isEmpty() || project == ".") projects().joinToString("\n") { "$it/" } else listIn(project, rest, limit)
    }

    fun search(scope: String, query: String, limit: Int): String {
        if (scope != ALL_PROJECTS) return searchIn(scope, query, limit)
        val hits = mutableListOf<String>()
        for (project in projects()) {
            if (hits.size >= limit) break
            val found = searchIn(project, query, limit - hits.size)
            if (found != NO_MATCHES) hits += found.lines().map { "$project/$it" }
        }
        return if (hits.isEmpty()) NO_MATCHES else hits.joinToString("\n")
    }

    fun read(scope: String, file: String, fromLine: Int, maxChars: Int): String {
        if (scope != ALL_PROJECTS) return readIn(scope, file, fromLine, maxChars)
        val (project, rest) = split(file)
        return readIn(project, rest, fromLine, maxChars)
    }

    /** The contents of one folder; "" is the project root. */
    private fun listIn(project: String, folder: String, limit: Int): String {
        val prefix = folder.trim().removePrefix("./").trim('/').let { if (it.isEmpty() || it == ".") "" else "$it/" }
        val entries = files(project).filter { it.startsWith(prefix) }.map {
            val rest = it.removePrefix(prefix)
            if ('/' in rest) rest.substringBefore('/') + "/" else rest
        }.distinct()
        if (entries.isEmpty()) return "Nothing found in '$folder'"
        val more = if (entries.size > limit) "\n(${entries.size - limit} more entries not shown)" else ""
        return entries.take(limit).joinToString("\n") + more
    }

    /** Case-insensitive plain-text search in file names and contents. */
    private fun searchIn(project: String, query: String, limit: Int): String {
        if (query.isBlank()) throw FileAccessException("The query is empty")
        val base = directory(project)
        val hits = mutableListOf<String>()
        for (file in files(project)) {
            if (hits.size >= limit) break
            if (file.contains(query, ignoreCase = true)) hits += file
            text(base, file)?.lineSequence()?.forEachIndexed { index, line ->
                if (hits.size < limit && line.contains(query, ignoreCase = true)) {
                    hits += "$file:${index + 1}: ${line.trim().take(160)}"
                }
            }
        }
        return if (hits.isEmpty()) NO_MATCHES else hits.joinToString("\n")
    }

    /** Numbered lines starting at [fromLine], cut at [maxChars]. */
    private fun readIn(project: String, file: String, fromLine: Int, maxChars: Int): String {
        val path = file.trim().removePrefix("./")
        if (path !in files(project)) throw FileAccessException("No readable file '$file'. Use list_files or search.")
        val content = text(directory(project), path)
            ?: throw FileAccessException("'$file' is binary, too large or not allowed")
        val lines = content.lines()
        val result = StringBuilder()
        var number = fromLine.coerceAtLeast(1)
        while (number <= lines.size && result.length < maxChars) {
            result.append(number).append(": ").append(lines[number - 1].take(500)).append('\n')
            number++
        }
        if (number <= lines.size) result.append("(continues; ${lines.size} lines, call again with from_line=$number)")
        return result.toString().ifEmpty { "The file has ${lines.size} lines" }
    }
}
