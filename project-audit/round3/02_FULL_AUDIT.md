# 02 Full audit (final synthesis)

Baseline `9f591de`. Source of truth for every field: `FINDINGS.json`. 146 findings in total (143 from agents A01-A06, A10 and the add-on agents A11-A14, 3 from the synthesis). 130 stay open; 15 were merged and 1 rejected.

Update pass (same day, fresh context): 46 findings were added from A11 (ADD, six extra checks) and the button-by-button inventory A12-A14 (INV1, INV2, INV3), and A11's owner-decision flags were checked against project memory. Agent fields `type` and `severity` keep the agent's value; the synthesis value is in `type_final` and `severity_final` (marked * below).

How to read this: `Sev` is the final severity (the synthesis changed it where marked with *). `Status` is the synthesis verdict. "Item N" = decision page item N (`mockups/decision-page.html`); every UI change waits for the owner's pick.

The app was never run (Android SDK blocked). "From source" means read, not seen. Core behaviour was run in JVM tests (see `09_TESTING_AND_VERIFICATION.md`).


## P1


### Money logic and tests

| Id | Sev | Type | Conf | Status | Title | Item |
|---|---|---|---|---|---|---|
| LOGIC-005 | MEDIUM | DEFECT | HIGH | CONFIRMED | The same euros count in two goals: a savings-account goal includes money already set aside for another goal | 1 |

### Product

| Id | Sev | Type | Conf | Status | Title | Item |
|---|---|---|---|---|---|---|
| PROD-103 | MEDIUM | DESIGN_ISSUE | HIGH | CONFIRMED | Money paid back through + › Received does not close the person's 'owes you' item, so it is still expected and counted twice | 5 |
| PROD-104 | MEDIUM | RISK | MEDIUM | CONFIRMED | Nothing leaves the phone by itself, the app never mentions Android backup (Help says the data is only on the phone), and the backup reminder has no button | 6 |

### Performance, security, reliability

| Id | Sev | Type | Conf | Status | Title | Item |
|---|---|---|---|---|---|---|
| PERF-1 | HIGH | DEFECT | HIGH | CONFIRMED | Overdue reminders: "Mark paid" of planned payment p<n> is the same PendingIntent as the "open" tap of p<n+1> (round-2 SEC-1 is NOT fixed) | - |
| PERF-2 | MEDIUM | DEFECT | MEDIUM | CONFIRMED | New save path: a change queued behind a running write is dropped when the screen closes for good (viewModelScope cancelled before the queued coroutine starts) | - |

### Red team (new)

| Id | Sev | Type | Conf | Status | Title | Item |
|---|---|---|---|---|---|---|
| RED-01 | MEDIUM | DEFECT | HIGH | CONFIRMED | Set aside cap and the account's 'Free to spend' ignore the credit-card debt paid from that account; after the card pay-off, free and spendable money go negative | 11 |

### Synthesis (new)

| Id | Sev | Type | Conf | Status | Title | Item |
|---|---|---|---|---|---|---|
| SYN-01 | MEDIUM | RISK | HIGH | CONFIRMED | No safety copy is taken before an app update or before load-time migrations rewrite the file | - |

## P2


### Architecture and integration

| Id | Sev | Type | Conf | Status | Title | Item |
|---|---|---|---|---|---|---|
| ARC-02 | MEDIUM* | RISK* | HIGH | PARTIALLY_CONFIRMED | PR 59 changed what stored GOAL entries mean without a format version or data repair: balance corrections made under the old model now count goal money twice | - |
| ARC-04 | MEDIUM | DEFECT | HIGH | CONFIRMED | Linked entries are tracked by ad-hoc sourceId conventions: deleting an income keeps its payday goal fill (INT-6 still open) and deleting a shared bill keeps the 'owes you' parts | - |
| ARC-05 | MEDIUM | DEFECT | HIGH | CONFIRMED | Widget, Quick Settings tile, reminders and budget warnings read wallet.json without the app's day processing, so they show and warn on different numbers than the app | - |
| ARC-06 | MEDIUM | DEFECT | HIGH | CONFIRMED | Account migration on every load silently unlocks cash accounts the user had locked (bank: the lock wins; cash: the pockets win), and depot locks can no longer be changed | - |
| ARC-08 | MEDIUM | DESIGN_ISSUE | HIGH | CONFIRMED | 'What is coming' still has several independent definitions; PR 59 added a core model (Ledger.upcoming) but Home's Coming up card builds its own list, so 'See all N' does not match the page | - |
| ARC-09 | MEDIUM | DESIGN_ISSUE | HIGH | CONFIRMED | No application layer between Android entry points and the UI: widget/tile/notifications/MainActivity depend on ui.* types and process-wide globals, and WalletViewModel is still the only place that knows how to open and change the wallet | - |
| ARC-12 | MEDIUM | DESIGN_ISSUE | HIGH | CONFIRMED | Money rules are split between core and UI: the plain Set aside cap, free/set-aside figures and foreign-amount maths are computed in composables while goal Set aside is capped in core | - |

### Code quality

| Id | Sev | Type | Conf | Status | Title | Item |
|---|---|---|---|---|---|---|
| CODE-03 | MEDIUM | DEFECT | HIGH | CONFIRMED | The copied 'walk recurring dates' loops disagree: a paused payment is missing from Budget's month list but counted in its limit and shown in Coming up and Calendar | - |
| CODE-04 | MEDIUM | DEFECT | HIGH | CONFIRMED | Help, toasts and hints still send users to Settings rows and buttons that no longer exist after the Settings rewrite and the Keep rename | - |
| CODE-05 | MEDIUM | RISK | MEDIUM | PARTIALLY_CONFIRMED | Quick actions and 'Mark paid' are re-run when the activity is re-created from Recents or after process death | - |
| CODE-06 | MEDIUM | RISK | HIGH | CONFIRMED | Failures in daily automation are swallowed silently: one bad recurring item stops all bookings, goal automation and safety copies stop without a word | - |

### Money logic and tests

| Id | Sev | Type | Conf | Status | Title | Item |
|---|---|---|---|---|---|---|
| LOGIC-001 | MEDIUM | DEFECT | HIGH | CONFIRMED | Keep-at-least: setting money aside today rewrites the limits of past months | - |
| LOGIC-003 | MEDIUM | DEFECT | HIGH | CONFIRMED | Budget warning never fires when you are well below your keep-at-least amount | - |
| LOGIC-004 | MEDIUM | DEFECT | HIGH | CONFIRMED | Switching the main currency still breaks goals: no account can fill them, and some amounts are not converted | - |
| LOGIC-006 | MEDIUM | DEFECT | HIGH | CONFIRMED | Payday filling depends on unrelated goals: the app throws away Goals.automatic's result whenever it has no message | - |
| LOGIC-011 | MEDIUM | DEFECT | HIGH | CONFIRMED | Budget 'Saved' still ignores money set aside for goals, although goals are now set-aside money | - |
| LOGIC-022 | MEDIUM | DESIGN_ISSUE | HIGH | CONFIRMED | Test gaps: the riskiest money logic has no tests (UI-layer maths, Goals.update/delete, migration of cash/depot, keep-mode warnings, currency switch × goals) | - |

### UI/UX

| Id | Sev | Type | Conf | Status | Title | Item |
|---|---|---|---|---|---|---|
| UX-002 | MEDIUM | DESIGN_ISSUE | HIGH | CONFIRMED | Account 'Release' ignores goal money although the card's 'Set aside' total includes it | 1 |
| UX-005 | MEDIUM | DESIGN_ISSUE | HIGH | PARTIALLY_CONFIRMED | Two vocabularies for the same money: 'Savings / to savings / Saved' vs the new 'Set aside / Free' | 2 |
| UX-006 | MEDIUM | DESIGN_ISSUE | HIGH | CONFIRMED | Money › Coming up lists planned payments and owed money twice, with two different '+ Add' patterns | 7 |
| UX-007 | MEDIUM | DEFECT | HIGH | CONFIRMED | Goal colours fail contrast on the light theme (rings, dots, and goal amounts in the Colourful style) | - |
| UX-011 | MEDIUM | DEFECT | HIGH | CONFIRMED | Goal entries ('Set aside for Japan') in Recent and Entries look tappable but do nothing — now created by every set-aside | 8 |

### Product

| Id | Sev | Type | Conf | Status | Title | Item |
|---|---|---|---|---|---|---|
| PROD-101 | MEDIUM* | DESIGN_ISSUE | HIGH | PARTIALLY_CONFIRMED | In 'Spend up to' mode (the setup default) Set aside and goals never change 'Left to spend'; the app gives three different answers to 'what's left' | 3 |
| PROD-102 | MEDIUM* | OPPORTUNITY | MEDIUM | CONFIRMED | No forecast of what will be left at month end or on payday, although all inputs exist | 4 |

### Performance, security, reliability

| Id | Sev | Type | Conf | Status | Title | Item |
|---|---|---|---|---|---|---|
| PERF-3 | LOW* | RISK | HIGH | PARTIALLY_CONFIRMED | Exported MainActivity accepts payPlanned and quickAdd extras from any app: enumerable ids let another app mark every planned payment paid, turn off budget warnings, cancel notes (round-2 SEC-2 still open, new surface added) | - |
| PERF-9 | LOW* | RISK | MEDIUM | PARTIALLY_CONFIRMED | Release trust chain: CI silently falls back to the public debug keystore in the repo, the production key is used on every claude/** push, actions are tag-pinned, and the in-app updater installs whatever 'latest' holds | - |

### Red team (new)

| Id | Sev | Type | Conf | Status | Title | Item |
|---|---|---|---|---|---|---|
| RED-02 | MEDIUM | DEFECT | HIGH | CONFIRMED | Moving money out of an account ignores the goal money set aside in it; the emptied account keeps the goal's slice and can even be archived with it | - |
| RED-03 | MEDIUM | DESIGN_ISSUE | HIGH | PARTIALLY_CONFIRMED | Travel mode leaves out the money saved for the trip in a buy goal, counts savings-account goals and plain set-aside money, and 'Spent' books the whole trip goal as one day of trip spending | 12 |

### Synthesis (new)

| Id | Sev | Type | Conf | Status | Title | Item |
|---|---|---|---|---|---|---|
| SYN-02 | MEDIUM | RISK | HIGH | CONFIRMED | Every merge to main ships at once to the only user, with no device run and no way back | - |
| SYN-03 | MEDIUM | OPPORTUNITY | MEDIUM | CONFIRMED | Missing: a 'check my data' health report that finds and explains broken money states | 21 |

### Add-on checks (A11)

| Id | Sev | Type | Conf | Status | Title | Item |
|---|---|---|---|---|---|---|
| ADD-01 | LOW | DEFECT | HIGH | CONFIRMED | German main-button labels are cut with '…': 'Wiederkehrende Einnahme hinzufügen' already at normal text size on the owner's 360 dp phone | 24 |
| ADD-02 | LOW | DEFECT | HIGH | CONFIRMED | Equal-width rows that cut or wrap at normal text size: Home 'Received money now has categories' card cuts 'Rückgängig' and 'Verstanden'; English reminder pill '3 days before' wraps | 24 |

### Inventory: shell, Home, Budget, entry points (A12)

| Id | Sev | Type | Conf | Status | Title | Item |
|---|---|---|---|---|---|---|
| INV1-01 | LOW | DEFECT | MEDIUM | PARTIALLY_CONFIRMED | Budget top card: in German 'Keep at least' mode the Spent amount gets no width; counted-recurring spent text is cut in English | 23 |
| INV1-02 | LOW | DEFECT | HIGH | CONFIRMED | A half-typed + entry is lost without asking when App lock engages or when the Quick Settings tile / a quick action opens a different entry | - |

### Inventory: + sheet, Money, sheets (A13)

| Id | Sev | Type | Conf | Status | Title | Item |
|---|---|---|---|---|---|---|
| INV2-01 | MEDIUM | DESIGN_ISSUE | HIGH | CONFIRMED | Correct balance on a credit card: typing what you owe as a positive number books twice that amount as income | 22 |
| INV2-05 | LOW | DESIGN_ISSUE | HIGH | CONFIRMED | Typed input is discarded without asking outside the + sheet; the cash count's 'Done' silently throws the count away | - |

### Inventory: Settings and the rest (A14)

| Id | Sev | Type | Conf | Status | Title | Item |
|---|---|---|---|---|---|---|
| INV3-01 | MEDIUM | DEFECT | HIGH | CONFIRMED | A category's new name is lost if you leave the Categories page (or tap another tile) within 0.7 s of typing | - |
| INV3-04 | MEDIUM | DESIGN_ISSUE | HIGH | CONFIRMED | After 'Delete all data', the automatic safety copy can only be restored after doing setup again | - |
| INV3-05 | LOW | DEFECT | HIGH | CONFIRMED | Restoring an in-app safety copy marks the wallet as 'backed up today' and silences the backup reminder | - |
| INV3-15 | LOW | DEFECT | HIGH | CONFIRMED | Deleting an 'other money in' category (Tax back, Gift, Sold…) turns its entries into Income, and the delete itself can fill payday goals | - |

## P3


### Architecture and integration

| Id | Sev | Type | Conf | Status | Title | Item |
|---|---|---|---|---|---|---|
| ARC-07 | LOW | DEFECT | HIGH | CONFIRMED | The cash 'balance = counted bills' rule is enforced only in Goals.sources; an Every-month goal kept in cash, a savings-account goal on cash and save-to-cash move money into cash without touching the count | - |
| ARC-10 | LOW | DEFECT | HIGH | CONFIRMED | Ask-first recurring payments still get the reminder text 'Recurring payment · booked on its day' | - |
| ARC-11 | LOW | RISK | HIGH | CONFIRMED | Side state outside wallet.json still falls out of step on restore and device transfer (INT-12 still open), and PR 59 added more of it | - |

### Code quality

| Id | Sev | Type | Conf | Status | Title | Item |
|---|---|---|---|---|---|---|
| CODE-01 | LOW* | DEFECT | MEDIUM | CONFIRMED | Editing a goal saves the Goal object captured when the sheet opened: payday filling can run twice, kept/finished state reverts | - |
| CODE-07 | LOW | DESIGN_ISSUE | HIGH | CONFIRMED | Dead code and dead stored data left by PR 59/60 and earlier redesigns | - |
| CODE-10 | LOW | DEFECT | HIGH | CONFIRMED | Single-slot toast: the month-end goal message and the 'file couldn't be read' note are overwritten within the same call | - |
| CODE-11 | LOW | RISK | MEDIUM | PARTIALLY_CONFIRMED | Error-prone Compose patterns in new UI: unkeyed list blocks before keyed rows, state written during composition, domain objects in remember | - |
| CODE-12 | LOW | DESIGN_ISSUE | HIGH | CONFIRMED | Duplicate German key 'On +' still present; GermanTextTest misses duplicates and counts category names as translations | - |
| CODE-13 | LOW | DESIGN_ISSUE | HIGH | CONFIRMED | Two declared dependencies are unused (lifecycle-viewmodel-compose, lifecycle-runtime-compose) | - |
| CODE-14 | LOW | DESIGN_ISSUE | HIGH | CONFIRMED | The + sheet is still one 700-line composable (EntryContent, 52 KB) holding money logic | - |

### Money logic and tests

| Id | Sev | Type | Conf | Status | Title | Item |
|---|---|---|---|---|---|---|
| LOGIC-009 | LOW | DEFECT | HIGH | CONFIRMED | Keep counts the whole goal slice as kept even when part of it was already spent | - |
| LOGIC-010 | LOW | DEFECT | MEDIUM | PARTIALLY_CONFIRMED | A salary confirmed late with 'Ask me first' fills last month's Every month goal, which is closed at once | - |
| LOGIC-012 | LOW | DEFECT | HIGH | CONFIRMED | Deleting a goal purchase still leaves the goal Done and empty | - |
| LOGIC-014 | LOW | DEFECT | HIGH | CONFIRMED | Deleting a paid planned payment still turns its payment into a 'recurring payment' in Budget | - |
| LOGIC-015 | LOW | DEFECT | HIGH | CONFIRMED | Deleting 'Family & friends' still turns money received from family into refunds that lower spending | - |
| LOGIC-017 | LOW | DEFECT | HIGH | CONFIRMED | The month's spent total and the category bars still disagree after a refund in a category without spending | - |
| LOGIC-018 | MEDIUM | DEFECT | HIGH | CONFIRMED | 'Count recurring payments in the limit' still counts savings plans from locked accounts and friends' shares | - |
| LOGIC-019 | LOW | DEFECT | HIGH | CONFIRMED | Expected money with a date is still missing from Budget's money still coming | - |
| LOGIC-020 | LOW* | SUBJECTIVE* | HIGH | PARTIALLY_CONFIRMED | Spending a buy goal still counts the whole saved amount against this month's spending limit | - |

### UI/UX

| Id | Sev | Type | Conf | Status | Title | Item |
|---|---|---|---|---|---|---|
| UX-001 | LOW* | DESIGN_ISSUE | HIGH | PARTIALLY_CONFIRMED | Goal money actions are split over three surfaces that behave differently; Release for a goal is hidden in its edit form | 1 |
| UX-003 | LOW* | DEFECT | HIGH | CONFIRMED | Account Set aside / Release silently books less than the button says | 1, 11 |
| UX-004 | LOW | DEFECT | HIGH | CONFIRMED | German: the 'Set aside' amount label reads as the verb 'Zurücklegen' (an instruction), next to a button with the same word | 2 |
| UX-008 | MEDIUM | DEFECT | HIGH | CONFIRMED | TalkBack: several switches announce no on/off state, the bottom bar announces no selected tab, goal colour swatches are unlabeled 32 dp targets | - |
| UX-009 | MEDIUM | SUSPECTED_DEFECT | MEDIUM | UNVERIFIED | Lock screen and PIN dialogs don't fit a phone in landscape (no scroll), so the last key rows and 'Forgot PIN?' are cut off | 15 |
| UX-010 | LOW | DESIGN_ISSUE | HIGH | CONFIRMED | Tablet/landscape: bottom sheets span the full window and cover the side rail, while goal forms are capped at 560 dp | 20 |
| UX-013 | LOW | SUBJECTIVE* | HIGH | PARTIALLY_CONFIRMED | Goal form copy contradicts itself and uses jargon ('Keep it set aside when it's full' = 'moves to Done goals'; '+ Name a part') | 18 |
| UX-014 | LOW | DEFECT | HIGH | CONFIRMED | Settings tab: German one-line summaries are cut, hiding the app-lock state | 16 |
| UX-015 | LOW | SUSPECTED_DEFECT | MEDIUM | UNVERIFIED | Widget: German locked state ('Entsperren zum Ansehen') pushes the days-left text out of a 4×1 widget | - |
| UX-016 | LOW | DESIGN_ISSUE | HIGH | CONFIRMED | Budget warning notification: the vague 'Turn off' action disables all budget warnings, and warnings share the 'Payment reminders' channel | 17 |
| UX-017 | LOW | SUBJECTIVE* | MEDIUM | PARTIALLY_CONFIRMED | Budget › Calendar: up to three stacked selectors, 'Chart' means two different things, and amounts at 9.5 sp | 14 |

### Product

| Id | Sev | Type | Conf | Status | Title | Item |
|---|---|---|---|---|---|---|
| PROD-105 | LOW* | SUBJECTIVE* | HIGH | PARTIALLY_CONFIRMED | About 62 choices remain behind the 6 Settings rows; a third of them style the same lists different ways | 9 |
| PROD-107 | LOW* | OPPORTUNITY | HIGH | CONFIRMED | Setup stops before salary, rent and subscriptions, which the numbers depend on | 10 |
| PROD-108 | LOW | DESIGN_ISSUE | HIGH | CONFIRMED | The month wrap-up offers Set aside only into the default account's plain part, and nothing in Keep mode | - |
| PROD-110 | LOW | OPPORTUNITY | HIGH | CONFIRMED | Cash counting is + / − only; no typed count | 19 |

### Performance, security, reliability

| Id | Sev | Type | Conf | Status | Title | Item |
|---|---|---|---|---|---|---|
| PERF-4 | LOW | DESIGN_ISSUE | HIGH | CONFIRMED | Cold start and resume still do whole-file work on the main thread: wallet.json read + parse + migrations in the ViewModel constructor, weekly safety copy serialized on the main thread, refreshDay run twice; backup actions also on the main thread | - |
| PERF-5 | LOW | DESIGN_ISSUE | MEDIUM | PARTIALLY_CONFIRMED | Home redoes whole-history work on every recomposition (sort, search filter, hidden count, wrap-up with its own Ledger) and recomposes on unrelated changes because Fmt is a new unstable object each time | - |
| PERF-6 | LOW | DESIGN_ISSUE | HIGH | CONFIRMED | Background surfaces re-read and fully parse wallet.json many times: on the main thread in every ReminderReceiver broadcast, three parses per daily check and per boot, and a full parse each time the Quick Settings panel opens | - |
| PERF-7 | LOW | DESIGN_ISSUE | HIGH | CONFIRMED | Keep-at-least mode: past-month stats rescan all entries per account, and QuickAdd.saved builds two fresh Ledgers inside the save lock after every write | - |
| PERF-8 | LOW | RISK | HIGH | CONFIRMED | Auto Backup on Android 8-11 still uploads wallet.json without requiring client-side encryption | - |
| PERF-10 | LOW | DESIGN_ISSUE | HIGH | CONFIRMED | Recovery: the kept unreadable file is reachable only while the recovery screen is up; its copy among safety copies is deleted after 30 days | - |
| PERF-11 | LOW | DESIGN_ISSUE | HIGH | CONFIRMED | Every save copies the whole old file to wallet.json.bak (delete-then-copy, not synced), so .bak is only one change old and can be left truncated when storage is full | - |
| PERF-12 | LOW | DESIGN_ISSUE | HIGH | CONFIRMED | Privacy surfaces: with App lock on the widget still shows 'Over budget in <month>' in the warning colour state, and without App lock nothing is protected on the lock screen or in recents | - |
| PERF-13 | LOW | RISK | HIGH | CONFIRMED | App lock unchanged: 4-digit PIN, weak-class biometrics, lockout end stored as wall-clock time, 10-minute grace after the app's own pickers | - |
| PERF-14 | LOW | RISK | HIGH | CONFIRMED | Restore and live data trust: backup version never checked, amounts not range-checked on restore, live prices/rates only checked for >0 and finite | - |

### Red team (new)

| Id | Sev | Type | Conf | Status | Title | Item |
|---|---|---|---|---|---|---|
| RED-04 | LOW | DESIGN_ISSUE | HIGH | CONFIRMED | Budget › Chart compares this month so far with the whole previous month, so spending looks 'less than last month' (green) and money in looks short (red) for most of every month | 13 |
| RED-05 | LOW | DESIGN_ISSUE | HIGH | CONFIRMED | Category recognition: first names override brands ('Jack & Jones', 'Tim Hortons', 'Paul Hewitt', 'Emma' mattress, 'Beitrag Jan' -> Family & friends) and common German chains are missing (Müller, Action, Primark, Bio Company, Lotto) | - |
| RED-06 | LOW | RISK | MEDIUM | PARTIALLY_CONFIRMED | While the recovery screen is up, reminders keep firing from the partly read file and 'Mark paid' is applied only in memory with a success toast, then lost if a copy is restored | - |
| RED-07 | LOW | DEFECT | HIGH | CONFIRMED | Amount keypad stops at 7 whole digits, so typical amounts in no-decimal currencies like Indonesian rupiah (a 12.000.000 Rp hotel) can't be typed on + or in the calculator | - |

### Add-on checks (A11)

| Id | Sev | Type | Conf | Status | Title | Item |
|---|---|---|---|---|---|---|
| ADD-03 | LOW | DEFECT | MEDIUM | PARTIALLY_CONFIRMED | At font scale 1.3 many fixed-width labels are cut (two-button rows, accent names, Settings summaries); nothing shrinks them | 24 |
| ADD-04 | LOW | DEFECT | HIGH | CONFIRMED | A 'This month' backup or safety copy taken during a trip moves the trip start to the backup day: after restoring it, Trip budget forgets the trip spending so far although the entries are still there | - |
| ADD-06 | LOW | DEFECT | HIGH | CONFIRMED | Typed amounts overflow: Money.parse turns a long number into a huge or negative amount (no length limit in text fields) | - |
| ADD-07 | LOW | DESIGN_ISSUE | HIGH | CONFIRMED | wallet.json bytes differ for the same data: the hidden-items list is written in set order, so a save after a load can change the file without any change | - |
| ADD-08 | LOW | DESIGN_ISSUE | HIGH | CONFIRMED | German wording slips: 'Rounding' is 'Runden' (reads as a verb or 'laps'), Settings summary says '1 Tag vorher / Am selben Tag' while the owner-picked pills say '1 Tag davor / Am Tag', and the cash pocket is named 'Zurücklegen' | - |

### Inventory: shell, Home, Budget, entry points (A12)

| Id | Sev | Type | Conf | Status | Title | Item |
|---|---|---|---|---|---|---|
| INV1-03 | LOW | DEFECT | HIGH | CONFIRMED | 'Log cash' app shortcut without a cash account opens a normal spending on the bank account, without saying so | - |
| INV1-04 | LOW | DESIGN_ISSUE | HIGH | CONFIRMED | Month wrap-up 'Not now' closes the card for good, although the label promises later | - |
| INV1-05 | LOW | DEFECT | HIGH | CONFIRMED | A snoozed payment reminder reappears after 3 h even when the payment was paid, changed or deleted meanwhile | - |
| INV1-06 | LOW | RISK | LOW | UNVERIFIED | App-icon shortcuts may restart the app (launcher clears the task for manifest shortcuts), unlike widget/tile/notifications which keep it | - |
| INV1-07 | LOW | DESIGN_ISSUE | HIGH | CONFIRMED | TalkBack misses state on Setup's budget-mode choice, action pills read as 'selected', Home's eye toggle, Budget's end-of-range month arrows and calendar days | - |
| INV1-08 | LOW | DEFECT | HIGH | CONFIRMED | Home Recent says 'Everything here is hidden.' and counts hidden entries it can't show when entries are dated later | - |

### Inventory: + sheet, Money, sheets (A13)

| Id | Sev | Type | Conf | Status | Title | Item |
|---|---|---|---|---|---|---|
| INV2-02 | LOW | DEFECT | MEDIUM | PARTIALLY_CONFIRMED | The + sheet's hand-picked currency is lost when a draft is restored and when 'Make it recurring' hands the amount over | - |
| INV2-03 | LOW | DEFECT | HIGH | CONFIRMED | A depot can be made the default account; +, planned and recurring forms then start on an account their pickers hide, and spending is booked from depot cash | - |
| INV2-04 | LOW | DEFECT | HIGH | CONFIRMED | 'Hide amounts' does not cover the + sheet's Correct balance and Set aside/Release screens | - |
| INV2-06 | LOW | DEFECT | HIGH | CONFIRMED | Two + sheet states show a disabled main button that does not say why (empty category limit; Move edit with From = To) | - |
| INV2-07 | LOW | DEFECT | HIGH | CONFIRMED | Editing a paid planned payment or a settled 'owes you' item changes the item but not its booked entry | - |
| INV2-08 | LOW | DEFECT | HIGH | CONFIRMED | Shared recurring payment accepts friends' parts above the total, so they 'owe' more than was paid | - |
| INV2-09 | LOW | DESIGN_ISSUE | HIGH | CONFIRMED | Deleting an entry does not say what else goes with it (lend: owed item and repayments; income: its savings part) | - |
| INV2-10 | LOW | DESIGN_ISSUE | HIGH | CONFIRMED | Accessibility gaps in the + sheet, goal and calculator screens not covered by UX-008 | - |
| INV2-11 | LOW | SUSPECTED_DEFECT | MEDIUM | UNVERIFIED | 'Get today's rate' inside the rate dialog reports its result in a toast drawn under the dialog | - |
| INV2-12 | LOW | DESIGN_ISSUE | MEDIUM | PARTIALLY_CONFIRMED | A goal can offer '+ Set aside' while no account can give to it; the dialog shows an empty 'From' and a disabled button | - |

### Inventory: Settings and the rest (A14)

| Id | Sev | Type | Conf | Status | Title | Item |
|---|---|---|---|---|---|---|
| INV3-02 | LOW | DEFECT | HIGH | CONFIRMED | With 'Go online for rates and prices' off, tapping a Main-currency or 'Show amounts in' chip still fetches rates online | - |
| INV3-03 | LOW | DEFECT | HIGH | CONFIRMED | Currency lists you edit reorder rows while you tap + Add / − Remove | - |
| INV3-06 | LOW | DEFECT | HIGH | CONFIRMED | A category's own colour is not the colour the picker previewed | - |
| INV3-07 | LOW | DESIGN_ISSUE | HIGH | CONFIRMED | A custom accent colour can make filled buttons and accent text unreadable (down to 1.9:1) | - |
| INV3-08 | LOW | DEFECT | HIGH | CONFIRMED | The 'Recognise category from text' switch is ignored when creating recurring payments | - |
| INV3-09 | LOW | RISK | HIGH | CONFIRMED | Two switches that loosen App lock skip the PIN check the other loosening switches require | - |
| INV3-10 | LOW | DEFECT | HIGH | CONFIRMED | 'Change PIN' ends with the toast 'App lock is on' | - |
| INV3-11 | LOW | DESIGN_ISSUE | MEDIUM | PARTIALLY_CONFIRMED | The card scanner and the installer settings screen make the app ask for the PIN again | - |
| INV3-12 | LOW | DESIGN_ISSUE | MEDIUM | PARTIALLY_CONFIRMED | Text fields have no accessible name: the placeholder is not part of the field's semantics | - |
| INV3-13 | LOW | DESIGN_ISSUE | HIGH | CONFIRMED | Selection and disabled states are not announced in Customise colours, look previews, category editor, loyalty colours and Recent (beyond UX-008) | - |
| INV3-14 | LOW | DESIGN_ISSUE | HIGH | CONFIRMED | Touch targets below 48 dp remain in Settings, Categories, Learned words and Pay & cards (round 2 UX-6 partly open) | - |
| INV3-16 | LOW | DESIGN_ISSUE | HIGH | CONFIRMED | Backup page wording left over from the old switches ('On:'/'Off:', 'without your history', 'Keep 3/7/14/30' without a unit) | - |
| INV3-17 | LOW | DESIGN_ISSUE | HIGH | CONFIRMED | Categories page: the editor sits above the tiles, so tapping a lower tile changes an editor that is off-screen (round 2 UX-17 still open) | - |
| INV3-18 | LOW | RISK | HIGH | CONFIRMED | Backup files are plain JSON and pile up in public Downloads (round 2 SEC-13 still open) | - |

## Changes the synthesis made to agent ratings

| Id | Change | Why |
|---|---|---|
| ARC-02 | HIGH -> MEDIUM; DEFECT -> RISK | Mechanism reproduced (A01, A03, A10). Severity lowered HIGH->MEDIUM, type DEFECT->RISK: such data can only exist if PR 57 build was installed, goal money put in and the balance corrected inside the ~4 h between the PR 57 and PR 59 merges on 10 Dec (A10 git history). The lasting problem is the missing format version (cluster RC-01). LOGIC-021 merged here. |
| CODE-01 | MEDIUM -> LOW | Reproduced by A02; red team lowered to LOW: needs Goals.automatic to change the goal while its edit sheet is open. |
| LOGIC-020 | MEDIUM -> LOW; DEFECT -> SUBJECTIVE | Behaviour confirmed (Goals.spend books an OUT). Round 2 recorded LOG-9 as "User decision (kept for the record)" (round2/FINDINGS.json), so type changed DEFECT->SUBJECTIVE. Owner question Q4. Owner-decision check (A11 flag): kept as is. The agent field `type` stays DEFECT by schema design; `type_final` SUBJECTIVE is the synthesis value. Memory project-audit.md lists "goal purchase counting in limit (LOG-9)" as a user decision. |
| UX-001 | MEDIUM -> LOW | Confirmed from source (GoalsUi, SetAside). UI change: awaiting pick, decision page item 1. Owner-decision check (A11 flag) partly accepted: goals.md says "buttons = main only ... Take out lives in the goal sheet", so "Release is in the goal form" is the owner's choice, and the simplest alternative (Release button on the goal row) is withdrawn. Still valid: the same goal opens different things on Goals, the account sheet and Recent. Item 1 A (one goal sheet) fits the owner rule. Severity MEDIUM->LOW, P3; item 1 stays because it also carries LOGIC-005 (P1). |
| UX-003 | MEDIUM -> LOW | Confirmed (EntrySheet.kt:920-923 vs 993-996); red team lowered to LOW because the hint line and toast state the real amount. Fix with item 1 / item 11. |
| UX-013 | DESIGN_ISSUE -> SUBJECTIVE | Confirmed. Awaiting pick, item 18. Owner-decision check (A11 flag) accepted: "Keep it when it's full" is the owner's own wording (goals.md). Kept as SUBJECTIVE with one piece of evidence: since PR 60 "Keep" also names the Every-month button with another meaning (project-audit.md, pick 1A). Item 18 is the owner's call; "Today" is a fine answer. |
| UX-017 | DESIGN_ISSUE -> SUBJECTIVE | Confirmed from source. Awaiting pick, item 14. Owner-decision check (A11 flag) accepted: List/Calendar and Tiles/Chart were owner picks (visual-fixes.md, Calendar picks). Only the 9.5 sp amount size is a legibility point outside the picks; item 14 stays as an offer. |
| PROD-101 | HIGH -> MEDIUM | Behaviour confirmed (Ledger.limitFor SPEND returns the fixed limit). Not a defect: a spending cap is not meant to move when money is set aside, and the owner chose both modes. The valid part is three unlinked "what is left" numbers. Severity HIGH->MEDIUM (red team). Awaiting pick, item 3. Owner-decision check (A11 flag): A11 suggested SUBJECTIVE/OPPORTUNITY; not accepted. The owner chose both budget modes (wallet-app-requirements.md, App feedback 1), and that part is not questioned. Three unlinked "what is left" numbers are a clarity cost no pick covers, so DESIGN_ISSUE MEDIUM stays. Option 3 B (Keep at least as default) questions an owner choice and is only an option. The agent field `severity` stays HIGH by schema design; `severity_final` is MEDIUM. |
| PROD-102 | HIGH -> MEDIUM | Absence confirmed (no month-end projection in ui/). Value lowered HIGH->MEDIUM: the Notes "Ready" line was a cash-out-today figure that Money already shows. Awaiting pick, item 4. |
| PROD-105 | MEDIUM -> LOW; DESIGN_ISSUE -> SUBJECTIVE | Counted by script. Awaiting pick, item 9. Owner-decision check (A11 flag) accepted: the 5 list-style switches, the per-screen defaults, safety copy options and the backup scope were each picked by the owner (visual-fixes.md 8 Dec "Settings choices", "Remember/reset screens picked C", round 4 A2 and B5). Recommending their removal is a preference, so SUBJECTIVE LOW, P3. The count (about 62 choices) is correct. Item 9 stays as an offer only. |
| PROD-107 | MEDIUM -> LOW | Absence confirmed. Low value now: the only user has finished setup already. Awaiting pick, item 10. |
| PERF-3 | MEDIUM -> LOW | Mechanism confirmed in source; needs a hostile app on the phone. Red team lowered to LOW. Fix together with PERF-1 (same intents). |
| PERF-9 | MEDIUM -> LOW | Workflow facts confirmed (build.yml). Owner set the private key since 1.0.35 (memory, via A10), so the live risk is a silent fallback if the secret disappears and key use on claude/** branches. Severity MEDIUM->LOW; still P2 because the fix is S. |

## Merged findings (nothing was dropped)

| Id | Merged into | Reason |
|---|---|---|
| ARC-01 | LOGIC-004 | MERGED into LOGIC-004 (same currency-switch defect; LOGIC-004 also covers that no account can feed goals afterwards). Reproduced by A01, A02, A03 and SYN. |
| ARC-03 | LOGIC-001 | MERGED into LOGIC-001 (same keep-at-least history defect, both reproduced). |
| CODE-02 | LOGIC-004 | MERGED into LOGIC-004. |
| CODE-08 | ARC-05 | MERGED into ARC-05 (same wallet.json readers; one reader fixes both). |
| CODE-09 | ARC-12 | MERGED into ARC-12. |
| LOGIC-002 | ARC-06 | MERGED into ARC-06. |
| LOGIC-007 | ARC-04 | MERGED into ARC-04 (income side). |
| LOGIC-008 | ARC-07 | MERGED into ARC-07. |
| LOGIC-013 | ARC-04 | MERGED into ARC-04 (shared-bill side). |
| LOGIC-016 | CODE-03 | MERGED into CODE-03. |
| LOGIC-021 | ARC-02 | MERGED into ARC-02 (same double count; A10 found LOGIC-021 framing as RISK closer to the truth, kept on ARC-02 as severity_final MEDIUM RISK). |
| UX-012 | CODE-04 | MERGED into CODE-04. |
| PROD-106 | UX-005 | MERGED into UX-005. Owner-decision check: its "Cash gets an optional set-aside pocket" part is withdrawn; the owner picked two cash pockets To spend / Saved (cash-redesign.md, option A). |
| PROD-111 | CODE-04 | MERGED into CODE-04. |
| ADD-05 | LOGIC-014 | MERGED into LOGIC-014 (same cause: Ledger.recurringOut treats every BILL whose sourceId is not an open planned id as recurring; LOGIC-014 reaches it by delete, ADD-05 by a "This month" backup). The one fix (recognise recurring BILLs by recurring id) closes both. Reproduced by A11. |

## Rejected findings

| Id | Title | Reason |
|---|---|---|
| PROD-109 | Learned words remember the category, not the account | Confirmed (Ops.learn stores only the category). REJECTED in the update pass: the owner declined exactly this ("declined per-shop account memory", wallet-app-requirements.md, bug-hunt ideas 8 Dec). A11 flag accepted. |

No other finding was rejected. Where a claim was overstated, the severity or type was lowered instead (table above). UNVERIFIED (need a device): UX-009, UX-015, INV1-06, INV2-11.


## Owner-decision check (update pass)

A11 compared every finding with the owner's recorded decisions (project memory). The synthesis read each quoted memory line itself. Verdicts are in the status reasons; short list:

- **LOGIC-020**: Owner-decision check (A11 flag): kept as is. The agent field `type` stays DEFECT by schema design; `type_final` SUBJECTIVE is the synthesis value. Memory project-audit.md lists "goal purchase counting in limit (LOG-9)" as a user decision.
- **UX-001**: Owner-decision check (A11 flag) partly accepted: goals.md says "buttons = main only ... Take out lives in the goal sheet", so "Release is in the goal form" is the owner's choice, and the simplest alternative (Release button on the goal row) is withdrawn. Still valid: the same goal opens different things on Goals, the account sheet and Recent. Item 1 A (one goal sheet) fits the owner rule. Severity MEDIUM->LOW, P3; item 1 stays because it also carries LOGIC-005 (P1).
- **UX-005**: Owner-decision check (A11 flag) partly accepted: Everyday | Savings, Set aside / Release (pick 3A, project-audit.md) and the "Auto" tag (goals.md) are owner picks; the rename of the Auto chip is withdrawn. The leftover old words (Savings / To savings / Saved / locked) are not covered by any pick, so the finding stays P2.
- **UX-013**: Owner-decision check (A11 flag) accepted: "Keep it when it's full" is the owner's own wording (goals.md). Kept as SUBJECTIVE with one piece of evidence: since PR 60 "Keep" also names the Every-month button with another meaning (project-audit.md, pick 1A). Item 18 is the owner's call; "Today" is a fine answer.
- **UX-017**: Owner-decision check (A11 flag) accepted: List/Calendar and Tiles/Chart were owner picks (visual-fixes.md, Calendar picks). Only the 9.5 sp amount size is a legibility point outside the picks; item 14 stays as an offer.
- **PROD-101**: Owner-decision check (A11 flag): A11 suggested SUBJECTIVE/OPPORTUNITY; not accepted. The owner chose both budget modes (wallet-app-requirements.md, App feedback 1), and that part is not questioned. Three unlinked "what is left" numbers are a clarity cost no pick covers, so DESIGN_ISSUE MEDIUM stays. Option 3 B (Keep at least as default) questions an owner choice and is only an option. The agent field `severity` stays HIGH by schema design; `severity_final` is MEDIUM.
- **PROD-105**: Owner-decision check (A11 flag) accepted: the 5 list-style switches, the per-screen defaults, safety copy options and the backup scope were each picked by the owner (visual-fixes.md 8 Dec "Settings choices", "Remember/reset screens picked C", round 4 A2 and B5). Recommending their removal is a preference, so SUBJECTIVE LOW, P3. The count (about 62 choices) is correct. Item 9 stays as an offer only.
- **PROD-106**: Owner-decision check: its "Cash gets an optional set-aside pocket" part is withdrawn; the owner picked two cash pockets To spend / Saved (cash-redesign.md, option A).
- **PROD-109**: REJECTED in the update pass: the owner declined exactly this ("declined per-shop account memory", wallet-app-requirements.md, bug-hunt ideas 8 Dec). A11 flag accepted.
- **PROD-110**: Owner-decision check (A11 flag) accepted: the "drop the Keep my last count switch" part is withdrawn; the switch was an owner pick (cash-redesign.md, PR 51). The typed count stays as the opportunity (item 19).
- **RED-03**: Owner-decision check (A11 flag) partly accepted: "Travel mode makes savings spendable" is an owner decision (wallet-app-requirements.md, App feedback 2), so savings-account goal money becoming spendable is by design, not a defect. Still valid and reproduced: Spent on a trip goal books the whole goal as one day of trip spending, and how goal money behaves in travel mode was never decided after pick 3A (owner question Q15).
- **SYN-02**: Owner-decision check (A11 flag) accepted: recommendation (2) (publish only after a manual step) contradicted "always merge PRs into main right away once the build passes, don't ask" (android-build.md) and was removed from the recommendation.

## Status reasons for P1 findings

- **LOGIC-005** (The same euros count in two goals: a savings-account goal includes money already set aside for another goal): Reproduced by A03, A10 and SYN (goals show 11.200 EUR on an 8.200 EUR account). Wrong numbers in the new saving model. Part of RC-02.
- **PROD-103** (Money paid back through + › Received does not close the person's 'owes you' item, so it is still expected and counted twice): Reproduced by A05 and SYN (Lena still owes 40 EUR after + Received from Lena). Common daily path, double count in Coming up and After planned & owed. UI change: awaiting pick, item 5.
- **PROD-104** (Nothing leaves the phone by itself, the app never mentions Android backup (Help says the data is only on the phone), and the backup reminder has no button): Confirmed: Help.kt:101 says data is "Only in this app on your phone"; reminder toast has no action and names a removed path (WalletViewModel.kt:441-442); no SAF folder export. Biggest real-loss risk for a one-phone app. Awaiting pick, item 6; the "Back up now" action and the Help fix need no pick.
- **PERF-1** (Overdue reminders: "Mark paid" of planned payment p<n> is the same PendingIntent as the "open" tap of p<n+1> (round-2 SEC-1 is NOT fixed)): Confirmed by SYN in source (Reminders.kt:136 open uses code, :146 Mark paid uses code+1, same Intent filter, FLAG_UPDATE_CURRENT) and by test: 89 of 99 neighbour ids p1..p100 collide. Normal posting order makes Mark paid of p(n) do nothing; a later re-post makes the tap on p(n+1) book p(n). Toast + 5 s Undo limit the harm, so HIGH stays but not P0.
- **PERF-2** (New save path: a change queued behind a running write is dropped when the screen closes for good (viewModelScope cancelled before the queued coroutine starts)): Code confirmed (WalletViewModel.kt:474 launch with default start; NonCancellable is inside the body). Reproduced on coroutines 1.6.4/1.7.3/1.9.0 (A06, A10). Rare on Android 12+, but a one-line fix of a silent data loss.
- **RED-01** (Set aside cap and the account's 'Free to spend' ignore the credit-card debt paid from that account; after the card pay-off, free and spendable money go negative): Reproduced by A10 and SYN: Set aside room = whole balance while the card owes 500 EUR from it; after pay-off the plain set-aside part silently shrinks by 500 (SYN) or free goes to -500 with a goal (A10). Hits every user with a card. Part of RC-02; display choice awaiting pick, item 11, but the core cap fix needs no pick.
- **SYN-01** (No safety copy is taken before an app update or before load-time migrations rewrite the file): SYN finding, confirmed from source (see evidence).
