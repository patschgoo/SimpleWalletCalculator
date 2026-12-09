package app.simplewallet.core

import java.io.File
import org.junit.Test
import org.junit.Assert.assertTrue

/** Every text the app shows through tr("…") or trAs("id", …) must have a German entry in ui/Tr.kt. */
class GermanTextTest {
    private val ui = File("../app/src/main/java/app/simplewallet")
    private val lit = "\"((?:[^\"\\\\]|\\\\.)*)\""

    @Test
    fun everyTextHasGerman() {
        if (!ui.isDirectory) return // core built on its own, without the app sources
        val tr = File(ui, "ui/Tr.kt").readText()
        val keys = Regex("^\\s*$lit to \"", RegexOption.MULTILINE).findAll(tr).map { it.groupValues[1] }.toSet()
        val missing = sortedSetOf<String>()
        ui.walkTopDown().filter { it.extension == "kt" }.forEach { f ->
            val t = f.readText()
            Regex("\\btr\\(\\s*$lit").findAll(t).map { it.groupValues[1] }
                .filter { it.any(Char::isLetter) && it !in keys }.forEach { missing += "${f.name}: $it" }
            Regex("\\btrAs\\(\\s*$lit\\s*,\\s*$lit").findAll(t).map { it.groupValues[1] }
                .filter { it !in keys }.forEach { missing += "${f.name}: id $it" }
        }
        assertTrue("German missing for:\n" + missing.joinToString("\n"), missing.isEmpty())
    }
}
