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

    @Test fun buyGoalHoldsItsOwnMoney() {
        var d = setUp()
        val giro = d.accounts[0].id
        d = Goals.add(d, "Phone", 90_000, LocalDate.of(2027, 4, 1), null, 0)
        val g = d.goals[0].id
        val before = Ledger(d, day).total
        // Set aside stays in the account and the total, only no longer free; never more than the goal.
        d = Goals.putIn(d, g, 64_000, giro, day)
        d = Goals.putIn(d, g, 50_000, giro, day)
        var l = Ledger(d, day)
        assertEquals(90_000L, Goals.held(l, d.goals[0]))
        assertEquals(0L, Goals.room(l, d.goals[0]))
        assertEquals(300_000L, l.balance(giro))
        assertEquals(210_000L, l.free(giro))
        assertEquals(90_000L, l.savingsOf(giro))
        assertEquals(before, l.total)
        // Release makes it free again.
        d = Goals.takeOut(d, g, 10_000, null, day)
        l = Ledger(d, day)
        assertEquals(80_000L, Goals.held(l, d.goals[0]))
        assertEquals(300_000L, l.balance(giro))
        assertEquals(220_000L, l.free(giro))
        // Spent: logged once as spending from the goal; balance and the goal's slice go down together.
        d = Goals.spend(d, g, "shop", day)
        l = Ledger(d, day)
        assertEquals(220_000L, l.balance(giro))
        assertEquals(220_000L, l.free(giro))
        assertEquals(true, d.goals[0].done)
        assertEquals(0L, Goals.held(l, d.goals[0]))
        val buy = d.txs.last()
        assertEquals(TxKind.OUT, buy.kind)
        assertEquals(true, Goals.isGoalSpend(buy))
        assertEquals(80_000L, l.monthStats(java.time.YearMonth.from(day)).spentCents)
        val back = WalletJson.read(WalletJson.write(d), day)
        assertEquals(d.txs, back.txs)
    }

    @Test fun monthlyGoalKeepsAndAsksForTheRest() {
        var d = setUp()
        val giro = d.accounts[0].id
        d = Goals.add(d, "Saving", 100_000, null, giro, 0, monthly = true)
        val g = d.goals[0].id
        d = Goals.putIn(d, g, 60_000, giro, day)
        var l = Ledger(d, day)
        assertEquals(60_000L, Goals.shown(l, d.goals[0]))
        assertEquals(300_000L, l.balance(giro))
        assertEquals(240_000L, l.free(giro))
        // Keep early: still set aside in Giro (now outside the goal), and the goal asks for the missing 40.000.
        d = Goals.keep(d, g, day)
        l = Ledger(d, day)
        assertEquals(300_000L, l.balance(giro))
        assertEquals(60_000L, l.nativeSavedPart(giro))
        assertEquals(40_000L, Goals.shownTarget(l, d.goals[0]))
        assertEquals(0L, Goals.shown(l, d.goals[0]))
        assertEquals(60_000L, Goals.progress(l, d.goals[0]))
        // Can't put in more than the rest.
        d = Goals.putIn(d, g, 90_000, giro, day)
        assertEquals(40_000L, Goals.held(Ledger(d, day), d.goals[0]))
        d = Goals.keep(d, g, day)
        l = Ledger(d, day)
        assertEquals(true, Goals.reached(l, d.goals[0]))
        assertEquals(100_000L, Goals.shown(l, d.goals[0]))
        // Next month it starts again at the full target.
        val jan = LocalDate.of(2027, 1, 3)
        assertEquals(100_000L, Goals.shownTarget(Ledger(d, jan), d.goals[0]))
        assertEquals(0L, Goals.progress(Ledger(d, jan), d.goals[0]))
        val back = WalletJson.read(WalletJson.write(d), day)
        assertEquals(d.goals, back.goals)
    }

    @Test fun monthlyGoalMoneyIsKeptWhenTheMonthEnds() {
        var d = setUp()
        val giro = d.accounts[0].id
        d = Goals.add(d, "Saving", 100_000, null, null, 0, monthly = true)
        val g = d.goals[0].id
        d = Goals.putIn(d, g, 30_000, giro, day)
        assertEquals(0, Goals.monthEnd(d, day).second.size)
        val jan = LocalDate.of(2027, 1, 2)
        val (d2, done) = Goals.monthEnd(d, jan)
        assertEquals(listOf(30_000L), done.map { it.second })
        val l = Ledger(d2, jan)
        assertEquals(0L, Goals.held(l, d2.goals[0]))
        assertEquals(300_000L, l.balance(giro))
        assertEquals(30_000L, l.nativeSavedPart(giro))
        // Counted for December, so January asks for the full target.
        assertEquals(100_000L, Goals.shownTarget(l, d2.goals[0]))
    }

    @Test fun savingsAccountGoalMovesMoneyAndFinishes() {
        var d = setUp()
        val giro = d.accounts[0].id
        val tg = d.accounts[1].id
        d = Goals.add(d, "Tagesgeld 6.000", 600_000, null, tg, 0)
        val g = d.goals[0].id
        var l = Ledger(d, day)
        assertEquals(500_000L, Goals.progress(l, d.goals[0]))
        assertEquals(listOf(giro), Goals.sources(d, d.goals[0]).map { it.id })
        val total = l.total
        d = Goals.putIn(d, g, 200_000, giro, day)
        l = Ledger(d, day)
        // Only the missing 100.000 moves; the total stays.
        assertEquals(600_000L, l.balance(tg))
        assertEquals(200_000L, l.balance(giro))
        assertEquals(total, l.total)
        assertEquals(Goals.MOVED, d.txs.last().title)
        assertEquals(true, Goals.reached(l, d.goals[0]))
        d = Goals.finish(d, g)
        assertEquals(true, d.goals[0].done)
        assertEquals(true, WalletJson.read(WalletJson.write(d), day).goals[0].done)
    }

    @Test fun savingsAccountGoalWithAutoKeepFinishesByItself() {
        var d = setUp()
        val giro = d.accounts[0].id
        val tg = d.accounts[1].id
        d = Goals.add(d, "Tagesgeld 6.000", 600_000, null, tg, 0)
        d = d.copy(goals = d.goals.map { it.copy(autoKeep = true) })
        val (d1, m1) = Goals.automatic(d, day)
        assertEquals(false, d1.goals[0].done)
        assertEquals(0, m1.size)
        d = Goals.putIn(d1, d1.goals[0].id, 100_000, giro, day)
        val (d2, m2) = Goals.automatic(d, day)
        assertEquals(true, d2.goals[0].done)
        assertEquals(listOf("autoFinish|${d2.goals[0].id}|600000"), m2)
    }

    @Test fun monthlyGoalKeptInFullRestsUntilNextMonth() {
        var d = setUp()
        val giro = d.accounts[0].id
        d = Goals.add(d, "Saving", 50_000, null, giro, 0, monthly = true)
        val g = d.goals[0].id
        d = Goals.putIn(d, g, 50_000, giro, day)
        d = Goals.keep(d, g, day)
        assertEquals(true, Goals.doneThisMonth(Ledger(d, day), d.goals[0]))
        assertEquals(false, Goals.doneThisMonth(Ledger(d, day.plusMonths(1)), d.goals[0]))
    }

    @Test fun paydayFillsGoalsAndAutoKeepKeepsThem() {
        var d = setUp()
        val giro = d.accounts[0].id
        d = Goals.add(d, "Saving", 100_000, null, giro, 0, monthly = true)
        d = Goals.add(d, "Phone", 90_000, null, null, 0)
        val saving = d.goals[0].id
        val phone = d.goals[1].id
        // Income from before payday filling was switched on doesn't count.
        d = Ops.addTx(d, Tx(0, TxKind.IN, 50_000, "Old pay", giro, day, categoryId = MoneyIn.SALARY)).first
        d = Goals.setPayday(d, saving, 100_000, null, null)
        d = Goals.setPayday(d, phone, 15_000, "r1", giro)
        d = d.copy(goals = d.goals.map { if (it.id == saving) it.copy(autoKeep = true) else it })
        assertEquals(0, Goals.automatic(d, day).second.size)
        // Any income fills Saving; only the "r1" income fills Phone.
        d = Ops.addTx(d, Tx(0, TxKind.IN, 237_300, "Arbeit", giro, day, categoryId = MoneyIn.SALARY, sourceId = "r1")).first
        val (d2, msgs) = Goals.automatic(d, day)
        val l = Ledger(d2, day)
        assertEquals(15_000L, Goals.held(l, d2.goals[1]))
        // Saving was filled and, being full, kept at once.
        assertEquals(0L, Goals.held(l, d2.goals[0]))
        assertEquals(100_000L, Goals.progress(l, d2.goals[0]))
        assertEquals(100_000L, l.nativeSavedPart(giro))
        assertEquals(true, msgs.any { it.startsWith("payday|2|115000") })
        // Running again changes nothing.
        assertEquals(d2, Goals.automatic(d2, day).first)
        // A refund or a bonus typed by hand only fills the "any income" goal.
        val d3 = Ops.addTx(d2, Tx(0, TxKind.IN, 30_000, "Bonus", giro, day, categoryId = MoneyIn.SALARY)).first
        val d4 = Goals.automatic(d3, day).first
        assertEquals(15_000L, Goals.held(Ledger(d4, day), d4.goals[1]))
        assertEquals(d4.goals, WalletJson.read(WalletJson.write(d4), day).goals)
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

}
