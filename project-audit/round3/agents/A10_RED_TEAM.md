# A10 — Independent Red-Team Investigator (round 3, pack v5)

Agent A10 · prefix RED · baseline `9f591de` (app/core tree identical on the audit branch) · JSON: `agents/A10_RED_TEAM.json` · scratch tests: `agents/A10_RED_TEAM_tests/`

App runtime is BLOCKED (no Android SDK). Every UI statement below is **from source**. Core behaviour was exercised with JVM scratch tests in `/tmp/A10-run` (a copy; nothing outside `project-audit/` was changed).

## 1. What I did

1. Read the pack (00, 01 Part III/VI, 02, 04), the project map, the registry, the cross-review and all six specialist reports and JSON files.
2. Re-checked the four HIGH findings and D1–D5 against the code, `git log`/`git show` history and my own tests.
3. Re-tested 11 MEDIUM findings I thought weakest (6 by test, 5 by code or history).
4. Swept the coverage gaps named in `00_CROSS_REVIEW.md` and looked for interaction problems between the new saving model and cards, transfers/archive, travel mode, recovery, Undo and the background surfaces.
5. Wrote 7 new findings (RED-01…RED-07) and one root-cause cluster suggestion.

Facts taken from the project memory (not from the repo) are marked **[memory]**: the owner's "Ready" number in the Notes list was "total you could cash out today", not a forecast; the private signing secrets were set by the owner from build 1.0.35; round-2 cross-check had already marked "goal purchase counts in the limit" (LOG-9) as an owner decision; "Count recurring payments in my limit" is off by default.

## 2. Verdicts on other agents' conclusions

### 2.1 HIGH findings and disagreements D1–D5

| Id | Verdict | Evidence and exact reason |
|---|---|---|
| **ARC-02** (HIGH DEFECT) / **D1** vs LOGIC-021 | **QUALIFY → LOW–MEDIUM RISK** (LOGIC-021's framing is closer) | Mechanism confirmed: `A10RedTeamTest.d1_oldCorrectionCountsGoalMoneyTwice` → Giro 350 000 vs bank 300 000. **But the exposure window is about 4 hours on one day.** `TxKind.GOAL` didn't exist before PR 57: `git show 9dc7601:core/.../Ledger.kt` has only `SAVE -> 0` in `effect()`. PR 57 (`08828b6`, the old "GOAL lowers the balance" model) was merged at 14:53 UTC on 10 Dec, and PR 59 (`d9e25d1`, the new model) at 18:51 UTC the same day. Only `main` publishes the "latest" release that the in-app updater installs (`build.yml` "Publish as the latest release", `if: … refs/heads/main`). So data with the double count exists only if, inside that window, someone installed build 1.0.N of PR 57, put money into a goal, **and** corrected that account's balance. Round 2 had flagged exactly this Correct-balance problem (PROD-1/RT-1) at 17:25 UTC, inside the window **[memory]**. The same window limits the "balances-only backup loses goal money" variant. Android also blocks a downgrade (versionCode = run number), so the "old app reads new file" path needs a manual uninstall. The lasting part, "no data format version, so the file can't say which meaning it was written with", is valid; it belongs with ARC-11 as a MEDIUM DESIGN_ISSUE/RISK, not a HIGH defect. Recommendation: the one-time "check balances of accounts holding goal money" card (ARC-02's simplest alternative) is enough; bump the version for future meaning changes. |
| **PROD-101** (HIGH DESIGN_ISSUE) / **D2** | **QUALIFY → reclassify SUBJECTIVE/OPPORTUNITY, MEDIUM** | Behaviour confirmed by reading the code: `Ledger.limitFor` returns the fixed `monthlyLimitCents` in SPEND mode (Ledger.kt:465-473), so Set aside never moves "Left to spend". This is the defined meaning of a spending cap, though. Money you set aside is not money you spent, and the owner asked for two explicit modes: "Spend up to X/month" OR "Keep at least X" **[memory, app feedback 1]**. Home already explains the KEEP mode ("Only free money counts"). The valid part is presentation: three different "what's left" figures (Home limit − spent, account sheet "Free to spend", Money "After planned & owed") with nothing linking them. That is worth a muted line in SPEND mode, not a HIGH design defect. |
| **PROD-102** (HIGH OPPORTUNITY) | **QUALIFY → MEDIUM** | Confirmed absent. `grep` finds no month-end or payday projection in `ui/`. Coming up shows only "Next 30 days −X · +Y" (ComingUpScreen.kt:102-109). The value is overstated, though. The owner's Notes bottom line "Ready" was "total you could cash out today, excluding money owed" **[memory]**, which Money's net-worth card already gives. KEEP mode's `keepRoom()` is already "spendable − keep − bills still due this month". A forecast is a good addition but not a HIGH-value gap. |
| **PERF-1** (HIGH DEFECT) / **D3** | **CONFIRM** (severity defensible; mitigations noted) | `Reminders.kt:133-149`: the body tap is `getActivity(code = tag.hashCode())` and Mark paid is `getActivity(code + 1)`. Both are `Intent(ctx, MainActivity)` with no action or data, so `filterEquals` treats them as the same and `FLAG_UPDATE_CURRENT` swaps the extras. `"overdue:p13".hashCode() == "overdue:p12".hashCode() + 1`. Test `perf1_collidingPlannedIds`: **179 of 200** consecutive id pairs among p1..p200 collide; only the x9→x10 length change breaks a pair. There are no clashes between different ids for due-day tags (`planned:<id>:<date>`). Preconditions: ids come from one shared `nextId` (Ops.kt:23; used by entries, accounts, goals, cards…), so the two planned payments must be created back to back, which is common when entering several bills at once. Both must also be overdue. With different due dates, the weekly re-reminder or a snooze re-posts the older one later, which is the harmful order: tapping the newer note books the older payment. Mitigations the specialists didn't mention: the toast names the booked payment ("Marked paid: X") and offers Undo for 5 s. Keep HIGH or lower to MEDIUM because of the toast and Undo: synthesis call. The fix is trivial (distinct action or data). |
| **D4** LOGIC-010 / 011 / 020 | **Owner questions, with my lean** | **LOGIC-020**: confirmed (Goals.spend books a normal OUT; my travel test also shows it hitting the trip budget, see RED-03). Round 2 already recorded it as an owner decision (LOG-9) **[memory]**, so → 10_UNRESOLVED_QUESTIONS, not a defect. **LOGIC-011**: confirmed (`savedIn` counts SAVE in PART accounts and moves to savings, not GOAL; Ledger.kt:476-489). Under PR 59's own model ("goals are named parts of Set aside"), leaving GOAL out is an inconsistency, not a preference. Counting signed GOAL entries can't double count (Keep books GOAL −x and SAVE +x), so I lean DEFECT MEDIUM. **LOGIC-010**: genuinely arguable (the income is dated in November): owner question, LOW. |
| **PERF-2** / **D5** | **CONFIRM mechanism, QUALIFY severity → LOW on Android 12+** | I re-ran A06's replica (renamed `A10SaveRaceTest`) on **kotlinx-coroutines 1.7.3** (the version lifecycle 2.8.x uses; google maven is blocked, so this is from knowledge) **and 1.9.0**. The result is the same as A06's 1.6.4: queued v2 is lost (`on disk after cancel: v1`), and 196/200 saves launched just before cancel are never written. `CoroutineStart.DEFAULT` skips the body of a coroutine cancelled before dispatch in every version since 1.0, and `NonCancellable` inside it doesn't help. Trigger: `viewModelScope` is cancelled only when the Activity finishes. `configChanges` covers rotation, font scale and locale (manifest line 40), and nothing calls `finish()`. On Android 12+ Back moves the root task to the background instead of finishing it, so the realistic triggers are Back on Android 8–11 or a system finish inside a 7–70 ms window. Note: the "two saves per tap" path mostly coalesces, because the second `save()` sees `pending != null` while the first launch hasn't started yet. Fix as A06 says (`CoroutineStart.ATOMIC` or an app-lifetime scope). |

### 2.2 MEDIUM findings I re-tested (weakest first)

| Id | Verdict | Evidence |
|---|---|---|
| CODE-01 (stale goal snapshot) | **QUALIFY → LOW** | Confirmed in code: `edit = g` holds a Goal value (GoalsUi.kt:64, 107) and Save writes `g.copy(...)` through `Goals.update` (GoalsUi.kt:311). Harm needs `Goals.automatic` to change that goal **while the edit sheet is open** (resume after midnight, Mark paid, payday arrives). Opening the sheet always takes the current goal. A narrow window, no money lost. |
| UX-003 (Set aside books less than the button says) | **QUALIFY → LOW** | Confirmed (EntrySheet.kt:920-923 label vs 993-996 `minOf`). But the sheet's hint line already says "X free to set aside" / "X set aside here, not in a goal" (EntrySheet.kt:367), and the toast states the booked amount. Inconsistent with the goal dialog, but not silent. |
| PERF-3 (exported MainActivity extras) | **CONFIRM mechanism, QUALIFY → LOW** | `handle()` / `QuickAdd.take` accept `payPlanned`/`quickAdd=warnOff` from any caller (MainActivity.kt:95-111, QuickAdd.kt:48-66). This needs a hostile app on the owner's phone that targets this one app, and with App lock on the payment waits for unlock. Real but unlikely for a single-user personal app. Fix together with PERF-1 (same intents). |
| PERF-9 (release trust chain) | **QUALIFY → LOW** | Workflow facts confirmed (`build.yml`: secret decoded for `main` and `claude/**`, tag-pinned actions, no failure when the secret is missing). The owner set the private signing secrets and builds since 1.0.35 are signed with them **[memory]**, so the live risk is a silent fallback if the secret is ever removed, not a current debug-key signature. |
| LOGIC-003 (keep-mode warning silent far below floor) | **CONFIRM** | `logic003_keepModeFarBelowFloorNoWarning`: KEEP 4.000, limit=0, counted=5000, over=true, alerts=0 (`check()` returns on `limit <= 0`, BudgetAlerts.kt:52). |
| LOGIC-005 (same euros in two goals) | **CONFIRM** | `logic005_twoGoalsSameEuros`: goals show 820 000 + 300 000 = 1 120 000 against 820 000 in Tagesgeld. |
| LOGIC-018 (count recurring counts a savings plan from a locked account) | **CONFIRM**, scope note | `logic018_…`: ETF plan of 200 € from Tagesgeld (Savings) → counted 20 000, left 80 000. This affects only users who turned the switch on (off by default **[memory]**). |
| LOGIC-011 / 020 / 010 | see D4 | |
| PROD-103, ARC-05, ARC-06 | **CONFIRM (code read, not re-run)** | The code paths match the cited lines. A05/A01/A03 tests are sound. |

No HIGH or MEDIUM finding was rejected outright. The common pattern is that HIGH severities were given without weighing exposure (ARC-02) or owner intent (PROD-101/102).

## 3. New findings (details in JSON)

| Id | Sev | Type | One line |
|---|---|---|---|
| RED-01 | MEDIUM | DEFECT | Set aside cap and "Free to spend" ignore the card debt paid from the account; after the card pay-off, free and spendable go negative (tested: asideRoom 3.000 while the card owes 500, then free −500, spendable −500) |
| RED-02 | MEDIUM | DEFECT | Moves ignore goal slices; an emptied account keeps the goal's money and can be archived with it (tested: canArchive=true, free −1.000 hidden, spendable short by 1.000) |
| RED-03 | MEDIUM | DESIGN_ISSUE | Travel mode leaves out a buy goal saved for the trip but includes savings-account goals; "Spent" dumps the whole trip goal into trip spending on one day (tested: trip budget 1.500 → −500 at once) |
| RED-04 | LOW | DESIGN_ISSUE | Budget › Chart compares month-to-date with the whole previous month (green "less" spending, red "less" money in, mid-month every month) |
| RED-05 | LOW | DESIGN_ISSUE | Recognition: first names override brands (Jack & Jones, Tim Hortons, Paul Hewitt, Emma, "Beitrag Jan"); Müller/Action/Primark/Bio Company/Lotto missing |
| RED-06 | LOW | RISK | During recovery, reminders keep posting from the partly read file and Mark paid is confirmed by a toast but only applied in memory (lost if a copy is restored) |
| RED-07 | LOW | DEFECT | The keypad caps at 7 whole digits, which blocks normal IDR amounts on + and in the calculator |

**Suggested cluster RC-RED-A (for synthesis):** "set-aside claims are not enforced or carried by balance-changing operations". It covers RED-01, RED-02, LOGIC-007, ARC-07, LOGIC-005 and UX-003. The fundamental fix is one core "free money of an account" function (after card debt, the plain part and goal slices), used by every cap, plus an explicit rule per operation (move, card pay-off, archive, deleting an income, cash count) for slices above the new balance.

## 4. Coverage-gap sweep (from source unless a test is named)

| Area | Status | Result |
|---|---|---|
| Categories screen | INVESTIGATED | `Ops.deleteCategory` moves entries, planned, recurring, owed refundCat and learned words consistently (Ops.kt:624-636). Limit ± in 10 € steps only. No new finding. |
| PayCards / PayApps | INVESTIGATED | Full brightness and keep-screen-on restored on leave (PayCards.kt:160-170); app launch falls back to Play Store; package-visibility `<queries>` match. No finding. Loyalty numbers sit in wallet.json/backups (low sensitivity). |
| Currencies / rates page | INVESTIGATED | RateDialog flip, pin and "Get today's rate" are fine; rates kept as "1 main = X". See RED-07 for the input cap. |
| Calculator | INVESTIGATED | Swap keeps the converted value; the price list scales to the currency. RED-07 applies. |
| Learned words | INVESTIGATED | Learning keys are the whole normalised text (Ops.learn). A one-off correction of a single word ("Amazon" → Gifts) becomes permanent for that word; a deliberate product choice, and the screen allows forgetting. No finding beyond PROD-109. |
| Cash counting UI | INVESTIGATED | Cash.setCounts/saveCount/move keep balance = count and set aside = saved pocket. Goals exclude cash. Nothing new beyond ARC-07/PROD-110. |
| Charts | INVESTIGATED | RED-04. |
| Recognition / Names quality | VERIFIED | `recognitionSweep`, 46 inputs → RED-05. |
| StockQuotes UI / background | INVESTIGATED | Morning job writes only `stock-quotes.json`; the app applies it. Depot money is locked, so price moves don't change spendable. No finding. |
| Large font scale | INVESTIGATED (static) | No `fontScale` handling. `EvenText`/`FitLine` shrink text that would cut words or amounts (down to 0.5×/0.4×), which partly undoes a user's larger system font. The wrap-up "Set aside" button is a fixed 48 dp with two lines (HomeScreen.kt:297). Can't be measured without a device; not raised as a finding. |
| Help / tour content | INVESTIGATED | Beyond stale paths (CODE-04/UX-012/PROD-111): Help says savings are "never" in the big number and travel makes "your savings" spendable. Both are inaccurate for goal money in travel mode (folded into RED-03). Help still names "Keep set aside" after PR 60 renamed it to "Keep" (falls under CODE-04). |

Interaction checks with **no** new problem found:
- Undo × migration: migrations run only in `load()`, never inside `update`.
- Undo × refreshDay: Undo can roll back an automatic booking made within its 5 s, but the next refreshDay books it again (processRecurring is idempotent from `nextDate`).
- Widget × app lock: already covered by PERF-12.
- Recovery × QuickAdd: quick actions wait in `QuickAdd.pending` until the normal UI shows.
- Depot × goals: depot cash can fund goals, but depots are locked.
- Currency switch × goals: ARC-01 group.

## 5. Tests run

- `/tmp/A10-run`: full core suite plus my scratch tests: **232 tests, 0 failures** (219 baseline + 13 A10). The A10 asserts document observed behaviour, so passing = reproduced.
- `A10RedTeamTest` (9 tests): D1 re-run, PERF-1 collision count, RED-01 card debt, RED-02 archive, RED-03 travel, RED-05 recognition sweep, LOGIC-003/005/018 re-tests. The key output lines are quoted in §2–3. Raw output: `core/build/test-results/test/TEST-app.simplewallet.core.A10RedTeamTest.xml` in the run copy.
- `A10SaveRaceTest` (A06 replica) on kotlinx-coroutines **1.7.3** and **1.9.0** (`-PcoVer=1.9.0`): the queued save is lost in both.
- Git history: `git log --format='%h %ai | %ci %s'`, `git show 9dc7601:/08828b6:/5510a11~1:` on Ledger.kt, Model.kt and Ops.kt (D1 window); `build.yml` and `app/build.gradle.kts` (release path, versionCode).

Re-run instructions: `agents/A10_RED_TEAM_tests/README.txt`.

## 6. Limitations

- No device: RED-04 (chart colours), RED-06 (recovery flow) and the font-scale notes are from source only.
- The lifecycle → coroutines version (1.7.3) is from knowledge, because google maven is blocked. I tested 1.7.3 and 1.9.0 to bracket it.
- How likely D1 data is to exist rests on the merge times plus "only main publishes latest". A manually sideloaded branch artifact from PR 57 can't be ruled out.
- Memory-sourced facts (marked **[memory]**) were not re-checked against GitHub (no access to repo secrets or releases).

## 7. Flags for other specialists

- **A03/A01:** RC-RED-A cluster. LOGIC-007 and ARC-07 are the same root cause as RED-01/RED-02.
- **A04:** RED-04 (chart colours mid-month); the Help text in RED-03; large font scale still unmeasured.
- **A06/A02:** fix PERF-1 and PERF-3 together (distinct actions or data, plus ignoring extras while recovery is pending, RED-06).
- **Synthesis:** severity changes proposed: ARC-02 HIGH→LOW–MEDIUM, PROD-101 HIGH→MEDIUM SUBJECTIVE/OPPORTUNITY, PROD-102 HIGH→MEDIUM, PERF-2 MEDIUM→LOW (Android 12+), CODE-01/UX-003/PERF-3/PERF-9 MEDIUM→LOW, LOGIC-011 kept as a DEFECT. LOGIC-020 and LOGIC-010 go to 10_UNRESOLVED_QUESTIONS.
