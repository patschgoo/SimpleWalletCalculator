# Product & Feature review (PROD)

Reviewer scope: whether the app does the user's core job (replace the German Notes money list), how heavy it has become, which concepts overlap, what is missing, and how the daily and monthly flows go. Read-only on the repo at HEAD 08828b6. Two throwaway core tests were run in `/tmp/prod-repo` (ProdGoalTest, ProdOwedTest). Their output is quoted below.

## Core job vs. feature map (summary)

| User wish (from the Notes list) | Where it lives now | Verdict |
|---|---|---|
| Log amount + what for | + sheet: keypad, "What for?", category guessed (EntrySheet.kt:589-645) | Strong. Best part of the app |
| Categories with icons | 28 spending + money-in categories, 5 flags each (Model.kt:123-140) | Done, but the flag model is heavy |
| Balance per account + total | Home account cards + Total; Money › Net worth | Done, but goals now break "balance = bank balance" (PROD-1) |
| Spending limit vs savings | Spend up to / Keep at least / Count recurring switch | Done; 3 ways to budget |
| Monthly reset keeping balances | WrapUpCard (HomeScreen.kt:283) | Done |
| Savings target | Goals (3 kinds) + saved part + Savings accounts + locked + cash Saved pocket + income split + wrap-up "Put aside" | Overbuilt: 7+ ways to "save" (PROD-3) |
| Upcoming dated expenses | Planned (Money) + + sheet with a later date | Done, two entry routes (PROD-6) |
| Expected money (tax refund) | Owed with lent=false | Done, but shares a model with debts, which causes PROD-2 |
| Debts others owe | Lent on + / Owed | Done |
| ~40 subscriptions | Recurring page: pause/skip/end, per month/year, shares | Strong |
| ~1800 salary | Recurring income, auto-booked | Done. Booked blind (PROD-9) |
| Cash by denomination | CashPockets (two pockets) | Done |
| Trade Republic cash + shares | DEPOT account with cash + stocks, live Yahoo prices | Done |
| Light/dark | Settings › Theme | Done |
| FEW settings | ~70 user choices (PROD-4) | Not met |

Extras beyond the wish list: multi-currency with 12+ currency settings, travel mode with a trip budget, currency calculator (with buttons on Home and the Travel card), Pay & cards (launch wallet apps, loyalty barcodes), hidden items, rounding, 7 "look" pickers, Screens memory per view, self-updater, app lock with 6 sub-options, safety copies with 4 sub-options.

## Daily flow: "log a coffee" (from code)

1. Unlock the phone, find the app icon, open it. With App lock on, enter the PIN or use biometrics (AppLock.kt). Nothing outside the app adds an entry: no widget, no app shortcut, no Quick Settings tile (AndroidManifest.xml has only the launcher activity). See PROD-5.
2. Tap + (the center tab). The sheet opens on Spent (or on the last type if `plusRemembers` is on). The custom keypad is open.
3. Type 3,50 on the keypad.
4. Tap "What for?". The system keyboard opens and the custom keypad hides (EntrySheet.kt:792 `!imeOpen`). Type "Bäcker". The category is guessed live (EntrySheet.kt:597-600).
5. Account and date are shown in one summary line, defaulting to the default account and today (EntrySheet.kt:663-672).
6. Tap Save. A toast with Undo appears (WalletViewModel.kt:346-354).

That is 4 taps plus typing, which is good. The friction is all before step 2 (PROD-5), plus small things: a coffee paid in cash needs "Change" → account sheet → Cash → Done, which is 3 more taps. Nothing remembers that "Bäcker" is usually paid in cash. The learned words store only the category (Ops.learn, Ops.kt:81).

## Monthly flow: payday and month end

- **Payday.** Recurring income is booked automatically on its date at the fixed amount (Ops.processRecurring, Ops.kt:195-225). There is no step to confirm it. An optional fixed "to savings" split runs (Recurring.saveCents). Separately, a goal can "On payday, put in" (GoalsUi.kt:270; Goal.payCents). If the salary arrives late or is a different amount, the app is wrong until the user finds and edits the booked entry (PROD-9).
- **Bills.** All ~40 recurring payments auto-book as BILL. By default they are not in the limit (`limitCountsRecurring=false`, Model.kt:274).
- **Month end.** On the first open of the new month, the WrapUpCard (HomeScreen.kt:283-313) shows spent vs. limit and offers "Put aside <leftover>" into the default account's saved part. This only works in "Spend up to" mode with a PART default account (Ops.kt:608-620). It does not offer the goals, the Savings account or the "Keep at least" users. Then Got it.
- **Reconcile with the bank.** The user opens an account → "Correct balance" (Sheets.kt:460) → types the bank figure. An ADJ "Balance corrected" is booked, which is not spending (Ops.kt:173). Counting cash books the difference as spending instead (Cash.kt:65). See PROD-1 and PROD-8.

---

### PROD-1: "Put in" to a goal takes money out of the account balance, so app balances no longer match the bank, and correcting them double-counts
- Category: Logic problems
- Priority: HIGH
- Status: Confirmed (test/command proves it)
- Confidence: high
- Files: core/src/main/kotlin/app/simplewallet/core/Ledger.kt:33, core/src/main/kotlin/app/simplewallet/core/Model.kt:24-29, app/src/main/java/app/simplewallet/ui/GoalsUi.kt:359, core/src/main/kotlin/app/simplewallet/core/Ops.kt:166-174, app/src/main/java/app/simplewallet/ui/MoneyScreen.kt:68-72
- Problem: Since PR 57, Put in on a "Something to buy" or "Every month" goal books a GOAL entry with `effect = -amount` on the source account. The money disappears from the account balance, from Total, and from "Net worth today". In reality it is still in the Girokonto. The account sheet does not say that part of the real balance is in goals. "Set balance" (the user's natural way to match the bank) then books the goal money a second time.
- Why it matters: The whole point of the app is "balance per account + total" that matches the Notes list and the bank. After the first Put in, the Giro shown in the app is lower than the banking app with no explanation. "Net worth today" also leaves out money the user owns. Fixing the balance by hand silently creates money.
- Evidence: ProdGoalTest (in /tmp/prod-repo). Giro opening 1000,00 €, Put in 300 € to a buy goal → `balance k1=70000 total=70000 held=30000`. Then `Ops.setBalance(d,"k1",100_000)` → `after set balance: k1=100000 held=30000 total+goal=130000`. That is 1300 € of wealth from 1000 € of real money. UI text at GoalsUi.kt:359: "Leaves the account and is only in the goal. It doesn't count in your total."
- Fix: Model goal money as earmarked inside the account (like the saved part or a SAVE entry) instead of as an outflow. The balance stays equal to the bank balance, and only "spendable" drops. If keeping the outflow model, then (a) show "incl. X in goals" on each account card and in the account sheet, (b) make Set balance compare against balance + goal money held from that account, and (c) add goal money to "Net worth today".
- Benefit: Restores trust in the one number the user checks against the bank, and removes a silent double-count.
- Complexity: M

### PROD-2: Money › "+ Add planned or owed money" › "I'll get money" for a person books the payback as Income (Salary)
- Category: Logic problems
- Priority: MEDIUM
- Status: Confirmed (test/command proves it)
- Confidence: high
- Files: app/src/main/java/app/simplewallet/ui/Sheets.kt:138-141,234, core/src/main/kotlin/app/simplewallet/core/Ops.kt:102-105,111-124
- Problem: The Money-tab form invites "Who or what? e.g. Hans" but always creates `Owed(lent=false)`. When "Got it" is tapped, settleOwed books an IN entry. Its category is guessed from the name and falls back to `MoneyIn.SALARY`. Only the + sheet's "Lent" creates `lent=true`, which is booked as REPAY (not income). Two paths for "Hans owes me 50 €" give different accounting.
- Why it matters: Paybacks from friends inflate "Income" in Budget › Money in and in the charts. Owed money that never left your account (you paid for Hans's dinner, he owes you) is a very common case, and the form placeholder points straight at it.
- Evidence: ProdOwedTest: `Ops.addOwed(d,"Hans",5000,...)`, then `settleOwed` → `OWED kind=IN cat=income asIncome=true`.
- Fix: Split the form's "I'll get money" into two clear choices: "Someone owes me" (a person; payback = REPAY, not income) and "Money I expect" (refund or tax back; category picked). Or default a person-like name (Recognition.peopleOf already exists) to a non-income money-in category such as "Paid back".
- Benefit: Correct income figures, and one consistent meaning for "owed".
- Complexity: S

### PROD-3: Seven overlapping ways to "save" money; the core concept is hard to explain
- Category: Product improvements
- Priority: HIGH
- Status: Suggestion (subjective)
- Confidence: high
- Files: core/src/main/kotlin/app/simplewallet/core/Model.kt:32-40 (SavingsMode), :76 (locked), :86-87 (cash pockets), :170-172 (recurring saveCents), :431-479 (Goal, 3 kinds), :271-276 (KEEP mode); app/src/main/java/app/simplewallet/ui/Sheets.kt:442-453,513; core/src/main/kotlin/app/simplewallet/core/Ops.kt:608-631 (wrap-up Put aside); app/src/main/java/app/simplewallet/ui/EntrySheet.kt:709 (income split)
- Problem: Money can be "saved" by: (1) the saved part inside an everyday account (Put aside / Take out), (2) a Savings account (SavingsMode.WHOLE), (3) the "Counts for spending" lock on any account, (4) the cash "Saved" pocket, (5) a goal (buy / every month with "keeping" / savings account), (6) the income split "How much goes to savings?" on + and on recurring income, (7) the wrap-up "Put aside" leftover. "Keep at least X" is an 8th, budget-level variant, and Travel mode undoes 2+3. Several of these interact: an every-month goal "keeps" money into (1), and Travel mode makes savings spendable again (Ledger.kt:259,282). The Help FAQ needs separate answers for the saved part (Help.kt:107) and goals (Help.kt:109), and the goals answer is already stale (PROD-7).
- Why it matters: The user asked for "simple smart". A new user cannot tell what "Saved", "Keeping", "Locked", "Savings", "in goals" and "Kept" each mean. Every new savings feature has had to be reconciled with the others in code (Goals.kt is 335 lines), and that is where bugs like PROD-1 come from.
- Evidence: The terms visible in the UI include "Saved in this account" (Sheets.kt:442), "Counts for spending / Locked" (Sheets.kt:513), "Keeping" (BudgetScreen), "Kept this month" and "went into keeping" (GoalsUi), "Saved" pocket (CashPockets.kt:61), "To savings" (EntrySheet.kt:716), "Put aside" (wrap-up and account sheet), "+ X in goals" (HomeScreen.kt:105).
- Fix: Collapse to two ideas. (a) **Spendable vs. not**: every account is either spending or savings (drop the separate lock flag; a depot is automatically "not spendable"). (b) **Goals as earmarks**: a goal earmarks money inside any account (this replaces the saved part, the cash Saved pocket, the "keeping" mechanics and the wrap-up "Put aside"). The income split and payday filling become "fill goals on payday". Keep "Keep at least" only as a budget mode label.
- Benefit: One mental model ("this money is for X"), fewer code paths, and simpler Help.
- Complexity: L

### PROD-4: About 70 user choices in Settings, against the stated wish for "FEW settings"; several are settings about settings
- Category: Product improvements
- Priority: HIGH
- Status: Suggestion (subjective)
- Confidence: high
- Files: app/src/main/java/app/simplewallet/ui/SettingsScreen.kt (22 ToggleRow, 20 Segmented, 5 QuickSwitch, 14 NavRow, 7 ColourChoice), app/src/main/java/app/simplewallet/ui/ViewsUi.kt:83-110, core/src/main/kotlin/app/simplewallet/core/Model.kt:255-400
- Problem: Settings has 11 fold sections. Currency alone has main, "next to main", "show amounts in", "+ compares with shown", "new entries start in" (4 options plus a fixed pick), favourites on +, "also for recurring", list style, exchange rates, "ask when rate older than", calculator, plus buttons on the Travel card and on Home. Looks: Home shows, Coming up style, Recurring total style, Money summary style, Money lists style, "Paid" button style, date style, show account in Recent, two rounding rows, coloured account icons, coloured category icons, in/out/over/minus/goal colours, accent plus a custom hue. Screens (ViewsUi.kt) adds Remember vs. Start fresh plus 7 defaults with per-view "Remember this" pins, including whether *Settings sections* start open (Views.SETTINGS). Backup has 4 + 4 sub-options. Privacy has 6.
- Why it matters: Each choice was a reasonable request on its own, but together they make Settings the biggest screen (810 lines), double the test surface, and leave many states the user will never see. Preview dialogs (LookPreview.kt, 274 lines) exist only to explain the choices.
- Evidence: `grep -c` counts above. The Settings data class has more than 80 fields (Model.kt:255-400).
- Fix: Pick one default per look choice and remove the others (keep Theme, Accent, Language, Hide amounts, Rounding). Move all currency options behind one "I use other currencies" switch, off for a EUR-only user. Remove Settings › Screens (always remember, Budget always returns to this month). Collapse backup to Back up / Restore / reminder, with safety copies always on. Target: under 20 visible choices.
- Benefit: Matches the original brief, shrinks the code, and makes each remaining setting findable.
- Complexity: M

### PROD-5: No way to log spending without opening the app (no widget, app shortcut or Quick Settings tile)
- Category: Missing features
- Priority: HIGH
- Status: Likely (code reading, high confidence)
- Confidence: high
- Files: app/src/main/AndroidManifest.xml:39-48 (only the MAIN/LAUNCHER activity; no `<receiver>` for AppWidgetProvider, no TileService, no `android.app.shortcuts` meta-data), app/src/main/res/xml/ (only backup_rules, data_extraction_rules, file_paths)
- Problem: The fastest path to logging is: open the app, unlock (with App lock), tap +. There is no launcher long-press shortcut "Add spending", no home-screen widget showing "Left this month" with a + button, and no QS tile.
- Why it matters: Logging at the till is the daily habit the app depends on. Missed entries are why balances drift and why the user needs "Correct balance". Every competitor (and the Notes app the user came from) is one tap from the home screen.
- Evidence: Manifest contents. `grep -rn "AppWidget\|TileService\|shortcut"` finds nothing.
- Fix: Step 1 (S): a static app shortcut `shortcuts.xml` "Add spending" that deep-links to `Entry.New(fromPlus=true)` (the existing draft and App lock gates still apply). Step 2 (M): a Glance widget with "Left this month" plus a + button (respect `hideAmounts` and App lock by showing •••).
- Benefit: Fewer missed entries, and a budget glance without opening the app.
- Complexity: S (shortcut) / M (widget)

### PROD-6: Planned, expected, owed, lent, recurring and "dated later" are six entry concepts spread over three entry points
- Category: Inconsistencies
- Priority: MEDIUM
- Status: Suggestion (subjective)
- Confidence: high
- Files: app/src/main/java/app/simplewallet/ui/EntrySheet.kt:933-941 (+ with a later date or "Later, no date" → Planned/Owed), app/src/main/java/app/simplewallet/ui/Sheets.kt:133-150 (Money › "+ Add planned or owed money", system keyboard, no currency), app/src/main/java/app/simplewallet/ui/EntrySheet.kt:324 (Lent on +), app/src/main/java/app/simplewallet/ui/EntrySheet.kt:688-697 (the "Make it recurring →" link), app/src/main/java/app/simplewallet/ui/Help.kt:105
- Problem: A future payment can be made on + (Spent + later date, which becomes Planned) or on Money (I'll pay). Expected money can be made on + (Received + later date, which becomes Owed lent=false with a refund category) or on Money (I'll get money, same model but no category picker). A debt can be made on + (Lent, REPAY) or on Money (Owed lent=false, which becomes Income, see PROD-2). The Money form uses a plain text amount field with the system keyboard and no currency; the + sheet has the custom keypad, a currency and recognition. Planned without a category is a BILL (not in the limit) but with one it is spending (Ops.kt:144-150), which the user cannot see.
- Why it matters: The same real-world event gives different data depending on which button the user found first. Help needs a dedicated FAQ ("What's the difference between planned and recurring?").
- Evidence: As cited.
- Fix: Make + the only way to create anything. Spent/Received with a date in the future = "Coming up". Received from a person = "owes me". The Money-tab dashed button opens + preset to a later date instead of a separate form. Show "counts in your budget: yes/no" on planned items.
- Benefit: One mental model ("everything goes through +, the date decides if it's done or coming"), less code (ItemFormSheet), and consistent accounting.
- Complexity: M

### PROD-7: The Help answer for monthly saving describes a switch that no longer exists
- Category: Inconsistencies
- Priority: MEDIUM
- Status: Confirmed (test/command proves it)
- Confidence: high
- Files: app/src/main/java/app/simplewallet/ui/Help.kt:109, app/src/main/java/app/simplewallet/ui/GoalsUi.kt:239,310
- Problem: The FAQ "How do I save a fixed amount each month in one account?" says: "Turn on “Protect it in my budget”: once the account has grown by the target this month, that amount is set aside there". PR 57 removed that switch (GoalsUi now always saves `protect = false`, line 310) and replaced it with Put in / Keep / "Keep it when it's full". Goals.protectReached is a no-op (Goals.kt:115).
- Why it matters: Help is the only manual. It sends the user to a switch that is gone, for the newest and most complex feature.
- Evidence: `grep -rn "Protect it in my budget"` matches only Help.kt:109 (and Tr.kt), not any UI. GoalsUi.kt:239: "Put money in. Reached, it goes into keeping. Starts again each month."
- Fix: Rewrite the FAQ around Put in / Keep / payday filling. Add one FAQ for "Something to buy" goals that explains that their money leaves the account total (or fix PROD-1 so it doesn't need explaining). Add a test that each FAQ's quoted “…” UI label exists in the tr() keys.
- Benefit: Help stays correct. The test prevents the same drift next time.
- Complexity: S

### PROD-8: "Correct balance" books untracked spending as a neutral adjustment, but "Count my cash" books it as spending
- Category: Inconsistencies
- Priority: MEDIUM
- Status: Likely (code reading, high confidence)
- Confidence: high
- Files: core/src/main/kotlin/app/simplewallet/core/Ops.kt:166-174, core/src/main/kotlin/app/simplewallet/core/Cash.kt:57-65, core/src/main/kotlin/app/simplewallet/core/Model.kt:21
- Problem: For a bank account, Set balance books `TxKind.ADJ` "Balance corrected", which never counts against the monthly limit. For cash, counting books `TxKind.OUT` "Cash spent" in Other, which does count. The user gets no choice in either case.
- Why it matters: The commonest reason a bank balance is lower than the app is spending the user forgot to log. With ADJ, that spending vanishes from Budget, so the month looks better than it was, and the Notes-list habit "balance is truth" quietly undermines the limit. The opposite choice was made for cash, so the two behave differently for the same situation.
- Evidence: Ops.kt:173 `addTx(d, nativeTx(d, TxKind.ADJ, diff, "Balance corrected", ...))` vs Cash.kt:65 `if (diff < 0) TxKind.OUT else TxKind.IN ... "Cash spent"`.
- Fix: On Correct balance, when the new balance is lower, ask once: "Count the difference as spending (Other)?" with Yes / "No, just correct". Use the same question for the cash count.
- Benefit: The budget stays honest even when logging is imperfect, and bank and cash work the same way.
- Complexity: S

### PROD-9: Recurring income and bills are booked blindly on their date at the fixed amount; there is no confirm step for variable or late payments
- Category: Product improvements
- Priority: MEDIUM
- Status: Likely (code reading, high confidence)
- Confidence: high
- Files: core/src/main/kotlin/app/simplewallet/core/Ops.kt:195-225, core/src/main/kotlin/app/simplewallet/core/Model.kt:157-182, app/src/main/java/app/simplewallet/Reminders.kt:120
- Problem: processRecurring books every due Recurring as IN or BILL at `amountCents` on `nextDate` as soon as the app opens. There is no "variable amount" flag and no "awaiting confirmation" state. A salary that lands on Monday because the 1st was a Sunday, a final pay with a bonus, or an electricity Abschlag that changed is all wrong until the user finds the auto entry and edits it.
- Why it matters: Payday is the most important monthly moment. A wrong salary figure ripples into "Left this month" (KEEP mode), Money in, and goals with payday filling (Goal.payIncome is keyed on income entries).
- Evidence: Ops.kt:200-218, a `while (!next.isAfter(today))` loop that books unconditionally.
- Fix: Add a per-recurring "Confirm each time" option (default on for income). When due, it shows in Coming up as "Salary expected today · 1.800 € [Got it] [Different amount]", reusing the Owed/Planned "Got it" UI, and books only on confirm. Fixed subscriptions keep auto-booking.
- Benefit: Accurate payday, a natural daily touchpoint, and payday goal filling runs on real money.
- Complexity: M

### PROD-10: No alert when the monthly limit or a category limit is crossed; reminders cover only payments
- Category: Missing features
- Priority: MEDIUM
- Status: Likely (code reading, high confidence)
- Confidence: high
- Files: app/src/main/java/app/simplewallet/Reminders.kt:93-123, core/src/main/kotlin/app/simplewallet/core/Model.kt:385-388
- Problem: Notifications exist only for planned and recurring payments and for expected income. Nothing warns at 80% or 100% of the limit or of a category limit, and nothing nudges "you haven't logged anything for 3 days".
- Why it matters: "Spending limit vs savings" was a core wish. The limit only helps if the user sees it before overspending, and they won't open Budget every day. A logging nudge directly protects data quality.
- Evidence: Reminder strings in Reminders.kt are all payment or income texts ("Tomorrow: %1$s", "Coming in today", "Not marked paid yet").
- Fix: After a save on +, show an inline toast when crossing 80% or 100% (no notification needed; cheap). Optionally add one daily evening notification "Nothing logged today?", off by default, in the existing Reminders section.
- Benefit: The budget actually influences behaviour.
- Complexity: S

### PROD-11: No CSV/spreadsheet export; the only export is the app's own JSON backup
- Category: Missing features
- Priority: LOW
- Status: Likely (code reading, high confidence)
- Confidence: high
- Files: app/src/main/java/app/simplewallet/ui/SettingsScreen.kt:523-557, core/src/main/kotlin/app/simplewallet/core/Backup.kt
- Problem: Backup / Send a backup write the JSON wallet. There is no "Export entries as CSV" for a month or a year.
- Why it matters: Within weeks a German user hits a case like the Steuererklärung (donations, work costs), a shared-flat settle-up, or just wanting a spreadsheet. The Notes list was copy-pasteable; the app's data is now locked in.
- Evidence: `grep -rni csv` over app and core finds nothing.
- Fix: Settings › Backup › "Export as CSV (Excel)": date; type; account; category; what for; amount (German decimal comma, `;` separator, UTF-8 BOM). Use the year picker from the calendar Year view.
- Benefit: Data portability and tax use, at small cost.
- Complexity: S

### PROD-12: The Money tab has become a catch-all: eight stacked sections
- Category: UI/UX
- Priority: MEDIUM
- Status: Suggestion (subjective)
- Confidence: medium
- Files: app/src/main/java/app/simplewallet/ui/MoneyScreen.kt:60-281
- Problem: Money stacks Net worth (+ Savings/Stocks tiles, + "After planned & owed"), the Travel card, Accounts, Pay & cards, Goals, Money in (recurring income), Recurring (link card), Planned one-time payments, and Money coming to you, then a dashed add button. Recurring income shows both as its own "Money in" card here and inside the Recurring page. Coming up items show on Home, Money and Budget › Calendar.
- Why it matters: The Notes list was one scrollable page with a clear order. Here "where is X?" has three possible answers, and the key information (accounts) sits below a large summary card.
- Evidence: Section order from MoneyScreen.kt:60-281.
- Fix: Money = Accounts (with goals shown as earmarks inside them) + Coming up (planned + expected + owed, one list sorted by date). Move Recurring (in and out) to a single entry row. Move Pay & cards to a long-press on Cash or drop it (PROD-14). Move Travel to a chip that appears only when on.
- Benefit: Shorter scroll, one place per concept.
- Complexity: M

### PROD-13: Dead or legacy settings and UI paths are still in the model and the code
- Category: Technical debt
- Priority: LOW
- Status: Likely (code reading, high confidence)
- Confidence: high
- Files: core/src/main/kotlin/app/simplewallet/core/Model.kt:279 (savingsGoalCents), :298 (recurringInBudget), :352-353 (fxLent, fxMove); app/src/main/java/app/simplewallet/ui/App.kt:74 (`object Goal : Entry()`); app/src/main/java/app/simplewallet/ui/EntrySheet.kt:245,313,364,813,829,887; app/src/main/java/app/simplewallet/ui/SettingsScreen.kt:53-58 (icon map names "Monthly savings goal", "Recurring payments in the Budget tab", "Include history in backups")
- Problem: `Entry.Goal` (the old monthly savings goal sheet) is never opened (`grep "= Entry.Goal"` finds nothing) but still has branches in 6 places. `recurringInBudget`, `fxLent` and `fxMove` are saved and loaded in Json but read by no UI. The Settings search/icon map still lists rows that no longer exist.
- Why it matters: This is weight with no user value. It invites bugs when someone "fixes" a path no one can reach, and Settings search may surface ghosts.
- Evidence: As cited. `grep -rn "recurringInBudget\|fxLent\|fxMove"` finds only Model.kt and Json.kt.
- Fix: Delete Entry.Goal and its branches. Keep `savingsGoalCents` only for the migration read in Json, and drop the field after one release. Remove the dead flags and the stale icon-map entries.
- Benefit: Less code, and fewer false leads for future reviewers.
- Complexity: S

### PROD-14: Pay & cards, the currency calculator buttons, live Yahoo stock prices and the self-updater are outside the core job
- Category: Product improvements
- Priority: LOW
- Status: Suggestion (subjective)
- Confidence: medium
- Files: app/src/main/java/app/simplewallet/ui/PayApps.kt (340 lines), app/src/main/java/app/simplewallet/ui/PayCards.kt (342), core/src/main/kotlin/app/simplewallet/core/Cards.kt, app/src/main/java/app/simplewallet/ui/Calculator.kt, app/src/main/java/app/simplewallet/StockPrices.kt, app/src/main/AndroidManifest.xml:9-27 (package queries incl. all LAUNCHER apps)
- Problem: Launching Google Wallet or PayPal and showing loyalty barcodes is a different product (Stocard/Google Wallet already do it). It needs a `<queries>` for every launcher app. The calculator gets two extra placement toggles. Stock prices come from an unofficial Yahoo endpoint that can break at any time. All of this is off by default, but each adds code, settings and permissions.
- Why it matters: Roughly 1,000 lines and several settings for features that don't touch "how much money do I have / can I spend".
- Evidence: File sizes from `wc -l`. Settings rows at SettingsScreen.kt:322-324,409.
- Fix: Keep stocks (they were in the Notes list) but treat a quote failure as "price from <date>" and never block. Consider removing Pay & cards and the calculator placement toggles (keep the calculator inside the Travel card only).
- Benefit: A smaller surface and a smaller permission footprint.
- Complexity: S

### PROD-15: Learned words remember only the category, not the account; cash habits need 3 extra taps each time
- Category: Product improvements
- Priority: LOW
- Status: Suggestion (subjective)
- Confidence: medium
- Files: core/src/main/kotlin/app/simplewallet/core/Ops.kt:81-92, core/src/main/kotlin/app/simplewallet/core/Model.kt:413, app/src/main/java/app/simplewallet/ui/EntrySheet.kt:663-672,756-760
- Problem: `learned: Map<String,String>` maps text → category only. Bäcker, Kiosk and Flohmarkt are paid in cash every time, but the + sheet always starts on the default account. Changing it takes "Change" → pick Cash → Done.
- Why it matters: It slows down the highest-frequency action. The app already has the recognition machinery to make this smart.
- Evidence: Ops.learn signature `learn(d, text, categoryId)`.
- Fix: When an entry is saved with a non-default account and a name, remember name → account too (or the last account used for that category) and preselect it with the same "Remembered from last time" hint.
- Benefit: Fits "simple smart" directly: logging a cash coffee becomes 4 taps again.
- Complexity: S

### PROD-16: "Hidden items" is a third visibility concept next to Hide amounts and Show money owed
- Category: Product improvements
- Priority: LOW
- Status: Suggestion (subjective)
- Confidence: medium
- Files: core/src/main/kotlin/app/simplewallet/core/Model.kt:408-409, app/src/main/java/app/simplewallet/ui/SettingsScreen.kt:172,406,454, app/src/main/java/app/simplewallet/ui/HomeScreen.kt:89,237-240, app/src/main/java/app/simplewallet/ui/MoneyScreen.kt:207,226-233,243,268
- Problem: Entries, planned items and owed items can each be hidden from lists while still counting. Separately, "Show money owed to you" hides the whole owed section, and "Hide amounts" masks numbers. Each comes with its own "N hidden · Show" footer, an "All hidden." empty state and a Settings toggle.
- Why it matters: It is a niche privacy need served three ways, adding UI states to every list.
- Evidence: As cited.
- Fix: Keep Hide amounts (the eye) and the App lock. Drop per-item hiding and the showOwed toggle, or fold per-item hiding into "Delete" for items the user no longer wants to see.
- Benefit: Fewer states in every list.
- Complexity: S

### PROD-17: The month wrap-up offers "Put aside" only to the default account's saved part, not to goals or savings accounts, and nothing in Keep mode
- Category: Logic problems
- Priority: LOW
- Status: Likely (code reading, high confidence)
- Confidence: high
- Files: core/src/main/kotlin/app/simplewallet/core/Ops.kt:608-631, app/src/main/java/app/simplewallet/ui/HomeScreen.kt:283-313
- Problem: `canPutAside` is non-zero only when `limitMode == SPEND`, the default account is PART, main-currency and not a depot. It always targets the saved part of that one account. With goals now the main savings tool (PR 57), the month-end moment, when the user is most motivated to save, can't feed a goal or the Savings account.
- Why it matters: Month end is the second core flow. In Keep mode the card just says "Got it", and the leftover is not even meaningful.
- Evidence: Ops.kt:616-618.
- Fix: Offer "Put <leftover> into: [goal chips] [Savings account]", using Goals.putIn or a MOVE. In Keep mode, show "You stayed X above your keep line" instead of a spend/limit sentence.
- Benefit: Connects the monthly reset to the savings target, which was the user's original "spending limit vs savings" wish.
- Complexity: S

### PROD-18: Five flags per category, plus a "money-in vs. spending" split, for what the user described as "categories with icons"
- Category: Product improvements
- Priority: LOW
- Status: Suggestion (subjective)
- Confidence: medium
- Files: core/src/main/kotlin/app/simplewallet/core/Model.kt:123-140, app/src/main/java/app/simplewallet/ui/CategoriesScreen.kt
- Problem: Each Category has `isIncome`, `asIncome`, `spendOnly`, `onSpent`, `onReceived` and `limitCents`. Defaults start most categories switched off (`onSpent=false`) to keep the picker short, so a user who needs "Drugstore" must first find Settings › Categories and switch it on.
- Why it matters: Wanted: categories with icons, moderate customisation. The switch matrix (PR 58) is a power-user tool, and the defaults hide categories a German household uses weekly (Drogerie, Friseur, Sport).
- Evidence: Model.kt:479-505: `Category("drug", "Drugstore", ..., onSpent = false, onReceived = false)`.
- Fix: Show all spending categories on Spent, ordered by use (the picker already has a "faded/off" grid; use it for rarely used ones instead of hiding them). Reduce the flags to "kind: spending | money in (income) | money in (other)", and allow money back for any spending category automatically.
- Benefit: The picker gets simpler, and there is no hunting in Settings for an everyday category.
- Complexity: M

---

## Bigger product directions (3-5)

1. **"Bank-true balances" (reconcile mode).** Make "my app balance equals my bank balance" an invariant. Goal money and saved parts are earmarks inside accounts (fixes PROD-1/3). Add a per-account weekly "Check with bank" prompt that books the gap as spending or as a correction (PROD-8). Add a "Confirm salary" step (PROD-9). Rationale: this is what the Notes list gave the user, and it is the basis of trust. Later, an optional CSV import from the bank or Trade Republic statement can pre-fill entries to confirm. That is a large piece of work, but it's the only thing that fixes missed entries at scale.

2. **One "Coming up" timeline instead of Planned / Owed / Expected / Recurring / dated-later.** Each item has a date (or none), an amount in or out, a person (optional), and "auto-book" or "confirm". + creates all of them; Home shows the next 3; Money shows the full list. Rationale: it removes PROD-2/6/9/12 together and matches the Notes list's "upcoming" lines.

3. **Settings diet + "simple by default".** Keep about 15 choices. Hide all multi-currency UI until a second currency is used (account currency or a trip). Pay & cards and the calculator placements go. Rationale: this is the user's stated wish (PROD-4/13/14/16). Every PR has added options, so a one-off reset with a written "no new look setting without removing one" rule keeps it lean.

4. **Logging-first surfaces.** An app shortcut, a widget ("Left this month" + add), remembered accounts per word, a limit-crossing toast, and an optional evening nudge (PROD-5/10/15). Rationale: the data is only as good as the logging habit, and these are the cheapest ways to protect it.

5. **Month-end ritual.** Turn the wrap-up card into a 3-step review: what you spent vs. limit and top categories → put leftover into a goal or savings → "Check balances with your bank" (direction 1). Add a CSV export of the month (PROD-11/17). Rationale: it replaces the user's old monthly Notes rewrite with a 30-second guided flow, and it is where the savings target gets fed.

## Not checked / limits
- No device run. Flows and tap counts are from code, and actual layout (e.g. whether Save is visible above the IME) was not verified.
- Didn't review CalendarView, Charts, RecurringScreen, CategoriesScreen or LockScreen in depth beyond what each feature offers. Checked as present: year view (Views.CAL Year), search (Home › See all), and Undo (toast, WalletViewModel.kt:346).
- Phone-to-phone sync: absent (backup file + Android cloud backup only). Not listed as a finding because the app is single-user, single-phone by design.
- Didn't check whether the GOAL outflow in PROD-1 also affects KEEP-mode spendable or the card logic. Other reviewers covering Goals.kt may want to.
- Test files for PROD-1/2 are in /tmp/prod-repo/core/src/test/kotlin/app/simplewallet/core/ProdGoalTest.kt and ProdOwedTest.kt.
