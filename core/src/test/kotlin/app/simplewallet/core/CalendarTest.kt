package app.simplewallet.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

class CalendarTest {
    private val day = LocalDate.of(2026, 12, 8)

    private fun setUp(): WalletData = Ops.finishSetup(
        WalletData.fresh(day),
        listOf(Ops.SetupAccount("Giro", AccountKind.BANK, SavingsMode.PART, 300_000)),
        LimitMode.SPEND, 100_000
    )

    private fun tx(id: Long, kind: TxKind, cents: Long, date: LocalDate, acc: String) = Tx(id, kind, cents, "t$id", acc, date)

    @Test fun pastAndComingByDay() {
        var d = setUp()
        val giro = d.accounts[0].id
        d = d.copy(
            txs = d.txs + tx(1, TxKind.OUT, 2_430, day.minusDays(3), giro) + tx(2, TxKind.IN, 50_000, day.minusDays(3), giro) +
                tx(3, TxKind.MOVE, 9_999, day.minusDays(2), giro) + tx(4, TxKind.OUT, 1_000, day.plusDays(2), giro),
            recurring = listOf(Recurring("r", "Netflix", 1_399, 1, RepeatUnit.MONTH, LocalDate.of(2026, 12, 15), giro, 0, startDate = LocalDate.of(2026, 1, 15)),
                Recurring("p", "Lohn", 180_000, 1, RepeatUnit.MONTH, LocalDate.of(2026, 12, 28), giro, 0, startDate = LocalDate.of(2026, 1, 28), income = true)),
            planned = listOf(Planned("pl", "Papa", 28_000, LocalDate.of(2026, 12, 1), giro)),
            owed = listOf(Owed("o", "Hans", 5_000, giro, lent = false, since = day, expected = LocalDate.of(2026, 12, 20)))
        )
        val c = MoneyCalendar(Ledger(d, day))
        val days = c.days(YearMonth.of(2026, 12))
        assertEquals(CalSum(spent = 2_430, received = 50_000), days[day.minusDays(3)])
        assertEquals(null, days[day.minusDays(2)]) // moves are not spending
        assertEquals(CalSum(comingOut = 1_000), days[day.plusDays(2)])
        assertEquals(CalSum(comingOut = 1_399), days[LocalDate.of(2026, 12, 15)])
        assertEquals(CalSum(comingIn = 180_000), days[LocalDate.of(2026, 12, 28)])
        assertEquals(CalSum(comingIn = 5_000), days[LocalDate.of(2026, 12, 20)])
        // The overdue planned payment shows on today.
        assertEquals(CalSum(comingOut = 28_000), days[day])
        // Next year: Netflix every month, paycheck every month.
        val year = c.months(2027)
        assertEquals(12, year.size)
        assertEquals(1_399L, year[YearMonth.of(2027, 3)]!!.comingOut)
        assertEquals(180_000L, year[YearMonth.of(2027, 3)]!!.comingIn)
        val dec = c.months(2026)[YearMonth.of(2026, 12)]!!
        assertEquals(2_430L, dec.spent)
        assertEquals(1_000L + 1_399 + 28_000, dec.comingOut)
        assertTrue(2026 in c.years() && 2027 in c.years())
    }

    @Test fun remindersPickTheRightDay() {
        var d = setUp()
        val giro = d.accounts[0].id
        d = d.copy(recurring = listOf(Recurring("r", "Netflix", 1_399, 1, RepeatUnit.MONTH, LocalDate.of(2026, 12, 9), giro, 0, startDate = LocalDate.of(2026, 1, 9)),
            Recurring("p", "Lohn", 180_000, 1, RepeatUnit.MONTH, LocalDate.of(2026, 12, 9), giro, 0, startDate = LocalDate.of(2026, 1, 9), income = true)))
        assertEquals(listOf("Netflix"), Reminders.due(Ledger(d, day)).map { it.title })
        val withIncome = d.copy(settings = d.settings.copy(remindIncome = true))
        assertEquals(setOf("Netflix", "Lohn"), Reminders.due(Ledger(withIncome, day)).map { it.title }.toSet())
        val sameDay = d.copy(settings = d.settings.copy(remindDays = 0))
        assertEquals(listOf("Netflix"), Reminders.due(Ledger(sameDay, day.plusDays(1))).map { it.title })
        val off = d.copy(settings = d.settings.copy(remindOn = false))
        assertTrue(Reminders.due(Ledger(off, day)).isEmpty())
    }

    @Test fun threePaymentsOnOneDayComeTogether() {
        fun item(name: String, c: Long, on: LocalDate = day, income: Boolean = false, full: Long = 0) = CalItem(on, name, c, income, true, null, fullCents = full)
        val two = listOf(item("Rent", 95_000), item("Phone", 2_500))
        assertTrue(Reminders.together(two + item("Pay", 1, income = true) + item("Gym", 1, day.plusDays(1))).isEmpty())
        // Biggest first, by what the bank takes, not by your part of it.
        val three = Reminders.together(two + item("Spotify", 600, full = 9_800))
        assertEquals(listOf("Rent", "Spotify", "Phone"), three[day]!!.map { it.title })
    }
}
