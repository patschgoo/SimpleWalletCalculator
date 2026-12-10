package app.simplewallet.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

class BudgetAlertsTest {
    private val day = LocalDate.of(2026, 12, 20)

    private fun setUp(limit: Cents = 100_000, mode: LimitMode = LimitMode.SPEND, keep: Cents = 0): WalletData {
        val d = Ops.finishSetup(
            WalletData.fresh(day),
            listOf(
                Ops.SetupAccount("Giro", AccountKind.BANK, SavingsMode.PART, 300_000),
                Ops.SetupAccount("Bargeld", AccountKind.CASH, SavingsMode.PART, 5_000)
            ),
            mode, if (mode == LimitMode.KEEP) keep else limit
        )
        return d
    }

    private fun spend(d: WalletData, cents: Cents, cat: String? = null) =
        Ops.addTx(d, Tx(0, TxKind.OUT, cents, "x", d.accounts[0].id, day, categoryId = cat)).first

    private fun due(d: WalletData, sent: Set<String> = emptySet()) = BudgetAlerts.due(Ledger(d, day), day, sent)

    @Test fun nothingBelow80() {
        val d = spend(setUp(), 79_999)
        val r = due(d)
        assertTrue(r.alerts.isEmpty())
        assertTrue(r.marks.isEmpty())
    }

    @Test fun at80OnceThenAt100() {
        var d = spend(setUp(), 80_000)
        val r = due(d)
        assertEquals(1, r.alerts.size)
        val a = r.alerts[0]
        assertEquals(80, a.percent)
        assertNull(a.categoryId)
        assertEquals(20_000L, a.leftCents)
        assertEquals(12, a.daysLeft)
        assertEquals(YearMonth.of(2026, 12), a.month)
        assertEquals(setOf("2026-12|limit|80"), r.marks)
        // Already sent: nothing new.
        val sent = r.marks
        d = spend(d, 5_000)
        assertTrue(due(d, sent).alerts.isEmpty())
        // Past the limit: the 100 % note.
        d = spend(d, 16_200)
        val r2 = due(d, sent)
        assertEquals(listOf(100), r2.alerts.map { it.percent })
        assertEquals(101_200L, r2.alerts[0].spentCents)
        assertEquals(-1_200L, r2.alerts[0].leftCents)
        assertTrue(due(d, sent + r2.marks).alerts.isEmpty())
    }

    @Test fun jumpPast100SendsOneNoteAndMarksBoth() {
        val d = spend(setUp(), 120_000)
        val r = due(d)
        assertEquals(listOf(100), r.alerts.map { it.percent })
        assertEquals(setOf("2026-12|limit|80", "2026-12|limit|100"), r.marks)
    }

    @Test fun onlyTheChosenThreshold() {
        var d = setUp()
        d = d.copy(settings = d.settings.copy(budgetWarnAt = 100))
        assertTrue(due(spend(d, 90_000)).alerts.isEmpty())
        assertEquals(listOf(100), due(spend(d, 100_000)).alerts.map { it.percent })
        d = d.copy(settings = d.settings.copy(budgetWarnAt = 80))
        val r = due(spend(d, 130_000))
        assertEquals(listOf(80), r.alerts.map { it.percent })
        assertEquals(setOf("2026-12|limit|80"), r.marks)
    }

    @Test fun offNoLimitAndTravelSendNothing() {
        val d = spend(setUp(), 150_000)
        assertTrue(due(d.copy(settings = d.settings.copy(budgetWarnOn = false))).alerts.isEmpty())
        assertTrue(due(d.copy(settings = d.settings.copy(monthlyLimitCents = 0))).alerts.isEmpty())
        assertTrue(due(d.copy(settings = d.settings.copy(travelMode = true))).alerts.isEmpty())
    }

    @Test fun lastMonthMarksDoNotCountAndArePruned() {
        val d = spend(setUp(), 85_000)
        val old = setOf("2026-11|limit|80", "2026-11|limit|100")
        assertEquals(1, due(d, old).alerts.size)
        assertEquals(setOf("2026-12|limit|80"), BudgetAlerts.prune(old + "2026-12|limit|80", day))
    }

    @Test fun categoryLimitsOnlyWhenSwitchedOn() {
        var d = setUp(limit = 1_000_000)
        val cat = d.categories.first { !it.isIncome }
        d = d.copy(categories = d.categories.map { if (it.id == cat.id) it.copy(limitCents = 40_000) else it })
        d = spend(d, 33_000, cat.id)
        assertTrue(due(d).alerts.isEmpty())
        d = d.copy(settings = d.settings.copy(budgetWarnCats = true))
        val r = due(d)
        assertEquals(1, r.alerts.size)
        assertEquals(cat.id, r.alerts[0].categoryId)
        assertEquals(cat.name, r.alerts[0].categoryName)
        assertEquals(80, r.alerts[0].percent)
        assertEquals(setOf("2026-12|cat:${cat.id}|80"), r.marks)
    }

    @Test fun keepModeUsesWhatIsSpendable() {
        // 305.000 in total, keep 205.000: 100.000 may be spent this month.
        var d = setUp(mode = LimitMode.KEEP, keep = 205_000)
        d = spend(d, 85_000)
        val r = due(d)
        assertEquals(listOf(80), r.alerts.map { it.percent })
        assertEquals(100_000L, r.alerts[0].limitCents)
        assertEquals(15_000L, r.alerts[0].leftCents)
    }

    @Test fun settingsRoundTrip() {
        val d = setUp()
        val def = WalletJson.read(WalletJson.write(d), day).settings
        assertTrue(def.budgetWarnOn)
        assertEquals(0, def.budgetWarnAt)
        assertFalse(def.budgetWarnCats)
        val changed = d.copy(settings = d.settings.copy(budgetWarnOn = false, budgetWarnAt = 100, budgetWarnCats = true))
        val back = WalletJson.read(WalletJson.write(changed), day).settings
        assertFalse(back.budgetWarnOn)
        assertEquals(100, back.budgetWarnAt)
        assertTrue(back.budgetWarnCats)
    }

    @Test fun widgetInfoAndCashAccount() {
        val d = spend(setUp(), 58_800)
        val i = HomeWidget.info(Ledger(d, day), day)
        assertEquals(41_200L, i.leftCents)
        assertFalse(i.over)
        assertTrue(i.limitSet)
        assertEquals(12, i.daysLeft)
        assertEquals(d.accounts.first { it.kind == AccountKind.CASH }.id, HomeWidget.cashAccountId(d))
        val noCash = d.copy(accounts = d.accounts.filter { it.kind != AccountKind.CASH })
        assertNull(HomeWidget.cashAccountId(noCash))
        assertFalse(HomeWidget.info(Ledger(d.copy(settings = d.settings.copy(monthlyLimitCents = 0)), day), day).limitSet)
    }
}
