package app.simplewallet.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate

class GoalsTest {
    private val day = LocalDate.of(2026, 12, 8)

    private fun setUp(): WalletData = Ops.finishSetup(
        WalletData.fresh(day),
        listOf(
            Ops.SetupAccount("Giro", AccountKind.BANK, SavingsMode.PART, 300_000),
            Ops.SetupAccount("Tagesgeld", AccountKind.BANK, SavingsMode.WHOLE, 500_000)
        ),
        LimitMode.SPEND, 100_000
    )

    @Test fun potsAndLinkedGoals() {
        var d = setUp()
        val giro = d.accounts[0].id
        val tg = d.accounts[1].id
        d = Goals.add(d, "Japan", 300_000, LocalDate.of(2027, 4, 1), null, 0)
        d = Goals.add(d, "Car", 1_500_000, null, tg, 0)
        val pot = d.goals[0].id
        val car = d.goals[1].id
        var l = Ledger(d, day)
        assertEquals(500_000L, Goals.progress(l, d.goals[1]))
        assertEquals(500_000L, Goals.potRoom(l))
        // A pot only takes savings that exist.
        d = Goals.putIn(d, pot, 900_000, null, day)
        l = Ledger(d, day)
        assertEquals(500_000L, Goals.progress(l, d.goals[0]))
        assertEquals(0L, Goals.potRoom(l))
        d = Goals.takeOut(d, pot, 286_000, null, day)
        l = Ledger(d, day)
        assertEquals(214_000L, Goals.progress(l, d.goals[0]))
        // 86.000 left over 4 months (Dec -> Apr).
        assertEquals(21_500L, Goals.perMonth(l, d.goals[0], day))
        // Linked: Put in moves money from Giro into Tagesgeld.
        d = Goals.putIn(d, car, 50_000, giro, day)
        l = Ledger(d, day)
        assertEquals(550_000L, Goals.progress(l, d.goals[1]))
        assertEquals(250_000L, l.balance(giro))
        assertEquals(listOf(giro), Goals.sources(d, d.goals[1]).map { it.id })
        assertNull(Goals.perMonth(l, d.goals[1], day))
        // Linked to an everyday account: its saved part.
        d = Goals.add(d, "Fund", 100_000, null, giro, 0)
        val fund = d.goals[2].id
        d = Goals.putIn(d, fund, 40_000, null, day)
        l = Ledger(d, day)
        assertEquals(40_000L, Goals.progress(l, d.goals[2]))
        d = Goals.takeOut(d, fund, 10_000, null, day)
        assertEquals(30_000L, Goals.progress(Ledger(d, day), d.goals[2]))
        // Saved and read back.
        val back = WalletJson.read(WalletJson.write(d), day)
        assertEquals(d.goals, back.goals)
    }

    @Test fun goalOnAYenAccountCountsInYen() {
        var d = setUp()
        d = d.copy(settings = d.settings.copy(rates = mapOf("JPY" to 160.0)))
        d = Ops.addAccount(d, "Cash ¥", AccountKind.CASH, SavingsMode.WHOLE, "JPY")
        d = Ops.addAccount(d, "Suica", AccountKind.CASH, SavingsMode.WHOLE, "JPY")
        val cash = d.accounts.first { it.name == "Cash ¥" }.id
        val suica = d.accounts.first { it.name == "Suica" }.id
        d = Ops.addTx(d, Ops.nativeTx(d, TxKind.IN, 3_000_000, "Exchange", suica, day)).first // ¥30.000
        d = Goals.add(d, "Tokyo", 5_000_000, null, cash, 0) // ¥50.000
        val g = d.goals[0]
        var l = Ledger(d, day)
        assertEquals("JPY", Goals.currencyOf(l, g))
        assertEquals(0L, Goals.progress(l, g))
        assertEquals(listOf(suica), Goals.sources(d, g).map { it.id })
        d = Goals.putIn(d, g.id, 2_000_000, suica, day) // ¥20.000 from Suica
        l = Ledger(d, day)
        assertEquals(2_000_000L, Goals.progress(l, d.goals[0]))
        assertEquals(1_000_000L, l.nativeBalance(suica))
        // In the main currency that is 125 €.
        assertEquals(12_500L, l.balance(cash))
        d = Goals.takeOut(d, g.id, 500_000, suica, day)
        assertEquals(1_500_000L, Goals.progress(Ledger(d, day), d.goals[0]))
    }

    @Test fun calendarConvertsForeignRecurring() {
        var d = setUp()
        d = d.copy(settings = d.settings.copy(rates = mapOf("USD" to 1.25)),
            recurring = listOf(Recurring("r", "Cloud", 1_000, 1, RepeatUnit.MONTH, LocalDate.of(2026, 12, 20), d.accounts[0].id, 0, startDate = LocalDate.of(2026, 1, 20), currency = "USD")))
        val days = MoneyCalendar(Ledger(d, day)).days(java.time.YearMonth.of(2026, 12))
        assertEquals(800L, days[LocalDate.of(2026, 12, 20)]!!.comingOut) // $10 = 8 €
    }
}
