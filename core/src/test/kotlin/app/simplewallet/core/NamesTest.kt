package app.simplewallet.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NamesTest {
    private val ids = Defaults.categories.filter { !it.isIncome && it.onSpent }.map { it.id }.toSet()
    private fun g(t: String, people: Set<String> = emptySet()) = Recognition.guess(t, emptyMap(), ids, people)

    @Test fun firstNamesAreFamily() {
        for (t in listOf("Hans", "Gabi", "Lukas", "Mehmet", "Aylin", "Olga", "Geschenk Jana", "für Uwe", "Jürgen", "Sören", "Mami"))
            assertEquals(t, "family", g(t)?.categoryId)
        assertTrue(g("Hans")!!.person)
    }

    @Test fun shopsAndWordsWin() {
        assertEquals("eat", g("Pizza mit Hans")?.categoryId)
        assertEquals("groc", g("Lidl Hans")?.categoryId)
        assertEquals("eat", g("Hans im Glück")?.categoryId)
        assertEquals("eat", g("Peter Pane")?.categoryId)
        assertEquals("shop", g("Otto")?.categoryId)
        assertEquals("clothes", g("Tom Tailor")?.categoryId)
        assertEquals("clothes", g("Marc O'Polo")?.categoryId)
        assertEquals("clothes", g("Ernsting's family")?.categoryId)
        assertEquals("fuel", g("getankt Klaus")?.categoryId)
    }

    @Test fun nameBeatsPaymentServiceAndBank() {
        assertEquals("family", g("PayPal an Hans")?.categoryId)
        assertEquals("family", g("Überweisung Anna")?.categoryId)
        assertEquals(null, g("Überweisung Sparkasse"))
    }

    @Test fun namesYouLentToAreKnown() {
        assertEquals(null, g("Jola"))
        val d = WalletData.fresh(java.time.LocalDate.of(2026, 12, 9)).let {
            it.copy(owed = listOf(Owed("o1", "Jola", 2000, "k1", lent = true, since = java.time.LocalDate.of(2026, 12, 1)),
                Owed("o2", "Steuer", 9000, "k1", lent = false, since = java.time.LocalDate.of(2026, 12, 1))))
        }
        val people = Recognition.peopleOf(d)
        assertEquals(setOf("jola"), people)
        assertEquals("family", g("Jola", people)?.categoryId)
    }

    @Test fun noNameWithoutTheCategory() {
        assertEquals(null, Recognition.guess("Hans", emptyMap(), ids - "family"))
    }
}
