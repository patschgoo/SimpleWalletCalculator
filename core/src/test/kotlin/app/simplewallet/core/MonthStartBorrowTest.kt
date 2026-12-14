package app.simplewallet.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

class MonthStartBorrowTest {
    private val today = LocalDate.of(2026, 12, 14)
    private fun base(s: Settings = Settings(setupDone = true)) = WalletData.fresh(today).copy(settings = s)

    @Test fun firstOfMonthIsTheDefault() {
        val p = BudgetPeriod(base())
        assertFalse(p.custom)
        assertEquals(YearMonth.of(2026, 12), p.monthOf(today))
        assertEquals(LocalDate.of(2026, 12, 31), p.end(YearMonth.of(2026, 12)))
    }

    @Test fun startDayNamesTheMonthItEndsIn() {
        val p = BudgetPeriod(base(Settings(setupDone = true, monthStart = 25)))
        val dec = YearMonth.of(2026, 12)
        assertEquals(LocalDate.of(2026, 11, 25), p.start(dec))
        assertEquals(LocalDate.of(2026, 12, 24), p.end(dec))
        assertEquals(dec, p.monthOf(today))
        assertEquals(YearMonth.of(2027, 1), p.monthOf(LocalDate.of(2026, 12, 25)))
        assertEquals(30, p.days(dec))
    }

    @Test fun monthStartSurvivesSaving() {
        val d = base(Settings(setupDone = true, monthStart = 25, monthStartPay = true, blackTheme = true, bankNotifs = true))
        val s = WalletJson.read(WalletJson.write(d), today).settings
        assertEquals(25, s.monthStart)
        assertTrue(s.monthStartPay && s.blackTheme && s.bankNotifs)
    }

    @Test fun payModeFollowsSalaryAndEarlyPay() {
        var d = base(Settings(setupDone = true, monthStartPay = true))
        assertFalse(BudgetPeriod(d).custom)
        val r = Recurring("r1", "Lohn", 180000, 1, RepeatUnit.MONTH, LocalDate.of(2026, 12, 27), "k1", 0xFF00AA00, income = true)
        d = d.copy(recurring = d.recurring + r)
        // Salary arrived 2 days early on 25 Nov: the December budget month starts that day.
        d = Ops.addTx(d, Tx(0, TxKind.IN, 180000, "Lohn", "k1", LocalDate.of(2026, 11, 25), sourceId = "r1")).first
        val p = BudgetPeriod(d)
        assertEquals(27, p.startDay)
        assertEquals(LocalDate.of(2026, 11, 25), p.start(YearMonth.of(2026, 12)))
        assertEquals(YearMonth.of(2026, 12), p.monthOf(LocalDate.of(2026, 11, 25)))
        assertEquals(YearMonth.of(2026, 11), p.monthOf(LocalDate.of(2026, 11, 24)))
    }

    @Test fun borrowingAddsMoneyAndAPayBack() {
        val d0 = base()
        val before = Ledger(d0, today).balance("k1")
        val d = Ops.borrow(d0, "Anna", "Pay back Anna", 5000, "k1", today)
        assertEquals(before + 5000, Ledger(d, today).balance("k1"))
        val p = d.planned.single { it.name == "Pay back Anna" }
        assertEquals(5000L, p.amountCents)
        assertTrue(d.txs.any { it.kind == TxKind.REPAY && it.sourceId == p.id && it.title == "Borrowed from Anna" })
    }
}
