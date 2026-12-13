// server-client: what is, and is not, in the files git would take.
package io.github.saketh77.voai

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

private val repository = File("..").canonicalFile // tests run in app/

private fun line(file: String, key: String): String? = File(repository, file).takeIf { it.exists() }
    ?.readLines()?.firstOrNull { it.startsWith("$key=") }?.substringAfter('=')?.trim()?.takeIf { it.isNotEmpty() }

class RepositoryTest {
    @Test fun theHostIsInOneFileAndNoTokenIsCommitted() {
        val git = ProcessBuilder("git", "-C", repository.path, "ls-files", "--cached", "--others", "--exclude-standard").start()
        val files = git.inputStream.bufferedReader().readLines()
        assertEquals(0, git.waitFor())
        val host = line("server.properties", "VOAI_SERVER_HOST")!!
        // The token this computer builds with, if it has one, must be in no file git would take.
        val token = line("local.properties", "VOAI_APP_TOKEN")
        val withHost = mutableListOf<String>()
        for (file in files) {
            val text = File(repository, file).takeIf { it.isFile }?.readText() ?: continue
            if (text.contains(host)) withHost.add(file)
            val assigned = Regex("(?m)^VOAI_APP_TOKEN *= *\\S").containsMatchIn(text)
            assertTrue("a token in $file", !assigned && (token == null || !text.contains(token)))
        }
        assertEquals(listOf("server.properties"), withHost)
    }

    @Test fun aReleaseBuildCarriesNoToken() {
        val build = File(repository, "app/build.gradle.kts").readText()
        assertTrue(build.contains("""release { buildConfigField("String", "APP_TOKEN", "\"\"") }"""))
    }
}
