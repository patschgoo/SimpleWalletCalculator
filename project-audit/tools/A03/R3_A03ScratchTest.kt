package app.simplewallet.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

/**
 * A03 (round 3) scratch scenarios. Every test asserts the behaviour a user would expect; a failing test is a
 * reproduced defect. Not part of the product; lives only in /tmp/A03-run.
 */
class R3_A03ScratchTest {
    private val day = LocalDate.of(2026, 12, 10)
    private val dec = YearMonth.of(2026, 12)
    private val nov = YearMonth.of(2026, 11)

    private fun setUp(mode: LimitMode = LimitMode.SPEND, amount: Long = 100_000): WalletData = Ops.finishSetup(
        WalletData.fresh(day),
        listOf(
            Ops.SetupAccount("Giro", AccountKind.BANK, SavingsMode.PART, 300_000),
            Ops.SetupAccount("Tagesgeld", AccountKind.BANK, SavingsMode.WHOLE, 820_000),
            Ops.SetupAccount("Cash", AccountKind.CASH, SavingsMode.PART, 20_000)
        ),
        mode, amount
    )

    // ---- 1. Migration: a cash account the user had locked becomes spendable ----
    @Test fun migrationKeepsALockedCashAccountOutOfSpendable() {
        var d = setUp()
        val cash = d.accounts[2].id
        // Old data: "Cash" with both pockets (PART), switched "Counts for spending" off in the old account sheet.
        d = d.copy(accounts = d.accounts.map { if (it.id == cash) it.copy(locked = true) else it })
        val oldSpendable = Ledger(d, day).spendable
        val read = WalletJson.read(WalletJson.write(d), day)
        val newSpendable = Ledger(read, day).spendable
        // BANK accounts: "the lock decided what you could spend, so it wins". Cash should follow the same rule.
        assertEquals("spendable money changed by the update alone", oldSpendable, newSpendable)
    }

    // ---- 2. Keep-at-least: setting aside today changes LAST month's limit (history rewritten) ----
    @Test fun settingAsideTodayDoesNotRewriteLastMonthsKeepLimit() {
        var d = setUp(LimitMode.KEEP, 100_000)
        val giro = d.accounts[0].id
        d = Ops.addTx(d, Tx(0, TxKind.OUT, 10_000, "Aldi", giro, LocalDate.of(2026, 11, 15), categoryId = "groc")).first
        val before = Ledger(d, day).monthStats(nov).limitCents
        d = Goals.add(d, "Laptop", 150_000, null, null, 0)
        d = Goals.putIn(d, d.goals[0].id, 150_000, giro, day)
        val after = Ledger(d, day).monthStats(nov).limitCents
        assertEquals("November's limit must not move because of a December set-aside", before, after)
    }

    // ---- 3. Budget warning never fires when you are far below the keep-at-least amount ----
    @Test fun budgetWarningFiresWhenFarBelowKeepAmount() {
        var d = setUp(LimitMode.KEEP, 400_000) // keep 4.000; only 3.000 spendable (Giro) + 200 cash
        val giro = d.accounts[0].id
        d = Ops.addTx(d, Tx(0, TxKind.OUT, 5_000, "Lidl", giro, day, categoryId = "groc")).first
        val l = Ledger(d, day)
        val st = l.monthStats(dec)
        assertTrue("month is over (below the floor)", st.over || st.limitCents == 0L)
        val res = BudgetAlerts.due(l, day, emptySet())
        assertTrue("no warning at all although the floor is broken: $res (limit=${st.limitCents})", res.alerts.isNotEmpty())
    }

    // ---- 4. LOG-3 re-check: switching main currency leaves Every-month goal (with account) and payday amounts unconverted ----
    @Test fun switchMainCurrencyConvertsEveryMonthGoalAndPayday() {
        var d = setUp()
        val giro = d.accounts[0].id
        d = d.copy(settings = d.settings.copy(rates = mapOf("USD" to 2.0)))
        d = Goals.add(d, "Monthly", 10_000, null, giro, 0, monthly = true)
        d = Goals.setPayday(d, d.goals[0].id, 5_000, null, null)
        val out = Ops.switchMainCurrency(d, "USD")
        val g = out.goals[0]
        assertEquals("target in new main currency", 20_000L, g.targetCents)
        assertEquals("payday amount in new main currency", 10_000L, g.payCents)
    }

    @Test fun afterMainCurrencySwitchGoalsCanStillBeFilled() {
        var d = setUp()
        val giro = d.accounts[0].id
        d = d.copy(settings = d.settings.copy(rates = mapOf("USD" to 2.0)))
        d = Goals.add(d, "Laptop", 100_000, null, null, 0)
        d = Ops.switchMainCurrency(d, "USD")
        assertTrue("no account can give to a buy goal after the switch: ${Goals.sources(d, d.goals[0]).map { it.name }}",
            Goals.sources(d, d.goals[0]).isNotEmpty())
        assertTrue(Goals.maxPutIn(d, d.goals[0].id, giro, day) > 0)
    }

    // ---- 5. LOG-10 re-check: Budget "Saved" ignores goal set-asides ----
    @Test fun budgetSavedCountsMoneySetAsideForGoals() {
        var d = setUp()
        val giro = d.accounts[0].id
        d = Goals.add(d, "Laptop", 100_000, null, null, 0)
        d = Goals.putIn(d, d.goals[0].id, 40_000, giro, day)
        assertEquals(40_000L, Ledger(d, day).monthStats(dec).savedCents)
    }

    // ---- 6. LOG-14 re-check: deleting a goal purchase leaves the goal Done and empty ----
    @Test fun deletingGoalPurchaseReopensGoal() {
        var d = setUp()
        val giro = d.accounts[0].id
        d = Goals.add(d, "Phone", 50_000, null, null, 0)
        d = Goals.putIn(d, d.goals[0].id, 50_000, giro, day)
        d = Goals.spend(d, d.goals[0].id, "shop", day)
        val buy = d.txs.first { Goals.isGoalSpend(it) }
        d = Ops.deleteTx(d, buy.id)
        val g = d.goals[0]
        val l = Ledger(d, day)
        assertTrue("goal still done=${g.done}, held=${Goals.held(l, g)}", !g.done || Goals.held(l, g) > 0)
    }

    // ---- 7. LOG-13 re-check: payday from cash income silently skipped, never retried ----
    @Test fun paydayFromCashIncomeIsNotSilentlyLost() {
        var d = setUp()
        val cash = d.accounts[2].id
        d = Goals.add(d, "Phone", 90_000, null, null, 0)
        d = Goals.setPayday(d, d.goals[0].id, 5_000, null, null)
        d = Ops.addTx(d, Tx(0, TxKind.IN, 20_000, "Pay", cash, day, categoryId = MoneyIn.SALARY)).first
        val (d2, msgs) = Goals.automatic(d, day)
        val filled = Goals.held(Ledger(d2, day), d2.goals[0])
        assertTrue("nothing filled ($filled) and no message ($msgs), but paySince moved past the income",
            filled > 0 || msgs.isNotEmpty() || d2.goals[0].paySince <= d.txs.last().id)
    }

    // ---- 8. Monthly goal kept into a cash account, then cash counted: the kept money turns into spending ----
    @Test fun keepIntoCashSurvivesACashCount() {
        var d = setUp()
        val giro = d.accounts[0].id
        val cash = d.accounts[2].id
        d = Goals.add(d, "Monthly", 10_000, null, cash, 0, monthly = true)
        d = Goals.putIn(d, d.goals[0].id, 10_000, giro, day)
        d = Goals.keep(d, d.goals[0].id, day)
        val l = Ledger(d, day)
        assertEquals(30_000L, l.balance(cash))
        assertEquals(10_000L, l.savedPart(cash))
        // The user counts the bills actually in the wallet (unchanged: 200 €) with "log the difference".
        d = Cash.saveCount(d, cash, mapOf(10_000 to 2), emptyMap(), asEntry = true, date = day)
        val st = Ledger(d, day).monthStats(dec)
        assertEquals("kept goal money booked as 'Cash spent'", 0L, st.spentCents)
    }

    // ---- 9. Edited income: payday goal money stays set aside, free money goes negative silently ----
    @Test fun editingPaydayIncomeDownKeepsFreeNonNegative() {
        var d = setUp()
        val giro = d.accounts[0].id
        d = Ops.addTx(d, Tx(0, TxKind.OUT, 300_000, "Rent+", giro, day, categoryId = "other")).first // Giro 0 free
        d = Goals.add(d, "Phone", 90_000, null, null, 0)
        d = Goals.setPayday(d, d.goals[0].id, 50_000, null, giro)
        val (d1, inc) = Ops.addTx(d, Tx(0, TxKind.IN, 200_000, "Pay", giro, day, categoryId = MoneyIn.SALARY))
        d = Goals.automatic(d1, day).first
        assertEquals(50_000L, Goals.held(Ledger(d, day), d.goals[0]))
        // Typo fixed: the pay was 200,00 not 2.000,00
        d = Ops.updateTx(d, inc.copy(amountCents = 20_000))
        d = Goals.automatic(d, day).first
        assertTrue("free is ${Ledger(d, day).free(giro)}", Ledger(d, day).free(giro) >= 0)
    }

    // ---- 10. Saving.migrate idempotence + JSON stability on old-looking data ----
    @Test fun migrationIsStableOverRepeatedLoads() {
        var d = setUp()
        val giro = d.accounts[0].id
        d = Ops.putAside(d, giro, 50_000, LocalDate.of(2026, 10, 1))
        d = Goals.add(d, "Laptop", 100_000, null, null, 0)
        d = Goals.add(d, "Every month", 30_000, null, null, 0, monthly = true)
        d = Ops.addTx(d, Tx(0, TxKind.GOAL, 60_000, "Laptop", giro, LocalDate.of(2026, 10, 5), sourceId = d.goals[0].id)).first
        d = Ops.addTx(d, Tx(0, TxKind.GOAL, 30_000, "Every month", giro, LocalDate.of(2026, 11, 5), sourceId = d.goals[1].id)).first
        d = d.copy(settings = d.settings.copy(savingsGoalCents = 20_000))
        val once = WalletJson.read(WalletJson.write(d), day)
        val twice = WalletJson.read(WalletJson.write(once), day)
        assertEquals(once, twice)
        assertEquals(once, Saving.migrate(once))
        val (auto1, _) = Goals.automatic(once, day)
        val (auto2, m2) = Goals.automatic(auto1, day)
        assertEquals(auto1, auto2); assertTrue(m2.isEmpty())
        val l = Ledger(auto1, day)
        assertEquals(300_000L + 820_000L + 20_000L, l.total)
        assertTrue(l.free(giro) >= 0)
    }

    // ---- 11. Backup without history keeps goal money AND monthly-goal month-end behaviour ----
    @Test fun backupWithoutHistoryKeepsEveryMonthGoalState() {
        var d = setUp()
        val giro = d.accounts[0].id
        d = Goals.add(d, "Every month", 30_000, null, null, 0, monthly = true)
        d = Goals.putIn(d, d.goals[0].id, 30_000, giro, day)
        d = Goals.keep(d, d.goals[0].id, day)
        val before = Ledger(d, day)
        val r = WalletJson.read(WalletJson.write(Backup.withoutHistory(d, day)), day)
        val l = Ledger(r, day)
        assertEquals(before.savedPart(giro), l.savedPart(giro))
        assertEquals(Goals.doneThisMonth(before, d.goals[0]), Goals.doneThisMonth(l, r.goals[0]))
        assertEquals(before.free(giro), l.free(giro))
    }
}
