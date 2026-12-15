# A03 — Logic & Functional Correctness + QA & Testing (round 3)

Agent A03 (roles A03 Logic + A08 QA, prefix LOGIC). Baseline `9f591de`. Findings JSON: `agents/A03_LOGIC.json` (22 findings). Scratch test sources: `agents/A03_LOGIC_appendix_tests.md`.

## 1. What I did

- **Read:** all money logic in `core/`: Saving, Goals, Ledger, Ops, Backup, Json, Cash, AskFirst, Upcoming, Calendar/Reminders, BudgetAlerts and MoneyIn (parts). I also read the money logic in the UI: `ui/SetAside.kt`, `ui/GoalsUi.kt` (GoalDialog, GoalMoneyDialog, GoalSpendDialog), `ui/EntrySheet.kt save()`, and `WalletViewModel.update/protectGoals`.
- **Old model:** to check the migration, I read the pre-PR-59 model with `git show 5510a11~1:` for Ledger.effect, Goals, Ops.balanceGap and the old account sheet.
- **Test runs:** everything ran in `/tmp/A03-run`, using the AGENT_COMMON recipe.
  - Baseline: **219/219 pass** (43 s).
  - I added 24 scenario tests (4 files, all in the appendix). With them the suite has 243 tests: **222 pass, 21 fail**.
  - Every failure is a reproduced defect. The 3 A03 tests that pass are: migration idempotence, the backup of Every-month goal state, and a reflective JSON round trip of every model field.
- **Not run:** the app. Runtime is BLOCKED (no Android SDK). UI observations are from source only.

## 2. The new saving model: verdict

**What works (verified):**
- The core invariants of PR 59 hold on the paths the tests cover:
  - goal money stays in the balance and in the total
  - `free = balance − plain part − goal money`
  - Set aside is capped by free money (`capPutIn`/`canGive`)
  - Release is capped (`maxTakeOut`)
  - Correct balance counts goal money once
  - Backup without history keeps goal slices, including Every-month "kept" state (my test `backupWithoutHistoryKeepsEveryMonthGoalState` passes)
- `Saving.migrate` and the full `WalletJson` read are idempotent. Reading the data twice gives the same data, and `Goals.automatic` reaches a fixed point (test `migrationIsStableOverRepeatedLoads`, on old-looking data: GOAL entries from Oct/Nov, an old `savingsGoalCents`, and a plain saved part).

**Where it breaks:**
1. **History (LOGIC-001).** Goal money (and the plain part) are subtracted "as of now" from past keep-at-least months. Since GOAL entries lost their dated balance effect, every Set aside rewrites the limits of earlier months. In my test, November's limit went from 2.200 € to 700 € after a 1.500 € Set aside on 10 Dec. This is a regression on top of LOG-16.
2. **Double counting between goal kinds (LOGIC-005).** A savings-account goal measures everything set aside in the account, which includes other goals' slices. In my test, goals showed 11.200 € on an 8.200 € account.
3. **Migration edges:**
   - A locked cash account is unlocked by the update (LOGIC-002). The bank rule says "the lock wins", but cash follows its pockets, and the switch to re-lock it is gone.
   - Users who corrected balances in the old model may see goal money twice (LOGIC-021, risk; arithmetic from code).
4. **Lifecycle gaps.** Payday filling isn't linked to its income (LOGIC-007). Keep counts more than it keeps (LOGIC-009). Keep into a cash account fabricates cash (LOGIC-008). A late-confirmed Ask-first salary lands in last month's goal (LOGIC-010).
5. **App/core disagreement (LOGIC-006).** `protectGoals` drops `Goals.automatic`'s data whenever there is no message. Whether a payday that couldn't be filled is retried therefore depends on whether some other goal produced a message.
6. **Budget "Saved" (LOGIC-011, ex LOG-10).** It still ignores goal set-asides, so it now contradicts the account sheet's "Set aside".

## 3. Findings (HIGH confidence unless noted)

| ID | Sev | Type | One line |
|---|---|---|---|
| LOGIC-001 | MEDIUM | DEFECT | Keep-at-least: setting aside today rewrites past months' limits (regression, extends LOG-16) |
| LOGIC-002 | MEDIUM | DEFECT | Migration un-locks a locked cash account; spendable jumps |
| LOGIC-003 | MEDIUM | DEFECT | Budget warning silent when far below the keep-at-least floor (limit clamped to 0) |
| LOGIC-004 | MEDIUM | DEFECT | Main-currency switch: goals can't be filled at all; Every-month-with-account target, payCents and shares not converted (LOG-3/LOG-4 still open) |
| LOGIC-005 | MEDIUM | DEFECT | Same euros counted in two goals (savings-account goal + slice goal) |
| LOGIC-006 | MEDIUM | DEFECT | Payday filling depends on unrelated goals (`protectGoals` drops data); LOG-13 still silent in core |
| LOGIC-011 | MEDIUM | DEFECT | Budget "Saved" ignores goal set-asides (LOG-10 still open) |
| LOGIC-013 | MEDIUM | DEFECT | Deleting a shared bill leaves the friends' owed entries (LOG-5 still open) |
| LOGIC-018 | MEDIUM | DEFECT | Count-recurring-in-limit counts savings plans and friends' shares (LOG-8 still open) |
| LOGIC-020 | MEDIUM | DEFECT | Goal purchase counts fully against this month's limit (LOG-9, code unchanged, not re-run) |
| LOGIC-021 | MEDIUM | RISK (conf MEDIUM) | Old balance corrections + migration can double goal money |
| LOGIC-022 | MEDIUM | DESIGN_ISSUE | Test gaps map (below) |
| LOGIC-007 | LOW | DEFECT | Correcting or deleting an income leaves its payday set-aside; free goes negative |
| LOGIC-008 | LOW | DEFECT | Every-month goal kept into cash, then the cash is counted: phantom "Cash spent" |
| LOGIC-009 | LOW | DEFECT | Keep records the full slice as kept although part was spent |
| LOGIC-010 | LOW | DEFECT (conf MEDIUM) | Late-confirmed Ask-first salary fills last month's goal, which is closed at once |
| LOGIC-012 | LOW | DEFECT | Deleting a goal purchase leaves the goal Done and empty (LOG-14 still open) |
| LOGIC-014 | LOW | DEFECT | Deleted paid planned payment becomes "recurring" in Budget (LOG-7 still open) |
| LOGIC-015 | LOW | DEFECT | Deleting Family & friends turns family money into refunds (LOG-11 still open) |
| LOGIC-016 | LOW | DEFECT | Paused recurring missing in the month the pause ends (LOG-6 still open) |
| LOGIC-017 | LOW | DEFECT | Spent total ≠ category bars with a refund (LOG-12 still open) |
| LOGIC-019 | LOW | DEFECT | Dated expected money missing from Budget's coming money in (LOG-15 still open) |

Each finding in the JSON has file:line evidence, the failing assertion message, and a fix with its simplest alternative. The test code is in the appendix.

## 4. Round-2 findings in my scope: re-check against today's code

| Old ID | Status today | Evidence |
|---|---|---|
| LOG-1 (Put in unchecked) | **Fixed** | `Goals.capPutIn/maxPutIn/canGive`; SetAsideTest.setAsideIsCappedToFreeMoney and paydayFillingNeverOverdraws pass |
| LOG-2 (savings-goal Take out uncapped) | **Fixed** | `Goals.maxTakeOut`; SetAsideTest.releaseOfASavingsAccountGoalIsCapped passes; GoalsUi shows "Only … possible" |
| INT-1 (backups drop goal money) | **Fixed** | Backup.kt:26-31 goal slices; SetAsideTest.backupWithoutHistoryKeepsGoalMoney and my Every-month backup test pass |
| QA-1 (refund words booked as income) | **Fixed** | RefundReceivedTest ("Rückerstattung", "Storno", "Retoure") passes |
| LOG-3, LOG-4 | Still open → LOGIC-004 | scratch tests |
| LOG-5 / 6 / 7 / 8 / 10 / 11 / 12 / 14 / 15 | Still open → LOGIC-013/016/014/018/011/015/017/012/019 | scratch tests |
| LOG-9 | Still open (code unchanged) → LOGIC-020 | Goals.spend books an OUT; computeMonthStats counts it |
| LOG-13 | Changed. In core it is still silent and moves paySince on. In the app the result is dropped, so it is retried, but only when no other goal produced a message → LOGIC-006 | scratch tests |
| LOG-16 | Still open and **worse** → LOGIC-001 | scratch test |
| QA-3, QA-4, QA-5 | Not re-checked (persistence/CI; A06/A07 scope) | — |

## 5. Test coverage map (QA)

**Well covered (passing tests exist):**
- goals: buy, monthly, account, payday, autoKeep
- set-aside caps
- Ask first (10 tests)
- budget alerts in spend mode
- Upcoming grouping
- refunds and money-in categories
- foreign currencies and fx (21 tests)
- recognition
- look presets
- cash pockets (basic)
- card pay-off catch-up
- wrap-up
- the JSON round trip of the classic fields

**Untested and risky (ordered by money impact):**
1. **UI-layer money logic, 0 tests.**
   - `EntrySheet.save()` (974-1092): correct balance with "what was the difference", Aside caps, currency conversion with bank amount/fee, edit follow-ups (lend ↔ owed, received savings part, learn), later-dated IN → Owed.
   - `WalletViewModel.protectGoals` (its drop-on-no-message rule caused LOGIC-006).
   - The GoalsUi Max/cap notes.

   All of it is plain logic and could move to core.
2. **Saving model lifecycle across operations:** income edit/delete × payday (LOGIC-007); currency switch × goals (LOGIC-004); keep × spent money (LOGIC-009); keep destination × cash count (LOGIC-008); account goal × slice goals (LOGIC-005).
3. **Keep-at-least history:** `Ledger.spendableOn` and `keepRoom` have no direct test; past-month behaviour after new set-asides is untested (LOGIC-001). BudgetAlerts has no keep-mode case (LOGIC-003).
4. **Migrations:** `Saving.migrate` is tested for bank only, not cash or depot (LOGIC-002). `Goals.migrateMonthly` and `MoneyIn.simplify` have no direct tests.
5. **Delete/undo of linked entries:** deleteTx for shared bills, goal purchases and paid planned payments (LOGIC-012/013/014). There is no test for `Ops.deleteOwed/deletePlanned/deleteRecurring/deleteAccount`.
6. **Never referenced in tests:**
   - `Goals.update` (kind change hands money back), `Goals.canProtect`
   - `Ledger.pace`, `Ledger.afterAll`
   - `Ops.followReceivedPart`, `Ops.saveTargetFor`, `Ops.updateRecurring`

**Recommended test additions** (LOGIC-022):
- Keep `A03JsonRoundTripTest` permanently. It is reflective, so a new field that is not written or read fails without anyone editing the test.
- Turn the 21 failing scratch tests into regression tests as each fix lands.
- Add one invariant test that runs random operation sequences, checking:
  - total = Σ balances
  - free(PART) = balance − savingsOf
  - the goals of an account never show more than is set aside there
  - read(write(d)) == d
  - migrate is idempotent

## 6. Flags for other specialists

- **A01/A09:** goal logic is split between core (`Goals.automatic`) and the ViewModel (`protectGoals` decides what to keep). This split is the root cause of LOGIC-006. Separately, `switchMainCurrency` converts fields from a hand-written list (LOGIC-004), so every new Cents field is a future bug.
- **A05 (owner decisions):**
  - LOGIC-010: which month a late-confirmed salary's payday belongs to.
  - LOGIC-020: should a goal purchase count against the monthly limit?
  - LOGIC-011: should goal set-asides count as "Saved"?
- **A04:** account sheet "Free to spend / Set aside" (SetAside.kt:68-70) shows the right numbers per the core formulas. Goal rows use `Goals.heldBy` (all entries, including future-dated ones), while Ledger uses booked entries only. That is harmless today because no path creates future GOAL entries.
- **A06/A07:** after the migration the app shows no note or prompt about changed balances (LOGIC-021).

## 7. Limitations

- The app can't run here: all UI statements are from source. LOGIC-006 replays `protectGoals`' exact logic in a core test, but the ViewModel itself didn't run.
- LOGIC-021's likelihood depends on how real users reconciled balances before PR 59. No real data was available.
- LOGIC-020 (LOG-9) was confirmed from unchanged code, not by a separate failing test.
- I didn't cover these areas in depth: Recognition/Names, StockQuotes, LookStyle, Views, HomeWidget text model, Calculator/PayApps. They are mostly display or non-money logic.
