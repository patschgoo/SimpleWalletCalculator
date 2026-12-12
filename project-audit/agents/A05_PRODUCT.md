# A05 — Product Strategist (PROD), audit round 3

Baseline `9f591de`. Everything about the UI is **from source**: the app cannot be built or run here. Core behaviour that the findings rely on was **verified with JVM tests** in a copy (`/tmp/A05-run`). The test source is in `agents/A05_PRODUCT_scratch_test.kt.txt`.

The owner is replacing a German Notes-app money list: Konto 1/2/3 plus a total, monthly expense lines, a savings goal, upcoming dated expenses, expected money (tax refund), debts others owe, subscriptions (about 40 €/month), salary (about 1,800 €), cash by bills and coins, and Trade Republic stocks. Their stated wish is "simple, smart, beautiful, few settings, moderate customisation".

## 1. Verdict in five lines

1. **The app now covers every line of the Notes list**, and the daily loops are short: logging spending takes 2 taps plus the digits, and payday, bills and month end take 0–1 taps. PR 59/60 fixed most of the round 2 product findings (see §6).
2. **The new saving model is clean inside an account, but it does not reach the headline number in the default budget mode.** With "Spend up to" (the mode setup selects first), setting money aside or filling a goal leaves "Left to spend" exactly the same. The app also gives three different answers to "what's left" (PROD-101).
3. **The one capability the Notes list effectively had and the app lacks is a forecast:** "what will I have at month end or on payday?" The parts are already computed (Coming up shows "Next 30 days −X · +Y"); only the result line is missing (PROD-102).
4. **"Few settings" is true on the first screen (6 rows), but not behind it.** About 62 choices remain, a third of them cosmetic list styles and per-screen defaults (PROD-105).
5. **Data safety from the user's view is weaker than the Notes app it replaces.** Nothing leaves the phone automatically except Android Auto Backup, which the app never mentions (Help even says the data is "only in this app on your phone"). The backup reminder is a toast with no button that names a Settings path that no longer exists (PROD-104).

## 2. What I inspected and ran

- **Read in full or in the relevant parts:**
  - `ui/App.kt` (tabs, pages, sheets, + button)
  - `HomeScreen.kt` (hero, wrap-up, Coming up, Recent)
  - `EntrySheet.kt` (load, fields, save path 974–1092)
  - `SetAside.kt`, `Sheets.kt` › `AccountSheet`, `CashPockets.kt`
  - `MoneyScreen.kt` (segments, net worth, Coming up, travel)
  - `GoalsUi.kt` (texts and actions)
  - `SettingsScreen.kt` (all pages, controls counted by script)
  - `ViewsUi.kt`, `SetupScreen.kt`, `Help.kt` (FAQ and tour), `ComingUpScreen.kt`, `AskFirstUi.kt`, `BudgetScreen.kt` (stat row)
  - `QuickAdd.kt`, `WalletViewModel.kt` (backup reminder, safety copies, delete all)
  - the manifest and backup XML
  - core `Saving.kt`, `Goals.kt`, `Ledger.kt` (free/spendable/keepRoom/limitFor/afterAll/stillDue), `Ops.kt` (learn, lend, settleOwed, putAside, asideRoom, wrap-up), `AskFirst.kt`, `MoneyIn.guessReceived`, `Model.kt` defaults
- **Ran:** 4 scratch JVM tests (`A05ProductTest`), all passing. The output is quoted in the findings. I did not re-run the full suite; that belongs to A03.
- **Not possible:** any on-device check (tap counts are counted from code paths, not observed), and widget/tile behaviour.

## 3. Product inventory (from source)

| Surface | Count | Notes |
|---|---|---|
| Tabs | 4 + round "+" | Home, Budget, Money, Settings. A side rail at ≥840 dp |
| Segments inside tabs | Money: 3 (Accounts / Goals / Coming up); Budget: 3 views (List / Chart / Calendar) | |
| Full pages | 16 | 9 content pages (Recurring, Categories, Accounts, Rates, Calculator, Entries, Help, Learned words, Coming up) + 7 Settings pages |
| Bottom sheets | 9 | Account, Recurring detail, Recurring form, Item form, Stock form, Entry, Card form, Pay app, Card show |
| Entry sheet modes | 8 | New/Edit, Correct balance, Set aside/Release, Limit, Category limit, Goal (**unreachable**: nothing sets `Entry.Goal`), Pay card |
| Settings choices (toggles + segmented + quick switches) | 48 by script count over `SettingsScreen.kt`, plus 5 colour groups, accent, style preset and 7 view defaults ≈ **62** | `Settings` data class has **91** fields (`Model.kt`) |
| Per-account choices | up to 7 | Everyday/Savings, Show on Home, currency, fee %, card pay day, cash use, Keep my last count |

## 4. Main workflows, step by step (taps counted from source)

| # | Job | Path (from source) | Taps | Comment |
|---|---|---|---|---|
| 1 | Log spending | `+` (App.kt `plus`) → digits on the keypad → (optional) tap "What for?", type; the category is guessed (`Recognition.guess`) → "Add −X" | **2 + digits** (+1 + letters with a name) | Excellent. Changing the account costs 3 more taps ("Change" → pill → "Done", EntrySheet 757–851). Learned words still don't remember the account (PROD-109). The widget/shortcut "Cash" (QuickAdd.CASH) avoids that for cash |
| 2 | Check what's left | Open the app → Home hero "Left to spend in December" | **0** | In "Spend up to" mode this number ignores Set aside and Free (PROD-101) |
| 3 | Month end | Home wrap-up card → "Set aside X" or "Not now" | **1** | Every-month goals are kept by themselves (`Goals.monthEnd`). The wrap-up offers only the default account's plain part, and nothing in Keep mode (PROD-108) |
| 4 | Payday | Booked on its day by itself (0), or with "Ask me first": Home card "Did Lohn arrive?" → "Yes, 1.800 €" | **0–1** (3 with a different amount) | Payday goal amounts are set aside by themselves. Good |
| 5 | Pay a bill | Recurring: 0, or 1 with ask-first. Planned: Coming up tile → sheet → "Mark as paid" | **2** | Also "Mark paid" on the reminder notification |
| 6 | Someone pays back | Coming up tile "Lena owes you" → "Mark as received" | **2** | The *natural* path (+ → Received → "Lena") does **not** close Lena's item (PROD-103) |
| 7 | Count cash | Cash card → "Count my cash"/"Adjust" → −/+ per bill or coin → "Save count" → if different: category + "Spent it"/"Counted wrong" | **3–5 + one tap per piece** | No way to type a count; 23 coins = 23 taps (PROD-110) |
| 8 | Match a bank balance (Konto 1/2/3) | Account card → "Correct balance" → type → "Spent it"/"Just correct it" → "Set to X" | **3–4 + digits** | Good: it asks what the difference was |
| 9 | Set money aside | Account card → "Set aside" → amount → confirm (3). For a goal: Money → Goals → "+ Set aside" → amount/account → confirm (4) | **3–4** | |
| 10 | Back up | Settings → "Backup & about" → "Back up" | **3** | Nothing automatic leaves the phone (PROD-104) |

## 5. Findings

Severity for OPPORTUNITY and SUBJECTIVE findings means the size of the expected value. JSON: `agents/A05_PRODUCT.json`.

### PROD-101 (HIGH, DESIGN_ISSUE, confidence HIGH): in "Spend up to" mode, the new saving model never reaches "Left to spend", and the app answers "what's left" three ways

- **Evidence:**
  - `Ledger.limitFor` (Ledger.kt 465–473) returns `s.monthlyLimitCents` for SPEND mode, so `leftCents` = limit − spent. Free, set-aside and goal money are not part of it.
  - Only KEEP mode uses `keepRoomSigned()` = spendable − keep − still due (Ledger.kt 307–312), and spendable excludes set-aside and goal money (Ledger.kt 216–225).
  - Setup starts on SPEND (`SetupScreen.kt:96`; default in `Model.kt:278`).
  - Scratch test `spendModeIgnoresSetAsideAndGoals`: `A05 SPEND: left before=100000 after=100000 free(giro)=50000`. That is after setting aside 1.500 € and putting 1.000 € into a goal: the headline does not move, only the account's Free figure does. In KEEP mode the same set-aside lowers the headline 3.000 → 1.500 (`keepModeFeelsSetAside`).
  - Three "what's left" numbers sit on different screens:
    - Home hero "Left to spend" (limit − spent)
    - account sheet "Free to spend" (`SetAside.kt`, balance − set aside)
    - Money "After planned & owed" (`Ledger.afterAll` = total − planned + owed, Ledger.kt 268)
- **Why it matters:** the owner chose (10 Dec) the model where every account has Free and Set aside. In the default mode, pressing "Set aside" has no visible effect on the one number the app leads with, so the model looks like labelling only. This is the most likely cause of "I set money aside but nothing changed".
- **Recommendation:** pick one headline that is balance-based for this owner. Simplest: recommend "Keep at least" in setup (put it first, with "0 = spend what's free") because it mirrors a Notes money list (money − set aside − bills still due). Cheaper option if SPEND stays the default: in SPEND mode, add one muted line on the hero, "Free in your accounts after bills still due: X", and show "Doesn't change Left to spend" in the Set aside sheet.
- **Related:** round-2 PROD-3.

### PROD-102 (HIGH, OPPORTUNITY, confidence MEDIUM): no forecast of "what I'll have at month end or on payday"

- **Evidence:**
  - `Ledger.afterAll` = total − open planned + owed (Ledger.kt 268). It ignores recurring bills and recurring income.
  - The Coming up page already computes `Coming.totals(items, today)` and shows "Next 30 days −X · +Y" (ComingUpScreen.kt 102–109), but never the resulting balance.
  - `Ledger.stillDueThisMonth` (Ledger.kt 282–298) already sums the bills still to come.
- **Why it matters:** the Notes list combined accounts, monthly costs, upcoming expenses, expected money and salary. Its whole point was "after all that, what's left". The app holds every input but shows no end result.
- **Recommendation:** one line on the Coming up page and in the Money net-worth card: "End of December ≈ X" (or "Before next payday ≈ X"), computed as spendable (or total) − bills still due + income still due ± planned/expected. Reuse `Coming.totals` / `stillDueThisMonth`. Effort S–M.
- **Confidence:** MEDIUM only because the owner's exact Notes formula is inferred from its lines.

### PROD-103 (MEDIUM, DESIGN_ISSUE, confidence HIGH): money paid back through "+ › Received" doesn't close the person's "owes you" item

- **Evidence:**
  - EntrySheet `save()` books Received through `Ops.receive` (EntrySheet.kt 1056–1085). It never looks at `d.owed`.
  - Only `Ops.settleOwed` (Ops.kt 110–124), reached from the Coming up row, closes the item.
  - Scratch test `receivedFromPersonWhoOwesDoesNotSettle`: `openOwed=[(Lena, 4000)] cat=family balance=300000`. Lena's 40 € is in the balance *and* still expected.
- **Why it matters:** "someone pays back" is one of the owner's list lines. The natural path (+ → Received → "Lena") leaves a stale "Lena owes you" tile on Home, a stale reminder, and an "After planned & owed" total too high by the same amount.
- **Recommendation:** when Received's name matches an open owed person (`Recognition.peopleOf` already knows those names), show one chip in the sheet: "Lena owes you 40 € · count as paid back" (on by default), and save through `settleOwed`. Effort S–M.

### PROD-104 (MEDIUM, RISK, confidence MEDIUM): nothing leaves the phone by itself, the user isn't told about Auto Backup, and the reminder can't be acted on

- **Evidence:**
  - Safety copies live in app storage (`WalletViewModel.makeSafetyCopy`, 405–424), so they are lost with the phone or an uninstall.
  - There is no automatic export to a folder (no `OpenDocumentTree` or `takePersistableUriPermission` anywhere).
  - `allowBackup=true` with Auto Backup of `wallet.json` (manifest:29–31, `res/xml/backup_rules.xml`), but Help says "Only in this app on your phone" (Help.kt:101).
  - The reminder (WalletViewModel.kt 434–443) is a plain toast without an action, naming "Settings › Backup › Back up". The row is now called "Backup & about".
- **Why it matters:** the Notes app it replaces is usually synced to the cloud. Losing or resetting the phone with Google backup off loses all history. The user cannot judge this risk because the app never says where the data is copied.
- **Recommendation:**
  - (a) Give the reminder toast a "Back up now" action (S).
  - (b) Offer "Back up by itself to a folder you pick" (weekly; a SAF tree URI, which can be a Drive- or Nextcloud-synced folder) as the one backup setting (M).
  - (c) Make Help and the Backup page say whether Android backup is on.

### PROD-105 (MEDIUM, DESIGN_ISSUE, confidence HIGH): about 62 choices behind the 6 Settings rows; a third of them style the same lists different ways

- **Evidence:**
  - Script count over `SettingsScreen.kt`: Main 1 · Budget 3 · Accounts & currency 9 · Categories 2 · Reminders & lock 13 · Look 3 · Customise 11 (+5 colour groups, +7 view defaults from `ViewDefaults`, ViewsUi.kt 69–82) · Backup 6.
  - `Settings` has 91 fields.
  - Customise holds the Coming up style, recurring total style, money summary style, money list style, paid style and date style (SettingsScreen.kt 654–690).
  - Backup has 5 segmented controls for copies (how often, keep, what, scope, reminder).
- **Why it matters:** the owner asked for "few settings, moderate customisation". The 6-row top level achieves that at a glance, but every page opened shows dense switch lists. Each list style also doubles the UI that must be designed and tested (none of the app layer is tested).
- **Recommendation (remove, keeping the best default):**
  - Remove the 5 list-style switches (Coming up, recurring total, money summary, money list, paid style). Look presets already give "moderate customisation".
  - Replace the 7 per-screen view defaults with the single "Remember where I was" switch.
  - Fix the safety-copy frequency, count and scope (weekly, 7, everything), and drop "Backups include".
  - Hide the FX display style and the rate-age question until a second currency is in use.
  - Target: ≤ 30 choices.
- **Related:** round-2 PROD-4 (partly fixed: the top level is now 6 rows).

### PROD-106 (MEDIUM, DESIGN_ISSUE, confidence HIGH): the saving words are still split across screens

- **Evidence:**
  - Bank: "Everyday | Savings", "Free to spend / Set aside" (SetAside.kt).
  - Cash: "This cash is for Spending | Savings | Both", pockets "To spend / Set aside" (CashPockets.kt).
  - Money: "Savings" tile (MoneyScreen.kt:85).
  - Budget: "Saved this month" (BudgetScreen.kt:158).
  - Received: "How much goes to savings? … To savings" (EntrySheet.kt:806–819).
  - Travel: "savings and locked accounts count as spendable" (MoneyScreen.kt:408). "Locked" no longer exists as a user concept after `Saving.migrate`.
- **Why it matters:** one concept, six spellings, in German as well. The model is understandable only once the user realises these are the same thing.
- **Recommendation:** use one pair everywhere, **Free / Set aside**, with account type **Everyday / Savings**:
  - cash: "Everyday / Savings" plus an optional set-aside pocket, instead of "Spending / Savings / Both"
  - "Savings" tile → "Set aside"
  - "To savings" → "Set aside"
  - travel: "Set-aside money counts as free"
- **Related:** PROD-101, round-2 PROD-3.

### PROD-107 (MEDIUM, OPPORTUNITY, confidence HIGH): onboarding stops before the regular money that makes the numbers right

- **Evidence:**
  - Setup has 2 steps, accounts with balances and the budget mode (SetupScreen.kt 75–170), then a 3-card tour.
  - Salary, rent and subscriptions are added later from Home › Recurring or via "Make it recurring →" on Received.
  - Keep mode subtracts "payments still due" (`stillDueThisMonth`), which is 0 until those exist, so the first days overstate what's left.
- **Why it matters:** the Notes list already contains these lines. Typing them in one go during setup is quicker and gives correct numbers from day one.
- **Recommendation:** an optional step 3, "Money that comes and goes every month": a salary row (amount + day + account) and quick rows for fixed costs/subscriptions (name, amount, day). Skippable. Reuse the RecurringForm defaults. Effort M.

### PROD-108 (LOW, DESIGN_ISSUE, confidence HIGH): the month wrap-up offers Set aside only into the default account, and nothing in Keep mode

- **Evidence:**
  - `Ops.pendingWrapUp` (Ops.kt 656–668) sets `room` only for SPEND mode and a default account in PART mode. `applyWrapUp` puts the money into that account's plain part.
  - Scratch test `wrapUpOffersNothingInKeepModeAndOnlyDefaultAccount`: `canPutAside=0` in Keep mode.
- **Why it matters:** month end is when goals are naturally fed. The card cannot send leftover money to a goal or to the savings account.
- **Recommendation:** add a target picker to the "Set aside" button (default account / a goal / the savings account). In Keep mode, offer the month's leftover above "keep at least".
- **Related:** round-2 PROD-17 (still open).

### PROD-109 (LOW, OPPORTUNITY, confidence HIGH): learned words remember the category, not the account

- **Evidence:** `Ops.learn` (Ops.kt 81–92) stores `key → categoryId` only.
- **Why it matters:** "Bäcker" is always paid in cash. Each time it costs 3 extra taps (Change → Cash → Done), unless the owner uses the Cash shortcut.
- **Recommendation:** remember the account with the word when it differs from the default.
- **Related:** round-2 PROD-15 (still open; partly mitigated by the Cash shortcut/widget).

### PROD-110 (LOW, OPPORTUNITY, confidence HIGH): cash counting is +/− only

- **Evidence:** `PieceRow` has only − and + buttons (CashPockets.kt 268–285). There is no typed count.
- **Why it matters:** counting a full wallet (for example 23 × 1 € coins, 8 × 20 €) takes dozens of taps.
- **Recommendation:** make the count number tappable and typeable. The "Keep my last count" switch could then go: always start from the last count, with a "Start at 0" text button.

### PROD-111 (LOW, DESIGN_ISSUE, confidence HIGH): Help and hints point to Settings places that no longer exist

- **Evidence:**
  - Help.kt:101 "Settings › “Privacy”" (now "Reminders & lock")
  - Help.kt:104 "Settings › “Currency” › …" and MoneyScreen.kt:472/479/519 "Settings › Currency › Exchange rates" (now inside "Accounts & currency")
  - Help.kt:105 and WalletViewModel.kt:441–442 "Settings › Backup" (now "Backup & about")
  - Help.kt:110 "Settings › “Adding entries”" (now inside Categories)
  - Sheets.kt:347 "Settings › Live data" (a section, not a row)
  - MainActivity.kt:30 "Settings › Privacy"
  - Help.kt:96 tells the user to "switch to Refund", but refunds are now recognised and shown as a chip (EntrySheet.kt 711–735)
- **Why it matters:** these are the texts that should help the owner find things, especially the stock-price switch (`liveRates` is off by default, `Model.kt:340`) that Trade Republic holdings need.
- **Recommendation:** fix these strings. Better, build the paths from the same `tr()` names the Settings rows use. A04 owns the full text-drift sweep.

## 6. Round 1/2 product findings re-checked against `9f591de`

| Old ID | Status now | Evidence |
|---|---|---|
| PROD-1 goal money vs. correct balance | **Fixed** | Goal money stays in accounts (`Saving.kt` doc, `Ledger.free`). Correct balance shows "Includes X set aside for goals" (EntrySheet.kt:435) |
| PROD-2 "I'll get money" from a person booked as Salary | **Fixed** | `settleOwed` guesses the category from the name (Ops.kt 118–121) |
| PROD-3 seven ways to save | **Partly fixed** | Unified model with Set aside/Release, but see PROD-101 and PROD-106 |
| PROD-4 ~70 settings | **Partly fixed** | 6 top rows. About 62 choices remain (PROD-105) |
| PROD-5 no widget/shortcut/tile | **Fixed** | `QuickAdd.kt`, `Widget.kt`, `QuickTile.kt`, `res/xml/shortcuts.xml` |
| PROD-6 six entry concepts | **Mostly fixed** | + with a later date goes to Coming up. The Coming up page "+ Add" offers I'll pay / I'll get / I lent / recurring. The gap left is PROD-103 |
| PROD-7 Help monthly saving | **Fixed** (minor wording: Help.kt:109 says "Keep set aside", the button is "Keep") | |
| PROD-8 correct balance never spending | **Fixed** | Asks "What was the difference?" (EntrySheet.kt 443–475) |
| PROD-9 blind recurring booking | **Fixed** | `AskFirst.kt`, `AskFirstUi.kt` |
| PROD-10 no budget alerts | **Fixed** | Budget warnings 80/100 % (SettingsScreen.kt 470–482) |
| PROD-11 no CSV export | **Still open, not re-filed.** Low value for this owner; JSON backup covers safety | No "csv" anywhere in app/core |
| PROD-12 Money tab catch-all | **Fixed** | Segments Accounts / Goals / Coming up (MoneyScreen.kt:62) |
| PROD-13 dead settings/paths | **Partly open** | `Entry.Goal` / `savingsGoalCents` "Monthly savings goal" mode is unreachable (only EntrySheet.kt references it; `Goals.migrateMonthly` zeroes the field). Flagged to A02 |
| PROD-14 Pay & cards, calculator, stocks, updater | **Resolved by defaults** | `payCards`, `calcHome`, `calcTravel`, `liveRates`, `multiCurrency` all default off (Model.kt). The updater is the only update channel for a sideloaded app, so keep it |
| PROD-15 learned words without account | **Still open** → PROD-109 | |
| PROD-16 hidden items concept | Owner decision ("hidden items still count"). Note: the "Show hidden items" switch sits on the Reminders & lock page (SettingsScreen.kt:510), an odd home for it. Flag to A04 | |
| PROD-17 wrap-up only default account | **Still open** → PROD-108 | |
| PROD-18 five flags per category | Owner decision (per-category switches) | |

## 7. The few changes that would matter most to this owner (ranked)

1. **Make the saving model visible in the headline** (PROD-101): Keep-at-least first in setup, or a "Free after bills" line in Spend-up-to mode.
2. **Add the month-end / payday forecast line** (PROD-102). It is the Notes list's bottom line, and the inputs already exist.
3. **Automatic off-phone backup plus a one-tap reminder** (PROD-104).
4. **Close "owes you" when the money comes in through +** (PROD-103).
5. **Remove the list-style and per-screen-default settings, and fix the backup sub-settings** (PROD-105), to keep "few settings" true below the top level.

To simplify or remove: the 5 list-style switches; the 7 view defaults; safety-copy frequency, count and scope; backup scope; the unreachable "Monthly savings goal" entry mode; the "Keep my last count" switch (after PROD-110); and the cash "Spending / Savings / Both" wording (PROD-106).

## 8. Flags for other specialists

- **A02:** `Entry.Goal` mode and the `savingsGoalCents` UI are dead (EntrySheet.kt 252/327/378/910/926/1006; nothing assigns `Entry.Goal`).
- **A04:** stale "Settings › …" paths (PROD-111). "Show hidden items" is placed under Reminders & lock. The hero shows no hint in Spend-up-to mode (PROD-101 copy).
- **A06:** RecoveryScreen.kt:108 says the broken file is "kept under Settings › Backup". Check that the Backup page actually lists or offers it (I found no such row). Also check whether Android Auto Backup restore works for a sideloaded install (that decides PROD-104's real exposure).
- **A03:** the `afterAll` double count after an unlinked payback (PROD-103) also affects any total that uses `openOwedCents`.

## 9. Limitations

- No runtime: tap counts are from code paths. Scroll distance, keyboard behaviour and what is visible without scrolling are not verified.
- The owner's current budget mode and Google-backup state are unknown. PROD-101 and PROD-104 matter more or less depending on them.
- The Notes list's exact arithmetic is inferred from its lines (PROD-102: confidence MEDIUM).
