# A01: Architecture + Integration review (round 3)

Agent A01. Roles: Principal Software Architect (A01) and Integration & Systems Engineer (A09). Prefix `ARC`.
Baseline: `9f591de` (app/core tree of branch `claude/project-thread-wwnwp5`). Read-only, from source. Core behaviour checked with JVM scenario tests in `/tmp/A01-run`. The Android app was not built or run (SDK blocked); anything about app runtime below is **from source**.

## 1. What I inspected

- **Core:** `Saving.kt`, `Goals.kt`, `Ledger.kt` (all of it), `Ops.kt` (add/delete/correct/aside, recurring, cards, currency switch, archive/delete, wrap-up), `Backup.kt`, `Json.kt` (write, readReport, migrations), `AskFirst.kt`, `Upcoming.kt`, `Calendar.kt`, `HomeWidget.kt`, `BudgetAlerts.kt`, `Cash.kt`, `Model.kt` (money fields, defaults).
- **App:** `WalletViewModel.kt` (load, recovery, save/coalescing, update/undo, protectGoals, refreshDay, safety copies, import), `MainActivity.kt`, `Reminders.kt`, `QuickAdd.kt`, `Widget.kt`, `QuickTile.kt`, `BudgetAlerts.kt` (app), `AndroidManifest.xml`, `res/xml` (shortcuts, backup rules), `ui/App.kt` (the Ui state holder and page switch), `ui/SetAside.kt`, the Set aside, Release and Spend dialogs in `ui/GoalsUi.kt`, the Home Coming up card in `ui/HomeScreen.kt`, and the `save()` and foreign-amount parts of `ui/EntrySheet.kt`.
- **History:** I diffed PR 59 (`git show d9e25d1^` vs `d9e25d1`) for `Ledger.effect`, `Goals.kt`, `Ops.setBalance` and the old account sheet, because several of the findings come from what PR 59 changed in meaning, not in code shape.
- **Round 2 findings re-checked in my scope:** INT-1, INT-4, INT-5, INT-6, INT-11, INT-12, PROD-1, ARCH-1/2/3/4/6 (results in §4).

## 2. Architecture as it stands (short)

```
Android entry points ──► MainActivity ──► WalletViewModel (state + file IO + recovery + HTTP + backups + goal texts)
  widget / tile / shortcuts ─► QuickAdd.pending (global Compose state) ─► App.kt Ui ─► EntrySheet …
  notifications (Mark paid) ─► MainActivity.pendingPay ─► vm.update
  ReminderReceiver / Widget / QuickTile / StockPrices ─► read wallet.json themselves (4 readers) ─► core Ledger
UI (19 files, 124 vm.update sites) ──► core Ops / Goals / Saving / Cash (pure) ──► WalletData
                                     └► core Ledger (read model, 1 cached per data+day in VM, 14 ad-hoc constructions in app)
Persistence: one JSON file, version 1 forever, migrations = flags + "run on every load" (Saving.migrate, Goals.migrateMonthly)
```

Strengths worth keeping: the core is pure Kotlin and well covered (219 tests at baseline, 228 with mine, all green). There is a single writer for `wallet.json` (only the VM writes; the background code only reads). Saving is coalesced and atomic (tmp, fsync, rename, `.bak`), the recovery path never writes over a file it could not read, and Undo is a whole-data snapshot, so it is correct by construction. PR 59 fixed several round-2 integration defects: INT-1 is fixed, INT-11 mostly fixed, and the forward half of PROD-1 is fixed.

What keeps producing bugs is not one module. It is the same five structural gaps showing up at the seams. The findings below are grouped under them (see §5).

## 3. Findings (details and full fields in `A01_ARCHITECTURE.json`)

| ID | Sev | Conf | Type | One line |
|---|---|---|---|---|
| ARC-02 | HIGH | HIGH | DEFECT | PR 59 changed what stored GOAL entries mean, with no format version and no data repair: balance corrections made under the old model now count goal money twice (old stripped backups lose it) |
| ARC-01 | MEDIUM | HIGH | DEFECT | Switching the main currency leaves goal payday amounts, Every-month goals with a keep-in account, and shared-payment parts in the old currency |
| ARC-03 | MEDIUM | HIGH | DEFECT | Keep-at-least: setting money aside today rewrites the limit and "over" state of closed months |
| ARC-04 | MEDIUM | HIGH | DEFECT | Linked entries rely on ad-hoc `sourceId` conventions. Deleting an income keeps its payday fill (INT-6 still open). Deleting a shared bill keeps the "owes you" parts |
| ARC-05 | MEDIUM | HIGH | DEFECT | The widget, tile, reminders and budget warnings read the file without the app's day processing, so they show different numbers from the app |
| ARC-06 | MEDIUM | HIGH | DEFECT | The account migration silently unlocks cash accounts the user had locked. Depot locks can no longer be changed |
| ARC-08 | MEDIUM | HIGH | DESIGN_ISSUE | "What is coming" still has several definitions. Home's card ignores the new `Ledger.upcoming`, so "See all N" doesn't match the page |
| ARC-09 | MEDIUM | HIGH | DESIGN_ISSUE | There is no application layer: Android entry points depend on `ui.*` and on globals, and the VM is the only place that can open and change the wallet |
| ARC-12 | MEDIUM | HIGH | DESIGN_ISSUE | Money rules are split between core and UI (Set aside cap, free/aside figures, foreign-amount maths), and core reads the wall clock |
| ARC-07 | LOW | HIGH | DEFECT | The cash rule "balance = counted bills" is enforced only in `Goals.sources`. Keep-in-cash and savings-account goals on cash break it |
| ARC-10 | LOW | HIGH | DEFECT | Ask-first payments still get the reminder text "booked on its day" |
| ARC-11 | LOW | HIGH | RISK | State kept outside `wallet.json` still goes out of step on restore and transfer (INT-12 still open), and PR 59 added more of it |

ARC-02 needs one caveat. The mechanism is proven, both in the code and by a test. Whether the owner's real data contains such corrections is unknown. It does if any account holding goal money was corrected to the bank figure between PR 57 and PR 59, which round-2 PROD-1 described as the natural thing to do.

### Integration seams the brief asked about, and what I found

| Seam | Result |
|---|---|
| Saving model × backups | Fixed for new files: `Backup.withoutHistory` keeps each goal's share in each account as one GOAL entry. My test `backupWithoutHistoryKeepsGoalMoney` passes: total, held and free all match. Older stripped backups, and the double counting of earlier corrections, are **ARC-02** |
| Saving model × currency switch | **ARC-01**. Also, after a switch, goal money sits in accounts that are now "kept in" the old currency. `Goals.sources` then excludes them, so more money can't be set aside from them (by design of `sources`, but not explained) |
| Saving model × cash pockets | **ARC-07**. Cash itself can't be a source, which is correct |
| Saving model × credit cards | No defect found. Cards are excluded as sources. `free()` ignores card debt, but `spendable` subtracts all card debt once. Note: a card paid from a Savings account still reduces spendable (unchanged from before) |
| Saving model × travel mode | Consistent. `travelSpendable` subtracts `goalIn` for every account, including Savings accounts |
| Saving model × Budget / keep-at-least | **ARC-03**. Today's figures are consistent; history is not |
| Widget / QuickAdd / tile | **ARC-05**, **ARC-09**. Intents are routed correctly. Quick actions wait for unlock and aren't run during recovery. Mark paid uses a different mechanism and is not blocked during recovery |
| Reminders × ask-first | **ARC-10**. Also: a waiting ask-first item gets no reminder after its day (Home asks instead). That is acceptable, but nothing reminds you if the app stays closed |
| Undo × linked entries | Undo is a whole-data snapshot, so it is safe. Delete is not (**ARC-04**). Observation, no finding: `refreshDay()` calls `set()` without cancelling an open Undo. Undo within 5 s of coming back to the app therefore also rolls back that day's automatic bookings. They are booked again on the next resume, so it heals itself |
| Core ↔ UI contract | **ARC-12**, **ARC-08** |
| Persistence contract and migrations | **ARC-02**, **ARC-06**. The ask-first default (`ask = optBoolean("ask", income)` turns ask-first on for every existing recurring income) is an intentional migration, not a finding. It does mean old incomes no longer trigger payday filling until they are confirmed |

## 4. Round-2 findings re-checked

| Old ID | Status today | Evidence |
|---|---|---|
| INT-1 (stripped backups drop goal money) | **Fixed** for files written now | `Backup.kt:24-31` keeps GOAL slices; test `backupWithoutHistoryKeepsGoalMoney` passes. Older stripped files: ARC-02 |
| PROD-1 / RT-1 (Correct balance double-counts goal money) | **Fixed for new corrections** (GOAL has no balance effect; `balanceGap` compares with the full balance). **Corrections already made are not repaired:** ARC-02 | test `oldBalanceCorrectionDoubleCountsGoalMoneyAfterUpgrade` |
| INT-6 (payday fill not linked to income) | **Still open:** ARC-04 | test `deletingIncomeKeepsPaydayFillAndReentryFillsTwice` |
| INT-11 (archive while goal holds its money) | **Mostly fixed.** Goal money stays in the account, so the balance is > 0 and `canArchive` refuses. Remaining edge: an account spent down to 0 while its goals still claim money can be archived, with goal shares left on it (harmless to totals, since the balance is 0) | `Ops.kt:580-584`, `Ledger.kt:24` |
| INT-4 (five "coming" definitions) | **Partly addressed.** `Upcoming.kt` is new, but Home, Calendar, Budget, keep mode and reminders still use their own: ARC-08 | `HomeScreen.kt:411-520` |
| INT-5 (success toast when core refused) | **Code unchanged** (`WalletViewModel.kt:508`). The goal dialogs now cap before calling, so the message mostly matches; still possible for other no-op updates. Flag to A03 | — |
| INT-12 (side state) | **Still open, and grew:** ARC-11 | — |
| ARCH-1 (money logic in the UI) | **Still open:** ARC-12 | `EntrySheet.kt:160-185, 994-998`, `SetAside.kt:68-70` |
| ARCH-2 / ARCH-3 (VM god object, globals) | **Still open, and grew** (recovery, coalesced saving, QuickAdd hook, background threads setting globals): ARC-09 | — |
| ARCH-4 (schema versioning) | **Still open, and now caused a real defect:** ARC-02 | `Json.kt:9` |
| ARCH-6 (navigation flags, not saveable) | Still about 27 `mutableStateOf` fields in `Ui`, kept in `remember`. Rotation no longer recreates the Activity (the manifest declares `configChanges`), so only process death loses them. The new entry draft (`EntryDraft`) covers the important case. Not re-raised | `App.kt:90-158`, `AndroidManifest.xml:39` |

## 5. Structural causes (cluster proposals for synthesis)

- **RC-A: The data contract is defined only by code.** No version, migrations run on every load, and a change of meaning counts as "no migration needed". Findings: ARC-02, ARC-06, ARC-11. Fundamental fix: a versioned file with one-time, recorded migrations that can ask the user something, plus a list of wallet-scoped side state.
- **RC-B: No registry of money fields or their currency.** Every operation that walks "all amounts" (currency switch, backup stripping, conversion) enumerates fields by hand. Finding: ARC-01. Fix: one declaration of which fields are main-currency money, and a test that checks every field changes under a currency switch.
- **RC-C: Derived records have no explicit cause link.** `sourceId` carries six different link kinds without a type, so delete and edit can only follow the ones they know. Findings: ARC-04 (INT-6). Fix: a typed cause link, plus delete/edit that follows it.
- **RC-D: The read model mixes "now" and "history", and each view walks its own schedule.** Findings: ARC-03, ARC-05, ARC-08, and the clock part of ARC-12. Fix: date-parameterised read functions (goal money and saved part as of a date), one occurrences generator, and one pure `Day.open(d, today)` used by every reader.
- **RC-E: No application/service layer.** Android surfaces and the UI call core directly through the VM. Invariants live in callers, and texts and formatting rely on globals. Findings: ARC-09, ARC-12, ARC-07, ARC-05. Fix: `WalletRepository` plus `WalletService`, self-guarding core operations, and a formatter object instead of globals.

If the owner fixes only three things first: ARC-02 (a balance check after upgrade, then the version bump), ARC-01 (an S-sized patch) and ARC-03 (an S-sized patch). Then do `Day.open` from ARC-05, which is also the first step of ARC-09.

## 6. Tests run

- Copied the repo to `/tmp/A01-run`, stripped the Android plugins and ran `:core:test` with the round-3 init script.
- Full suite: **228 tests, 0 failures, 0 errors** (219 baseline plus my 9).
- `A01IntegrationTest`: 9 out of 9 pass. Each test asserts **today's (defective) behaviour**, so a pass means the defect was reproduced. The exception is `backupWithoutHistoryKeepsGoalMoney`, which is a positive check that INT-1 is fixed.

| Test | Shows |
|---|---|
| currencySwitchLeavesPaydayAmountMonthlyTargetAndSharesUnconverted | ARC-01 |
| oldBalanceCorrectionDoubleCountsGoalMoneyAfterUpgrade | ARC-02 |
| settingAsideTodayRewritesClosedKeepModeMonth | ARC-03 |
| deletingIncomeKeepsPaydayFillAndReentryFillsTwice | ARC-04 (INT-6) |
| deletingSharedBillLeavesOwedShares | ARC-04 |
| widgetFromFileDiffersFromAppUntilAppIsOpened | ARC-05 (core level: `HomeWidget.info` on the unprocessed vs processed file) |
| lockedCashIsUnlockedOnLoadAndSpendableJumps | ARC-06 |
| monthlyKeepIntoCashBreaksTheCountInvariant | ARC-07 |
| backupWithoutHistoryKeepsGoalMoney | INT-1 fixed |

How to re-run: put the source from Appendix A into `core/src/test/kotlin/app/simplewallet/core/A01IntegrationTest.kt` in a fresh copy, then run the AGENT_COMMON command with `--tests 'app.simplewallet.core.A01IntegrationTest'`.

## 7. Not verified / limits

- **The app layer is from source only.** ARC-05 (what the widget actually draws), ARC-09 (intent handling on lock and recovery) and ARC-10 (notification text) were not seen on a device. The core parts of ARC-05 are tested.
- **ARC-02:** I can't tell whether the owner's real `wallet.json` contains old-model corrections. I didn't read any user data, and none is in the repo.
- **Not checked deeply here, flagged instead:**
  - Ask-first UI flow (`AskFirstUi.kt`): to A03.
  - Concurrency and process-death timing of the coalesced save: to A06.
  - Correct balance "what was the difference" in UI wording: to A04.
- **Not covered by me:** updater, app lock, signing, performance.

## 8. Flags for other specialists

- **A03:** Check INT-5 again: `update()` still shows the success message on no-op changes (`WalletViewModel.kt:508`). Check that `Ops.receive` with a save-to-own-account part, when goals already claim the money, books a SAVE that `savedParts` silently clamps (`Ledger.kt:147`), so the entry text overstates what was set aside. Check that `Goals.spend` with a legacy pot can book the purchase from a cash account (`Goals.kt:324`).
- **A06:** Mark paid (`MainActivity.payNow`) runs `vm.update` even while the recovery screen is up (it changes in-memory partial data). `Widget.readWallet` and `PaymentReminders.check` write `Money.currency`/`Tr.lang` from worker threads.
- **A04/A05:** After a currency switch, goal money sits in accounts now "kept in" the old currency, which can no longer feed goals, and nothing explains why. A depot's "counts for spending" can no longer be changed (ARC-06).
- **A02:** `QuickAdd` imports `ui.Ui`/`Entry`/`Tab`. There are 4 separate `wallet.json` readers. `Ledger(d)` without a date is used in core and app (14 constructions in the app).

## Appendix A: scratch test source (`A01IntegrationTest.kt`)

```kotlin
package app.simplewallet.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

/**
 * A01 (architecture + integration) scenario tests, round 3. Each test PASSES when the integration defect it
 * describes is PRESENT (it asserts today's behaviour), so a green run = defect reproduced.
 */
class A01IntegrationTest {
    private val day = LocalDate.of(2026, 12, 8)

    private fun setUp(mode: LimitMode = LimitMode.SPEND, amount: Cents = 100_000): WalletData = Ops.finishSetup(
        WalletData.fresh(day),
        listOf(
            Ops.SetupAccount("Giro", AccountKind.BANK, SavingsMode.PART, 300_000),
            Ops.SetupAccount("Tagesgeld", AccountKind.BANK, SavingsMode.WHOLE, 500_000)
        ),
        mode, amount
    )

    private fun roundTrip(d: WalletData, today: LocalDate = day) = WalletJson.read(WalletJson.write(d), today)

    // ARC-01: currency switch leaves goal / share amounts in the old currency.
    @Test fun currencySwitchLeavesPaydayAmountMonthlyTargetAndSharesUnconverted() {
        var d = setUp()
        val giro = d.accounts[0].id
        val tg = d.accounts[1].id
        d = d.copy(settings = d.settings.copy(rates = mapOf("HUF" to 400.0)))
        // Buy goal with payday filling 100 €, Every month goal kept in Tagesgeld (accountId set), shared bill.
        d = Goals.add(d, "Laptop", 100_000, null, null, 0)
        val laptop = d.goals.last().id
        d = Goals.setPayday(d, laptop, 10_000, null, giro)
        d = Goals.add(d, "Save every month", 20_000, null, tg, 0, monthly = true)
        val monthly = d.goals.last().id
        d = Ops.addRecurring(d, Recurring("", "Spotify", 1_799, 1, RepeatUnit.MONTH, day.plusDays(5), giro, 0, shares = listOf(Share("Max", 600))))
        val sw = Ops.switchMainCurrency(d, "HUF")
        val l = Ledger(sw, day)
        // Buy goal target IS converted (100 000 cents € -> 40 000 000 cents Ft) ...
        assertEquals(40_000_000L, sw.goals.first { it.id == laptop }.targetCents)
        // ... but its payday amount is not: 100 € became 100 Ft.
        assertEquals(10_000L, sw.goals.first { it.id == laptop }.payCents)
        // Every month goal with a keep-in account: target stays 200 € -> read as 200 Ft, although held() is in main (Ft).
        val mg = sw.goals.first { it.id == monthly }
        assertEquals(20_000L, mg.targetCents)
        assertTrue(Goals.holdsMoney(mg))
        // Shared payment: the bill itself is converted when booked (currency = EUR now), Max's share is not.
        val r = sw.recurring.first()
        assertEquals("EUR", r.currency)
        assertEquals(1_799L * 400, l.mainAmount(r))
        assertEquals(600L, r.shares.first().amountCents)
        // So "you pay" = whole bill minus 6 Ft instead of minus 6 €.
        assertEquals(1_799L * 400 - 600, l.yourPart(r))
    }

    // ARC-02: corrections booked under the old (outflow) goal model are counted twice after the PR 59 re-reading.
    @Test fun oldBalanceCorrectionDoubleCountsGoalMoneyAfterUpgrade() {
        var d = setUp()
        val giro = d.accounts[0].id
        d = Goals.add(d, "Laptop", 100_000, null, null, 0)
        val laptop = d.goals.last().id
        // Old version: Put in 50 000 took it OUT of Giro (app showed 250 000, the bank still 300 000) ...
        d = Ops.addTx(d, Tx(0, TxKind.GOAL, 50_000, "Laptop", giro, day.minusDays(10), sourceId = laptop)).first
        // ... so the user corrected Giro to the bank's 300 000: the old setBalance booked ADJ +50 000.
        d = Ops.addTx(d, Tx(0, TxKind.ADJ, 50_000, "Balance corrected", giro, day.minusDays(9))).first
        val now = roundTrip(d)
        val l = Ledger(now, day)
        // Bank: 300 000. App after upgrade: 350 000, and 50 000 more "free" than really exists.
        assertEquals(350_000L, l.balance(giro))
        assertEquals(50_000L, l.goalIn(giro))
        assertEquals(300_000L, l.free(giro))
        // Nothing in the data marks the file as written under the old meaning (version is always 1).
        assertTrue(WalletJson.write(now).contains("\"version\":1"))
    }

    // ARC-03: keep-at-least: setting money aside today changes the limit (and "over") of a CLOSED month.
    @Test fun settingAsideTodayRewritesClosedKeepModeMonth() {
        var d = setUp(LimitMode.KEEP, 200_000)
        val giro = d.accounts[0].id
        d = Ops.addTx(d, Tx(0, TxKind.OUT, 20_000, "Shop", giro, LocalDate.of(2026, 10, 10), categoryId = "other")).first
        val oct = YearMonth.of(2026, 10)
        val before = Ledger(d, day).monthStats(oct)
        assertTrue(!before.over)
        // December: set 90 000 aside for a goal (money stays in Giro; nothing about October changed).
        d = Goals.add(d, "Holiday", 200_000, null, null, 0)
        d = Goals.putIn(d, d.goals.last().id, 90_000, giro, day)
        val after = Ledger(d, day).monthStats(oct)
        assertEquals(90_000L, before.limitCents - after.limitCents)
        // Old model dated it: GOAL entries only lowered balances from their day on. Now October is "over".
        assertTrue(after.over)
    }

    // ARC-04a (re-check INT-6): deleting income keeps its payday fill; typing it again fills again.
    @Test fun deletingIncomeKeepsPaydayFillAndReentryFillsTwice() {
        var d = setUp()
        val giro = d.accounts[0].id
        d = Goals.add(d, "Laptop", 100_000, null, null, 0)
        val g = d.goals.last().id
        d = Goals.setPayday(d, g, 10_000, null, null)
        fun income(x: WalletData) = Ops.receive(x, Tx(0, TxKind.IN, 250_000, "Salary", giro, day, categoryId = MoneyIn.SALARY), 0, null)
        d = Goals.automatic(income(d), day).first
        assertEquals(10_000L, Goals.held(Ledger(d, day), d.goals.first { it.id == g }))
        val inId = d.txs.first { it.kind == TxKind.IN }.id
        d = Goals.automatic(Ops.deleteTx(d, inId), day).first
        // Income gone, goal money stays (set aside from money that never arrived).
        assertEquals(10_000L, Goals.held(Ledger(d, day), d.goals.first { it.id == g }))
        d = Goals.automatic(income(d), day).first
        assertEquals(20_000L, Goals.held(Ledger(d, day), d.goals.first { it.id == g }))
    }

    // ARC-04b: deleting a booked shared bill leaves the "Max owes you" entries it created.
    @Test fun deletingSharedBillLeavesOwedShares() {
        var d = setUp()
        val giro = d.accounts[0].id
        d = Ops.addRecurring(d, Recurring("", "Spotify", 1_799, 1, RepeatUnit.MONTH, day, giro, 0, shares = listOf(Share("Max", 600))))
        d = Ops.processRecurring(d, day)
        val bill = d.txs.first { it.kind == TxKind.BILL }
        assertEquals(1, d.owed.count { !it.done })
        d = Ops.deleteTx(d, bill.id)
        assertEquals(0, d.txs.count { it.kind == TxKind.BILL })
        // The bill is gone but Max still "owes" 6 €: nothing links the owed entry to the bill.
        assertEquals(1, d.owed.count { !it.done && it.name == "Max" })
        assertEquals(600L, Ledger(d, day).openOwedCents)
    }

    // ARC-05: background readers (widget, tile, reminders) read the file without the app's day processing.
    @Test fun widgetFromFileDiffersFromAppUntilAppIsOpened() {
        var d = setUp()
        val giro = d.accounts[0].id
        d = d.copy(settings = d.settings.copy(limitCountsRecurring = true))
        d = Ops.addRecurring(d, Recurring("", "Rent", 80_000, 1, RepeatUnit.MONTH, LocalDate.of(2026, 12, 3), giro, 0, ask = false))
        // Saved before Dec 3 (app not opened since): the rent is due but not booked in the file.
        val file = roundTrip(d)
        val widget = HomeWidget.info(Ledger(file, day), day)
        val app = HomeWidget.info(Ledger(Ops.processRecurring(file, day), day), day)
        // Widget says 1 000 € left; the app (after refreshDay books the rent) says 200 € left.
        assertEquals(100_000L, widget.leftCents)
        assertEquals(20_000L, app.leftCents)
        assertNotEquals(widget.leftCents, app.leftCents)
    }

    // ARC-06: Saving.migrate: a locked cash account (old "Counts for spending" off) is silently unlocked.
    @Test fun lockedCashIsUnlockedOnLoadAndSpendableJumps() {
        var d = setUp()
        val (id, d1) = d.nextId to d.copy(nextId = d.nextId + 1)
        d = d1.copy(accounts = d1.accounts + Account("a$id", "Emergency cash", AccountKind.CASH, SavingsMode.NONE, openingCents = 50_000, locked = true))
        val before = Ledger(d, day).spendable
        val after = Ledger(roundTrip(d), day).spendable
        assertEquals(false, roundTrip(d).accounts.first { it.id == "a$id" }.locked)
        assertEquals(50_000L, after - before)
    }

    // ARC-07: an Every month goal kept in a cash account moves money into cash without touching its bill count.
    @Test fun monthlyKeepIntoCashBreaksTheCountInvariant() {
        var d = setUp()
        val giro = d.accounts[0].id
        d = Ops.addAccount(d, "Cash", AccountKind.CASH, SavingsMode.PART)
        val cash = d.accounts.last().id
        d = Cash.saveCount(d, cash, mapOf(2000 to 2), emptyMap(), false, day)
        assertEquals(Cash.counted(d.accounts.last()), Ledger(d, day).nativeBalance(cash))
        d = Goals.add(d, "Monthly", 20_000, null, cash, 0, monthly = true)
        d = Goals.putIn(d, d.goals.last().id, 20_000, giro, day)
        d = Goals.keep(d, d.goals.last().id, day)
        val a = d.accounts.first { it.id == cash }
        // Balance 240 € but the stored count still says 40 € (Goals.sources excludes cash for exactly this reason).
        assertEquals(24_000L, Ledger(d, day).nativeBalance(cash))
        assertEquals(4_000L, Cash.counted(a))
    }

    // Positive check (INT-1 re-check): a backup without history keeps goal money now.
    @Test fun backupWithoutHistoryKeepsGoalMoney() {
        var d = setUp()
        val giro = d.accounts[0].id
        d = Goals.add(d, "Laptop", 100_000, null, null, 0)
        d = Goals.putIn(d, d.goals.last().id, 40_000, giro, day.minusDays(3))
        val b = roundTrip(Backup.withoutHistory(d, day))
        val l = Ledger(b, day)
        assertEquals(Ledger(d, day).total, l.total)
        assertEquals(40_000L, Goals.held(l, b.goals.last()))
        assertEquals(Ledger(d, day).free(giro), l.free(giro))
    }
}
```
