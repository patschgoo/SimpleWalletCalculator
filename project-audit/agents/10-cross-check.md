# Round 2 report: Cross-check of round 1

Reviewer 10 (Cross-checker). Prefix for new findings: XC. Repo read at `08828b6`; nothing in the repo was changed.

Machine-readable verdicts for all 113 round-1 findings are in `10-cross-check.json`, next to this file. This report holds the reasoning.

## 1. Summary of the most important corrections

1. **New, confirmed data-loss bug (XC-1, HIGH).** A backup without history, and a safety copy with scope 1 or 2, drops every GOAL entry. The account balance is stored as it is after the goal took the money, so money held in goals disappears on restore. Test: total plus goals is 3,000.00 € before and 2,500.00 € after the restore. No round-1 reviewer covered this seam (Backup × Goals).
2. **PROD-1 is partly a user decision.** The PR 57 commit message says goals "take money out of an account (not in the total)", and GoalsUi.kt:359 tells the user so. The remodel PROD-1 proposes, and the one in PROD-3/UX-3, would reverse that decision. Two problems remain real and are HIGH: "Correct balance" double-counts goal money (re-run: 1,300 € from 1,000 €), and "Net worth today" leaves goal money out (MoneyScreen.kt:69 uses `l.total`). Both should be fixed inside the user's model.
3. **LOG-1 is over-rated: HIGH → MEDIUM.** The app allows overdrafts everywhere. Any spending that pushes the balance below the saved part shrinks it in the same way (Ledger.kt:136). Money is conserved. The real risk is payday filling, which runs unattended from `payFrom`.
4. **ARCH-8 (HIGH) is contradicted by SEC-5.** The published APK is signed with the private key, so the "anyone can install over the app" scenario is not live today. It goes down to LOW and folds into SEC-5.
5. **CONS-1 is wrong.** A bank account never sees the "set it to Both" text: a PART bank account is always its own save target (Ops.kt:303).
6. **Seven findings attack user-requested features** and are re-labelled "User decision": UX-1 (+ follows the page), LOG-9 (a goal purchase counts as spending, which a test asserts), PROD-4/UX-11/DEBT-5 (number of settings), PROD-14 (Pay & cards), PROD-16 (hidden items) and PROD-18 (category switches). Small valid parts stay as LOW, for example the TalkBack label "Log spending" on the + button.
7. **PROD-8 is half wrong.** Counting cash already asks "Spent it / Counted wrong" (CashPockets.kt:216-218). Only "Correct balance" on bank accounts lacks that question.
8. **PROD-2 has a one-line root cause.** `settleOwed` uses `MoneyIn.guess`, which only looks at income categories. It should use `guessReceived`, which already maps "Hans" to Family & friends.
9. **Priorities for one user on one phone.** Performance, threading and TalkBack items go down (PERF-1/3/4/6, ARCH-3/6, UX-7). So do the currency-switch bugs (LOG-3/4), because a EUR-only user rarely switches main currency. The data-safety items stay up: XC-1, SEC-3, SEC-4, LOG-5 and the PROD-1 reconciliation trap.
10. **Every logic proof still fails in my copy, as reported.** I re-ran LogicAuditTest, ProdGoalTest, ProdOwedTest and SecAuditTest; output is in §3. One LOG "checked OK" item relies on a test whose output looks alarming but describes an unrealistic setup (catsMigrateHidesUsed, see §5).

## 2. Method

- I read all 7 reports (113 findings: LOG 16, ARCH 10, PERF 9, CQ 13, DEBT 5, SEC 15, PROD 18, UX 18, CONS 9).
- For every HIGH and MEDIUM finding, I opened the cited code at `08828b6`. I also opened the LOW findings that looked shaky: LOG-13, CQ-9, UX-18, CONS-1, CONS-6, SEC-1 and SEC-2.
- Proof tests: I copied `/tmp/coretest/repo` to `/tmp/xcheck-repo` and added the round-1 test files (LogicAuditTest, ProdGoalTest, ProdOwedTest, SecAuditTest, SecAudit2Test) plus my own `XCheckTest.kt`. I ran them with the brief's gradle command.
- User decisions: I checked against BRIEF.md and the git log messages (PR 8, 18, 27, 41, 44, 47, 48, 50, 51, 54, 57, 58).
- I re-derived SEC-1's hash collision with Java's `String.hashCode` rule.

## 3. Proof re-runs (in /tmp/xcheck-repo)

27 tests ran; 11 failed, which is the expected result where a test asserts the correct behaviour.

| Test | Output | Matches the claim? |
|---|---|---|
| LOG-1 putInBeyondBalance | `giro balance=-100000 saved=0 held=400000` | yes. The logic is sound, but the impact is overstated (see LOG-1) |
| LOG-2 accountGoalTakeOutUncapped | `tagesgeld=-400000 giro=1200000`; "Already there": `shown=300000` | yes, but the total is conserved |
| LOG-3 switchMain_monthlyGoalWithAccount | `monthly target=10000 ... reached=true`, `sources ... =[]` | yes |
| LOG-4 switchMain_sharesAndPayCents | `yourPart=3000` (expected 2400) | yes |
| LOG-5 deleteSharedBillLeavesOwed | `owed after delete=[Lena:600] openOwed=600` | yes |
| LOG-6 pausedRecurringMissingFromBudgetMonth | `Jan recurringOut=[] stillDue=3000 calendar=[Gym]` | yes |
| LOG-7 deletePaidPlannedBecomesRecurring | `recurring before=0 after=12000` | yes; reachable from MoneyScreen.kt:201 → Sheets.kt:194-199 |
| LOG-8 lockedRecurringCountsInLimit / countsRecurringShared | `recurringDue=20000 ... stillDue(keep mode)=0`; `1800 (your part 600)` | yes |
| LOG-9 goalPurchaseBlowsLimit | SPEND `over=true`, KEEP `over=false` | yes; the behaviour is deliberate (GoalsTest.kt:48) |
| LOG-10 savedStatIgnoresGoals | `0` then `50000` | yes |
| LOG-11 deleteFamilyTurnsGiftIntoRefund | `spent 25000->15000 otherIn 10000->0` | yes |
| LOG-12 / 13 / 14 | `spent=5000 sumCats=10000` / `held=0 msgs=[] paySince=3` / `done=true held=0` | yes |
| PROD-1 ProdGoalTest | `k1=70000 ...` then `after set balance: ... total+goal=130000` | yes |
| PROD-2 ProdOwedTest | `OWED kind=IN cat=income asIncome=true` | yes |
| SEC-8/9/10 SecAuditTest | parse overflow, version 99 accepted, negative amount accepted, `stocksValue` wrap | yes |
| **XC-1 XCheckTest.historylessBackupLosesGoalMoney** | `scope=1 before total+goals=300000 after=250000 goalHeld=0` | **new** |

## 4. Verdicts on HIGH and MEDIUM findings

The verdict values are Agree, Wrong priority (with the new level), Partly wrong, Wrong and User decision. Every finding not listed here is in the JSON.

### Logic (03)

| Id | Round 1 | Verdict | Evidence / reason |
|---|---|---|---|
| LOG-1 | HIGH | Wrong priority → MEDIUM | No balance cap at Goals.kt:161-165 (confirmed). However, spending and moves don't check balances either (EntrySheet.kt:352 even says "Use ± for an overdrawn account"), and any spending clamps the saved part (Ledger.kt:136). Money is conserved. The real risk is payday filling from `payFrom` (Goals.kt:308-310), which runs unattended. Fix: an "Only X free in Giro" warning in GoalMoneyDialog (GoalsUi.kt:369), plus a cap in payday filling. |
| LOG-2 | MEDIUM | Wrong priority → LOW | It is a move, so the total is unchanged. "Money appears from nowhere in the total split" is wrong; only the per-account split goes negative. The "Already there" toast overstating the amount is valid. |
| LOG-3 | MEDIUM | Wrong priority → LOW | Real (Ops.kt:433; Goals.kt:107 only accepts `currency == null \|\| == main`, so no source is left after the switch). A main-currency switch is rare for this EUR user. |
| LOG-4 | MEDIUM | Wrong priority → LOW | Real (Ops.kt:424-430 never maps `shares`). Same rarity. |
| LOG-5 | MEDIUM | Agree | `addShareOwed` (Ops.kt:227-231) stores no link to the BILL, and `deleteTx` (Ops.kt:66-75) has no case for it. Money owed stays inflated for good. |
| LOG-6 | MEDIUM | Wrong priority → LOW | Real (Ledger.kt:351; `pausedNext` is cleared only on booking, Ops.kt:221). It affects one month per pause, and the limit only with `limitCountsRecurring` on (default false, Model.kt:274). |
| LOG-7 | MEDIUM | Wrong priority → LOW | Real and reachable, but rare: you have to delete a paid planned item. It only changes the limit with the switch on. |
| LOG-8 | MEDIUM | Agree | `recurringOut` (Ledger.kt:364-369) has no locked/counts filter and no `yourPart`. This is systematic every month once the user turns on the switch they asked for in PR 54. |
| LOG-9 | MEDIUM | User decision | The PR 57 message says "buying logs the spending once", and GoalsTest.kt:48 asserts `spentCents=80000`. The SPEND vs KEEP mismatch is a question for the user, not a bug. |
| LOG-10 | MEDIUM | Partly wrong (MEDIUM) | The gap is real (Ledger.kt:440-453). But the proposed fix (add all GOAL amounts) would count money for a Something-to-buy goal as "Saved" and never subtract it once spent. Count Every-month goals only, or show "into goals" on its own line. |
| LOG-11 | MEDIUM | Wrong priority → LOW | Real. Deleting Family & friends is rare and behind a confirm dialog that names where entries go (CategoriesScreen.kt:148-150). |

### Architecture and performance (01, 05)

| Id | Round 1 | Verdict | Evidence / reason |
|---|---|---|---|
| ARCH-1 | HIGH | Wrong priority → MEDIUM | The counts are verified (118 `vm.update` calls, 37 with `.copy(`). However, no reviewer found a real money bug in UI code; every confirmed money bug is in the tested core. Keep it as the enabler for DEBT-1. |
| ARCH-2 | MEDIUM | Agree | Primary over CQ-10. The string protocol is at WalletViewModel.kt:362-371. |
| ARCH-3 | MEDIUM | Wrong priority → LOW | App.kt:215-217 writes the same value for a given data version. Writing snapshot state (`Tr.lang`) from a non-UI thread is allowed. The only visible effect is that `Dates.style` is not state. |
| ARCH-4 | MEDIUM | Agree | Primary over DEBT-3. The claim that `migrateMonthly` "runs every load" is harmless: it zeroes `savingsGoalCents` after its first run (Goals.kt:128-133). |
| ARCH-5 | MEDIUM | Agree | It hides a concrete bug: `refreshStocks` and `refreshRates` end in `remember()` (WalletViewModel.kt:195-197), which removes the Undo of an entry that was just saved (WalletViewModel.kt:380). This only happens with live data on. |
| ARCH-6 | MEDIUM | Wrong priority → LOW | An M-size refactor for one user. The + draft already survives process death. |
| ARCH-8 | HIGH | Partly wrong → LOW | SEC-5 checked the published APK's certificate (`CN=SimpleWallet`, not the debug key). The remaining risk is the silent fallback, which is SEC-5. |
| ARCH-10 | MEDIUM | Agree | The plan should start with data safety (XC-1, SEC-3, SEC-4, the PROD-1 Set balance trap), not PERF-1. |
| PERF-1 | HIGH | Wrong priority → MEDIUM | The mechanism is real (WalletViewModel.kt:331). The 21–131 ms figures are for a synthetic 3-year, 6k-entry wallet; the user's wallet is weeks old. Fix it together with SEC-3, because both change `set()`. |
| PERF-3 | MEDIUM | Wrong priority → LOW | The double `refreshDay` is real (WalletViewModel.kt:76 + MainActivity.kt:110). The effect is duplicate network calls. |
| PERF-4 | MEDIUM | Wrong priority → LOW | It scales with history and is not noticeable at today's size. |
| PERF-6 | MEDIUM | Wrong priority → LOW | It only runs at boot and on update. Same fix area as CQ-11. |

### Code quality (02)

| Id | Round 1 | Verdict | Evidence / reason |
|---|---|---|---|
| CQ-1 | HIGH | Wrong priority → MEDIUM | No direct user impact. |
| CQ-2 | MEDIUM | Wrong priority → LOW | Confirmed (Tr.kt:81 "Auf +" vs :974 "Bei +"). Both are correct German. |
| CQ-4 | HIGH | Wrong priority → MEDIUM | The catch at VM:256 is deliberate ("A broken entry must never stop the app from opening"). The real problems are that it is silent and all-or-nothing. The `set()` half is SEC-3. |
| CQ-5, CQ-6 | MEDIUM | Wrong priority → LOW | No bug was traced to them. |
| CQ-7 | MEDIUM | duplicate of ARCH-3 → LOW | |
| CQ-9 | MEDIUM | Partly wrong → LOW | Both cited "leaks" are edit forms that show the number the user is typing right then: the trip budget editor (MoneyScreen.kt:400-402) and the stock form's "Worth", which is typed shares × typed price (Sheets.kt:351). The structural point (three hiding mechanisms) stands. |
| CQ-10 | MEDIUM | duplicate of ARCH-2 | |
| CQ-11 | MEDIUM | Wrong priority → LOW | All the readers are read-only background paths. |
| DEBT-1 | HIGH | duplicate of ARCH-1 → MEDIUM | It depends on ARCH-1: the logic has to be moved into testable code first. |
| DEBT-3 | MEDIUM | duplicate of ARCH-4 | The positional `Goal(...)` constructor (Json.kt:173-174) is its strongest point. |

### Security and reliability (06)

| Id | Round 1 | Verdict | Evidence / reason |
|---|---|---|---|
| SEC-1 | HIGH | Wrong priority → MEDIUM | Re-derived: `"overdue:p12".hashCode()=1636491447` and `"overdue:p13"=1636491448`. The intents at Reminders.kt:137 and :147 have no action or data, so they collide. The bug is real. It is lowered because the result is visible and can be undone: `payNow` books through `vm.update`, which shows "Marked paid: <name>" with Undo (MainActivity.kt:105). |
| SEC-2 | MEDIUM | Wrong priority → LOW | A hostile app on the user's own phone is a weak threat. The re-delivery from Recents is Potential. It has the same fix as SEC-1. |
| SEC-3 | MEDIUM | Agree | No try in WalletViewModel.kt:332-341. |
| SEC-4 | MEDIUM | Agree | WalletViewModel.kt:101-105, and the migrations at Json.kt:251-257 sit outside the per-entry try. Safety copies can be reached again after Setup, so the data is recoverable if the user knows where to look. |
| SEC-5 | MEDIUM | Agree | Primary over ARCH-8. build.yml:28-31 has no `else`. |

### Product (07)

| Id | Round 1 | Verdict | Evidence / reason |
|---|---|---|---|
| PROD-1 | HIGH | Partly wrong (stays HIGH) | The model is a user decision (PR 57 message; GoalsUi.kt:359). The double-count after Set balance (re-run, Ops.kt:166-174) and the goal money missing from "Net worth today" (MoneyScreen.kt:69) are real. Fix them inside that model: show "incl. X in goals" on the account and make Set balance take goal money into account. |
| PROD-2 | MEDIUM | Agree | Root cause: Ops.kt:122 uses `MoneyIn.guess` (income categories only, MoneyIn.kt:70-71). `MoneyIn.guessReceived` (MoneyIn.kt:77-81) already maps names to Family & friends; Names.kt:31 contains "hans". |
| PROD-3 | HIGH | Wrong priority → MEDIUM | Subjective and L-sized. Its fix would remove the cash Saved pocket, the saved part and the goals' "not in total" behaviour, all of which were requested (PR 47, 51, 57). |
| PROD-4 | HIGH | User decision (LOW) | Many of these choices were explicit requests. Cutting them is a conversation with the user, not a defect. |
| PROD-5 | HIGH | Wrong priority → MEDIUM | A missing feature the user never asked for. Step 1, the static app shortcut, is size S. |
| PROD-6 | MEDIUM | Agree | Primary over CONS-2. |
| PROD-7 | MEDIUM | Agree | Primary over UX-5; also fix Help.kt:96 ("Refund" switch). |
| PROD-8 | MEDIUM | Partly wrong (MEDIUM) | Cash already asks "Spent it / Counted wrong" with a category (CashPockets.kt:209-223, a PR 47 request). Only bank Set balance books ADJ without asking (Ops.kt:173). |
| PROD-9, PROD-10 | MEDIUM | Agree | Suggestions. |
| PROD-12 | MEDIUM | Wrong priority → LOW | Subjective. Primary over UX-16. |

### UI/UX and consistency (04)

| Id | Round 1 | Verdict | Evidence / reason |
|---|---|---|---|
| UX-1 | HIGH | User decision (LOW remainder) | `plusFollowsPage` is a Settings toggle ("+ fits the page you're on", PR 8, on by default). The form it opens looks clearly different. The valid remainder: the TalkBack label "Log spending" (App.kt:352) is wrong when + opens another form. |
| UX-2 | HIGH | Partly wrong → MEDIUM | Money does list planned (MoneyScreen.kt:200-225) and owed items. What is missing there: recurring payments (one tap away) and future-dated entries (`l.scheduled` is only used at HomeScreen.kt:409 and in the calendar). Those come only from editing an entry's date. |
| UX-3 | HIGH | duplicate of PROD-3 → MEDIUM | The objective point that "All savings" is contradicted by "Counts for spending" is weak: picking All savings sets `locked = true` (Sheets.kt:434). |
| UX-4 | MEDIUM | Agree | Size S. RecurringScreen.kt:102 and :121 and EntrySheet.kt:373 ignore `limitCountsRecurring`. |
| UX-5 | MEDIUM | duplicate of PROD-7 | |
| UX-6 | MEDIUM | Agree | GoalsUi.kt:172 is 32 dp, and `tap()` is a plain `clickable` with no minimum size (Components.kt:81). |
| UX-7 | MEDIUM | Wrong priority → LOW | One sighted user. |
| UX-8 | MEDIUM | Agree | GoalsUi.kt:55 uses dark colour variants, and `Palette.cat` passes them through unchanged in light mode (Theme.kt:53-57). |
| UX-10 | MEDIUM | Agree (subjective) | The line references have drifted: the "in goals" line is at HomeScreen.kt:104-108. |
| UX-11 | MEDIUM | User decision | Duplicate of PROD-4. |
| CONS-1 | MEDIUM | **Wrong** | See Disagreements. |
| CONS-2 | MEDIUM | duplicate of PROD-6 | |
| CONS-3 | MEDIUM | Wrong priority → LOW | The light layout for new entries was a deliberate redesign (PR 41/42). |
| CONS-4 | MEDIUM | Agree | GoalsUi.kt:176-189. |
| CONS-5 | MEDIUM | Wrong priority → LOW | Cosmetic. |
| CONS-6 | MEDIUM | Partly wrong → LOW | Plain totals next to coloured signed amounts can be a deliberate rule. Real mismatches: BudgetMoney.kt:130-131 colours one sum line and not the next, and `p.pos` ignores the Money-in colour setting. |

## 5. Contradictions between reviewers

1. **ARCH-8 vs SEC-5.** ARCH-8 rates the debug-key fallback HIGH because "anyone can build an APK that installs over the user's app". SEC-5 inspected the released APK and found it signed with the private key. SEC-5 is right; ARCH-8 is a hypothetical.
2. **PROD-8 vs the code (and LOG-13).** PROD-8 says the user "gets no choice" when cash is counted. LOG-13 says a cash surplus silently becomes Income. In fact the cash dialog asks "Spent it / Counted wrong / Go back", and the Income pill it preselects can be changed (CashPockets.kt:203, 216-218).
3. **LOG "checked OK" list vs UX-15.** LOG treats "GOAL entries can't be opened from Recent" (HomeScreen.kt:209) as a safety property. UX-15 reports the same dead tap as a bug. Both are right. The fix must keep GOAL rows read-only (open the goal instead), otherwise the delete paths LOG worried about become reachable.
4. **ARCH-7 vs CQ-3.** They give 150 and 53 unused German keys. CQ-3 also counted `trAs` ids and substrings, so 53 is the better number.
5. **SEC "checked OK: save path is atomic" vs PERF-2.** PERF-2 points out the non-atomic fallback `file.writeText(text)` when the rename fails (WalletViewModel.kt:339). Both are true. The fallback is rare, but it isn't atomic.
6. **PROD-1/PROD-3/UX-3 vs PR 57.** All three propose "goals as earmarks inside the account". The user's own PR 57 chose "out of the account, not in the total". The reviewers agree with each other but contradict an explicit user decision.
7. **LOG checked-OK on Cats.migrate vs its own test output.** `catsMigrateHidesUsed` prints `coffee onSpent ... false`, which looks like the migration hides a category the user uses. It doesn't in practice: coffee wasn't a built-in before PR 58. The pre-58 list (edb622c Model.kt:442-454) has 13 categories, all on. LOG's conclusion holds, and the test setup is just unrealistic.
8. **UX-1 vs the brief.** UX-1 calls "+ follows the page" a HIGH defect. The brief and PR 8 show it is a requested, switchable behaviour.

## 6. Duplicates (primary first)

| Primary | Others | Note |
|---|---|---|
| ARCH-1 | DEBT-1 | DEBT-1 depends on ARCH-1 |
| ARCH-2 | CQ-10 | |
| ARCH-3 | CQ-7 | |
| ARCH-4 | DEBT-3 | SEC-9 is related (newer-format backups) |
| SEC-5 | ARCH-8 | |
| SEC-3 | CQ-4 | CQ-4's `set()` half only |
| PERF-1 | SEC-15 | SEC-15 also overlaps PERF-3 and PERF-9 |
| CQ-12 | PERF-8 | one `occurrences()` helper fixes both |
| CQ-8 | PROD-13 | |
| DEBT-2 | ARCH-7, CQ-3 | one stronger GermanTextTest; also add CQ-2's duplicate-key check |
| CQ-2 | UX-18 | the second half of UX-18 only |
| PROD-3 | UX-3 | |
| PROD-4 | UX-11, DEBT-5 | |
| PROD-6 | CONS-2 | |
| PROD-7 | UX-5 | |
| PROD-12 | UX-16 | |
| CQ-11 | PERF-6 | same fix area (one wallet reader) |

## 7. Dependencies and fix order (key chains; the full map is in the JSON)

- **Decide the PROD-1 model first.** PROD-3, UX-3, PROD-8, LOG-10 and PROD-12 all depend on whether goal money stays "outside the total".
- **Rewrite `set()` once.** PERF-1 and SEC-3 change the same function; do them together.
- **Fix LOG-8 before LOG-6, LOG-7 and UX-4.** All of them adjust `recurringOut` and the texts about the limit.
- **ARCH-4 before SEC-4's per-migration try and before CQ-8.** CQ-8 removes `savingsGoalCents`/`Entry.Goal`, which first needs a numbered migration.
- **ARCH-1 before DEBT-1.** The logic has to move before it can be tested.
- **CONS-4 before CONS-5 and UX-6.** Button and sheet tokens come first, then the touch targets.
- **LOG-5 benefits from CQ-5.** A typed link from a share's owed entry to its BILL needs one.
- **SEC-1 and SEC-2 share one fix:** a non-exported receiver plus unique intent identity.

## 8. Priority re-check for one user, one phone, personal finance data

**Up, or confirmed high:**
- XC-1 (new, HIGH).
- The Set balance part of PROD-1 (HIGH).
- SEC-3, SEC-4 and LOG-5 stay MEDIUM. They are the items that silently corrupt or lose data.
- UX-4 and PROD-7 should be done first among the MEDIUMs, because they are size S and fix wrong instructions.

**Down:**
- To MEDIUM: LOG-1, ARCH-1, CQ-1, CQ-4, DEBT-1, PERF-1, SEC-1, PROD-3, PROD-5, UX-2, UX-3.
- To LOW: LOG-2, LOG-3, LOG-4, LOG-6, LOG-7, LOG-11, ARCH-3, ARCH-6, ARCH-8, PERF-3, PERF-4, PERF-6, CQ-2, CQ-5, CQ-6, CQ-7, CQ-9, CQ-11, SEC-2, PROD-12, UX-7, CONS-3, CONS-5, CONS-6.

**User decision (no defect, or only a small remainder):** LOG-9, PROD-4, PROD-14, PROD-16, PROD-18, UX-1, UX-11, DEBT-5.

## 9. New finding

### XC-1: A backup without history, or a safety copy with scope 1 or 2, loses all money held in goals
- Category: Bugs
- Priority: HIGH
- Status: Confirmed bug
- Confidence: high
- Files: core/src/main/kotlin/app/simplewallet/core/Backup.kt:14-38, :46-47; core/src/main/kotlin/app/simplewallet/core/Goals.kt:40-45; app/src/main/java/app/simplewallet/WalletViewModel.kt:279
- Problem: `Backup.withoutHistory` stores each account's balance as of the cut date in `openingCents`. That balance is already lowered by every GOAL entry. It then keeps only entries dated after the cut (`d.txs.filter { it.date.isAfter(cut) }`). The money in a goal is the sum of its GOAL entries (`Goals.heldBy`), so after a restore every goal holds 0, and the money that left the accounts is gone. A buy goal's `potCents` survives; GOAL entries do not.
- Why it matters: The user can turn off history in backups (PR 9; `backupHistory` defaults to true but the switch exists), and routine safety copies use `safetyScope`, which can be 1 or 2. These are exactly the copies used after a disaster. A restore then silently lowers net worth by everything saved in goals, and nothing reports a problem.
- Evidence: `XCheckTest.historylessBackupLosesGoalMoney` (in /tmp/xcheck-repo):
  - Setup: Giro 3,000 €; 500 € put into a buy goal on 5 Nov; backup on 10 Dec with scope 1.
  - Output: `scope=1 before total+goals=300000 after=250000 goalHeld=0 giro=250000`.
- Fix: In `withoutHistory`, keep GOAL entries that make up a goal's current holding. Simplest: keep all GOAL entries of goals that are not done. They are few, and they carry no private shop names. Alternatively, write one consolidated GOAL entry per goal and account at the cut date. Add a test that the total of balances plus goal money is the same before and after `Backup.text(d, today, 1|2)` + read.
- Benefit: Restores give back the same money, goals included.
- Complexity: S
- Dependencies: none
- Related: PROD-1, SEC-4, SEC-13, ARCH-4

## 10. Areas no reviewer covered properly

| Area | Status after round 1 | Note from my spot check |
|---|---|---|
| Backup × Goals | not covered | **XC-1** (confirmed bug) |
| MoneyCalendar / CalendarView numbers | only PERF-5 (speed) and UX-14 (font) | Calendar.kt:40-46 counts BILLs as spent and refunds as received. Budget leaves BILLs out of spent and subtracts refunds, so a month's calendar "spent" will differ from Budget's. Likely an inconsistency; unverified on a device. |
| Charts.kt values | none | Out/in totals and "expected" were never compared with `monthStats`/`moneyInItems` |
| CategoriesScreen flows | UX-17, UX-7, LOG-11 only | add, edit, switches and limit ± were not reviewed |
| LockScreen and AppLock UI | SEC-14 (code), UX-13 (landscape) | PIN set/change, Forgot PIN and biometric fallback not reviewed |
| SetupScreen flow | none | opening balances, saved parts at setup, restore-from-setup path (`importText(fromSetup)`) |
| PayCards scanner and PayApps | explicitly skipped by SEC | zxing rendering, scanner results, launch intents |
| Help and Tour | two FAQ answers | the other answers, and a test that the labels quoted in the FAQ exist |
| LookPreview | none | previews compared with the real rendering |
| Recognition dictionary quality | light (PROD-15) | German/English word list and first-name false positives in Names.kt; there are no dictionary tests |
| Updater | SEC-6 (download only) | update UI flow and `Updater.newer` version compare (untested) |
| Travel mode trip budget in a trip currency | LOG read it only | |
| Month rollover with the app left open | LOG "not checked" | `vm.today` changes only on resume |
| Reminders.due / overdue selection | none (SEC-1 covers PendingIntents only) | |
| RecurringScreen form save logic | none | one-time branch, income split, in UI code |
| Currencies/RatesScreen, Calculator, EntriesScreen search, LearnedWords | skimmed or none | |

## Disagreements

- **CONS-1 (Wrong).** The text "set Girokonto to “Both”" is shown only when `Ops.saveTargets(d, f.acct)` is empty (RecurringScreen.kt:373-381). A BANK account is always PART or WHOLE (Sheets.kt:433-434). A PART account is its own save target (Ops.kt:303), and WHOLE takes the first branch ("is all savings"). So a bank account can never reach the "Both" text. It shows only for cash set to "Spending", where "Both" does exist (CashPockets.kt:91), or for a credit card, where the text is pointless but harmless.
- **ARCH-8 (Partly wrong).** The claim depends on the fallback key being in use, and SEC-5 proved it isn't. See contradiction 1.
- **LOG-1 (Partly wrong on impact).** "Can wipe out savings": every spending entry and every move can do the same, because the saved part is clamped to the balance (Ledger.kt:132-136). The goal case isn't special. Only the unattended payday filling is.
- **LOG-2 (Partly wrong).** "Money appears from nowhere in the total split": the MOVE keeps the total unchanged.
- **PROD-8 (Partly wrong).** Cash already asks; see contradiction 2.
- **CQ-9 (Partly wrong).** The two cited leaks are input forms, not displays.
- **UX-1, LOG-9, PROD-4/14/16/18, UX-11, DEBT-5 (User decision).** The reasons are in §4 and in the JSON.
- **UX-2 (Partly wrong).** The Money tab does contain planned and owed items.
- **LOG-10 (Partly wrong fix).** Adding every GOAL amount would count buy-goal money as saved.

## Not checked / limits

- Nothing was run on a device. UI verdicts come from reading the code, like round 1.
- I verified LOW findings only where they looked shaky: LOG-13, CQ-9, UX-18, CONS-1, CONS-6 and SEC-2. All other LOW verdicts are "Agree" without re-checking. The JSON says this in each note.
- I didn't check performance numbers or recomposition claims beyond reading the code.
- The Calendar vs Budget inconsistency in §10 comes from reading Calendar.kt. I didn't test it and didn't raise it as a finding.
- My throwaway test is `/tmp/xcheck-repo/core/src/test/kotlin/app/simplewallet/core/XCheckTest.kt`. The round-1 proof files were copied unchanged into the same directory.
