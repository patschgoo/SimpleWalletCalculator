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

class ReviewRound1Test {
    private val day = LocalDate.of(2026, 12, 8)
    private fun setUp(): WalletData = Ops.finishSetup(
        WalletData.fresh(day),
        listOf(Ops.SetupAccount("Giro", AccountKind.BANK, SavingsMode.PART, 300_000), Ops.SetupAccount("Tagesgeld", AccountKind.BANK, SavingsMode.WHOLE, 500_000)),
        LimitMode.SPEND, 100_000
    )

    @Test fun potShowsOnlySavingsThatAreStillThere() {
        var d = setUp()
        val tg = d.accounts[1].id
        d = Goals.add(d, "Japan", 300_000, null, null, 0)
        d = Goals.putIn(d, d.goals[0].id, 300_000, null, day)
        d = Ops.addTx(d, Tx(0, TxKind.OUT, 400_000, "Car repair", tg, day)).first
        val l = Ledger(d, day)
        assertEquals(100_000L, Goals.progress(l, d.goals[0]))
        assertEquals(200_000L, Goals.potShort(l, d.goals[0]))
    }

    @Test fun payDaySetBeforeItsDayIsCaughtUpNextMonth() {
        var d = setUp()
        d = Ops.addAccount(d, "Card", AccountKind.CARD, SavingsMode.NONE)
        val card = d.accounts.last().id
        d = Ops.setPayDay(d, card, 20, LocalDate.of(2026, 10, 5))
        d = Ops.addTx(d, Tx(0, TxKind.OUT, 5_000, "Shop", card, LocalDate.of(2026, 10, 6))).first
        // Not opened between 20 Oct and 10 Nov: October's pay-off is still made.
        d = Ops.processCards(d, LocalDate.of(2026, 11, 10))
        assertEquals(0L, Ledger(d, LocalDate.of(2026, 11, 10)).balance(card))
        assertEquals(LocalDate.of(2026, 10, 20), d.txs.last().date)
    }

    @Test fun moveBetweenTwoForeignAccountsSurvivesJson() {
        var d = setUp().let { it.copy(settings = it.settings.copy(rates = mapOf("USD" to 1.10, "GBP" to 0.85))) }
        d = Ops.addAccount(d, "Dollars", AccountKind.BANK, SavingsMode.PART, "USD")
        val usd = d.accounts.last().id
        d = Ops.addAccount(d, "Pounds", AccountKind.BANK, SavingsMode.PART, "GBP")
        val gbp = d.accounts.last().id
        d = Ops.addTx(d, Tx(0, TxKind.MOVE, 10_000, "Swap", usd, day, toAccountId = gbp)).first
        val back = WalletJson.read(WalletJson.write(d), day)
        assertEquals(8_500L, back.txs.last().toFx?.cents)
        assertEquals(11_000L, back.txs.last().fx?.cents)
    }

    @Test fun backupWithoutHistoryCanKeepThisMonth() {
        var d = setUp()
        val giro = d.accounts[0].id
        d = Ops.addTx(d, Tx(0, TxKind.OUT, 2_000, "Old", giro, LocalDate.of(2026, 11, 20))).first
        d = Ops.addTx(d, Tx(0, TxKind.OUT, 5_000, "Shop", giro, LocalDate.of(2026, 12, 3))).first
        val kept = Backup.withoutHistory(d, day, keepMonth = true)
        assertEquals(listOf("Shop"), kept.txs.map { it.title })
        assertEquals(Ledger(d, day).nativeBalance(giro), Ledger(kept, day).nativeBalance(giro))
        assertEquals(5_000L, Ledger(kept, day).monthStats(java.time.YearMonth.from(day)).spentCents)
        assertEquals(0, Backup.withoutHistory(d, day).txs.size)
    }

    @Test fun cashCanBeSpendingSavingsOrBoth() {
        var d = setUp()
        d = Ops.addAccount(d, "Cash 1", AccountKind.CASH, SavingsMode.PART)
        val cash = d.accounts.last().id
        d = Cash.setUse(d, cash, SavingsMode.WHOLE, day)
        d = Cash.setCounts(d, cash, mapOf(2000 to 2), mapOf(1000 to 1), day)
        val a = d.accounts.first { it.id == cash }
        assertEquals(SavingsMode.WHOLE, a.savings)
        assertEquals(mapOf(2000 to 2, 1000 to 1), a.cashSaved)
        assertEquals(5_000L, Ledger(d, day).nativeBalance(cash))
        d = Cash.setUse(d, cash, SavingsMode.NONE, day)
        assertEquals(mapOf(2000 to 2, 1000 to 1), d.accounts.first { it.id == cash }.cashSpend)
        assertEquals(5_000L, Ledger(d, day).nativeBalance(cash))
    }

    @Test fun monthlyGoalOnAccountSetsAsideWhenReached() {
        var d = setUp()
        val giro = d.accounts[0].id
        val tg = d.accounts[1].id
        d = Goals.add(d, "Konto savings", 100_000, null, giro, 0, monthly = true, protect = true)
        val g = d.goals.last()
        assertEquals(giro, g.accountId)
        assertEquals(true, g.protect)
        // Not reached yet: nothing happens.
        d = Ops.addTx(d, Tx(0, TxKind.IN, 60_000, "Lohn", giro, day)).first
        assertEquals(0, Goals.protectReached(d, day).second.size)
        assertEquals(60_000L, Goals.progress(Ledger(d, day), g))
        // Reached: the target is set aside once.
        d = Ops.addTx(d, Tx(0, TxKind.IN, 90_000, "Lohn 2", giro, day)).first
        val (d2, done) = Goals.protectReached(d, day)
        assertEquals(listOf(100_000L), done.map { it.second })
        assertEquals(100_000L, Ledger(d2, day).nativeSavedPart(giro))
        assertEquals(0, Goals.protectReached(d2, day).second.size)
        // Spending afterwards doesn't undo the goal for this month.
        val d3 = Ops.addTx(d2, Tx(0, TxKind.OUT, 120_000, "Rent", giro, day)).first
        assertEquals(100_000L, Goals.progress(Ledger(d3, day), g))
        // A whole-savings account can't protect (it's all saved already).
        val d4 = Goals.add(d3, "TG", 50_000, null, tg, 0, monthly = true, protect = true)
        assertEquals(false, d4.goals.last().protect)
        // Survives a backup round trip.
        val back = WalletJson.read(WalletJson.write(d2), day)
        assertEquals(true, back.goals.first { it.id == g.id }.protect)
    }
}
