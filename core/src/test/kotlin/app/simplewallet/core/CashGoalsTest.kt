package app.simplewallet.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/** Pick 1B (12 Dec 2026): goals can use cash, and the bill counts follow the goal money. */
class CashGoalsTest {
    private val day = LocalDate.of(2026, 12, 12)

    /** Giro 1.200 €, cash counted: To spend 5 × 20 €, Set aside 1 × 50 €. */
    private fun setUp(): WalletData {
        var d = Ops.finishSetup(WalletData.fresh(day), listOf(
            Ops.SetupAccount("Giro", AccountKind.BANK, SavingsMode.PART, 120_000),
            Ops.SetupAccount("Bargeld", AccountKind.CASH, SavingsMode.PART, 0)), LimitMode.SPEND, 100_000)
        d = Cash.setCounts(d, cash(d), mapOf(2000 to 5), mapOf(5000 to 1), day)
        return d
    }
    private fun giro(d: WalletData) = d.accounts[0].id
    private fun cash(d: WalletData) = d.accounts[1].id
    private fun acct(d: WalletData) = d.accounts[1]

    @Test fun buyGoalTakesCashAndBillsMove() {
        var d = setUp()
        d = Goals.add(d, "Bike", 30_000, null, null, 0)
        val g = d.goals.last()
        assertTrue(Goals.sources(d, g).any { it.id == cash(d) })
        d = Goals.putIn(d, g.id, 4_000, cash(d), day, mapOf(2000 to 2))
        val l = Ledger(d, day)
        assertEquals(4_000L, Goals.held(l, d.goals.last()))
        assertEquals(15_000L, l.nativeBalance(cash(d)))
        assertEquals(6_000L, l.free(cash(d)))
        assertEquals(mapOf(2000 to 3), acct(d).cashSpend)
        assertEquals(mapOf(5000 to 1, 2000 to 2), acct(d).cashSaved)
        // Counting the same bills again keeps the goal and the plain saved 50 €.
        val a = acct(d)
        d = Cash.saveCount(d, cash(d), a.cashSpend, a.cashSaved, true, day)
        val l2 = Ledger(d, day)
        assertEquals(4_000L, Goals.held(l2, d.goals.last()))
        assertEquals(5_000L, l2.nativeSavedPart(cash(d)))
        assertEquals(15_000L, l2.nativeBalance(cash(d)))
        assertEquals(0L, Cash.goalShort(d, cash(d), a.cashSaved, day))
    }

    @Test fun releaseAndSpendMoveBillsBack() {
        var d = setUp()
        d = Goals.add(d, "Bike", 30_000, null, null, 0)
        val g = d.goals.last().id
        d = Goals.putIn(d, g, 4_000, cash(d), day)
        d = Goals.takeOut(d, g, 2_000, null, day)
        assertEquals(mapOf(2000 to 4), acct(d).cashSpend)
        assertEquals(mapOf(5000 to 1, 2000 to 1), acct(d).cashSaved)
        d = Goals.spend(d, g, "other", day)
        assertEquals(mapOf(5000 to 1), acct(d).cashSaved)
        val l = Ledger(d, day)
        assertEquals(13_000L, l.nativeBalance(cash(d)))
        assertEquals(Cash.counted(acct(d)), l.nativeBalance(cash(d)))
    }

    @Test fun shortCountAsksAndSettles() {
        var d = setUp()
        d = Goals.add(d, "Bike", 30_000, null, null, 0)
        val g = d.goals.last().id
        d = Goals.putIn(d, g, 4_000, cash(d), day)
        // Set aside counted 70 € (50 + 20) while goals hold 40 € + plain 50 €: plain part covers it, no question.
        assertEquals(0L, Cash.goalShort(d, cash(d), mapOf(5000 to 1, 2000 to 1), day))
        // Counted only 20 €: 20 € of Bike's money is missing.
        assertEquals(2_000L, Cash.goalShort(d, cash(d), mapOf(2000 to 1), day))
        d = Goals.settleCashShort(d, g, cash(d), 2_000, spent = true, date = day)
        val l = Ledger(d, day)
        assertEquals(2_000L, Goals.held(l, d.goals.last()))
        assertEquals(13_000L, l.nativeBalance(cash(d)))
        d = Cash.saveCount(d, cash(d), mapOf(2000 to 3), mapOf(5000 to 1, 2000 to 1), true, day)
        val l2 = Ledger(d, day)
        assertEquals(2_000L, Goals.held(l2, d.goals.last()))
        assertEquals(5_000L, l2.nativeSavedPart(cash(d)))
    }

    @Test fun savingsGoalOnCashKeepsMoneyAfterRecount() {
        var d = setUp()
        d = Goals.add(d, "Emergency", 20_000, null, cash(d), 0)
        val g = d.goals.last().id
        // Already in Bargeld: 2 × 20 € go from To spend to Set aside.
        d = Goals.putIn(d, g, 4_000, null, day, mapOf(2000 to 2))
        assertEquals(9_000L, Goals.shown(Ledger(d, day), d.goals.last()))
        assertEquals(mapOf(5000 to 1, 2000 to 2), acct(d).cashSaved)
        // From Giro: the bills you got (1 × 50 €, 1 × 10 €) land in Set aside, balance and count still match.
        d = Goals.putIn(d, g, 6_000, giro(d), day, mapOf(5000 to 1, 1000 to 1))
        val l = Ledger(d, day)
        assertEquals(15_000L, Goals.shown(l, d.goals.last()))
        assertEquals(Cash.counted(acct(d)), l.nativeBalance(cash(d)))
        val a = acct(d)
        d = Cash.saveCount(d, cash(d), a.cashSpend, a.cashSaved, true, day)
        assertEquals(15_000L, Goals.shown(Ledger(d, day), d.goals.last()))
        // Set aside counted 50 € of the goal's 150 €: 100 € is goal money, so the app asks.
        assertEquals(10_000L, Cash.goalShort(d, cash(d), mapOf(2000 to 2, 1000 to 1), day))
    }

    @Test fun pickFindsExactBills() {
        val a = Account("c", "C", AccountKind.CASH, SavingsMode.PART)
        assertEquals(mapOf(2000 to 3), Cash.pick(a, mapOf(5000 to 1, 2000 to 3), 6_000))
        assertEquals(null, Cash.pick(a, mapOf(5000 to 1), 3_000))
        assertEquals(mapOf(5000 to 1, 1000 to 1), Cash.pick(a, null, 6_000))
    }
}
