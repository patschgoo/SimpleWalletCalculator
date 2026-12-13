package app.simplewallet.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/** 13 Dec, decision 3 A: a deleted goal leaves no Set aside / Released entries behind. */
class DeletedGoalTest {
    private val day = LocalDate.of(2026, 12, 13)

    private fun setUp(): WalletData = Ops.finishSetup(
        WalletData.fresh(day),
        listOf(Ops.SetupAccount("Konto 1", AccountKind.BANK, SavingsMode.PART, 300_000)),
        LimitMode.SPEND, 100_000
    )

    private fun goalRows(d: WalletData) = d.txs.filter { it.kind == TxKind.GOAL }

    @Test fun deletingABuyGoalTakesItsEntriesAndFreesTheMoney() {
        var d = setUp()
        val k = d.accounts[0].id
        val free0 = Ledger(d, day).free(k)
        d = Goals.add(d, "Handy", 40_000, null, null, 0)
        val g = d.goals[0].id
        d = Goals.putIn(d, g, 5_000, k, day)
        d = Goals.putIn(d, g, 5_000, k, day)
        assertEquals(2, Goals.markerCount(d, g))
        d = Goals.delete(d, g, day)
        assertTrue(goalRows(d).isEmpty())
        val l = Ledger(d, day)
        assertEquals(300_000L, l.balance(k))
        assertEquals(free0, l.free(k))
    }

    @Test fun deletingAKeptEveryMonthGoalKeepsTheKeptMoney() {
        var d = setUp()
        val k = d.accounts[0].id
        d = Goals.add(d, "Handy", 10_000, null, null, 0, monthly = true)
        val g = d.goals[0].id
        d = Goals.putIn(d, g, 5_000, k, day)
        d = Goals.putIn(d, g, 5_000, k, day)
        d = Goals.keep(d, g, day)
        val saved = Ledger(d, day).nativeSavedPart(k)
        d = Goals.delete(d, g, day)
        assertTrue(goalRows(d).isEmpty())
        assertEquals(saved, Ledger(d, day).nativeSavedPart(k))
        assertEquals(300_000L, Ledger(d, day).balance(k))
    }

    @Test fun leftoversFromOlderVersionsGoOnLoadButMarkedMoneyStays() {
        var d = setUp()
        val k = d.accounts[0].id
        d = Goals.add(d, "Handy", 10_000, null, null, 0, monthly = true)
        d = Goals.add(d, "Bike", 50_000, null, null, 0)
        val (h, b) = d.goals[0].id to d.goals[1].id
        d = Goals.putIn(d, h, 10_000, k, day)
        d = Goals.keep(d, h, day)
        d = Goals.putIn(d, b, 7_000, k, day)
        // As an older app left it: goals gone, their entries still there.
        val old = d.copy(goals = emptyList())
        val back = WalletJson.read(WalletJson.write(old), day)
        assertTrue(back.txs.none { it.kind == TxKind.GOAL && it.sourceId == h })
        // Bike's 70 € is still marked: it stays for "Check my data" to release.
        assertEquals(7_000L, back.txs.filter { it.kind == TxKind.GOAL && it.sourceId == b }.sumOf { it.amountCents })
    }
}
