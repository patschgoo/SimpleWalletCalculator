package app.simplewallet.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/** Raising "Keep at least" counts as saving (28 Dec picks 1A, 2B, 3B, 4A, 5B, 6A). */
class KeepSavingTest {
    private val day = LocalDate.of(2026, 12, 28)

    /** 16.835 € on Konto 1, 751 € on its card, 15 € cash, 1.864 € spent: 1.084 € left above 15.000 €. */
    private fun setUp(): WalletData {
        var d = Ops.finishSetup(WalletData.fresh(day), listOf(
            Ops.SetupAccount("Konto 1", AccountKind.BANK, SavingsMode.PART, 1_869_900),
            Ops.SetupAccount("Konto 2", AccountKind.BANK, SavingsMode.WHOLE, 1_490_000),
            Ops.SetupAccount("Karte", AccountKind.CARD, SavingsMode.PART, -75_100),
            Ops.SetupAccount("Cash", AccountKind.CASH, SavingsMode.PART, 1_500)
        ), LimitMode.KEEP, 1_500_000)
        d = Ops.addTx(d, Tx(0, TxKind.OUT, 187_900, "Dies und das", d.accounts[0].id, day.minusDays(5))).first
        return Goals.add(d, "Sparen", 100_000, null, null, 0xFF22C55E, monthly = true)
    }
    private fun k(d: WalletData, i: Int) = d.accounts[i].id
    private fun st(d: WalletData) = Ledger(d, day).let { it.monthStats(it.curMonth) }

    @Test fun onlyRaisingLooksLikeSpending() {
        val d = setUp()
        assertEquals(108_400L, st(d).leftCents)
        val r = d.copy(settings = d.settings.copy(keepCents = 1_600_000))
        assertEquals(8_400L, st(r).leftCents)
        assertEquals(0L, st(r).asideCents)
    }

    /** Nothing spent yet this month and already below what you keep: the minus shows, not 0 (2 Jan). */
    @Test fun belowWhatYouKeepShowsTheMinus() {
        val d = setUp().let { it.copy(settings = it.settings.copy(keepCents = 1_700_000)) }
        // Same month: 1.879 € spent, 916 € below.
        assertEquals(-91_600L, st(d).leftCents)
        assertEquals(0L, st(d).shortCents)
        // Next month, nothing spent yet.
        val jan = LocalDate.of(2027, 1, 2)
        val l = Ledger(d, jan)
        val s = l.monthStats(l.curMonth)
        assertEquals(0L, s.spentCents)
        assertEquals(0L, s.limitCents)
        assertEquals(-91_600L, s.leftCents)
        assertTrue(s.over)
        val w = HomeWidget.info(l, jan)
        assertTrue(w.limitSet && w.over && w.leftCents == -91_600L && w.usedFraction == 1f)
        assertEquals(-91_600L, Sums.of(l, Sums.Of.LEFT).sumOf { it.cents })
        assertTrue(Sums.of(l, Sums.Of.LEFT).none { it.what == Sums.What.ROUND })
        // Money coming in closes the gap; more spending widens it by exactly that, and is warned about.
        val more = Ops.addTx(d, Tx(0, TxKind.OUT, 2_000, "Laden", k(d, 0), jan)).first
        val lm = Ledger(more, jan)
        assertEquals(-93_600L, lm.barStats.leftCents)
        assertEquals(1, BudgetAlerts.due(lm.let { Ledger(more.copy(settings = more.settings.copy(budgetWarnOn = true)), jan) }, jan, emptySet()).alerts.size)
        val inn = Ops.addTx(d, Tx(0, TxKind.IN, 100_000, "Gehalt", k(d, 0), jan, "salary")).first
        assertEquals(8_400L, Ledger(inn, jan).barStats.leftCents)
    }

    @Test fun raiseFillsTheGoalAndIsTakenOffOnce() {
        val d = setUp()
        val l = Ledger(d, day)
        assertEquals(100_000L, KeepSaving.raise(l, 1_600_000))
        assertEquals(0L, KeepSaving.raise(l, 1_400_000))
        assertEquals("Konto 1", KeepSaving.sources(l, 100_000).first().name)
        val g = KeepSaving.goals(l).first()
        val r = KeepSaving.saveRaise(d, 1_600_000, k(d, 0), null, g.id, day)
        val s = st(r)
        assertEquals(8_400L, s.leftCents)
        assertEquals(100_000L, s.asideCents)
        assertEquals(s.leftCents + s.spentCents + 100_000, s.wholeCents)
        assertEquals(1_500_000L, r.settings.keepCents)
        assertEquals(1_600_000L, KeepSaving.shown(Ledger(r, day)))
        assertEquals(100_000L, Goals.progress(Ledger(r, day), r.goals[0]))
        assertEquals(100_000L, Ledger(r, day).savingsOf(k(d, 0)))
        assertEquals(l.total, Ledger(r, day).total)
        // Typing the same number again changes nothing.
        assertEquals(1_500_000L, KeepSaving.keepFor(Ledger(r, day), 1_600_000))
        // The goal hands over to the plain part: still saved once.
        val kept = Goals.keep(r, g.id, day)
        assertEquals(100_000L, st(kept).asideCents)
        assertEquals(8_400L, st(kept).leftCents)
        assertEquals(1_600_000L, KeepSaving.shown(Ledger(kept, day)))
    }

    @Test fun moreThanTheGoalNeedsIsSetAsideWithoutOne() {
        val d = setUp()
        val r = KeepSaving.saveRaise(d, 1_605_000, k(d, 0), null, d.goals[0].id, day)
        assertEquals(100_000L, Goals.held(Ledger(r, day), r.goals[0]))
        assertEquals(5_000L, Ledger(r, day).savedPart(k(d, 0)))
        assertEquals(3_400L, st(r).leftCents)
        assertEquals(105_000L, st(r).asideCents)
        // Without a goal all of it is plain.
        val n = KeepSaving.saveRaise(d, 1_605_000, k(d, 0), null, null, day)
        assertEquals(105_000L, Ledger(n, day).savedPart(k(d, 0)))
        assertEquals(0L, Goals.progress(Ledger(n, day), n.goals[0]))
    }

    @Test fun movedToTheSavingsAccount() {
        val d = setUp()
        assertEquals(listOf("Konto 2"), KeepSaving.targets(Ledger(d, day)).map { it.name })
        val r = KeepSaving.saveRaise(d, 1_600_000, k(d, 0), k(d, 1), d.goals[0].id, day)
        val l = Ledger(r, day)
        assertEquals(Ledger(d, day).balance(k(d, 0)) - 100_000, l.balance(k(d, 0)))
        assertEquals(1_590_000L, l.balance(k(d, 1)))
        assertEquals(100_000L, Goals.progress(l, r.goals[0]))
        assertEquals(8_400L, st(r).leftCents)
        assertEquals(100_000L, st(r).asideCents)
        assertEquals(1_500_000L, KeepSaving.shown(l))
    }

    @Test fun savedEarlier() {
        val d0 = setUp()
        val d = d0.copy(settings = d0.settings.copy(keepCents = 1_600_000))
        for (to in listOf(null, k(d, 1))) {
            val r = KeepSaving.saveAlready(d, 100_000, k(d, 0), to, d.goals[0].id, day)
            assertEquals(1_500_000L, r.settings.keepCents)
            assertEquals(st(d).leftCents, st(r).leftCents)
            assertEquals(100_000L, st(r).asideCents)
            assertTrue(Goals.reached(Ledger(r, day), r.goals[0]))
        }
        // Never more than what is kept.
        assertEquals(20_000L, KeepSaving.maxAlready(Ledger(d.copy(settings = d.settings.copy(keepCents = 20_000)), day), k(d, 0)))
    }

    @Test fun moreThanIsFreeIsOnlyKept() {
        val d = setUp()
        val cash = k(d, 3)
        val r = KeepSaving.saveRaise(d, 1_600_000, cash, null, null, day)
        assertEquals(1_500L, Ledger(r, day).savingsOf(cash))
        assertEquals(1_598_500L, r.settings.keepCents)
        assertEquals(1_600_000L, KeepSaving.shown(Ledger(r, day)))
        assertEquals(8_400L, st(r).leftCents)
    }

    @Test fun onlyThisMonthInKeepMode() {
        val d = setUp()
        val r = KeepSaving.saveRaise(d, 1_600_000, k(d, 0), null, null, day)
        assertEquals(0L, st(r.copy(settings = r.settings.copy(limitMode = LimitMode.SPEND, monthlyLimitCents = 200_000))).asideCents)
        assertEquals(0L, KeepSaving.raise(Ledger(r.copy(settings = r.settings.copy(limitMode = LimitMode.SPEND)), day), 9_000_000))
        // Next month starts clean, and the money stays set aside.
        val jan = day.plusDays(10)
        val l = Ledger(r, jan)
        assertEquals(0L, l.monthStats(l.curMonth).asideCents)
        assertEquals(1_600_000L, KeepSaving.shown(l))
        // Taking it back out lowers it again.
        assertEquals(60_000L, st(Ops.putAside(r, k(d, 0), -40_000, day)).asideCents)
        val i = HomeWidget.info(Ledger(r, day), day)
        assertEquals(100_000L, i.savedCents)
        assertTrue(i.savedFraction > 0.3f && i.usedFraction < 0.7f)
    }

    @Test fun monthEndDoesNotCountAsNewSaving() {
        val d = setUp()
        val r = KeepSaving.saveRaise(d, 1_600_000, k(d, 0), null, d.goals[0].id, day)
        val jan = day.plusDays(10)
        val (n, done) = Goals.monthEnd(r, jan)
        assertEquals(1, done.size)
        val l = Ledger(n, jan)
        assertEquals(0L, l.monthStats(l.curMonth).asideCents)
    }

    @Test fun aGoalPurchaseDoesNotHideWhatWasSaved() {
        var d = Goals.add(setUp(), "Handy", 50_000, null, null, 0)
        val phone = d.goals.last().id
        d = Goals.putIn(d, phone, 50_000, k(d, 0), day.minusMonths(1))
        d = KeepSaving.saveRaise(d, KeepSaving.shown(Ledger(d, day)) + 30_000, k(d, 0), null, d.goals[0].id, day)
        assertEquals(30_000L, st(d).asideCents)
        assertEquals(30_000L, st(Goals.spend(d, phone, "other", day)).asideCents)
    }
}
