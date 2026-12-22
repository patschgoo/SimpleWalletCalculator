package app.simplewallet.core

import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

/** End month, planned and open pauses, restart, totals and the heads-up (22 Dec picks 1C 2A 3A 4A 5B 6A 7A+B 8A). */
class LifeTest {
    private val today = LocalDate.of(2026, 12, 22)
    private fun day(y: Int, m: Int, d: Int) = LocalDate.of(y, m, d)
    private val base = Ops.finishSetup(WalletData.fresh(LocalDate.of(2026, 12, 22)),
        listOf(Ops.SetupAccount("Giro", AccountKind.BANK, SavingsMode.PART, 500_000)), LimitMode.SPEND, 100_000)
    private val acct = base.accounts.first().id

    private fun rec(id: String, name: String, cents: Long, next: LocalDate, income: Boolean = false) =
        Recurring(id, name, cents, 1, RepeatUnit.MONTH, next, acct, 0xFF000000, income = income)

    private val d0 = base.copy(recurring = listOf(rec("job", "Lohn", 265_000, day(2027, 1, 1), true), rec("gym", "Gym", 3_490, day(2027, 1, 3)), rec("rent", "Rent", 95_000, day(2027, 1, 5))))
    private fun WalletData.r(id: String) = recurring.first { it.id == id }
    private fun WalletData.count(id: String) = txs.count { it.sourceId == id }

    @Test fun endsAfterTheMonth() {
        val d = Life.setEnd(d0, "job", YearMonth.of(2027, 3))
        assertEquals(listOf(day(2027, 1, 1), day(2027, 2, 1), day(2027, 3, 1)), Life.dates(d.r("job")).toList())
        assertEquals(day(2027, 3, 1), Life.last(d.r("job")))
        assertFalse(Life.isOver(d.r("job")))
        // The app wasn't opened for half a year: still only three.
        val later = Ops.processRecurring(d, day(2027, 7, 1))
        assertEquals(3, later.count("job"))
        assertTrue(Life.isOver(later.r("job")))
        assertEquals(3, Ops.processRecurring(later, day(2027, 9, 1)).count("job"))
    }

    @Test fun askFirstStopsAtTheEnd() {
        var d = Life.setEnd(d0.copy(recurring = d0.recurring.map { if (it.id == "job") it.copy(ask = true) else it }), "job", YearMonth.of(2027, 1))
        val t = day(2027, 2, 10)
        assertEquals(1, AskFirst.waiting(d, t).size)
        d = AskFirst.confirm(d, "job", t)
        assertTrue(Life.isOver(d.r("job")))
        assertTrue(AskFirst.waiting(d, t).isEmpty())
        assertEquals(d, AskFirst.confirm(d, "job", t))
    }

    @Test fun endNowDropsOneStillWaiting() {
        val d = d0.copy(recurring = d0.recurring.map { it.copy(ask = true) })
        val e = Life.endNow(d, "job", day(2027, 1, 4))
        assertTrue(Life.isOver(e.r("job")))
        assertFalse(AskFirst.isWaiting(e.r("job"), day(2027, 1, 4)))
        assertEquals(0, e.count("job"))
    }

    @Test fun nothingComingAfterTheEnd() {
        val d = Life.endNow(d0, "rent", today)
        val l = Ledger(d, today)
        assertTrue(l.upcoming(today.plusMonths(2)).none { it.id == "rent" })
        assertTrue(l.recurringOut(YearMonth.of(2027, 1)).none { it.sourceId == "rent" })
        assertTrue(MoneyCalendar(l).items(today, day(2027, 3, 1)).none { it.id == "rent" })
        assertEquals(3_490, l.recurringPerMonth)
    }

    @Test fun restartKeepsEverythingElse() {
        val e = Life.endNow(d0, "gym", today)
        val r = Life.restart(e, "gym", day(2027, 5, 10), today).r("gym")
        assertEquals(day(2027, 5, 10), r.nextDate)
        assertNull(r.endDate)
        assertEquals(3_490, r.amountCents)
        // A day already past isn't booked again.
        val past = Life.restart(e, "gym", day(2026, 12, 1), today)
        assertEquals(day(2027, 1, 1), past.r("gym").nextDate)
        assertEquals(0, past.count("gym"))
    }

    @Test fun plannedOpenPause() {
        val d = Life.pause(d0, "gym", day(2027, 4, 1), null, today)
        assertFalse(Life.isPaused(d.r("gym"), today))
        assertEquals(day(2027, 4, 1), Life.plannedPause(d.r("gym"), today))
        val may = Ops.processRecurring(d, day(2027, 5, 20))
        assertEquals(3, may.count("gym"))
        assertTrue(Life.isPaused(may.r("gym"), day(2027, 5, 20)))
        assertTrue(Life.dates(may.r("gym")).none())
        assertEquals(3, Ops.processRecurring(may, day(2028, 1, 1)).count("gym"))
        val back = Life.resume(may, "gym", day(2027, 9, 10))
        assertEquals(day(2027, 10, 3), back.r("gym").nextDate)
        assertFalse(Life.isPaused(back.r("gym"), day(2027, 9, 10)))
        assertEquals(4, Ops.processRecurring(back, day(2027, 10, 3)).count("gym"))
    }

    @Test fun plannedPauseWithLength() {
        val d = Life.pause(d0, "gym", day(2027, 2, 1), 2, today)
        assertEquals(listOf(day(2027, 1, 3), day(2027, 4, 3)), Life.dates(d.r("gym")).take(2).toList())
        // Opened only after the pause, and month by month: the same payments.
        val once = Ops.processRecurring(d, day(2027, 5, 4))
        var step = d
        var x = today
        while (!x.isAfter(day(2027, 5, 4))) { step = Ops.processRecurring(step, x); x = x.plusDays(1) }
        assertEquals(listOf(day(2027, 1, 3), day(2027, 4, 3), day(2027, 5, 3)), once.txs.filter { it.sourceId == "gym" }.map { it.date }.sorted())
        assertEquals(once.txs.filter { it.sourceId == "gym" }.map { it.date }.sorted(), step.txs.filter { it.sourceId == "gym" }.map { it.date }.sorted())
        assertEquals(once.r("gym"), step.r("gym"))
        assertNull(once.r("gym").pauseFrom)
    }

    @Test fun pausedNowWhileOneWaits() {
        val t = day(2027, 1, 4)
        val d = Life.pause(d0.copy(recurring = d0.recurring.map { it.copy(ask = true) }), "gym", t, null, t)
        assertTrue(Life.isPaused(d.r("gym"), t))
        assertFalse(AskFirst.isWaiting(d.r("gym"), t))
        assertEquals(day(2027, 2, 3), Life.resume(d, "gym", t).r("gym").nextDate)
    }

    @Test fun totalsAndWhatChanges() {
        var d = Life.setEnd(d0, "job", YearMonth.of(2027, 3))
        d = Life.pause(d, "gym", today, 3, today)
        assertEquals(day(2027, 4, 3), d.r("gym").nextDate)
        val l = Ledger(d, today)
        assertEquals(95_000, l.recurringPerMonth)
        assertEquals(265_000, l.incomePerMonth)
        assertEquals(Life.Change(YearMonth.of(2027, 4), 0, 98_490), Life.nextChange(l, today))
        assertNull(Life.nextChange(Ledger(d0, today), today))
    }

    @Test fun headsUpTwoWeeksBefore() {
        val d = Life.setEnd(d0, "job", YearMonth.of(2027, 1))
        assertTrue(Life.headsUp(d, day(2026, 12, 17)).isEmpty())
        assertEquals(day(2027, 1, 1), Life.headsUp(d, day(2026, 12, 18)).single().last)
        assertTrue(Life.headsUp(Life.seen(d, "job"), today).isEmpty())
        // A new end month asks again.
        assertEquals(1, Life.headsUp(Life.setEnd(Life.seen(d, "job"), "job", YearMonth.of(2027, 2)), day(2027, 1, 25)).size)
    }

    @Test fun newJobTakesTheGoalsOnlyWhenTheOldOneEnds() {
        val (a, gid) = Goals.add(d0, "Trip", 300_000, null, null, 0).let { it to it.goals.last().id }
        var d = Goals.setPayday(a, gid, 15_000, "job", null)
        d = Life.setEnd(d, "job", YearMonth.of(2027, 3))
        assertEquals(15_000, Life.goalsFrom(d, d.r("job")))
        assertEquals(day(2027, 4, 1), Life.nextStart(d.r("job"), today))
        d = Ops.addRecurring(d, rec("", "New", 280_000, day(2027, 4, 1), true).copy(follows = "job", takeGoals = mapOf(gid to 20_000L)))
        val newId = d.recurring.last().id
        // Not counted twice before it starts.
        assertEquals(265_000, Ledger(d, today).incomePerMonth)
        assertEquals(280_000, Life.nextChange(Ledger(d, today), today)!!.inCents)
        fun run(x: WalletData, t: LocalDate) = Goals.automatic(Ops.processRecurring(x, t), t).first
        // Not opened until May: three fillings from the old job, two from the new one.
        val may = run(d, day(2027, 5, 2))
        assertEquals(3 * 15_000L + 2 * 20_000L, Goals.held(Ledger(may, day(2027, 5, 2)), may.goals.last()))
        d = run(d, day(2027, 2, 1))
        assertEquals("job", d.goals.last().payIncome)
        d = run(d, day(2027, 3, 1))
        assertEquals(3 * 15_000L, Goals.held(Ledger(d, day(2027, 3, 1)), d.goals.last()))
        assertEquals(newId, d.goals.last().payIncome)
        assertEquals(20_000, d.goals.last().payCents)
        assertTrue(d.r(newId).takeGoals.isEmpty())
        d = run(run(d, day(2027, 4, 1)), day(2027, 5, 2))
        assertEquals(85_000L, Goals.held(Ledger(d, day(2027, 5, 2)), d.goals.last()))
    }

    @Test fun savedAndReadBack() {
        var d = Life.seen(Life.setEnd(d0, "job", YearMonth.of(2027, 3)), "job")
        d = Life.pause(d, "gym", day(2027, 4, 1), 6, today)
        d = Life.pause(d, "rent", today, null, today)
        d = d.copy(recurring = d.recurring.map { if (it.id == "job") it.copy(follows = "gym", takeGoals = mapOf("g1" to 5L)) else it })
        assertEquals(d.recurring, WalletJson.read(WalletJson.write(d), today).recurring)
    }

    @Test fun endedOnesDontBlockAnAccount() {
        val (two) = listOf(Ops.addAccount(d0, "Old", AccountKind.BANK, SavingsMode.NONE))
        val id = two.accounts.last().id
        val d = two.copy(recurring = listOf(rec("x", "X", 100, day(2027, 1, 1)).copy(accountId = id)))
        assertFalse(Ops.canDeleteAccount(d, id))
        val e = Ops.deleteAccount(Life.endNow(d, "x", today), id)
        assertTrue(e.accounts.none { it.id == id } && e.recurring.isEmpty())
    }
}
