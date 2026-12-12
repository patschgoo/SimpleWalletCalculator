package app.simplewallet.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

class UpcomingTest {
    // A Thursday.
    private val day = LocalDate.of(2026, 12, 10)

    private fun setUp(): WalletData = Ops.finishSetup(
        WalletData.fresh(day),
        listOf(Ops.SetupAccount("Giro", AccountKind.BANK, SavingsMode.PART, 300_000)),
        LimitMode.SPEND, 100_000
    )

    private fun wallet(): WalletData {
        val d = setUp()
        val giro = d.accounts[0].id
        return d.copy(
            txs = d.txs + Tx(1, TxKind.OUT, 31_200, "Car insurance", giro, LocalDate.of(2026, 12, 20)) +
                Tx(2, TxKind.OUT, 999, "Past", giro, day.minusDays(1)) +
                Tx(3, TxKind.MOVE, 5_000, "To savings", giro, LocalDate.of(2026, 12, 15), toAccountId = giro),
            recurring = listOf(
                Recurring("n", "Netflix", 1_299, 1, RepeatUnit.MONTH, LocalDate.of(2026, 12, 11), giro, 0, startDate = LocalDate.of(2026, 1, 11)),
                Recurring("l", "Lohn", 180_000, 1, RepeatUnit.MONTH, LocalDate.of(2026, 12, 30), giro, 0, startDate = LocalDate.of(2026, 1, 30), income = true),
                Recurring("y", "Insurance", 50_000, 1, RepeatUnit.YEAR, LocalDate.of(2027, 6, 1), giro, 0, startDate = LocalDate.of(2025, 6, 1))
            ),
            planned = listOf(
                Planned("tyres", "Winter tyres", 48_000, LocalDate.of(2026, 12, 12), giro),
                Planned("concert", "Concert tickets", 8_900, null, giro),
                Planned("paid", "Paid already", 1_000, LocalDate.of(2026, 12, 13), giro, done = true),
                Planned("late", "Late bill", 2_000, LocalDate.of(2026, 12, 1), giro)
            ),
            owed = listOf(
                Owed("anna", "Anna", 5_000, giro, lent = true, since = LocalDate.of(2026, 12, 2), expected = LocalDate.of(2026, 12, 22)),
                Owed("tax", "Tax refund", 42_000, giro, lent = false, since = day, expected = LocalDate.of(2027, 1, 5)),
                Owed("hans", "Hans", 2_500, giro, lent = true, since = day)
            )
        )
    }

    @Test fun everythingAheadInDateOrder() {
        val list = Ledger(wallet(), day).upcoming(day.plusMonths(2))
        val names = list.map { it.name }
        // Only later entries; done planned payments are left out.
        assertFalse("Past" in names)
        assertFalse("Paid already" in names)
        assertEquals("Late bill", names.first())
        // Things without a date come last.
        assertEquals(setOf("Concert tickets", "Hans"), list.takeLast(2).map { it.name }.toSet())
        assertTrue(list.dropLast(2).all { it.date != null })
        assertEquals(list.dropLast(2).map { it.date }, list.dropLast(2).map { it.date }.sortedBy { it })
        // Kinds.
        val byName = list.associateBy { it.name }
        assertEquals(UpcomingKind.ENTRY, byName["Car insurance"]!!.kind)
        assertEquals(UpcomingKind.PLANNED, byName["Winter tyres"]!!.kind)
        assertEquals(UpcomingKind.OWED, byName["Anna"]!!.kind)
        assertEquals(UpcomingKind.EXPECTED, byName["Tax refund"]!!.kind)
        assertTrue(byName["Tax refund"]!!.income)
        assertFalse(byName["Car insurance"]!!.income)
    }

    @Test fun recurringRepeatsUpToTheEnd() {
        val list = Ledger(wallet(), day).upcoming(day.plusMonths(2))
        // Netflix on 11.12., 11.01. and 11.02. (the end is 10.02.: not that one).
        assertEquals(listOf(LocalDate.of(2026, 12, 11), LocalDate.of(2027, 1, 11)), list.filter { it.id == "n" }.map { it.date })
        // A yearly one far away still shows its next day once.
        assertEquals(listOf(LocalDate.of(2027, 6, 1)), list.filter { it.id == "y" }.map { it.date })
        assertTrue(list.filter { it.kind == UpcomingKind.RECURRING }.all { it.cents > 0 })
    }

    @Test fun hiddenAndOwedSwitches() {
        val d = wallet().let { it.copy(hidden = it.hidden + "p:tyres" + "t:1") }
        val l = Ledger(d, day)
        val names = l.upcoming(day.plusMonths(2)).map { it.name }
        assertFalse("Winter tyres" in names)
        assertFalse("Car insurance" in names)
        assertTrue("Winter tyres" in l.upcoming(day.plusMonths(2), showHidden = true).map { it.name })
        val noOwed = l.upcoming(day.plusMonths(2), owed = false)
        assertTrue(noOwed.none { it.kind == UpcomingKind.OWED || it.kind == UpcomingKind.EXPECTED })
    }

    @Test fun partlyPaidBackShowsWhatIsLeft() {
        var d = wallet()
        d = d.copy(txs = d.txs + Tx(9, TxKind.REPAY, 2_000, "Anna", d.accounts[0].id, day.minusDays(1), sourceId = "anna"))
        assertEquals(3_000L, Ledger(d, day).upcoming(day.plusMonths(2)).first { it.id == "anna" }.cents)
    }

    @Test fun groupsByWeekMonthAndNoDate() {
        assertEquals(UpcomingGroup.Overdue, Coming.group(LocalDate.of(2026, 12, 9), day))
        assertEquals(UpcomingGroup.ThisWeek, Coming.group(day, day))
        assertEquals(UpcomingGroup.ThisWeek, Coming.group(LocalDate.of(2026, 12, 13), day)) // Sunday
        assertEquals(UpcomingGroup.LaterThisMonth, Coming.group(LocalDate.of(2026, 12, 14), day))
        assertEquals(UpcomingGroup.Month(YearMonth.of(2027, 1)), Coming.group(LocalDate.of(2027, 1, 1), day))
        assertEquals(UpcomingGroup.NoDate, Coming.group(null, day))
        // The week runs into next month: still "This week".
        assertEquals(UpcomingGroup.ThisWeek, Coming.group(LocalDate.of(2027, 1, 2), LocalDate.of(2026, 12, 31)))

        val groups = Coming.grouped(Ledger(wallet(), day).upcoming(day.plusMonths(2)), day)
        assertEquals(
            listOf(UpcomingGroup.Overdue, UpcomingGroup.ThisWeek, UpcomingGroup.LaterThisMonth, UpcomingGroup.Month(YearMonth.of(2027, 1)),
                UpcomingGroup.Month(YearMonth.of(2027, 6)), UpcomingGroup.NoDate),
            groups.map { it.first }
        )
        assertEquals(listOf("Netflix", "Winter tyres"), groups[1].second.map { it.name })
    }

    @Test fun totalsForTheNext30Days() {
        val list = Ledger(wallet(), day).upcoming(day.plusMonths(2))
        val (out, inn) = Coming.totals(list, day)
        // Late bill, Netflix, tyres, car insurance (the move is not money out); Anna, Lohn and the tax refund in.
        assertEquals(2_000L + 1_299 + 48_000 + 31_200, out)
        assertEquals(5_000L + 180_000 + 42_000, inn)
    }

    @Test fun moneyViewIsAChoosableView() {
        assertTrue(Views.MONEY in Views.ALL)
        assertEquals(0, Views.start(ViewPrefs(), Views.MONEY, 2))
        assertEquals(2, Views.start(ViewPrefs(remember = true), Views.MONEY, 2))
    }
}
