package app.simplewallet.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class ViewsTest {
    private val day = LocalDate.of(2026, 12, 8)

    @Test fun newInstallsStartFresh() {
        val p = WalletData.fresh(day).settings.views
        assertFalse(p.remember)
        // Left on Calendar last time, but Start fresh opens the default List.
        assertEquals(0, Views.start(p, Views.BUDGET, 1))
        assertEquals(1, Views.start(p, Views.CAL, 0))
    }

    @Test fun rememberUsesHowYouLeftIt() {
        val p = ViewPrefs(remember = true)
        assertEquals(1, Views.start(p, Views.BUDGET, 1))
        assertEquals(3, Views.start(p, Views.TAB, 3))
        // Nothing saved yet, or junk: the default.
        assertEquals(0, Views.start(p, Views.BUDGET, null))
        assertEquals(0, Views.start(p, Views.REC_SORT, 7))
    }

    @Test fun pinnedViewRemembersEvenWhenFresh() {
        val p = Views.togglePin(ViewPrefs(), Views.BUDGET)
        assertTrue(Views.remembers(p, Views.BUDGET))
        assertEquals(2, Views.start(p, Views.BUDGET, 2))
        assertEquals(0, Views.start(p, Views.REC_TOTAL, 1))
        assertFalse(Views.remembers(Views.togglePin(p, Views.BUDGET), Views.BUDGET))
    }

    @Test fun defaultsAreChoosable() {
        var p = Views.withDefault(ViewPrefs(), Views.BUDGET, 2)
        p = Views.withDefault(p, Views.TAB, 3) // Settings is no default: ignored
        assertEquals(2, Views.start(p, Views.BUDGET, 1))
        assertEquals(0, Views.default(p, Views.TAB))
        p = Views.withDefault(p, Views.BUDGET, 0)
        assertTrue(p.defaults.isEmpty())
    }

    @Test fun survivesSaveAndLoad() {
        val d0 = WalletData.fresh(day)
        val v = ViewPrefs(remember = false, pins = setOf(Views.BUDGET, Views.CASH), defaults = mapOf(Views.CAL to 2, Views.TAB to 1))
        val back = WalletJson.read(WalletJson.write(d0.copy(settings = d0.settings.copy(views = v))), day).settings.views
        assertEquals(v, back)
        // Older files without the key load as Start fresh with built-in defaults.
        val old = WalletJson.write(d0).replace("\"views\"", "\"viewsOld\"")
        assertEquals(ViewPrefs(), WalletJson.read(old, day).settings.views)
    }
}
