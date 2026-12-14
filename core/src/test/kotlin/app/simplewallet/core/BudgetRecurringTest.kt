package app.simplewallet.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

/** Recurring payments and money in on Budget, and the "count recurring in my limit" switch. */
class BudgetRecurringTest {
    private val day = LocalDate.of(2026, 12, 10)
    private val m = YearMonth.from(day)

    private fun data(): WalletData {
        var d = WalletData.fresh(day).copy(settings = WalletData.fresh(day).settings.copy(limitMode = LimitMode.SPEND, monthlyLimitCents = 150_000))
        d = d.copy(recurring = listOf(
            Recurring("r1", "Miete", 45_000, 1, RepeatUnit.MONTH, LocalDate.of(2026, 12, 1), "k1", 0xFF000000, categoryId = "ins"),
            Recurring("r2", "Netflix", 1_399, 1, RepeatUnit.MONTH, LocalDate.of(2026, 12, 19), "k1", 0xFF000000),
            Recurring("r3", "Lohn", 180_000, 1, RepeatUnit.MONTH, LocalDate.of(2026, 12, 28), "k1", 0xFF000000, income = true, categoryId = MoneyIn.SALARY)
        ))
        d = Ops.processRecurring(d, day)
        d = Ops.addTx(d, Tx(0, TxKind.OUT, 20_000, "Lidl", "k1", day)).first
        d = Ops.addTx(d, Tx(0, TxKind.IN, 1_600, "Kirchensteuer", "k1", day.minusDays(2), categoryId = "in_tax")).first
        return d
    }

    @Test fun listsPaidAndDueRecurring() {
        val l = Ledger(data(), day)
        val rec = l.recurringOut(m)
        assertEquals(listOf("Miete" to true, "Netflix" to false), rec.map { it.name to it.done })
        assertEquals("ins", rec[0].categoryId)
        val st = l.monthStats(m)
        assertEquals(45_000L, st.recurringCents)
        assertEquals(1_399L, st.recurringDueCents)
        // Past months show nothing still due.
        assertTrue(l.recurringOut(m.minusMonths(1)).none { !it.done })
    }

    @Test fun moneyInHasReceivedAndExpected() {
        val l = Ledger(data(), day)
        val ins = l.moneyInItems(m)
        assertEquals(listOf("Kirchensteuer" to true, "Lohn" to false), ins.map { it.name to it.done })
        assertEquals(180_000L, ins.last().amountCents)
    }

    @Test fun monthSummaryForTabletCard() {
        val st = Ledger(data(), day).monthStats(m)
        // Money in = the tax back (Lohn is still to come); out = Lidl; recurring paid = Miete.
        assertEquals(1_600L, st.moneyInCents)
        assertEquals(1_600L - 20_000 - 45_000, st.differenceCents)
    }

    @Test fun switchOffKeepsLimitEverydayOnly() {
        // On by default since 14 Dec (pick 1B): turned off here.
        val d = data().let { it.copy(settings = it.settings.copy(limitCountsRecurring = false)) }
        val st = Ledger(d, day).monthStats(m)
        assertFalse(st.countsRecurring)
        assertEquals(130_000L, st.leftCents)
    }

    @Test fun switchOnTakesRecurringOff() {
        var d = data()
        d = d.copy(settings = d.settings.copy(limitCountsRecurring = true))
        val st = Ledger(d, day).monthStats(m)
        assertTrue(st.countsRecurring)
        assertEquals(150_000L - 20_000 - 45_000 - 1_399, st.leftCents)
        assertTrue(WalletJson.read(WalletJson.write(d), day).settings.limitCountsRecurring)
        // Keep-at-least mode already takes payments due off, so the switch does nothing there.
        val keep = d.copy(settings = d.settings.copy(limitMode = LimitMode.KEEP))
        assertFalse(Ledger(keep, day).monthStats(m).countsRecurring)
    }

    @Test fun pausedRecurringIsNotDue() {
        var d = data()
        d = d.copy(recurring = d.recurring.map { if (it.id == "r2") it.copy(pausedNext = it.nextDate, nextDate = it.nextDate.plusMonths(2)) else it })
        assertEquals(0L, Ledger(d, day).monthStats(m).recurringDueCents)
    }
}
