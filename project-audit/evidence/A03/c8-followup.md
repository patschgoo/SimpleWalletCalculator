# C8 — Round 3 follow-up and regression watchlist (A03, round 4, baseline 16f780a)

How each status was decided:
- **Test re-run (rung 3):** round 3's own test files were copied unchanged into a scratch copy (`/tmp/audit-run/A03/r3check`) and run against 16f780a. Output: `round3-tests-rerun.txt`. Round 3's A03 tests assert the correct behaviour, so a failure means the bug is still open. The SYN, A10, A13, A14 and A05 tests assert round 3's buggy behaviour, so a pass means nothing changed and a failure means the behaviour changed.
- **Static (rung 5):** read the current source, with file:line given. "fixed-unverified" means the fix is in the code but could not be run here (app layer).
- **New tests:** `AuditA03WatchlistTest` (this round) for the watchlist.

Statuses: fixed-and-verified / fixed-unverified / regressed / still open / no longer relevant.

## P1 items (7)

| Round 3 ID | Title (short) | Status | Evidence |
|---|---|---|---|
| LOGIC-005 | Same euros counted in two goals | **fixed-and-verified** | A10 `logic005_twoGoalsSameEuros` and SYN `sameEurosInTwoGoals` now fail (the behaviour changed: 820.000 instead of 1.120.000). R3 `goalsNeverShowMoreThanIsSetAside` passes. Goals.kt `accountSavings` (since #61). |
| PROD-103 | + Received from someone who owes you doesn't close the "owes you" item | **fixed (core verified; UI wiring unverified)** | `Ops.owedFor` and `Ops.receivePayback` (Ops.kt:170-193). Existing `PaybackTest` is green. EntrySheet.kt:1297-1299 calls them when `f.payback` is on. SYN `receivedDoesNotCloseOwed` still passes because it calls plain `receive` (expected). |
| PROD-104 | Nothing leaves the phone by itself | **fixed-unverified** | AutoBackupFolder.kt, "Back up by itself" (#61). App only, rung 5. Handed to A12. |
| PERF-1 | Mark paid of p<n> = open tap of p<n+1> | **fixed-unverified** | Reminders.kt:149/159: open and pay now have their own action and their own `data` URI (`noteUri("open"/"pay", tag)`), so `filterEquals` separates them even when request codes collide. SYN `perf1_requestCodesCollide` still passes, but it only checks the hash maths. |
| PERF-2 | Queued save lost when the screen closes | **fixed-unverified** | WalletViewModel.kt:613 `launch(io, start = CoroutineStart.ATOMIC)`. |
| RED-01 | Set aside cap ignores card debt | **fixed-and-verified** | A10 `cardDebtIsIgnoredBySetAsideCapAndFree` and SYN `setAsideCapIgnoresCardDebt` now fail (the behaviour changed). Ops.kt:317 and Goals.kt:72-76 include `nativeCardDebtOf`. |
| SYN-01 | No safety copy before an app update | **fixed-unverified** | WalletViewModel.kt:451 `_before-update-<ver>` copy, kept 90 days (line 481). Handed to A12. |

## P2 items (53)

| Round 3 ID | Title (short) | Status | Evidence |
|---|---|---|---|
| ARC-02 (+LOGIC-021) | Old-model balance corrections count goal money twice | **still open** (RISK, data from a narrow window only) | A10 `d1_oldCorrectionCountsGoalMoneyTwice` still passes. Health.kt can flag the symptom. A12 owns C2. |
| ARC-01 / CODE-02 / LOGIC-004 | Currency switch breaks goals and leaves amounts unconverted | **still open** | R3 `switchMainCurrencyConvertsEveryMonthGoalAndPayday` fails (target 10.000, expected 20.000). R3 `afterMainCurrencySwitchGoalsCanStillBeFilled` fails (sources = []). SYN `currencySwitch_goalsCannotBeFilledAndPaydayNotConverted` still passes. New this round: favourite fixed prices are not converted either (LOGIC-120). |
| ARC-03 / LOGIC-001 | Keep-at-least: Set aside today rewrites past months' limits | **still open** | R3 `settingAsideTodayDoesNotRewriteLastMonthsKeepLimit` fails: Nov limit 2.200 → 700 €. |
| ARC-04 / LOGIC-007 / LOGIC-013 | Deleting or correcting income keeps payday goal money; deleting a shared bill keeps the "owes you" parts | **still open** | R3 `editingPaydayIncomeDownKeepsFreeNonNegative` fails (free −300 €). R3 `deletingSharedBillRemovesShares` fails (1 open owed). |
| ARC-05 / CODE-08 | Widgets, tile and warnings read wallet.json without day processing | **still open** | Widget.kt:71-80 `readWallet` parses only. Widget.kt:102 and MoreWidgets.kt:150 build `Ledger(d, today)` without `processRecurring/processCards`. There are now 18 widgets on this path. |
| ARC-06 / LOGIC-002 | Load-time migration unlocks locked cash | **still open** | R3 `migrationKeepsALockedCashAccountOutOfSpendable` fails (+200 €). SYN `lockedCashUnlockedOnLoad` still passes. |
| ARC-08 | Several "what is coming" definitions; Home card ≠ page | **partly fixed** | Home card and Coming up page now share `Ledger.upcoming` (#61). Other walkers are still separate (Ledger.comingIn, stillDueThisMonth, MoneyCalendar.items, WidgetData.charges). This round they disagree again with month start on payday (LOGIC-106) and in the week view vs widget (LOGIC-121). |
| ARC-09 | No application layer; globals set from background | **still open** (structural) | Widget.kt:76-77 still sets `Money.currency` / `Tr.lang` from widget threads. A01's area. |
| ARC-12 / CODE-09 | Money rules split between core and UI | **still open** | Split amounts, refund caps (EntrySheet.kt:182 `refundLeft`) and the borrow flow live in UI code. New money UI logic was added the same way. |
| CODE-03 / LOGIC-016 | Paused payment missing from Budget in the month the pause ends | **still open** | R3 `pausedRecurringShowsInMonthPauseEnds` fails (0 instead of 1). |
| CODE-04 / UX-012 / PROD-111 | Help and toasts name rows that no longer exist | **fixed-unverified** | #61 "true Help texts". A04 re-checks the text (C1). |
| CODE-05 | Quick actions re-run when the activity is re-created | **still open** | MainActivity.kt:42 `handle(intent)` runs on every onCreate. There is no `savedInstanceState` or LAUNCHED_FROM_HISTORY check. |
| CODE-06 | Daily automation failures swallowed | **still open** | WalletViewModel.kt `refreshDay`: `try { … } catch (e: Exception) { data }`. `protectGoals` (line 660) still returns `d to null` on an exception. |
| LOGIC-003 | No budget warning far below the keep amount | **still open** | R3 `budgetWarningFiresWhenFarBelowKeepAmount` fails (limit 0, no alert). A10 `logic003…` still passes. |
| LOGIC-006 | Payday filling discarded when no message | **still open** | R3 `paydayRetryDoesNotDependOnOtherGoals` fails (0 instead of 20.000). WalletViewModel.kt:661 `if (msgs.isEmpty()) return d to null`. |
| LOGIC-011 | Budget "Saved" ignores goal set-asides | **still open** | R3 `budgetSavedCountsMoneySetAsideForGoals` fails (0 instead of 400 €). |
| LOGIC-022 | Test gaps on the riskiest logic | **partly fixed** | Core tests went from 219 to 335. UI-layer money maths (split, refund cap, borrow wiring, bulk selection) still has no tests. All 13 round 4 A03 defects are in code with no test. |
| UX-002 | Account Release ignores goal money | **fixed-unverified** | #61: Release says how much is in goals and opens the goal sheet. A04. |
| UX-005 / PROD-106 | Two vocabularies for set-aside money | **not re-checked** (A04, C1 glossary) | — |
| UX-006 | Coming up lists planned and owed twice | **fixed-unverified** | #61: one list with All / To pay / To get pills (ComingUpScreen). A04. |
| UX-007 | Goal colours fail contrast in the light theme | **not re-checked** (A04) | — |
| UX-011 | Goal entries look tappable but do nothing | **fixed-unverified** | EntriesScreen.kt:77 and HomeScreen.kt:234 open `goalEntry` for GOAL rows. Goals.ofEntry/undo in core. |
| PROD-101 | Spend-up-to ignores Set aside; three "what's left" answers | **no longer relevant as a defect** | The owner decided D-23 ("Free after bills still due" line). Round 3 also judged it not a defect. |
| PROD-102 | No month-end forecast | **partly addressed** | `Ledger.freeAfterBills` (D-23) is a spendable-minus-due forecast for Spend-up-to mode only. |
| PERF-3 | Exported MainActivity accepts payPlanned from any app | **not re-checked** (A07) | — |
| PERF-9 | Release trust chain | **not re-checked** (A07) | — |
| RED-02 | Moving money out ignores goal slices; archive with a goal slice | **still open** | A10 `archivedEmptyAccountKeepsGoalSliceAndDragsSpendable` still passes. |
| RED-03 | Travel mode ignores the trip goal; Spent dumps it into one day | **fixed-unverified (core)** | #61 Trip.sources/start/spendable/end and `Settings.tripUses`. The A10 test still passes because it runs the old-trip path (`tripUses == null`), which is kept on purpose. GoalSheetTripTest is green. |
| ADD-01, ADD-02 | Cut German button labels, unequal rows | **fixed-unverified** | #61 FitLabel/ButtonRow (pick 24A). A04 measures. |
| INV1-01 | Budget top card in keep mode, German | **fixed-unverified** | #61 pick 23A. A04. |
| INV1-02 | Half-typed + entry lost on lock or quick action | **fixed-unverified** | `EntryDraft` (EntrySheet.kt:73-77) keeps a draft for 6 h. |
| INV2-01 | Card Correct balance with positive owed books double income | **fixed-unverified** | UI now asks "what you owe" and uses `Ops.owedToBalance` (CardOwedTest green). The core `correctBalance` would still double if handed a positive target (SYN2 `inv2_01…` still passes). |
| INV2-05 | Cash count "Done" throws the count away | **still open** | CashPockets.kt:167 `Done` resets `spend/saved` to the base counts without asking. |
| INV3-01 | Category name lost if you leave within 0.7 s | **still open** | CategoriesScreen.kt:81-84: `delay(700)` in LaunchedEffect, no save on dispose. |
| INV3-04 | After Delete all, the safety copy only after setup | **still open** | WalletViewModel.kt:588-595. SetupScreen has no safety-copy restore. |
| INV3-05 | Restoring a safety copy silences the backup reminder | **still open** | WalletViewModel.kt:487-489 `restoreSafety` → `importText` sets `lastBackupAt = nowText()` (line 762). |
| INV3-15 | Deleting an other-money-in category makes income and fills payday goals | **still open** | SYN2 `inv3_15_deleteTaxBackMakesIncome` and A14 test still pass. Ops.kt:759. |
| SYN-02 | Every merge ships at once with no device run | **still open** (process; the owner's merge rule) | Profile §7. Since #63 nothing has been tested on a phone. |
| SYN-03 | No "check my data" report | **fixed-and-verified** | Health.kt check/repair; HealthTest is green. |

(The merged IDs above take their canonical item's status.)

## Round 3 P3 logic items re-run (same test files)

| ID | Status |
|---|---|
| LOGIC-008 kept goal money into cash becomes "Cash spent" on count | still open (`keepIntoCashSurvivesACashCount` fails: 100 € spent) |
| LOGIC-009 Keep counts more than stays set aside | still open |
| LOGIC-010 late-confirmed payday fills last month's goal | still open |
| LOGIC-012 deleting a goal purchase leaves the goal Done and empty | still open |
| LOGIC-014 deleted paid planned payment becomes "recurring" | still open. **Impact grew:** recurring now counts in the limit by default (D-07), so this 120 € now comes off Left to spend. See LOGIC-112. |
| LOGIC-015 deleting Family & friends turns money in into refunds | still open |
| LOGIC-017 spent total ≠ category bars after a refund | still open. **Impact grew** with linked refunds (D-19); see LOGIC-113. |
| LOGIC-018 count-recurring counts friends' shares and locked savings plans | still open (`countRecurringInLimitUsesYourPartOnly`: 218 € counted for a 6 € part). Now on by default; see LOGIC-112. |
| LOGIC-019 dated expected money missing from Budget | still open |
| JSON round trip (R3 `A03JsonRoundTripTest`) | fails only on two new fields that are validated on purpose: `Tx.photo` must be a safe file name and `noticeUnit` only WEEK/MONTH. Not a defect. |

## Regression watchlist (owner profile §10)

| Watch item | Result | Evidence |
|---|---|---|
| Goal money counted twice in the total, or lost after restoring a backup or safety copy (INT-1, PROD-1) | **OK** for the total and for a without-history backup round trip | `w1_goalMoneyCountedOnce`: total 8.000 € before and after Put in, 8.000 € after the no-history backup round trip, held 1.000 € both. Old-format restores: A12 (C2/C3). |
| "Correct balance" never counting as spending (PROD-8) | **OK** | `w2_correctBalanceCountsAsSpending`: 100 € in Groceries. |
| Refunds booked as Income and triggering payday filling (QA-1) | **REGRESSED through new paths** | `w3…`: a refund on + is fine. But a bank CSV line or a bank notification with no recognised category is stored with category null, which counts as Income and fills payday goals (`payday|1|5000`). `w3b…`: the partner's salary into a shared account fills my payday goal. See LOGIC-102 and LOGIC-103. |
| Put in / payday with no cap on the source (LOG-1) | **OK** | `w4_putInCappedToSource`: asked 9.000 €, held 3.000 €, free 0. |
| "Mark paid" hitting the wrong item (SEC-1) | **fixed-unverified** | See PERF-1 above (distinct data URIs). Rung 5. |
| Switching main currency keeps rates from the old base | **OK** | `w6…`: EUR 0,9091 and CHF 0,8636 after switching to USD (rebased). |
| Long-use balance drift (multi-year simulation) | Not run by A03. A12 owns C4. | Targeted drift cases found here: cash counts (LOGIC-107, LOGIC-108), ghost shares (LOGIC-109). |
| German texts wrapping or splitting words | A04 (C1). | — |
