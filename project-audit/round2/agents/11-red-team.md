# Independent red-team review (RT)

Reviewer 11, working independently. I read only `PROJECT_MAP.md` and the brief. I did not read any other report, so every **Related** line names RT ids only. The consolidator should cross-link.
Code reviewed at HEAD `477e52c` (code identical to `08828b6`).

**How the tests were run.** Throwaway tests are in my own copy at `/tmp/rt-repo/core/src/test/kotlin/app/simplewallet/core/RedTeamTest.kt`. I ran them with `gradle ... :core:test --tests 'app.simplewallet.core.RedTeamTest'`. There are 10 tests: 9 fail on purpose (each one proves a finding) and 1 is a timing probe. Each test prints its numbers with an `RT ` prefix; the numbers are quoted below.

---

### RT-1: Correcting an account to the bank's real balance counts goal money twice
- Category: Logic problems
- Priority: HIGH
- Status: Confirmed bug
- Confidence: high
- Files: core/.../Ops.kt:166-175 (`setBalance`), core/.../Goals.kt:159-166 (`putIn` books a GOAL entry), core/.../Ledger.kt:31 (`GOAL -> -amount`), app/.../ui/EntrySheet.kt:351-352 (correction hint)
- Problem: "Put in" on a buy goal or an Every month goal books a `GOAL` entry. That entry takes the money out of the account balance in the app, but the real money never leaves the bank account. Reconciling means typing the bank's number into "Correct <account>". The app then books a `+ADJ` for the difference. The goal still holds its money, so it now exists twice. The correction hint ("Now X. Type the real balance.") never mentions money in goals.
- Why it matters: Comparing with the bank app is the most natural action in any budget app, and here it silently inflates the total by everything in goals. Over 3 years with several goals the error grows with every reconciliation.
- Evidence: test `correctionToBankBalanceDoublesGoalMoney`. Giro 3.000 €, 500 € put into a goal, then corrected to the bank's 3.000 €: `RT reconcile: giro=300000 goal=50000 total+goals=850000 (real money 800000)`.
- Fix: (a) Quick: in `setBalance` / the correction sheet, show "Bank balance (includes X € in goals)" and subtract `Goals.heldBy(d, g)[accountId]` from the typed target. (b) Real fix: see RT-16 / Big question 1 (goal money as a labelled part inside the account, like the saved part).
- Benefit: Reconciling can no longer create money.
- Complexity: S (a) / L (b)
- Dependencies: none
- Related: RT-2, RT-3, RT-16

### RT-2: Backups and safety copies without history lose the money held in goals
- Category: Bugs
- Priority: HIGH
- Status: Confirmed bug
- Confidence: high
- Files: core/.../Backup.kt:14-40 (`withoutHistory`), core/.../Goals.kt:40-42 (`heldBy` sums GOAL entries), app/.../WalletViewModel.kt:270 (safety copies use `safetyScope`)
- Problem: `withoutHistory` bakes each account's balance into its opening amount. That balance already has the goal money taken out. It then drops every entry up to the cut-off, including the `GOAL` entries, and a goal's money is the sum of its `GOAL` entries. After a restore the goal shows 0, and the money is in no account either. Owed money gets special handling in this function (`left` is recomputed); goals got none.
- Why it matters: The loss is silent. It hits Settings › Backup with "include history" off, and safety copies with scope 1 ("balances + this month") or 2 ("balances only"). Those safety copies are exactly what a user restores after an accident.
- Evidence: test `backupWithoutHistoryLosesGoalMoney`. `RT backup: total before=750000 goal held before=50000 | after restore total=750000 goal held=0`. That is 500 € gone.
- Fix: In `withoutHistory`, for each goal that holds money, keep its pre-cut GOAL entries collapsed into one GOAL entry per source account, dated on the cut-off day. Alternatively, turn the held amount into `potCents` and keep the account opening amount *including* it. Add a round-trip test: total plus goals must stay equal.
- Benefit: Restoring a backup can't lose money.
- Complexity: S
- Dependencies: none
- Related: RT-1, RT-16

### RT-3: Balance corrections never count as spending, so the "Spend up to" budget becomes too optimistic over time
- Category: Logic problems / Product improvements
- Priority: HIGH
- Status: Confirmed bug (by design, but wrong for the app's main promise)
- Confidence: high
- Files: core/.../Ledger.kt:400-430 (`computeMonthStats` counts only `OUT` minus refunds), core/.../Ops.kt:166 (`setBalance` books `ADJ`), core/.../Cash.kt:41 (`setCounts` = correction)
- Problem: Nobody logs 100 % of their spending: card fees, a forgotten coffee, cash. Over months the real way to catch up is "Correct balance" or "Count my cash" (the plain correction). Both book `ADJ`, and `ADJ` never reaches `spentCents`. In "Spend up to" mode the main number ("left this month") therefore shows *all* unlogged spending as money still available. Only Cash's optional `asEntry` path books it as spending.
- Why it matters: For a real person over 3 years, every correction makes the budget lie in the optimistic direction, and the budget is the core promise of the app. "Keep at least" mode doesn't have this problem because it is balance-based.
- Evidence: test `correctionsBypassBudget`. 300 € logged spending, then the bank shows 300 € less than the app: `RT correction: spent=30000 left=70000 balance=240000`. The balance is right, but the budget still says 700 € left instead of 400 €.
- Fix: When a correction *lowers* a spendable account in the current month, ask "Count the difference as spending? (Other / unlogged)". Default yes; it books an `OUT` in an "Unlogged" category. Make the same the default for cash counting.
- Benefit: The budget number stays honest even for imperfect loggers.
- Complexity: S-M
- Dependencies: none
- Related: RT-1, RT-17

### RT-4: Entering a forgotten expense with its real (past) date permanently shrinks savings
- Category: Logic problems
- Priority: MEDIUM
- Status: Confirmed bug
- Confidence: high
- Files: core/.../Ledger.kt:121-141 (`savedParts`: "whenever the balance drops below the saved part … it does not come back")
- Problem: The saved part is replayed in date order over the whole history. Suppose a backdated entry makes the balance at some past day drop below the saved part. Then the saved part is cut, and it stays cut even though the balance today is far above it. The same expense dated today leaves savings alone, so the result depends on which date was typed.
- Why it matters: "I forgot the dentist bill from last week" is a daily situation. Savings quietly shrink, and the money shows up as spendable, which encourages overspending. Edits to old entries can have the same effect years later.
- Evidence: test `backdatedExpenseShrinksSavings`. 2.800 € saved, salary on the 1st, then a 500 € bill dated 28 Nov versus dated today: `RT savedPart: before=280000 backdated=250000 datedToday=280000 balance both=450000/450000`.
- Fix: Clamp the saved part only to the *current* balance (`min(saved, balanceNow)`), not to every past low point. Alternatively, apply the drop only for entries *entered* after the low point (by id), not for entries dated into the past. Add a test that the order or date of entry doesn't change savings when the end balance is the same.
- Benefit: Savings stay put unless the user really used them.
- Complexity: S-M
- Dependencies: none
- Related: RT-7

### RT-5: A salary paid at month end fills the Every month goal of the month that is ending
- Category: Logic problems
- Priority: MEDIUM
- Status: Confirmed bug (calendar-month model clashes with German pay cycles)
- Confidence: high
- Files: core/.../Goals.kt:294-315 (`automatic` → `putIn(..., t.date)`, line 310), core/.../Goals.kt:235-246 (`monthEnd` keeps for `MonthKey.of(last)`)
- Problem: Payday filling dates the Put in on the income's date. In Germany a salary usually arrives between the 25th and 31st, and it is meant for the *next* month. The put-in therefore counts for the ending month and is kept for that month on the 1st. The goal then shows "0 of target" for almost the whole month the salary was meant for, and only fills on the last days.
- Why it matters: The newest feature (PR 57) looks broken every month for its main user's pay cycle.
- Evidence: test `endOfMonthSalaryFillsWrongMonth`. Salary on 28 Nov fills 200 €, and on 2 Dec: `RT monthly goal on 2 Dec: progress=0 keptMonth=2026-11 kept=20000 reached=false`.
- Fix: Add a "budget month starts on payday" setting (one number, 1–31) used by monthly goals, `monthStats` and the wrap-up. Alternatively, let payday filling count an income dated within N days of month end for the next month.
- Benefit: Monthly goals and the budget match how the user is actually paid.
- Complexity: M
- Dependencies: none
- Related: RT-6

### RT-6: Deleting an income that filled a goal leaves the goal money; entering it again fills twice
- Category: Bugs
- Priority: MEDIUM
- Status: Confirmed bug
- Confidence: high
- Files: core/.../Ops.kt:60-78 (`deleteTx` removes only the `in:<id>` savings part), core/.../Goals.kt:300-315 (payday Put in has `sourceId = goal id`, no link to the income)
- Problem: Payday Put in entries are not linked to the income that caused them. Deleting the income (for example a wrong amount, deleted and typed again after the 5-second Undo is gone) leaves the 200 € in the goal. The new income entry has a new id, so it fills again.
- Evidence: test `deletedIncomeKeepsPaydayFill`. `RT payday after delete+re-add: goal held=40000 incomes=1`.
- Fix: Tag payday Put ins with `sourceId = goal id` plus a link such as `title = "pay:<incomeId>"`, or add a field. When `deleteTx` removes an income, also give its payday parts back (as it already does for `in:<id>`).
- Benefit: Goal money always follows the income that caused it.
- Complexity: S
- Dependencies: none
- Related: RT-5

### RT-7: In "Keep at least" mode, past months (and last month's wrap-up) change when money is put aside today
- Category: Logic problems
- Priority: MEDIUM
- Status: Confirmed bug (documented approximation, but its effect is large)
- Confidence: high
- Files: core/.../Ledger.kt:217-224 (`spendableOn`: "saved parts are taken as they are now"), core/.../Ledger.kt:430-437 (`limitFor`), core/.../Ops.kt:608-619 (`pendingWrapUp`)
- Problem: A past month's limit is `spent + spendableOn(monthEnd) − keep`, and it uses *today's* saved part. Putting 1.500 € aside today rewrites November: the limit drops from 2.000 € to 500 €. Last month's wrap-up therefore depends on what you do today, and payday filling of savings-account goals with protect can flip it by itself.
- Evidence: test `keepModePastMonthMovesWithToday`. `RT keep past month: Nov limit before=200000 left=180000 | after putting aside today: limit=50000 left=30000`.
- Fix: Compute the saved part as of the date, which the `savedParts` replay can already produce per date. Better still, freeze a month's result once the month is over (store `MonthResult` in data when the wrap-up is shown).
- Benefit: Past months stop changing on their own.
- Complexity: M
- Dependencies: RT-4 (same replay code)
- Related: RT-4

### RT-8: A device clock that jumps forward once leaves damage that doesn't heal when the clock is right again
- Category: Logic problems
- Priority: MEDIUM
- Status: Potential risk (core part confirmed by test)
- Confidence: medium
- Files: core/.../Ops.kt:195-224 (`processRecurring`, guard 1000), app/.../WalletViewModel.kt:251-262, 266-289 (safety copies by name and date), core/.../Backup.kt:49-53 (`safetyDue`), core/.../Ops.kt:633 (`dismissWrapUp` stores the month), core/.../Goals.kt:235 (`monthEnd`)
- Problem: Every "what is due" decision uses `LocalDate.now()` and stores forward-moving watermarks. One app open with the clock wrong, say 2030 (a manual date change for a game, a wrong network time, a bad backup restore of settings), does all of this:
  - It books every recurring payment and income up to 2030, plus share-owed entries.
  - It moves every `nextDate` to 2030.
  - It runs Goals month-end, and it writes `lastSeenMonth`, `lastBackupAt`, card `paidMonth`, and a safety copy named `copy-2030-…`.
  
  When the clock is right again, those entries sit as about 37 "Coming up" items per recurring payment, frozen at the old amounts. Routine safety copies stop, because the newest copy is "2030", so `safetyDue` is false until 2030. The backup reminder and the wrap-up stay silent.
- Evidence: test `clockJumpForward`: `RT clock: bills booked=37 next=2030-01-15`. The safety-copy and backup-reminder effects are from code reading only.
- Fix: Keep a `maxSeenDay` in data. If `today` is more than about 40 days past it, ask "The date jumped to … Book N payments?" before backfilling. Also ignore safety copies dated in the future when choosing `last`.
- Benefit: One wrong clock can't quietly corrupt years of schedule and switch off safety copies.
- Complexity: S-M
- Dependencies: none
- Related: RT-15

### RT-9: The daily reminder alarm is re-armed on every app resume and can keep being pushed to "tomorrow"
- Category: Bugs
- Priority: MEDIUM
- Status: Potential risk (needs device check)
- Confidence: medium
- Files: app/.../MainActivity.kt:108-128 (`onResume` → `reminders()` → `schedule`), app/.../Reminders.kt:47-56 (`setInexactRepeating`, next 9:00), app/.../Reminders.kt:150-157 (snooze uses `set`)
- Problem: `schedule()` runs on every resume and every + sheet open (`refreshDay` doesn't call it, but `onResume` does). It replaces the existing alarm and sets the first trigger to "the next 9:00". An inexact repeating alarm may be delivered up to 75 % of its interval late, and Doze defers it further. If the user opens the app after 9:00 but before the deferred alarm has fired, today's check is cancelled and moved to tomorrow. A daily user who opens the app in the morning may get the check late or not at all. Snooze uses inexact `set()`, so "3 h" can become about 5 h.
- Why it matters: The heaviest users get the least reliable "Tomorrow: Rent" notes, and the failure is invisible.
- Evidence: code as above. Android documents that setting an alarm with the same PendingIntent cancels the earlier one. On-device timing is not verified.
- Fix: Schedule only when no alarm exists (`PendingIntent.getBroadcast(..., FLAG_NO_CREATE) == null`) or when the setting changed. Alternatively, run the reminder check on app open as well (it only reads the file), or move to WorkManager periodic work. Use `setAndAllowWhileIdle` for snooze.
- Benefit: Reminders arrive reliably.
- Complexity: S
- Dependencies: none
- Related: none

### RT-10: Update and phone-move traps: silent debug-key fallback, and the in-app promise about Google backup
- Category: Architecture / Security
- Priority: MEDIUM
- Status: Potential risk
- Confidence: medium
- Files: app/build.gradle.kts:22-37 (falls back to `debug-shared.keystore`, password "android"), .github/workflows/build.yml:21-29, app/.../Updater.kt:83-98, app/.../ui/SettingsScreen.kt:640, app/src/main/res/xml/backup_rules.xml, data_extraction_rules.xml
- Problem:
  1. If the signing secret is missing, the release build signs with the public debug key **without failing**. This can happen after a secret rotation, a repo transfer or rename, or someone running the workflow on a fork. An APK signed with a different key can't install over the current one. The updater then downloads it and Android refuses it, and the only way forward is uninstall, which deletes `wallet.json` and the safety copies.
  2. Settings says "Android's backup to your Google account copies it too … so a new phone can get it back". The app is sideloaded from GitHub. New-phone setup only reinstalls Play apps. Whether the data is restored when the APK is installed by hand later is unverified, and it is bound to the signing certificate.
  3. `versionCode = GITHUB_RUN_NUMBER`. Renaming or recreating the workflow resets the number, and every later update becomes a "downgrade" that won't install.
- Why it matters: Each of these ends in "uninstall to continue", which means data loss unless the user has a recent manual backup.
- Evidence: code as quoted. The CI secrets in use are not visible from here.
- Fix: Make CI fail when `SIGNING_KEYSTORE_B64` is empty on `main`. Record the certificate SHA-256 in the release notes, and have the updater compare it with the installed signature (`PackageManager.getPackageArchiveInfo(..., GET_SIGNING_CERTIFICATES)`) before offering Install. Derive versionCode from a counter that can't reset (for example `git rev-list --count HEAD` plus an offset). Change the Settings text to "a manual backup file is the safe way to move phones".
- Benefit: Updates and phone moves can't force an uninstall that wipes data.
- Complexity: S
- Dependencies: none
- Related: none

### RT-11: The whole wallet is serialised on the main thread on every change; it grows forever with no archiving
- Category: Performance / Architecture
- Priority: MEDIUM
- Status: Confirmed (measured on JVM; phone numbers estimated)
- Confidence: medium
- Files: app/.../WalletViewModel.kt:329-342 (`set`: `WalletJson.write(d)` before the IO launch), app/.../WalletViewModel.kt:43, 84-106 (`load()` on the main thread), core/.../Json.kt
- Problem: Every `update` and `remember` serialises the full document on the main thread. That includes small things like the last kind used or the last currency picked. Cold start parses it on the main thread too. Nothing ever closes or archives a year.
- Evidence: test `scaleThreeYears` builds a heavy 3-year user: 6 entries a day, 6.438 entries, 60 subscriptions, 5 goals. On a desktop JVM: `json bytes=687825`, `write 39 ms`, `read 44–116 ms`, `ledger total+month 19–22 ms`, `withoutHistory 11–13 ms`. A mid-range phone is typically 3–8× slower. That is roughly 150–300 ms of main-thread work per tap at year 3, and a visible pause at start. The core calculations themselves are fine: Goals.automatic 0.3 ms, addTx 0.04 ms, 12 months of stats 8 ms.
- Fix: Move `WalletJson.write` into the IO coroutine (the data is immutable, so this is safe). Coalesce writes (debounce about 300 ms, always flush in `onStop`). Load in the background with a splash. Longer term: a yearly "close the books" step (like `withoutHistory`, but keeping a read-only archive file per year).
- Benefit: The app stays smooth in year 3 and beyond.
- Complexity: S (move off main) / M (archive)
- Dependencies: RT-2 (the archive must not lose goal money)
- Related: RT-15

### RT-12: Foreign amounts without a saved rate are silently converted 1:1 (¥1.500 becomes 1.500 €)
- Category: Bugs
- Priority: LOW
- Status: Confirmed bug (hard to reach through the current UI)
- Confidence: high
- Files: core/.../Ledger.kt:47 (`toMain`: "1:1 if there is none"), core/.../Ops.kt:205-215 (`processRecurring` uses `mainAmount`), core/.../Ledger.kt:483-490 (`perMonth`), core/.../Ops.kt:361-363 (cards *do* skip when there's no rate)
- Problem: When a recurring payment's currency has no rate, `processRecurring` books the foreign number as main-currency cents, without even an `fx` record. Yen count as 100, so ¥1.500 is booked as 1.500,00 €. The recurring form blocks saving without a rate (RecurringScreen.kt:452-453, "needs a rate first"), but a hand-edited or restored file, or any future path that drops a rate, reaches it. Card pay-offs already guard this case explicitly ("try again later").
- Evidence: test `recurringWithoutRateBookedOneToOne`. `RT fx-less recurring: booked 150000 main cents, fx=null, perMonth=150000`.
- Fix: In `processRecurring`, skip (and don't advance `nextDate` for) a payment in a currency without a rate, as `processCards` does, and show "Rate needed for …". Make `toMain` return null and force callers to decide.
- Benefit: Removes a landmine that can book thousands of euros by mistake.
- Complexity: S
- Dependencies: none
- Related: RT-13

### RT-13: After switching the main currency, buy and Every month goals can no longer be filled
- Category: Bugs
- Priority: LOW
- Status: Likely bug
- Confidence: medium-high
- Files: core/.../Goals.kt:105-111 (`sources`: only accounts with `currency == null || == main`), core/.../Ops.kt:396-401 (`switchMainCurrency` turns every old-main account into "kept in old")
- Problem: After moving from EUR to CHF, for example, every existing account is "kept in EUR", so `sources()` is empty. Put in has no account to take money from. Payday filling quietly does nothing, because `putIn` returns the data unchanged when `fromId` isn't a source. No message is shown.
- Evidence: code reading. The two filters are incompatible after a switch.
- Fix: Allow sources in any currency and convert at the saved rate, keeping the native amount in `fx` as `withFx` already does. Alternatively, at least tell the user why Put in is empty.
- Complexity: S-M
- Dependencies: none
- Related: RT-12, RT-16

### RT-14: Shared recurring payments create a new owed item per person per payment, forever
- Category: Product improvements
- Priority: LOW
- Status: Likely bug (design)
- Confidence: high
- Files: core/.../Ops.kt:216-231 (`addShareOwed` on every booking)
- Problem: A family plan shared with 4 people creates 48 "owes you" items a year, about 150 in 3 years. Each one must be ticked off one by one, and the unticked ones inflate "after all" and Coming up. Friends usually pay irregularly or in lump sums.
- Fix: Keep one running owed balance per person and share. A new payment adds to it, and a payback lowers it (partial paybacks already exist).
- Complexity: M
- Dependencies: none
- Related: none

### RT-15: Hidden single-writer assumption, and failures that are silently swallowed
- Category: Architecture
- Priority: LOW
- Status: Potential risk
- Confidence: medium
- Files: app/.../WalletViewModel.kt:256 (`catch (e: Exception) { data }` around all booking), app/.../WalletViewModel.kt:359 (same for goals), app/.../WalletViewModel.kt:329-342 (whole-file last writer wins), AndroidManifest.xml (MainActivity has no `launchMode`)
- Problem:
  1. If `processRecurring` or `processCards` ever throws (a future bug or odd data), *no* recurring payment or card is booked again, on every open, and nothing tells the user.
  2. Persistence assumes exactly one in-memory owner. A second `MainActivity` instance is possible: a notification `NEW_TASK|SINGLE_TOP` intent while another activity is on top creates a new instance and a new ViewModel. So is any future background writer, such as a widget or a payday worker. Either one silently overwrites the other's changes, because there is no version or mtime check.
- Fix: Catch per item and show "1 payment couldn't be booked". Set `launchMode="singleTask"`. Store a `rev` counter in the file and refuse or merge when the on-disk `rev` is newer than the one loaded.
- Complexity: S
- Dependencies: none
- Related: RT-8, RT-11

### RT-16: Goals that take money out of balances duplicate the saved-part mechanism and cause RT-1/2/13
- Category: Architecture / Subjective design recommendation
- Priority: MEDIUM
- Status: Subjective design recommendation
- Confidence: medium
- Files: core/.../Model.kt:28 (`GOAL` kind), core/.../Goals.kt (335 lines), core/.../Ledger.kt:117-141 (saved part)
- Problem: The app already has "money set aside inside an account" (saved part, `SAVE` entries): it stays in the balance, but it isn't spendable. Goals added a second, different idea: money that is in *no* account. That second idea is what breaks reconciliation (RT-1), lossy backups (RT-2) and currency switches (RT-13). It also needs `INTERNAL` entries, `potCents` for older data, `giveBack`, and three goal kinds.
- Fix: Model goal money as a *labelled saved part*: `SAVE` entries with `sourceId = goalId`. Balances then match the bank, and the "spendable" maths already excludes the money. A goal's progress is the sum of its labelled saves. "Spent" becomes un-save plus `OUT`.
- Benefit: About half of Goals.kt goes away, and the three bugs above disappear structurally.
- Complexity: L (needs a data migration)
- Dependencies: none
- Related: RT-1, RT-2, RT-13

### RT-17: The app has no notion of "the bank is the truth", so drift grows over the years
- Category: Product improvements
- Priority: MEDIUM
- Status: Subjective design recommendation
- Confidence: medium
- Files: core/.../Ledger.kt:80-90 (`balances` = opening + all entries since setup), core/.../Ops.kt:166
- Problem: Balances are derived from opening amounts plus every entry since setup. Nothing says when an account last matched reality. Recurring payments are booked "on their day" whether or not the bank really took them. Edits or deletes of years-old entries silently change today's balance. Corrections pile up as "Balance corrected" entries that count nowhere (RT-3). After 3 years the user can't tell whether a number is right.
- Fix: Add a light "Checked" step per account. Store `checkedOn` and `checkedCents`. On Home, show "checked 12 days ago". Turn the difference into "unlogged spending" (RT-3). Warn when an edit changes a balance before its last check.
- Benefit: Trust in the numbers, which is the whole reason the app exists.
- Complexity: M
- Dependencies: RT-1, RT-3
- Related: RT-3, RT-16

---

## Disagreements

None recorded. As instructed, I did not read the round-1 reports, so I can't agree or disagree with them.

## Big questions for the owner

1. **Where does goal money live?** Today it is outside every account (RT-1, RT-2, RT-13, RT-16). Do you think of a goal as a pot *inside* your bank account, the way your bank's "Spaces" or "Unterkonten" work? If yes, goals should be labelled saved parts, and a whole class of bugs disappears.
2. **What is the truth: your bank balance or your log?** If it's the bank, the app needs a first-class "check against bank" step whose difference counts as spending (RT-3, RT-17). If it's the log, every forgotten coffee makes the budget lie.
3. **When does your money month start?** With a salary at month end, calendar-month budgets, monthly goals and wrap-ups are all off by about a month (RT-5). A single "month starts on payday" number may be worth more than any Look setting.
4. **Feature freeze?** There were 57 PRs in 3 days. The data model changed with almost every PR, migrations are flags inside Settings, and `VERSION=1` is never read. Would you accept two weeks of "no new features, only data safety" (RT-2, RT-8, RT-10, RT-11, RT-15)?
5. **Which half of the Settings would you delete?** About 87 settings fields, many of them style variants (Coming up style, Recurring total style, Money summary style, Paid style, Fx style, colours…). Each one doubles the screens to test. My candidates to remove (subjective): the three summary styles, PaidStyle, FxStyle, plusFollowsShown/plusMoreOpen, the calculator's Home/Travel buttons.
6. **Do you really want privacy (no-history) backups?** They are inherently lossy (RT-2) and make restored budgets differ from the originals. An encrypted full backup may serve the same goal more safely.

## Not checked / limits

- No device or emulator. Android behaviour (RT-9 alarm timing, RT-10 restore at install, RT-15 second activity instance) is from code and platform documentation only. Performance on a phone is estimated from JVM timings (RT-11).
- I didn't review in depth: UI layout and visuals, Tr.kt German texts, Recognition dictionary quality, StockQuotes parsing, Pay & cards, the cash-pocket UI, App lock cryptography (I only skimmed it: PBKDF2 20k, 4 digits, and a lockout based on the device clock that can be bypassed by changing the clock).
- Locale: core formatting is locale-safe (`Locale.ROOT`/GERMANY, `lowercase()` is ROOT). One exception is `ui/Rows.kt:40,42` `String.format("%02d.%02d.")` without a Locale, which prints non-Latin digits under Arabic or Persian system locales. This is low impact for this user, so it is not raised as a finding.
- Rounding drift: amounts are stored as Long cents with the foreign amount kept per entry, so there is no cumulative drift. Switching the main currency back and forth changes limits and planned amounts by at most about 1 cent per switch. Long overflow is not reachable: the keypad allows at most 7 integer digits.
- Rate fetch racing a main-currency switch (`refreshRates` captures the base currency before the network call) is theoretically possible but needs a switch within about 8 s. It is not raised.
- Throwaway tests: `/tmp/rt-repo/core/src/test/kotlin/app/simplewallet/core/RedTeamTest.kt`. They are not in the repo.
