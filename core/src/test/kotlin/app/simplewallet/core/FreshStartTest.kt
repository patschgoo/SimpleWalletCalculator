package app.simplewallet.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/** The month bar starts again with what is left (28 Dec picks 1A, 3B, 4A, 5B, 7A). */
class FreshStartTest {
    private val day = LocalDate.of(2026, 12, 28)

    /** 84 € left above 16.000 €, 1.864 € spent. */
    private fun setUp(): WalletData {
        val d = Ops.finishSetup(WalletData.fresh(day), listOf(
            Ops.SetupAccount("Konto 1", AccountKind.BANK, SavingsMode.PART, 1_794_800),
            Ops.SetupAccount("Konto 2", AccountKind.BANK, SavingsMode.WHOLE, 1_490_000)
        ), LimitMode.KEEP, 1_600_000)
        return tx(d, TxKind.OUT, 186_400, day.minusDays(20))
    }
    private fun tx(d: WalletData, kind: TxKind, cents: Long, on: LocalDate, cat: String? = null) =
        Ops.addTx(d, Tx(0, kind, cents, "x", d.accounts[0].id, on, categoryId = cat)).first
    private fun bar(d: WalletData, on: LocalDate = day) = Ledger(d, on).barStats
    private fun whole(d: WalletData, on: LocalDate = day) = Ledger(d, on).let { it.monthStats(it.curMonth) }

    @Test fun whatIsLeftBecomesTheFullBar() {
        val d = setUp()
        assertEquals(8_400L, bar(d).leftCents)
        assertEquals(194_800L, bar(d).limitCents)
        assertTrue(Fresh.useful(Ledger(d, day)))
        val f = Fresh.start(d, day)
        assertEquals(d.txs, f.txs)
        assertEquals(8_400L, bar(f).leftCents)
        assertEquals(8_400L, bar(f).wholeCents)
        assertEquals(0L, bar(f).spentCents)
        assertEquals(186_400L, Fresh.spentBefore(Ledger(f, day)))
        assertFalse(Fresh.useful(Ledger(f, day)))
        // The month itself, and so the list, the chart and the review, stay whole.
        assertEquals(whole(d), whole(f))
        val pace = Ledger(f, day).pace(day)
        assertEquals(4, pace.daysLeft)
        assertEquals(2_100L, pace.perDayCents)
        assertEquals(0.25f, pace.fraction, 0.001f)
        val w = HomeWidget.info(Ledger(f, day), day)
        assertEquals(8_400L, w.leftCents)
        assertEquals(8_400L, w.limitCents)
        assertEquals(0f, w.usedFraction, 0f)
    }

    /** patschgo's question: taken back after new spending and received money. */
    @Test fun takenBackLaterLosesNothing() {
        var d = Fresh.start(setUp(), day)
        // The same day counts too, when it came after the tap.
        d = tx(d, TxKind.OUT, 3_000, day)
        d = tx(d, TxKind.IN, 5_000, day.plusDays(1), "salary")
        val on = day.plusDays(1)
        assertEquals(10_400L, bar(d, on).leftCents)
        assertEquals(13_400L, bar(d, on).limitCents)
        assertEquals(3_000L, bar(d, on).spentCents)
        val b = Fresh.back(d)
        assertEquals(d.txs, b.txs)
        assertEquals(10_400L, bar(b, on).leftCents)
        assertEquals(199_800L, bar(b, on).limitCents)
        assertEquals(189_400L, bar(b, on).spentCents)
        assertEquals(Ledger(d, on).total, Ledger(b, on).total)
    }

    @Test fun startedTwiceAndAnOldEntryTypedLater() {
        var d = tx(Fresh.start(setUp(), day), TxKind.OUT, 3_000, day)
        // Forgotten from last week: it was before, and only lowers what is left.
        d = tx(d, TxKind.OUT, 400, day.minusDays(6))
        assertEquals(5_000L, bar(d).leftCents)
        assertEquals(3_000L, bar(d).spentCents)
        d = Fresh.start(d, day)
        assertEquals(5_000L, bar(d).limitCents)
        assertEquals(0L, bar(d).spentCents)
    }

    @Test fun nextMonthStartsNormally() {
        val d = Fresh.start(setUp(), day)
        val jan = LocalDate.of(2027, 1, 3)
        val l = Ledger(d, jan)
        assertNull(Fresh.of(l))
        assertEquals(l.monthStats(l.curMonth), l.barStats)
        assertNull(Fresh.of(Ledger(d.copy(settings = d.settings.copy(travelMode = true)), day)))
    }

    @Test fun nothingLeftNothingToStartWith() {
        val d = tx(setUp(), TxKind.OUT, 15_400, day)
        assertEquals(-7_000L, bar(d).leftCents)
        assertNull(Fresh.start(d, day).freshStart)
        // Over after a fresh start: by the same amount as the whole month.
        val f = tx(Fresh.start(setUp(), day), TxKind.OUT, 15_400, day)
        assertEquals(-7_000L, bar(f).leftCents)
        assertTrue(bar(f).over)
    }

    @Test fun spendUpToWithBills() {
        var d = Ops.finishSetup(WalletData.fresh(day), listOf(Ops.SetupAccount("Konto 1", AccountKind.BANK, SavingsMode.PART, 500_000)), LimitMode.SPEND, 150_000)
        d = d.copy(settings = d.settings.copy(limitCountsRecurring = true),
            recurring = listOf(Recurring("r1", "Gym", 5_000, 1, RepeatUnit.MONTH, LocalDate.of(2026, 12, 30), d.accounts[0].id, 0xFF22C55E)))
        d = tx(d, TxKind.OUT, 100_000, day.minusDays(10))
        assertEquals(45_000L, bar(d).leftCents)
        val f = tx(Fresh.start(d, day), TxKind.OUT, 9_000, day)
        assertEquals(45_000L, bar(f).limitCents)
        assertEquals(36_000L, bar(f).leftCents)
        assertEquals(whole(f).leftCents, bar(f).leftCents)
        // Without a limit there is no bar to start again.
        val none = f.copy(settings = f.settings.copy(monthlyLimitCents = 0))
        assertNull(Fresh.of(Ledger(none, day)))
        assertFalse(Fresh.useful(Ledger(none, day)))
    }

    @Test fun savedMoneyStartsAgainToo() {
        val d0 = setUp().let { it.copy(settings = it.settings.copy(keepCents = 1_500_000)) }
        val d = KeepSaving.saveRaise(d0, 1_600_000, d0.accounts[0].id, null, null, day)
        assertEquals(100_000L, bar(d).asideCents)
        val f = Fresh.start(d, day)
        assertEquals(0L, bar(f).asideCents)
        assertEquals(8_400L, bar(f).wholeCents)
        val more = KeepSaving.saveRaise(f, 1_602_000, f.accounts[0].id, null, null, day)
        assertEquals(2_000L, bar(more).asideCents)
        assertEquals(6_400L, bar(more).leftCents)
        assertEquals(8_400L, bar(more).wholeCents)
    }

    @Test fun warnsAgainAboutTheNewBar() {
        val d0 = setUp().let { it.copy(settings = it.settings.copy(budgetWarnOn = true)) }
        val old = BudgetAlerts.due(Ledger(d0, day), day, emptySet())
        assertEquals(1, old.alerts.size)
        val f = Fresh.start(d0, day)
        assertTrue(BudgetAlerts.due(Ledger(f, day), day, old.marks).alerts.isEmpty())
        val more = tx(f, TxKind.OUT, 7_000, day)
        val a = BudgetAlerts.due(Ledger(more, day), day, old.marks)
        assertEquals(listOf(8_400L), a.alerts.map { it.limitCents })
        assertTrue(BudgetAlerts.due(Ledger(more, day), day, old.marks + a.marks).alerts.isEmpty())
        // Taken back: the whole month was said already.
        assertTrue(BudgetAlerts.due(Ledger(Fresh.back(more), day), day, old.marks + a.marks).alerts.isEmpty())
    }

    @Test fun keptInTheFile() {
        val f = Fresh.start(setUp(), day)
        assertNotNull(f.freshStart)
        assertEquals(f.freshStart, WalletJson.read(WalletJson.write(f), day).freshStart)
    }

    /** 2 Jan audit: an old entry typed later takes more than was left. It is over, and every place says so. */
    @Test fun anOldEntryTypedLaterTakesMoreThanWasLeft() {
        var d = Fresh.start(setUp(), day)
        d = tx(d, TxKind.OUT, 10_400, day.minusDays(6)).let { it.copy(settings = it.settings.copy(budgetWarnOn = true)) }
        assertEquals(-2_000L, bar(d).leftCents)
        assertEquals(0L, bar(d).limitCents)
        assertTrue(bar(d).over)
        val w = HomeWidget.info(Ledger(d, day), day)
        assertTrue(w.limitSet); assertTrue(w.over); assertEquals(-2_000L, w.leftCents)
        assertEquals(listOf(100), BudgetAlerts.due(Ledger(d, day), day, emptySet()).alerts.map { it.percent })
        // The same with "Spend up to", where a limit of 0 means none.
        var s = Ops.finishSetup(WalletData.fresh(day), listOf(Ops.SetupAccount("Konto 1", AccountKind.BANK, SavingsMode.PART, 500_000)), LimitMode.SPEND, 150_000)
        s = Fresh.start(tx(s, TxKind.OUT, 100_000, day.minusDays(10)), day)
        s = tx(s, TxKind.OUT, 60_000, day.minusDays(3))
        val x = HomeWidget.info(Ledger(s, day), day)
        assertTrue(x.limitSet); assertTrue(x.over); assertEquals(-10_000L, x.leftCents)
    }
}
