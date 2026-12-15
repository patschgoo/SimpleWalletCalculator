package app.simplewallet.core

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The six languages added on 15 Dec (pick 13A): each has every text the German map has, with the same
 * placeholders, so no screen falls back to English and no String.format breaks.
 */
class LanguagesTest {
    private val ui = File("../app/src/main/java/app/simplewallet/ui")
    private val pair = Regex("^\\s*\"(.*?)\"\\s+to\\s+\"(.*)\",?\\s*$")
    private val ph = Regex("%\\d\\\\\\$[sd]|%[sd]")

    private fun entries(file: String, after: String): Map<String, String> =
        File(ui, file).readText().substringAfter(after).lines().mapNotNull { l -> pair.find(l)?.let { it.groupValues[1] to it.groupValues[2] } }.toMap()

    @Test
    fun everyLanguageIsComplete() {
        if (!ui.isDirectory) return
        val de = entries("Tr.kt", "private val DE")
        val bad = mutableListOf<String>()
        for (code in listOf("Es", "Fr", "It", "Pl", "Pt", "Tr")) {
            val m = entries("Tr$code.kt", "Map<String, String> = hashMapOf(")
            for ((en, _) in de) {
                val t = m[en]
                if (t == null) { bad += "$code missing: $en"; continue }
                if (ph.findAll(en).map { it.value }.sorted().toList() != ph.findAll(t).map { it.value }.sorted().toList()) bad += "$code placeholders: $en -> $t"
            }
        }
        assertTrue(bad.take(40).joinToString("\n"), bad.isEmpty())
    }
}
