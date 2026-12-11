package app.simplewallet.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/** Money › Coming up: one list with All / To pay / To get pills, each item once (UX-006). */
class ComingUpFilterTest {
    private val day = LocalDate.of(2026, 12, 10)

    private fun wallet(): WalletData {
        val d = Ops.finishSetup(WalletData.fresh(day), listOf(Ops.SetupAccount("Giro", AccountKind.BANK, SavingsMode.PART, 300_000)), LimitMode.SPEND, 100_000)
        val giro = d.accounts[0].id
        return d.copy(
            txs = d.txs + Tx(1, TxKind.OUT, 31_200, "Car insurance", giro, LocalDate.of(2026, 12, 20)) +
                Tx(3, TxKind.MOVE, 5_000, "To savings", giro, LocalDate.of(2026, 12, 15), toAccountId = giro),
            recurring = listOf(
                Recurring("n", "Netflix", 1_299, 1, RepeatUnit.MONTH, LocalDate.of(2026, 12, 11), giro, 0),
                Recurring("l", "Lohn", 180_000, 1, RepeatUnit.MONTH, LocalDate.of(2026, 12, 30), giro, 0, income = true)
            ),
            planned = listOf(Planned("gift", "Weihnachtsgeschenke", 12_000, LocalDate.of(2026, 12, 20), giro)),
            owed = listOf(Owed("lena", "Lena", 4_000, giro, lent = true, since = LocalDate.of(2026, 12, 1)))
        )
    }

    @Test fun eachItemOnceAndPillsSplitInAndOut() {
        val all = Ledger(wallet(), day).upcoming(Coming.until(day))
        // Planned and owed items are in the one list once (no second section).
        assertEquals(1, all.count { it.id == "gift" })
        assertEquals(1, all.count { it.id == "lena" })
        val pay = Coming.filter(all, UpcomingFilter.PAY)
        val get = Coming.filter(all, UpcomingFilter.GET)
        assertTrue(pay.all { !it.income })
        assertTrue(get.all { it.income })
        assertTrue(pay.any { it.id == "gift" } && pay.any { it.name == "Netflix" } && pay.any { it.name == "Car insurance" })
        assertTrue(get.any { it.id == "lena" } && get.any { it.name == "Lohn" })
        // A dated move is neither in nor out: only under All.
        assertTrue(all.any { it.name == "To savings" })
        assertFalse((pay + get).any { it.name == "To savings" })
        assertEquals(all, Coming.filter(all, UpcomingFilter.ALL))
    }

    @Test fun onlyPlannedAndOwedHaveAButton() {
        val all = Ledger(wallet(), day).upcoming(Coming.until(day))
        assertEquals(setOf("gift", "lena"), all.filter { Coming.settles(it) }.map { it.id }.toSet())
    }

    @Test fun listGoesTwoMonthsAhead() {
        assertEquals(LocalDate.of(2027, 2, 10), Coming.until(day))
        // Netflix repeats in the window: Dec 11, Jan 11, Feb 11 is past the end.
        val n = Ledger(wallet(), day).upcoming(Coming.until(day)).count { it.name == "Netflix" }
        assertEquals(2, n)
    }
}
