package app.simplewallet.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

/** "Ask me first" on recurring money in and payments: nothing is booked until you say it arrived. */
class AskFirstTest {
    private val day = LocalDate.of(2026, 12, 20)

    private fun data(saveCents: Long = 0, saveTo: String? = null): WalletData {
        val f = WalletData.fresh(day)
        var d = f.copy(settings = f.settings.copy(setupDone = true))
        d = d.copy(recurring = listOf(
            Recurring("r1", "Lohn", 180_000, 1, RepeatUnit.MONTH, day, "k1", 0xFF000000, income = true, categoryId = MoneyIn.SALARY,
                saveCents = saveCents, saveTo = saveTo, ask = true),
            Recurring("r2", "Netflix", 1_299, 1, RepeatUnit.MONTH, day, "k1", 0xFF000000)
        ), nextId = 100)
        return d
    }

    private fun total(d: WalletData) = Ledger(d, day).total

    @Test fun waitingIsNotBookedButOthersAre() {
        val before = data()
        val d = Ops.processRecurring(before, day)
        // Netflix books by itself, Lohn waits.
        assertEquals(listOf("Netflix"), d.txs.map { it.title })
        assertEquals(total(before) - 1_299, total(d))
        val lohn = d.recurring.first { it.id == "r1" }
        assertEquals(day, lohn.nextDate)
        assertEquals(listOf("r1"), AskFirst.toAsk(d, day).map { it.id })
        // Opening the app again changes nothing.
        assertEquals(d, Ops.processRecurring(d, day))
        // Days later, Lohn still hasn't changed any balance.
        val later = Ops.processRecurring(d, day.plusDays(3))
        assertEquals(0, later.txs.count { it.kind == TxKind.IN })
        assertEquals(day, later.recurring.first { it.id == "r1" }.nextDate)
    }

    @Test fun confirmBooksExactlyOnce() {
        val d0 = Ops.processRecurring(data(), day)
        val d1 = AskFirst.confirm(d0, "r1", day)
        val ins = d1.txs.filter { it.kind == TxKind.IN }
        assertEquals(1, ins.size)
        assertEquals(180_000L, ins[0].amountCents)
        assertEquals("r1", ins[0].sourceId)
        assertEquals(day, ins[0].date)
        assertEquals(total(d0) + 180_000, total(d1))
        assertEquals(day.plusMonths(1), d1.recurring.first { it.id == "r1" }.nextDate)
        assertTrue(AskFirst.toAsk(d1, day).isEmpty())
        // A second tap (or a double tap) books nothing more.
        assertEquals(d1, AskFirst.confirm(d1, "r1", day))
        // And processRecurring doesn't book it again.
        assertEquals(1, Ops.processRecurring(d1, day).txs.count { it.kind == TxKind.IN })
    }

    @Test fun differentAmount() {
        val d = AskFirst.confirm(Ops.processRecurring(data(), day), "r1", day, 184_217)
        assertEquals(listOf(184_217L), d.txs.filter { it.kind == TxKind.IN }.map { it.amountCents })
        // The usual amount stays for next time.
        assertEquals(180_000L, d.recurring.first { it.id == "r1" }.amountCents)
    }

    @Test fun confirmKeepsSavingsSplit() {
        val f = data()
        val withSaving = f.copy(accounts = f.accounts.map { if (it.id == "k1") it.copy(savings = SavingsMode.PART) else it })
        val d0 = withSaving.copy(recurring = withSaving.recurring.map { if (it.id == "r1") it.copy(saveCents = 20_000, saveTo = "k1") else it })
        val d = AskFirst.confirm(Ops.processRecurring(d0, day), "r1", day)
        val saved = d.txs.filter { it.sourceId?.startsWith("in:") == true }
        assertEquals(1, saved.size)
        assertEquals(20_000L, saved[0].amountCents)
    }

    @Test fun confirmFillsPaydayGoal() {
        var d = Ops.processRecurring(data(), day)
        d = d.copy(goals = listOf(Goal("g1", "Urlaub", 100_000, null, null, color = 0xFFF472B6)), nextId = d.nextId + 1)
        d = Goals.setPayday(d, "g1", 5_000, "r1", "k1")
        val (before, _) = Goals.automatic(d, day)
        assertEquals(0L, Goals.held(Ledger(before, day), before.goals[0]))
        val (after, msgs) = Goals.automatic(AskFirst.confirm(d, "r1", day), day)
        assertEquals(5_000L, Goals.held(Ledger(after, day), after.goals[0]))
        assertTrue(msgs.any { it.startsWith("payday") })
    }

    @Test fun notYetHidesUntilTomorrow() {
        val d0 = Ops.processRecurring(data(), day)
        val d = AskFirst.notYet(d0, "r1", day)
        assertTrue(AskFirst.toAsk(d, day).isEmpty())
        assertEquals(listOf("r1"), AskFirst.waiting(d, day).map { it.id })
        assertEquals(total(d0), total(d))
        assertEquals(listOf("r1"), AskFirst.toAsk(d, day.plusDays(1)).map { it.id })
        // Confirming clears the "not yet".
        assertNull(AskFirst.confirm(d, "r1", day.plusDays(1)).recurring.first { it.id == "r1" }.askAgain)
    }

    @Test fun veryLateStillAsks() {
        val d = Ops.processRecurring(data(), day)
        val late = day.plusDays(75)
        // Weeks later it is still there, once per missed payment (oldest first).
        val p = Ops.processRecurring(d, late)
        assertEquals(listOf(day), AskFirst.toAsk(p, late).map { it.date })
        val c1 = AskFirst.confirm(p, "r1", late)
        assertEquals(listOf(day.plusMonths(1)), AskFirst.toAsk(c1, late).map { it.date })
        val c2 = AskFirst.confirm(c1, "r1", late)
        assertEquals(listOf(day, day.plusMonths(1)), c2.txs.filter { it.kind == TxKind.IN }.map { it.date })
    }

    @Test fun switchingOffBooksWhatWaits() {
        val d0 = Ops.processRecurring(data(), day)
        val d = AskFirst.setAsk(d0, "r1", false, day)
        assertEquals(1, d.txs.count { it.kind == TxKind.IN })
        assertFalse(d.recurring.first { it.id == "r1" }.ask)
        // Switched on, nothing is booked.
        val on = AskFirst.setAsk(d0, "r2", true, day)
        assertTrue(on.recurring.first { it.id == "r2" }.ask)
        assertEquals(d0.txs, on.txs)
    }

    @Test fun waitingCountsAsComingInBudget() {
        val d = Ops.processRecurring(data(), day)
        val items = Ledger(d, day).moneyInItems(YearMonth.from(day))
        assertEquals(listOf("Lohn" to false), items.map { it.name to it.done })
        assertEquals(day, items[0].date)
        // A waiting payment is still due (keep-at-least mode takes it off what you can spend).
        val bill = d.copy(recurring = d.recurring.map { if (it.id == "r1") it.copy(income = false, ask = true) else it })
        assertEquals(180_000L, Ledger(bill, day).stillDueThisMonth())
        // The calendar shows it on today.
        val cal = MoneyCalendar(Ledger(d, day)).items(day.withDayOfMonth(1), day.withDayOfMonth(31)).filter { it.source == "recurring" && it.id == "r1" }
        assertEquals(listOf(day), cal.map { it.date })
    }

    @Test fun jsonKeepsAskAndMigratesIncome() {
        val d = AskFirst.notYet(Ops.processRecurring(data(), day), "r1", day)
        val back = WalletJson.read(WalletJson.write(d), day)
        assertEquals(d.recurring, back.recurring)
        // Saved before the switch existed: money in asks, payments don't.
        val old = org.json.JSONObject(WalletJson.write(d))
        val arr = old.getJSONArray("recurring")
        for (i in 0 until arr.length()) { arr.getJSONObject(i).remove("ask"); arr.getJSONObject(i).remove("askAgain") }
        val migrated = WalletJson.read(old.toString(), day).recurring
        assertTrue(migrated.first { it.id == "r1" }.ask)
        assertFalse(migrated.first { it.id == "r2" }.ask)
    }
}
