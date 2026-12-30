package app.simplewallet.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

/** 30 Dec picks 1B, 2A, 3A: planned payments held back or not, money still expected, and both by name. */
class HoldBackTest {
    private val day = LocalDate.of(2026, 12, 18)
    private val dec = YearMonth.of(2026, 12)
    private val base = Ops.finishSetup(WalletData.fresh(day), listOf(Ops.SetupAccount("Konto 1", AccountKind.BANK, SavingsMode.PART, 300_000),
        Ops.SetupAccount("Konto 2", AccountKind.BANK, SavingsMode.WHOLE, 100_000)), LimitMode.KEEP, 200_000)
    private val k1 = base.accounts[0].id
    private val k2 = base.accounts[1].id
    private fun left(d: WalletData, on: LocalDate = day) = Ledger(d, on).let { it.monthStats(it.curMonth).leftCents }
    private fun plan(date: LocalDate?, hold: Boolean? = null) = Later.ask(base, Tx(0, TxKind.OUT, 24_000, "Tyres", k1, date ?: day, "car"), "Tyres", date, today = day, hold = hold)

    @Test fun withoutADateNothingIsHeldBack() {
        assertEquals(100_000L, left(base))
        assertEquals(100_000L, left(plan(null)))
        assertEquals(76_000L, left(plan(null, true)))
        assertEquals(76_000L, left(plan(day.plusDays(11))))
        assertEquals(100_000L, left(plan(day.plusDays(11), false)))
        // Overdue and not paid: still due.
        assertEquals(76_000L, left(plan(day.minusDays(3))))
        // January's payment waits for January, then it counts.
        plan(LocalDate.of(2027, 1, 5)).let { assertEquals(100_000L, left(it)); assertEquals(76_000L, left(it, LocalDate.of(2027, 1, 2))) }
        // The same in the grey line of "Spend up to".
        assertEquals(300_000L, Ledger(plan(null), day).freeAfterBills())
        // Paid: off the account, whatever the switch said.
        plan(null).let { assertEquals(276_000L, Ledger(Ops.payPlanned(it, it.planned[0].id, day), day).balance(k1)) }
    }

    /** What was planned before this version has no switch saved: it follows the new rule by itself, after an update and from an old backup. */
    @Test fun oldPaymentsFollowTheNewRule() {
        val old = Ops.addPlanned(Ops.addPlanned(base, "Someday", 7_000, k1, null), "Insurance", 6_000, k1, day.plusDays(4))
        val json = WalletJson.write(old)
        assertFalse(json.contains("\"hold\""))
        assertEquals(94_000L, left(WalletJson.read(json, day)))
    }

    @Test fun theSwitchIsKept() {
        for (h in listOf(null, true, false)) assertEquals(h, WalletJson.read(WalletJson.write(plan(null, h)), day).planned[0].hold)
        val d = plan(null, true)
        val t = Later.entryOf(d, d.planned[0].id, day)!!
        assertNull(Later.change(d, d.planned[0].id, t, "Tyres", null, emptyList(), day).planned[0].hold)
        val paid = Later.done(d, d.planned[0].id, t, "Tyres", emptyList(), day, day)
        assertEquals(true, Ops.unpayPlanned(paid, paid.planned[0].id).planned[0].hold)
    }

    @Test fun whatYouBorrowedStaysHeldBack() {
        val d = Ops.borrow(base, "Lena", "Pay back Lena", 4_000, k1, day)
        assertNull(d.planned[0].date)
        assertEquals(100_000L, left(d))
        assertEquals(listOf("Pay back Lena"), Ledger(d, day).dueItems.map { it.name })
    }

    @Test fun moneyComingInCountsWhenItArrives() {
        var d = Ops.addOwed(base, "Tax back", 28_000, k1, "", day, day.plusDays(2))
        d = Ops.addOwed(d, "Someday", 1_000, k1, "", day, null)
        d = Ops.addOwed(d, "January", 1_000, k1, "", day, LocalDate.of(2027, 1, 3))
        d = Ops.addTx(d, Tx(0, TxKind.IN, 5_000, "Gift", k1, day.plusDays(1), "in_gift")).first
        d = Ops.addRecurring(d, Recurring("", "Pay", 180_000, 1, RepeatUnit.MONTH, LocalDate.of(2026, 12, 30), k1, 0, income = true))
        d = Ops.addRecurring(d, Recurring("", "Interest", 100, 1, RepeatUnit.MONTH, LocalDate.of(2026, 12, 30), k2, 0, income = true))
        val l = Ledger(d, day)
        assertEquals(100_000L, l.monthStats(dec).leftCents)
        assertEquals(if (d.accounts[1].locked) listOf("Gift", "Tax back", "Pay") else listOf("Gift", "Tax back", "Pay", "Interest"), l.expectedIn.map { it.name })
        assertTrue(l.expectedIn.all { it.income })
        val got = Ops.settleOwed(d, d.owed[0].id, day)
        assertEquals(128_000L, left(got)); assertFalse(Ledger(got, day).expectedIn.any { it.name == "Tax back" })
        // Hidden things are not named.
        assertFalse(Ledger(d.copy(hidden = d.hidden + "o:${d.owed[0].id}"), day).expectedIn.any { it.name == "Tax back" })
    }

    @Test fun theNamesAddUpToTheLine() {
        var d = Ops.addPlanned(plan(null), "Insurance", 6_000, k1, day.plusDays(4))
        d = Ops.addRecurring(d, Recurring("", "Rent", 50_000, 1, RepeatUnit.MONTH, day.plusDays(10), k1, 0))
        d = Ops.addTx(d, Tx(0, TxKind.OUT, 1_500, "Cinema", k1, day.plusDays(1), "eat")).first
        d = Ops.addTx(d, Tx(0, TxKind.MOVE, 2_000, "", k1, day.plusDays(1), toAccountId = k2)).first
        for (s in listOf(d.settings, d.settings.copy(limitMode = LimitMode.SPEND), d.settings.copy(limitMode = LimitMode.SPEND, limitCountsRecurring = false), d.settings.copy(travelMode = true))) {
            val l = Ledger(d.copy(settings = s), day)
            assertEquals(l.stillDueThisMonth(), l.dueItems.sumOf { it.cents })
            for (of in listOf(Sums.Of.LEFT, Sums.Of.FREE_BILLS)) assertEquals(-Sums.of(l, of).filter { it.what == Sums.What.DUE }.sumOf { it.cents }, Sums.due(l, of).sumOf { it.cents })
        }
        val l = Ledger(d, day)
        assertEquals(listOf("Tyres"), Sums.notYet(l, Sums.Of.LEFT).map { it.name })
        assertTrue(Sums.due(l, Sums.Of.LEFT).map { it.name }.containsAll(listOf("Cinema", "Insurance", "Rent")))
        // A hidden payment still counts, but its name isn't given away.
        val hid = Ledger(d.copy(hidden = d.hidden + "p:${d.planned[1].id}"), day)
        assertEquals(l.stillDueThisMonth(), hid.stillDueThisMonth()); assertTrue(hid.dueItems.first { it.cents == 6_000L }.hidden)
    }
}
