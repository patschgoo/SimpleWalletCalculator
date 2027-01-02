package app.simplewallet.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

/** Price changes, trials, cancelled contracts, bills spread over the year, standing moves, your part, short accounts (25 Dec picks 28 to 39). */
class RecurringMoreTest {
    private val day = LocalDate.of(2026, 12, 25)
    private val base = WalletData(accounts = listOf(Account("g", "Konto 1", AccountKind.BANK, openingCents = 200_000), Account("s", "Konto 2", AccountKind.BANK, SavingsMode.WHOLE, openingCents = 500_000)),
        categories = Defaults.categories, nextId = 50)
    private fun rec(id: String, name: String, cents: Long, next: LocalDate, unit: RepeatUnit = RepeatUnit.MONTH, income: Boolean = false, ask: Boolean = false) =
        Recurring(id, name, cents, 1, unit, next, "g", 0, income = income, ask = ask)

    @Test fun newAmountLaterKeepsOneHistory() {
        val d = Life.setLater(base.copy(recurring = listOf(rec("r1", "Rent", 95_000, LocalDate.of(2027, 1, 1)))), "r1", YearMonth.of(2027, 3), 98_000)
        val l = Ledger(d, day)
        assertEquals(listOf(95_000L, 95_000L, 98_000L), l.upcoming(LocalDate.of(2027, 3, 5)).map { it.cents })
        assertEquals(98_000L, l.recurringOut(YearMonth.of(2027, 3)).single().amountCents)
        assertEquals(98_000L, Life.nextChange(l, day)!!.outCents)
        val back = WalletJson.read(WalletJson.write(d), day)
        assertEquals(d.recurring, back.recurring)
        val later = Ops.processRecurring(d, LocalDate.of(2027, 4, 2))
        assertEquals(listOf(95_000L, 95_000L, 98_000L, 98_000L), later.txs.map { it.amountCents })
        assertEquals(98_000L, later.recurring.single().amountCents); assertNull(later.recurring.single().laterFrom)
        assertEquals(4, Ledger(later, LocalDate.of(2027, 4, 2)).payments(later.recurring.single()).size)
    }

    @Test fun fromNowOnAndNotThisTime() {
        val d = base.copy(recurring = listOf(rec("r1", "Power", 6_400, day, ask = true)))
        val once = AskFirst.confirm(d, "r1", day, 7_000)
        assertEquals(6_400L, once.recurring.single().amountCents)
        val good = AskFirst.confirm(d, "r1", day, 7_000, forGood = true)
        assertEquals(7_000L, good.recurring.single().amountCents); assertEquals(7_000L, good.txs.single().amountCents)
        val none = AskFirst.notThisTime(d, "r1")
        assertTrue(none.txs.isEmpty()); assertEquals(day.plusMonths(1), none.recurring.single().nextDate)
    }

    @Test fun payTwoDaysEarly() {
        val d = AskFirst.arrived(base.copy(recurring = listOf(rec("r1", "Pay", 240_000, day.plusDays(2), income = true, ask = true))), "r1", day, day)
        assertEquals(day, d.txs.single().date); assertEquals(day.plusDays(2).plusMonths(1), d.recurring.single().nextDate)
    }

    @Test fun cancelledStopsTheWarning() {
        val r = rec("r1", "Gym", 3_000, LocalDate.of(2027, 1, 5)).copy(contractEnd = LocalDate.of(2027, 1, 31), notice = 1)
        val d = base.copy(recurring = listOf(r))
        assertEquals(1, Contracts.toRemind(d, day).size)
        val c = Contracts.cancelled(d, "r1", day)
        assertEquals(LocalDate.of(2027, 1, 31), c.recurring.single().endDate)
        assertTrue(Contracts.toRemind(c, day).isEmpty()); assertNull(Contracts.soon(c.recurring.single(), day))
    }

    @Test fun freeTrial() {
        val r = rec("r1", "Disney+", 899, LocalDate.of(2027, 1, 3)).copy(freeUntil = LocalDate.of(2027, 1, 2))
        val d = base.copy(recurring = listOf(r))
        assertEquals(0L, Ledger(d, day).recurringPerMonth)
        assertEquals(899L, Ledger(d, LocalDate.of(2027, 1, 1)).recurringPerMonth)
        assertTrue(Life.trialsEnding(d, LocalDate.of(2026, 12, 30)).isEmpty())
        assertEquals(1, Life.trialsEnding(d, LocalDate.of(2026, 12, 31)).size)
        assertTrue(Life.trialsEnding(d, LocalDate.of(2027, 1, 3)).isEmpty())
        assertEquals(r, WalletJson.read(WalletJson.write(d), day).recurring.single())
    }

    @Test fun yearlyBillIsSpread() {
        val due = LocalDate.of(2027, 12, 2)
        var d = base.copy(recurring = listOf(rec("r1", "Car insurance", 54_000, due, RepeatUnit.YEAR)))
        d = Goals.spreadBill(d, "r1", day)
        val g = d.goals.single()
        assertEquals(4_500L, Goals.held(Ledger(d, day), g)); assertEquals(54_000L, g.targetCents)
        // Again the same month: nothing more. Every month its part.
        assertEquals(4_500L, Goals.held(Ledger(d, day), Goals.fillBills(d, day).goals.single()).also { assertEquals(d.txs.size, Goals.fillBills(d, day).txs.size) })
        for (i in 1L..11L) d = Goals.automatic(d, day.withDayOfMonth(1).plusMonths(i)).first
        assertEquals(54_000L, Goals.held(Ledger(d, due), d.goals.single()))
        assertEquals(0L, Ledger(d, LocalDate.of(2027, 12, 1)).stillDueThisMonth())
        val free = Goals.canGive(Ledger(d, due), "g")
        d = Ops.processRecurring(d, due)
        assertEquals(0L, Goals.held(Ledger(d, due), d.goals.single()))
        assertEquals(free, Goals.canGive(Ledger(d, due), "g"))
        assertEquals(200_000L - 54_000L, Ledger(d, due).balance("g"))
        // Then it starts again for the next one.
        d = Goals.automatic(d, due).first
        assertEquals(4_500L, Goals.held(Ledger(d, due), d.goals.single())); assertEquals(due.plusYears(1), d.goals.single().by)
        assertEquals(d.goals, WalletJson.read(WalletJson.write(d), due).goals)
        // The bill is gone: a normal goal is left, its money still there.
        val gone = Goals.fillBills(Ops.deleteRecurring(d, "r1"), due)
        assertNull(gone.goals.single().billId); assertEquals(4_500L, Goals.held(Ledger(gone, due), gone.goals.single()))
    }

    @Test fun standingMoveIsNeverSpending() {
        val r = rec("r1", "Savings", 20_000, LocalDate.of(2027, 1, 1)).copy(moveTo = "s")
        val d = base.copy(recurring = listOf(r))
        val l = Ledger(d, day)
        assertEquals(0L, l.recurringPerMonth); assertTrue(l.recurringOut(YearMonth.of(2027, 1)).isEmpty())
        assertTrue(l.upcoming(day.plusMonths(1)).none { it.counts })
        val done = Ops.processRecurring(d, LocalDate.of(2027, 1, 1))
        val t = done.txs.single()
        assertEquals(TxKind.MOVE, t.kind); assertEquals("s", t.toAccountId)
        val l2 = Ledger(done, LocalDate.of(2027, 1, 1))
        assertEquals(180_000L, l2.balance("g")); assertEquals(520_000L, l2.balance("s"))
        assertEquals(0L, l2.monthStats(YearMonth.of(2027, 1)).spentCents); assertEquals(1, l2.payments(done.recurring.single()).size)
        assertEquals(done.recurring, WalletJson.read(WalletJson.write(done), day).recurring)
    }

    @Test fun totalsCountYourPart() {
        val r = rec("r1", "Spotify", 1_800, day.plusDays(2)).copy(shares = listOf(Share("Max", 600), Share("Lena", 600)))
        val l = Ledger(base.copy(recurring = listOf(r)), day)
        assertEquals(600L, l.recurringPerMonth)
        val c = MoneyCalendar(l).items(day, day.plusDays(5)).single()
        assertEquals(600L, c.cents); assertEquals(1_800L, c.fullCents)
        assertEquals(1_800L, l.stillDueThisMonth())
    }

    @Test fun oneAccountWontCoverTheRent() {
        val rent = rec("r1", "Rent", 95_000, LocalDate.of(2027, 1, 1))
        val d = base.copy(accounts = listOf(base.accounts[0].copy(openingCents = 60_000), base.accounts[1]), recurring = listOf(rent))
        val s = Shortage.find(Ledger(d, day), day).single()
        assertEquals("g", s.accountId); assertEquals(35_000L, s.missingCents); assertEquals(60_000L, s.hasCents); assertEquals("s", s.fromId); assertEquals("Rent", s.name)
        // Pay that comes in before counts; so does a standing move.
        assertTrue(Shortage.find(Ledger(d.copy(recurring = listOf(rent, rec("r2", "Pay", 50_000, LocalDate.of(2026, 12, 30), income = true))), day), day).isEmpty())
        assertTrue(Shortage.find(Ledger(d, LocalDate.of(2026, 12, 20)), LocalDate.of(2026, 12, 20)).isEmpty())
        // Later: away until its day comes, then asked again.
        val put = Shortage.later(d, s, day)
        assertTrue(Shortage.toShow(Ledger(put, day), day).isEmpty())
        assertEquals(1, Shortage.toShow(Ledger(put, day.plusDays(2)), day.plusDays(2)).size)
        assertEquals(put.settings.shortLater, WalletJson.read(WalletJson.write(put), day).settings.shortLater)
        // The other account can't help with more than it has.
        assertNull(Shortage.find(Ledger(d.copy(accounts = d.accounts.map { if (it.id == "s") it.copy(openingCents = 10_000) else it }), day), day).single().fromId)
    }

    /** 2 Jan audit: the month's part says nothing, so the app must keep what comes back even without a message. */
    @Test fun yearlyBillFillsWithoutAMessage() {
        var d = base.copy(recurring = listOf(rec("r1", "Car insurance", 54_000, LocalDate.of(2027, 12, 2), RepeatUnit.YEAR)))
        d = Goals.spreadBill(d, "r1", day)
        val feb = LocalDate.of(2027, 1, 1)
        val (out, msgs) = Goals.automatic(d, feb)
        assertTrue(msgs.isEmpty())
        assertEquals(9_000L, Goals.held(Ledger(out, feb), out.goals.single()))
        // A second look changes nothing, so nothing is saved twice.
        assertEquals(out, Goals.automatic(out, feb).first)
    }

    /** A goal that was full when the pay came doesn't take from that pay later, once its money was released. */
    @Test fun aFullGoalDoesntRefillFromAnOldPay() {
        var d = Goals.add(base, "Trip", 10_000, null, null, 1)
        val id = d.goals.single().id
        d = Goals.putIn(d, id, 10_000, "g", day)
        d = Goals.setPayday(d, id, 5_000, null, "g")
        d = Ops.addTx(d, Tx(0, TxKind.IN, 200_000, "Pay", "g", day, categoryId = MoneyIn.SALARY)).first
        val (seen, msgs) = Goals.automatic(d, day)
        assertTrue(msgs.isEmpty())
        val free = Goals.takeOut(seen, id, 4_000, null, day)
        assertEquals(6_000L, Goals.held(Ledger(free, day), free.goals.single()))
        assertEquals(6_000L, Goals.automatic(free, day).first.let { Goals.held(Ledger(it, day), it.goals.single()) })
    }
}
