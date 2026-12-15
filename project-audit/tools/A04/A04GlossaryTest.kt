package app.simplewallet.core

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * A04 (audit round 4): the owner's glossary in the German texts of ui/Tr.kt.
 * Settings = "Optionen" (Android's own settings may stay "Einstellungen"), Backup = "Sicherung",
 * reminder timing = "Am Tag / 1 Tag davor / 3 Tage davor", tour Start = "Start".
 */
class A04GlossaryTest {
    private val tr = File("../app/src/main/java/app/simplewallet/ui/Tr.kt")

    private fun entries(): List<Pair<String, String>> {
        if (!tr.isFile) return emptyList()
        // Line by line: one "en" to "de" pair per line (a regex over the whole 200 kB file overflows the stack).
        val pair = Regex("^\\s*\"(.*?)\"\\s+to\\s+\"(.*)\",?\\s*$")
        return tr.readText().substringAfter("private val DE").lines().mapNotNull { l -> pair.find(l)?.let { it.groupValues[1] to it.groupValues[2] } }
    }

    @Test
    fun glossary() {
        val bad = mutableListOf<String>()
        for ((en, de) in entries()) {
            // The app's own Settings tab is "Optionen"; Android's settings app may be "Einstellungen".
            if (Regex("Einstellung").containsMatchIn(de) && !Regex("Android|Displaysperre|Handy|Benachrichtigung|Konten, Einträge").containsMatchIn(de)) bad += "Settings≠Optionen: $en -> $de"
            if (Regex("\\bBackups?\\b").containsMatchIn(de)) bad += "Backup≠Sicherung: $en -> $de"
            if (Regex("Los geht").containsMatchIn(de)) bad += "Start: $en -> $de"
            if (Regex("Tag(e)? vorher|Am selben Tag").containsMatchIn(de) && en in setOf("Same day", "1 day before", "3 days before")) bad += "Reminder timing≠davor: $en -> $de"
        }
        println(bad.joinToString("\n"))
        assertTrue("Glossary not followed:\n" + bad.joinToString("\n"), bad.isEmpty())
    }
}
