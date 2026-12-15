# A03 LOGIC — appendix: scratch test sources (round 3)

Copy these four files into `core/src/test/kotlin/app/simplewallet/core/` of a scratch copy (see AGENT_COMMON run recipe) and run `:core:test`. Baseline 9f591de: 219 existing tests pass; of the 24 A03 tests, 21 fail (each failure = a reproduced defect, see A03_LOGIC.md) and 3 pass (migration idempotence, backup of Every month goal state, reflective JSON round trip).

## A03ScratchTest.kt

```kotlin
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
class A03ScratchTest {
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
```

## A03Scratch2Test.kt

```kotlin
package app.simplewallet.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

/** A03 round 3, batch 2: saving model edges and re-checks of round-2 findings. Failing = reproduced. */
class A03Scratch2Test {
    private val day = LocalDate.of(2026, 12, 10)
    private val dec = YearMonth.of(2026, 12)

    private fun setUp(): WalletData = Ops.finishSetup(
        WalletData.fresh(day),
        listOf(
            Ops.SetupAccount("Giro", AccountKind.BANK, SavingsMode.PART, 300_000),
            Ops.SetupAccount("Tagesgeld", AccountKind.BANK, SavingsMode.WHOLE, 820_000)
        ),
        LimitMode.SPEND, 100_000
    )

    // B1: the same euros count in two goals (savings-account goal + buy goal in that account).
    @Test fun goalsNeverShowMoreThanIsSetAside() {
        var d = setUp()
        val tg = d.accounts[1].id
        d = Goals.add(d, "Emergency fund", 1_000_000, null, tg, 0)
        d = Goals.add(d, "Car", 300_000, null, null, 0)
        d = Goals.putIn(d, d.goals[1].id, 300_000, tg, day)
        val l = Ledger(d, day)
        val shown = d.goals.sumOf { Goals.shown(l, it) }
        assertTrue("goals show $shown but only ${l.savingsOf(tg)} is set aside in Tagesgeld", shown <= l.savingsOf(tg))
    }

    // B2: the app's protectGoals drops Goals.automatic's result when there is no message, so whether paySince
    // moves on depends on unrelated goals. Simulated exactly as WalletViewModel.protectGoals (lines 517-519).
    private fun appUpdate(d: WalletData): WalletData { val (out, msgs) = Goals.automatic(d, day); return if (msgs.isEmpty()) d else out }

    @Test fun paydayRetryDoesNotDependOnOtherGoals() {
        fun scenario(withOtherGoal: Boolean): Long {
            var d = setUp()
            val giro = d.accounts[0].id
            val tg = d.accounts[1].id
            d = Ops.addTx(d, Tx(0, TxKind.OUT, 300_000, "Rent", giro, day, categoryId = "other")).first // Giro: 0 free
            d = Goals.add(d, "Phone", 90_000, null, null, 0)
            d = Goals.setPayday(d, d.goals[0].id, 20_000, null, giro)
            if (withOtherGoal) { d = Goals.add(d, "Car", 90_000, null, null, 0); d = Goals.setPayday(d, d.goals[1].id, 10_000, null, tg) }
            d = appUpdate(Ops.addTx(d, Tx(0, TxKind.IN, 10_000, "Pay", tg, day, categoryId = MoneyIn.SALARY)).first)
            // Later the same day free money arrives in Giro (another update).
            d = appUpdate(Ops.addTx(d, Tx(0, TxKind.IN, 50_000, "Gift", giro, day, categoryId = "family")).first)
            return Goals.held(Ledger(d, day), d.goals[0])
        }
        assertEquals("Phone payday result differs only because another goal exists", scenario(false), scenario(true))
    }

    // B3: Keep records the full slice as kept even when part of it was already spent.
    @Test fun keepNeverCountsMoreThanReallyStaysSetAside() {
        var d = setUp()
        val giro = d.accounts[0].id
        d = Goals.add(d, "Every month", 50_000, null, null, 0, monthly = true)
        d = Goals.putIn(d, d.goals[0].id, 50_000, giro, day)
        d = Ops.addTx(d, Tx(0, TxKind.OUT, 280_000, "Car repair", giro, day, categoryId = "car")).first // eats into the goal
        d = Goals.keep(d, d.goals[0].id, day)
        val l = Ledger(d, day)
        assertTrue("kept ${d.goals[0].keptCents}, set aside ${l.savedPart(giro)}", d.goals[0].keptCents <= l.savingsOf(giro))
    }

    // B6: salary due 30 Nov with "Ask me first", confirmed 2 Dec: payday money lands in November and is
    // month-ended at once; December's Every month goal shows nothing.
    @Test fun lateConfirmedPaydayCountsForTheMonthItWasSetAside() {
        val today = LocalDate.of(2026, 12, 2)
        var d = Ops.finishSetup(WalletData.fresh(today), listOf(Ops.SetupAccount("Giro", AccountKind.BANK, SavingsMode.PART, 100_000)), LimitMode.SPEND, 100_000)
        val giro = d.accounts[0].id
        d = Ops.addRecurring(d, Recurring("", "Salary", 250_000, 1, RepeatUnit.MONTH, LocalDate.of(2026, 11, 30), giro, 0, income = true, categoryId = MoneyIn.SALARY, ask = true))
        d = Goals.add(d, "Every month", 30_000, null, null, 0, monthly = true)
        d = Goals.setPayday(d, d.goals[0].id, 30_000, null, null)
        d = AskFirst.confirm(d, d.recurring[0].id, today)
        d = Goals.automatic(d, today).first
        d = Goals.automatic(d, today).first // any later update
        val l = Ledger(d, today)
        val g = d.goals[0]
        assertTrue("December progress ${Goals.progress(l, g)} (kept ${g.keptCents} for ${g.keptMonth})", Goals.progress(l, g) == 30_000L)
    }

    // Re-check LOG-5: deleting a booked shared payment leaves the friends' owed entries.
    @Test fun deletingSharedBillRemovesShares() {
        var d = setUp()
        val giro = d.accounts[0].id
        d = Ops.addRecurring(d, Recurring("", "Netflix", 1_800, 1, RepeatUnit.MONTH, day, giro, 0, shares = listOf(Share("Lena", 600))))
        d = Ops.processRecurring(d, day)
        val bill = d.txs.first { it.kind == TxKind.BILL }
        d = Ops.deleteTx(d, bill.id)
        assertEquals("open owed after deleting the bill", 0, d.owed.count { !it.done })
    }

    // Re-check LOG-7: deleting a paid planned payment turns its BILL into a recurring payment in Budget.
    @Test fun deletedPaidPlannedIsNotRecurring() {
        var d = setUp()
        val giro = d.accounts[0].id
        d = Ops.addPlanned(d, "Dentist", 12_000, giro, day)
        d = Ops.payPlanned(d, d.planned[0].id, day)
        d = Ops.deletePlanned(d, d.planned[0].id)
        assertEquals(0L, Ledger(d, day).monthStats(dec).recurringCents)
    }

    // Re-check LOG-11: deleting Family & friends turns money from family into a refund in Other.
    @Test fun deletingFamilyKeepsReceivedMoneyAsMoneyIn() {
        var d = setUp()
        val giro = d.accounts[0].id
        d = Ops.addTx(d, Tx(0, TxKind.OUT, 20_000, "Lidl", giro, day, categoryId = "other")).first
        d = Ops.addTx(d, Tx(0, TxKind.IN, 10_000, "Oma", giro, day, categoryId = "family")).first
        d = Ops.deleteCategory(d, "family")
        val st = Ledger(d, day).monthStats(dec)
        assertEquals(20_000L, st.spentCents)
    }

    // Re-check LOG-6: paused recurring missing from Budget in the month the pause ends.
    @Test fun pausedRecurringShowsInMonthPauseEnds() {
        var d = setUp()
        val giro = d.accounts[0].id
        d = Ops.addRecurring(d, Recurring("", "Gym", 3_000, 1, RepeatUnit.MONTH, LocalDate.of(2026, 12, 20), giro, 0))
        d = Ops.pauseRecurring(d, d.recurring[0].id, 1, day) // next: 20 Jan
        val jan = Ledger(d, day).recurringOut(YearMonth.of(2027, 1))
        assertEquals(1, jan.size)
    }
}
```

## A03Scratch3Test.kt

```kotlin
package app.simplewallet.core

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

/** A03 round 3, batch 3: quick re-runs of round-2 budget findings against today's code. Failing = still open. */
class A03Scratch3Test {
    private val day = LocalDate.of(2026, 12, 10)
    private val dec = YearMonth.of(2026, 12)

    private fun setUp(): WalletData = Ops.finishSetup(
        WalletData.fresh(day),
        listOf(
            Ops.SetupAccount("Giro", AccountKind.BANK, SavingsMode.PART, 300_000),
            Ops.SetupAccount("Tagesgeld", AccountKind.BANK, SavingsMode.WHOLE, 820_000)
        ),
        LimitMode.SPEND, 100_000
    )

    // LOG-12: total spent vs category bars.
    @Test fun spentTotalMatchesCategoryBars() {
        var d = setUp()
        val giro = d.accounts[0].id
        d = Ops.addTx(d, Tx(0, TxKind.OUT, 30_000, "Lidl", giro, day, categoryId = "groc")).first
        d = Ops.addTx(d, Tx(0, TxKind.IN, 8_000, "Refund restaurant (Nov)", giro, day, categoryId = "eat")).first
        val st = Ledger(d, day).monthStats(dec)
        assertEquals(st.spentCents, st.byCategory.sumOf { it.spentCents })
    }

    // LOG-8: "count recurring in limit" counts a savings plan from a locked account and friends' shares.
    @Test fun countRecurringInLimitUsesYourPartOnly() {
        var d = setUp()
        val giro = d.accounts[0].id
        val tg = d.accounts[1].id
        d = d.copy(settings = d.settings.copy(limitCountsRecurring = true))
        d = Ops.addRecurring(d, Recurring("", "ETF plan", 20_000, 1, RepeatUnit.MONTH, day.plusDays(5), tg, 0))
        d = Ops.addRecurring(d, Recurring("", "Netflix", 1_800, 1, RepeatUnit.MONTH, day.plusDays(5), giro, 0, shares = listOf(Share("Lena", 1_200))))
        val st = Ledger(d, day).monthStats(dec)
        assertEquals(600L, st.countedCents)
    }

    // LOG-15: expected money with a date is missing from Budget's money still coming.
    @Test fun datedExpectedMoneyShowsAsComing() {
        var d = setUp()
        val giro = d.accounts[0].id
        d = Ops.addOwed(d, "Tax refund", 40_000, giro, "", day, expected = day.plusDays(10))
        assertEquals(1, Ledger(d, day).moneyInItems(dec).count { !it.done })
    }
}
```

## A03JsonRoundTripTest.kt

```kotlin
package app.simplewallet.core

import org.junit.Assert.assertTrue
import org.junit.Test
import java.lang.reflect.Modifier
import java.time.LocalDate

/**
 * A03: every field of every stored model class gets a non-default value, then write -> read. Any field that comes
 * back different is listed (reflection, so new fields are covered without editing the test).
 */
class A03JsonRoundTripTest {
    private val day = LocalDate.of(2026, 12, 10)

    private val ints = mapOf("remindDays" to 3, "budgetWarnAt" to 80, "rateOldMonths" to 3, "safetyEvery" to 30, "safetyKeep" to 3,
        "safetyScope" to 1, "backupRemind" to 7, "every" to 2, "payDay" to 15)
    private val strings = mapOf("currency" to null, "lastForeign" to "USD", "plusFixed" to "USD", "lastPicked" to "USD", "showIn" to "USD",
        "calcFrom" to "USD", "calcTo" to "GBP", "tripCurrency" to "USD", "dateStyle" to "mdy", "lastBackupAt" to "2026-12-01T10:00",
        "ratesDate" to "2026-12-01", "ratesFetched" to "2026-12-01T10:00", "lastSaveTo" to "a2", "defaultAccountId" to null,
        "paidMonth" to "2026-11", "keptMonth" to "2026-12", "protectedMonth" to "2026-12", "payFrom" to "a2", "payIncome" to "r9",
        "saveTo" to "a2", "accent" to "rose", "refundCat" to "groc", "categoryId" to "groc", "toAccountId" to "a2", "sourceId" to "x9",
        "payFromId" to "a2", "accountId" to null, "id" to null, "icon" to "bag", "format" to "QR_CODE", "number" to null)

    @Suppress("UNCHECKED_CAST")
    private fun <T : Any> mutate(o: T, skip: Set<String> = emptySet()): T {
        for (f in o.javaClass.declaredFields) {
            if (Modifier.isStatic(f.modifiers) || f.isSynthetic || f.name in skip) continue
            f.isAccessible = true
            val cur = f.get(o)
            val n = f.name
            val v: Any? = when {
                f.type == java.lang.Boolean.TYPE -> !(cur as Boolean)
                f.type == Integer.TYPE -> ints[n] ?: ((cur as Int) + 1)
                f.type == java.lang.Long.TYPE -> (cur as Long) + 12_345
                f.type == java.lang.Double.TYPE -> 1.5
                f.type == java.lang.Float.TYPE -> if (n == "accentHue") 200f else 0.25f
                f.type == String::class.java -> if (n in strings) strings[n] ?: cur else "x-$n"
                f.type == LocalDate::class.java -> LocalDate.of(2026, 11, 3)
                f.type.isEnum -> f.type.enumConstants.last { it != cur }
                n == "rates" -> mapOf("USD" to 1.1, "GBP" to 0.86)
                n == "ratesTyped" -> mapOf("USD" to "2026-12-01T10:00")
                n == "currencies" || n == "pinnedRates" || n == "quickCurrencies" -> setOf("USD", "GBP")
                n == "payApps" -> listOf("com.x.pay")
                n == "views" -> ViewPrefs(remember = true)
                n == "cashSpend" || n == "cashSaved" -> mapOf(1000 to 2)
                n == "stocks" -> listOf(Stock("s7", "MSFT", 2.0, 40_000, "MSFT", "NAS", "2026-12-01T08:00", true))
                n == "shares" -> listOf(Share("Lena", 1_000))
                n == "fx" -> Fx("USD", 1_100, 1.1, 5)
                n == "toFx" -> Fx("GBP", 860, 0.86)
                else -> { println("A03 untouched ${o.javaClass.simpleName}.$n (${f.type.simpleName})"); cur }
            }
            f.set(o, v)
        }
        return o
    }

    private fun diff(name: String, a: Any, b: Any): List<String> = a.javaClass.declaredFields.filter { !Modifier.isStatic(it.modifiers) && !it.isSynthetic }.mapNotNull { f ->
        f.isAccessible = true
        if (f.get(a) != f.get(b)) "$name.${f.name}: wrote ${f.get(a)} read ${f.get(b)}" else null
    }

    @Test fun everyFieldSurvivesWriteRead() {
        val base = Ops.finishSetup(WalletData.fresh(day), listOf(
            Ops.SetupAccount("Giro", AccountKind.BANK, SavingsMode.PART, 100_000),
            Ops.SetupAccount("USD", AccountKind.BANK, SavingsMode.PART, 100_000)), LimitMode.SPEND, 100_000)
        val acct = mutate(base.accounts[0].copy(), setOf("savings", "kind", "locked"))
        val tx = mutate(Tx(5, TxKind.OUT, 100, "t", "a1", day), setOf("kind"))
        val rec = mutate(Recurring("r9", "Rent", 100, 1, RepeatUnit.MONTH, day, "a1", 0), setOf("unit"))
        val pl = mutate(Planned("p8", "TV", 100, null, "a1"))
        val ow = mutate(Owed("o7", "Lena", 100, "a1", false, since = day))
        val goal = mutate(Goal("g6", "Laptop", 100))
        val cat = mutate(Category("c5", "Pets", 0xFF00FF00, "paw"))
        val card = mutate(LoyaltyCard("k4", "Lidl", "4006381333931"))
        val st = mutate(base.settings.copy(), setOf("lookStyle"))
        val d = base.copy(accounts = listOf(acct, base.accounts[1]), txs = listOf(tx), recurring = listOf(rec), planned = listOf(pl), owed = listOf(ow),
            goals = listOf(goal), categories = base.categories + cat, cards = listOf(card), settings = st)
        val r = WalletJson.read(WalletJson.write(d), day)
        val problems = diff("Account", acct, r.accounts[0]) + diff("Tx", tx, r.txs[0]) + diff("Recurring", rec, r.recurring[0]) +
            diff("Planned", pl, r.planned[0]) + diff("Owed", ow, r.owed[0]) + diff("Goal", goal, r.goals[0]) +
            diff("Category", cat, r.categories.first { it.id == "c5" }) + diff("LoyaltyCard", card, r.cards[0]) + diff("Settings", st, r.settings)
        problems.forEach { println("A03 ROUNDTRIP $it") }
        // By design: savingsGoalCents is migrated into an Every month goal on read; lastKind only keeps OUT/IN/MOVE/LEND;
        // lookStyle is re-derived from the look settings (Custom once they differ from a preset).
        val unexpected = problems.filter { p -> listOf("Settings.savingsGoalCents", "Settings.lastKind", "Settings.lookStyle").none { p.startsWith(it) } }
        assertTrue(unexpected.joinToString("\n"), unexpected.isEmpty())
    }
}
```

