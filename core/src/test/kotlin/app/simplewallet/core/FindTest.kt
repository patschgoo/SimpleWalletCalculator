package app.simplewallet.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class FindTest {
    private fun tx(c: Long, t: String = "Zalando") = Tx(1, TxKind.OUT, c, t, "k1", LocalDate.of(2026, 12, 4))

    @Test fun amountsAsFarAsTyped() {
        assertEquals(4990L..4990L, Find.amounts("49,90"))
        assertEquals(4990L..4999L, Find.amounts("49,9"))
        assertEquals(4900L..4999L, Find.amounts("49"))
        assertEquals(4990L..4990L, Find.amounts("−49,90 €"))
        assertEquals(100000L..100099L, Find.amounts("1.000"))
        assertNull(Find.amounts("7-Eleven"))
        assertNull(Find.amounts("Lidl 5"))
        assertNull(Find.amounts(""))
    }

    @Test fun findsAmountsAndEveryWord() {
        assertTrue(Find.matches(tx(4990), "49,90", listOf("Zalando")))
        assertFalse(Find.matches(tx(4991), "49,90", listOf("Zalando")))
        assertTrue(Find.matches(tx(100, "Pizza 49"), "49", listOf("Pizza 49")))
        assertTrue(Find.matches(tx(100), "konto shoes", listOf("Shoes", "Konto 1", "Savings")))
        assertTrue(Find.matches(tx(100), "savings", listOf("Shoes", "Konto 1", "Savings")))
        assertFalse(Find.matches(tx(100), "konto hat", listOf("Shoes", "Konto 1")))
        assertTrue(Find.matches(tx(5000).copy(fx = Fx("USD", 5495, 1.099)), "54,95", emptyList()))
    }

    @Test fun homeParts() {
        val s = Settings()
        assertEquals(HomeParts.ALL, HomeParts.order(s))
        assertEquals(HomeParts.ALL - HomeParts.MONTH, HomeParts.shown(s, false))
        assertEquals(HomeParts.ALL, HomeParts.shown(s, true))
        val m = HomeParts.move(s, 3, 0)
        assertEquals("recent", HomeParts.order(m).first())
        // What was chosen under "Home shows" before still counts, until a part is switched.
        val old = s.copy(homeShows = HomeShows.TOTAL)
        assertFalse("accounts" in HomeParts.shown(old, false))
        val on = HomeParts.switch(old, "accounts", false)
        assertTrue("accounts" in HomeParts.shown(on, false))
        assertFalse("month" in HomeParts.shown(on, false))
        assertTrue("month" in HomeParts.shown(HomeParts.switch(on, "month", false), false))
        // A part a later version adds goes to its place.
        assertEquals(HomeParts.ALL.size, HomeParts.order(s.copy(homeOrder = listOf("recent", "gone", "left"))).size)
        val d = WalletData.fresh(LocalDate.of(2026, 12, 1)).copy(settings = HomeParts.switch(m, "left", false))
        assertEquals(d.settings.homeOrder to d.settings.homeOff, WalletJson.read(WalletJson.write(d), LocalDate.of(2026, 12, 1)).settings.let { it.homeOrder to it.homeOff })
    }
}
