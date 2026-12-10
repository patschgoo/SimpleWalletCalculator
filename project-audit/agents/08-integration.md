# Round 2 report: Integration & cross-component consistency (INT)

Reviewer 8. Scope: problems **between** modules (core ↔ UI, core ↔ background receivers, backup ↔ goals, categories ↔ refunds ↔ goals, Budget ↔ Calendar ↔ Home ↔ notifications). Repo read at `08828b6`; nothing in the repo was changed.

**How the claims were checked.** Throwaway JUnit tests ran in my own copy (`/tmp/int-repo`):
- `core/src/test/kotlin/app/simplewallet/core/IntSeamsTest.kt`
- `IntSeams2Test.kt`, `IntSeams3Test.kt`, `IntSeams4Test.kt`

Each one prints the numbers quoted below. Run with `gradle … :core:test --tests 'app.simplewallet.core.IntSeams*' -i`. UI-side claims come from reading the code, and each one is labelled that way.

Shared fixture: "Giro" is an everyday account (PART) with €3,000, and "Tagesgeld" is a savings account (WHOLE) with €5,000. Today is 8 Dec 2026.

---

### INT-1: "This month" / "Balances" backups and safety copies silently drop all money held in goals
- Category: Bugs
- Priority: HIGH
- Status: Confirmed bug
- Confidence: high
- Files: core/src/main/kotlin/app/simplewallet/core/Backup.kt:14-38 (esp. :20 and :24), core/src/main/kotlin/app/simplewallet/core/Goals.kt:40-45, app/src/main/java/app/simplewallet/ui/SettingsScreen.kt:522-526 (backup scope), :581 (safety-copy scope), app/src/main/java/app/simplewallet/WalletViewModel.kt:279, :43 (`Backup.text`)
- Problem: `Backup.withoutHistory` has two steps that don't fit together:
  - It bakes each account's balance as of the cut into `openingCents` (`l.nativeCash`). That figure already has every GOAL put-in taken off.
  - It then drops every entry dated on or before the cut (`d.txs.filter { it.date.isAfter(cut) }`).

  Money in a buy goal or an Every-month goal exists only as the sum of its GOAL entries (`Goals.heldBy`). After a restore, that money is gone from the goal and was never put back into any account. The data simply loses it.
- Why it matters: The user picks "This month" or "Balances" in Settings › Backup (for privacy) or for automatic safety copies. Restoring such a file shows the goal as empty and the total unchanged, so the goal money disappears without a trace. The user would only notice months later, when the "Phone" goal shows €0. Copies taken right before a restore or delete-all use scope 0 and are safe. Routine safety copies, and the "Back up" file, use the chosen scope.
- Evidence: test `IntSeamsTest.int1_backupScopesLoseGoalMoney`. €500 was put into a buy goal on 20 Nov and €100 into an Every-month goal on 2 Dec:
  ```
  INT-1 before: total=740000 held=[50000, 10000] visible=800000
  INT-1 scope=1 after restore: total=740000 held=[0, 10000] visible=750000 lost=50000
  INT-1 scope=2 after restore: total=740000 held=[0, 0] visible=740000 lost=60000
  INT-1 Back up (This month): lost=50000
  ```
- Fix: In `withoutHistory`, keep every `TxKind.GOAL` entry whatever its date, and add the pre-cut GOAL amounts back into that account's baked `openingCents`. Then balances stay the same and `heldBy` still adds up. The alternative is to bake each goal's held amount into a per-goal opening amount, i.e. extend `potCents` to all money-holding goals. Add a round-trip test: visible money (total + held) is unchanged for every scope.
- Benefit: Backups can no longer lose money; privacy scopes become safe to use.
- Complexity: S
- Dependencies: none
- Related: PROD-1, SEC-13, ARCH-4, LOG-14

### INT-2: Deleting a spending category turns a pending refund into Salary income, which then fills payday goals
- Category: Bugs
- Priority: MEDIUM
- Status: Confirmed bug
- Confidence: high
- Files: core/src/main/kotlin/app/simplewallet/core/Ops.kt:577-588 (`owed … refundCat = null` at :586; recurring at :585), core/src/main/kotlin/app/simplewallet/core/Ops.kt:117-122 (`settleOwed` fallback), core/src/main/kotlin/app/simplewallet/core/Goals.kt:285-287 (`isPayday`)
- Problem: `deleteCategory` treats the places that use a category differently:
  - Past entries move to "Other".
  - Planned payments move to "Other".
  - Expected money's `refundCat` is set to **null**.
  - Recurring payments get **null**, while their past bookings get "Other".

  When the refund later arrives, `settleOwed` falls back to `MoneyIn.guess(name) ?: MoneyIn.SALARY`. The money-back is then booked as income: spending isn't lowered, Budget income rises, and `Goals.automatic` treats it as payday.
- Why it matters: Tidying up categories changes how money that hasn't arrived yet will be counted. That isn't visible on the delete confirmation, which says entries move to "Other". The payday side effect moves real money out of an account into a goal.
- Evidence: test `IntSeamsTest.int2_deleteCategoryTurnsRefundIntoIncome`. A €80 jacket and an expected €80 return refund, both in "Shopping"; a goal fills €50 on payday:
  ```
  INT-2 control: cat=shop spent=0 income=0 goalHeld=0 msgs=[]
  INT-2 after delete: owed.refundCat=null oldTx.cat=other
  INT-2 deleted: cat=income spent=8000 income=8000 goalHeld=5000 msgs=[payday|1|5000]
  ```
- Fix: In `deleteCategory`, map `refundCat` the same way as entries: a spending category goes to "other", a money-in category to `MoneyIn.SALARY`. Map recurring expense categories to "other", not null, so past and future bookings agree. Add a test where a delete leaves `isRefund` unchanged for pending items.
- Benefit: Category clean-up no longer changes money that is still coming, or triggers goal transfers.
- Complexity: S
- Dependencies: none
- Related: LOG-11, PROD-2, LOG-13, PROD-18

### INT-3: The "today" reminder for a recurring payment depends on whether the app was opened before 9:00, and is then labelled "Entry dated later"
- Category: Bugs
- Priority: MEDIUM
- Status: Confirmed bug (core output); notification text from code reading
- Confidence: high
- Files: core/src/main/kotlin/app/simplewallet/core/Calendar.kt:95-107, app/src/main/java/app/simplewallet/Reminders.kt:82 (dedupe key), :119-123 (`body()`), app/src/main/java/app/simplewallet/WalletViewModel.kt:256 (booking on open)
- Problem: Notifications are de-duplicated by `"date|source|id"`.
  - **App not opened before the 9:00 check:** the day before, a recurring payment is announced as `2026-12-09|recurring|r3` ("Tomorrow: Netflix"). On the day it has the same key, so no "Today" note comes.
  - **App opened before 9:00:** `processRecurring` has already booked it as an entry. `Reminders.due` now returns it as source `tx` with the entry's id. That is a new key, so a second note appears. Its body is `else -> "Entry dated later"`, which is wrong: it is a recurring payment booked today.

  The code comment at Calendar.kt:100 ("A recurring payment the app already booked this morning still gets its 'today' note") describes the second case as if it were the rule, but it only happens because the key changed.
- Why it matters: The same payment produces one note or two depending on whether the phone happened to be unlocked early, and the second note has the wrong label. The user can't predict reminders, and the German text "Später datierter Eintrag" for a Netflix bill is confusing.
- Evidence: test `IntSeamsTest.int3_reminderTodayNoteDependsOnAppOpen`:
  ```
  INT-3 day before: [2026-12-09|recurring|r3]
  INT-3 due day, app not opened: [2026-12-09|recurring|r3]
  INT-3 due day, app opened before 9 (booked): [2026-12-09|tx|4]
  ```
- Fix: In `Reminders.due`, map an entry whose `sourceId` is a recurring id back to `source = "recurring", id = rid`, so the key is stable. Then decide explicitly whether a day-of note is wanted: if so, add the notice bucket ("ahead" or "today") to the key. In `body()`, label booked recurring entries "Recurring payment · booked today".
- Benefit: Reminders are predictable and correctly labelled.
- Complexity: S
- Dependencies: none
- Related: SEC-1, LOG-6, PERF-6

### INT-4: Five different definitions of "what is still coming" disagree on the same data
- Category: Inconsistencies
- Priority: MEDIUM
- Status: Confirmed bug (core views); Home row from code reading
- Confidence: high
- Files:
  - app/src/main/java/app/simplewallet/ui/HomeScreen.kt:409-425 (Home Coming up)
  - core/src/main/kotlin/app/simplewallet/core/Calendar.kt:48-66 (Calendar)
  - core/src/main/kotlin/app/simplewallet/core/Calendar.kt:95-114 (notifications)
  - core/src/main/kotlin/app/simplewallet/core/Ledger.kt:350-371 (Budget `recurringOut`/`recurringDueCents`)
  - core/src/main/kotlin/app/simplewallet/core/Ledger.kt:255-272 (`stillDueThisMonth`, used by keep mode and travel)
  - core/src/main/kotlin/app/simplewallet/core/Ops.kt:207-212 (card fee added at booking)
  - core/src/main/kotlin/app/simplewallet/core/Ledger.kt:478 (`mainAmount`)
- Problem: Each view walks recurring payments, planned payments and dated entries itself, with different rules:

  | Rule | Home Coming up | Calendar | Notifications | Budget "still due" | Keep mode `stillDueThisMonth` |
  |---|---|---|---|---|---|
  | Card fee on foreign recurring | no (native amount) | no | no | no | no (booking adds it) |
  | Paused, resumes this month | shown | shown | shown | **hidden** | counted |
  | Bill from a locked savings account | shown | shown | shown | counted | **excluded** |
  | Hidden planned payment | **hidden** | shown | **reminded** | n/a | counted |
  | Undated planned payment | shown | no | no | no | **counted** |

- Why it matters:
  - The keep-mode room, the Budget limit line, the Calendar and the notifications give different "what's still to pay" figures for the same month.
  - The amount announced for a foreign bill is below what is then booked.
  - "Hidden · still counted" items still trigger notifications.
- Evidence: test `IntSeamsTest.int4_upcomingDefinitionsDisagree`:
  ```
  INT-4 Calendar: [Geschenk=4000, Bausparen=5000, AWS=10000, Gym=3000]
  INT-4 Budget recurringOut coming: [Bausparen=5000, AWS=10000] sum=15000
  INT-4 stillDueThisMonth (keep mode): 24000
  INT-4 Reminders.due(30d): [Geschenk=4000, Bausparen=5000, AWS=10000, Gym=3000]
  INT-4 AWS actually booked: [10200]
  ```
  The test data: AWS is $108 with a 2 % card fee. Bausparen comes from the locked account. Gym is paused until 28 Dec. Geschenk is hidden. "Irgendwann" (€70) has no date.
- Fix: Add one core function, for example `Upcoming.items(ledger, from, to)`, that returns each item once. The amount includes the card fee (`mainAmount + feeFor`), and each item carries flags (`paused`, `locked`, `hidden`, `undated`, `source`). Each screen then filters on the flags explicitly. Put a test on it so the five views agree, or differ only on purpose.
- Benefit: One number for "still to pay" everywhere; fewer places to fix next time (CQ-12 lists 7 copies of the loop).
- Complexity: M
- Dependencies: none
- Related: LOG-6, LOG-8, LOG-15, UX-2, CQ-12, PROD-16

### INT-5: `vm.update` shows the success message even when core refused the change (e.g. goal Put in / Take out that does nothing)
- Category: Bugs
- Priority: MEDIUM
- Status: Confirmed bug (core returns unchanged data); UI path Likely bug (code reading)
- Confidence: medium
- Files: app/src/main/java/app/simplewallet/WalletViewModel.kt:349, app/src/main/java/app/simplewallet/ui/GoalsUi.kt:336, :350-351, :375-381, core/src/main/kotlin/app/simplewallet/core/Goals.kt:105-110, :167-172, :183-188
- Problem: `update()` does `if (after == before) { if (message != null) showToast(message, null); return }`. The success text is shown with no Undo even though nothing happened.

  Many core functions signal "refused" by returning `d` unchanged, for example `putIn` and `takeOut` for a savings-account goal with no source or target. Take a savings-account goal on a WHOLE account kept in a currency no other account uses:
  - `Goals.sources` is empty, so `others` is empty.
  - `canStay` is false, so `other` stays null.
  - `ok` is still true for non-holding goals (`!putIn || !holds || other != null`).

  Tapping Put in then shows "Put in $100", and nothing changes.
- Why it matters: The user sees the success message but no money moved. This is a general pattern: any `vm.update(msg) { Ops.x }` where `x` can no-op has the same blind spot.
- Evidence: test `IntSeamsTest.int5_putInNoOpButUiToast`: `INT-5 room=400000 putIn(from=null) unchanged=true takeOut(to=null) unchanged=true`. UI: GoalsUi.kt:375 `val ok = cents != null && cents > 0 && !tooMuch && (!putIn || !holds || other != null)`.
- Fix:
  1. In `update()`, when `after == before`, show nothing, or a neutral "Nothing changed", instead of the success text.
  2. In GoalsUi, disable the button when `other == null && !canStay`, and explain "No account in %s to move from".
  3. Longer term, core ops could return a result type (`Changed`, `Refused(reason)`).
- Benefit: Messages describe what actually happened.
- Complexity: S
- Dependencies: none
- Related: LOG-2, LOG-3, ARCH-1, UX-10

### INT-6: Payday filling isn't linked to the income entry: deleting the income leaves the goal transfer, and re-entering it fills again
- Category: Logic problems
- Priority: MEDIUM
- Status: Confirmed bug
- Confidence: high
- Files: core/src/main/kotlin/app/simplewallet/core/Goals.kt:294-318, core/src/main/kotlin/app/simplewallet/core/Ops.kt:60-79 (`deleteTx` only follows `in:<id>` savings parts)
- Problem: Payday filling creates GOAL entries with `sourceId = goal.id`. Nothing points back to the income that caused them. `deleteTx` removes the income's own savings part (`"in:$id"`), but not the payday fill.

  So when the user corrects a salary entry by deleting it and typing it again (common after a wrong account or date), the goal is filled a second time. When the user deletes a wrong income, the goal keeps money that left the account because of it. The Undo toast only helps within 5 seconds of the original entry.
- Why it matters: The goal money and the account balance drift from reality. The user has no hint that a fill happened, apart from a toast at the time.
- Evidence: test `IntSeamsTest.int6_deleteIncomeKeepsPaydayFill`:
  ```
  INT-6 after delete income: goalHeld=20000 giro=280000 msgs=[payday|1|20000]/[]
  INT-6 re-added: goalHeld=40000 msgs=[payday|1|20000]
  ```
  This is one real salary but €400 in the goal, and Giro is €200 short.
- Fix: Tag payday fills with the income id, for example a `Tx.sourceId` of `"pay:<goalId>:<incomeId>"` or a second link field. Make `deleteTx` give fills back the same way it removes the `in:` savings part. When an income's amount is edited, leave the fill and show it in the edit sheet ("€200 of this went to Urlaub").
- Benefit: Delete and Undo of income behave as users expect; goal and account stay consistent.
- Complexity: M
- Dependencies: none
- Related: LOG-13, LOG-14, PROD-1

### INT-7: Category limits ignore recurring payments booked in that category, even with "count recurring in the limit" on
- Category: Logic problems
- Priority: MEDIUM
- Status: Confirmed bug
- Confidence: high
- Files: core/src/main/kotlin/app/simplewallet/core/Ledger.kt:393-404 (`byCategory` = OUT only), app/src/main/java/app/simplewallet/ui/BudgetScreen.kt:176-182 (`CategoryBar`), core/src/main/kotlin/app/simplewallet/core/Ops.kt:207-212 (recurring books BILL with `categoryId`)
- Problem: Since PR 53/54, recurring payments have a category and appear in Budget under a separate "Recurring" block. The category limit bars still use `byCategory`, which counts only `TxKind.OUT`. The built-in category "Subscriptions" is exactly where recurring payments go, yet a limit on it never fills.
- Why it matters: A user who sets "Subscriptions max €30" sees "€0 of €30" while paying €35.98 a month. The limit looks satisfied when it is broken.
- Evidence: test `IntSeams4Test.int12_plannedBillAndCategoryLimit`: `INT-12 subs limit=3000 spentInBar=0 (recurring in subs=3598)`, with `limitCountsRecurring=true`.
- Fix: When `countsRecurring` is on, or always for limit bars, add the month's booked recurring payments in that category (`recurringOut(m).filter { done }` grouped by category) to the bar. Show the recurring part as a second shade. Otherwise, hide the limit control for categories used only by recurring payments.
- Benefit: Category limits mean the same thing as the main limit.
- Complexity: S
- Dependencies: none
- Related: LOG-8, PROD-18, PROD-10

### INT-8: Budget and Calendar disagree about a month's money: paid planned payments vanish from Budget, and refunds count as income in Calendar
- Category: Inconsistencies
- Priority: MEDIUM
- Status: Confirmed bug
- Confidence: high
- Files: core/src/main/kotlin/app/simplewallet/core/Ledger.kt:364-370 (`it.sourceId !in plannedIds`), :393-427, core/src/main/kotlin/app/simplewallet/core/Calendar.kt:38-47, :70-77, app/src/main/java/app/simplewallet/ui/Charts.kt:45-48, app/src/main/java/app/simplewallet/ui/CalendarView.kt:242-268, core/src/main/kotlin/app/simplewallet/core/Ops.kt:144-151
- Problem:
  1. A planned payment paid without a category becomes a BILL whose `sourceId` is the planned id.
     - `recurringOut` excludes it (so it isn't "Recurring").
     - `byCategory` excludes it (it isn't OUT).
     - The Budget "Money out" donut and bars (`cats + recurringCents`) therefore never show it.
     - Only `billsCents` holds it, and that appears only in a closed month's small text.
  2. The Calendar sums every OUT and BILL as "spent" and every IN as "received". A €30 refund is +€30 received in the Calendar, but −€30 spending in Budget.
- Why it matters: The €180 car tax leaves the account, appears in the Calendar, and appears nowhere in Budget's money-out. The Calendar year view ("Spent … · Paid, bills too", "Highest month") and Budget give different totals for the same month, and both look authoritative.
- Evidence:
  - `IntSeams4Test`: `INT-12 bills=21598 recurringCents=3598 counted=3598 chartOut=3598 calendarSpent=21598 balanceDrop=21598`.
  - `IntSeams2Test.int8_calendarVsBudget`, for November with €100 shoes, a €30 refund, €50 Netflix and €2,000 salary: `Budget: spent=7000 bills=5000 income=200000` vs `Calendar: CalSum(spent=15000, received=203000, …)`.
- Fix: Give paid planned bills a place in Budget, for example a "Planned payments" row next to "Recurring", included in `outTotal`. In `MoneyCalendar.sum`, net refunds against `spent` (`MoneyIn.isBack`), the way `monthStats` does. Add a test that Calendar month totals equal Budget's (spent + recurring + planned bills).
- Benefit: One month, one set of numbers.
- Complexity: S
- Dependencies: none
- Related: LOG-7, LOG-12, CONS-6, PROD-6

### INT-9: Month wrap-up and closed-month cards say "You spent €800 of €1,000, €50 over"
- Category: Bugs
- Priority: MEDIUM
- Status: Confirmed bug (numbers); text from code reading
- Confidence: high
- Files: app/src/main/java/app/simplewallet/ui/HomeScreen.kt:272-273, app/src/main/java/app/simplewallet/ui/BudgetScreen.kt:92-99, core/src/main/kotlin/app/simplewallet/core/Ledger.kt:339-341, :425
- Problem: Since PR 54, "over" and "left" come from `countedCents`, which is spending plus recurring payments when the switch is on. The wrap-up and closed-month text still prints `spentCents` as "spent". Also, `countsRecurring` for **past** months is taken from today's switch value, so turning the switch on changes every old month's verdict.
- Why it matters: The sentence contradicts itself (800 of 1,000 is not over), right on the first screen of a new month.
- Evidence: test `IntSeams2Test.int9_wrapUpText`: `INT-9 over=true spent=80000 limit=100000 left=-5000 -> text: 'You spent 80000 of 100000, 5000 over.'`
- Fix: When `countsRecurring`, print `countedCents` and add "incl. %s recurring". Or say "Spent €800 + €250 recurring of €1,000". Store the switch value per month, or label past months "uses today's settings" (the closed card already says "Uses today's limit").
- Benefit: The month summary is consistent with the limit maths.
- Complexity: S
- Dependencies: none
- Related: LOG-8, UX-4, LOG-16

### INT-10: Ids restart after "Delete all data" (and differ after a restore), but posted or snoozed "Mark paid" notifications stay and pay whatever now has that id
- Category: Bugs
- Priority: MEDIUM
- Status: Confirmed bug (id reuse and `payPlanned` by id); notification flow Likely bug (code reading)
- Confidence: medium
- Files: app/src/main/java/app/simplewallet/WalletViewModel.kt:320-327 (`deleteAll`), :447-465 (`importText`), app/src/main/java/app/simplewallet/MainActivity.kt:92-106, app/src/main/java/app/simplewallet/Reminders.kt:133-165 (`show`, `snooze` carry the planned id), core/src/main/kotlin/app/simplewallet/core/Model.kt:454, :461
- Problem:
  - `deleteAll` sets `WalletData.fresh`, so `nextId` is 1 again, and the new setup hands out the same ids (`a1`, `p2`…). Restoring a backup likewise brings a different id space.
  - Neither path cancels posted notifications or pending snooze alarms, and neither clears the `reminders` "sent" set.
  - `payNow` only checks `id && !done`. A leftover "Mark paid · Kfz-Steuer" (or its 3-hour snooze) therefore books whatever planned payment now has id `p2`.
- Why it matters: A tap on an old notification changes a balance for a different, unrelated payment, and the toast names that other payment. The "sent" set can also suppress the first reminder of a new item whose `date|source|id` matches an old one.
- Evidence: test `IntSeams2Test.int10_idReuse`: `INT-10 old=p2 new=p2 same=true; payPlanned(new data, oldId) pays 'Konzertkarten'`.
- Fix:
  - On `deleteAll` and `importText`, call `NotificationManagerCompat.cancelAll()`, cancel snooze alarms, and clear `reminders/sent`.
  - Keep `nextId` monotonic across delete-all (`fresh.copy(nextId = data.nextId)`).
  - Put the planned item's name and amount in the intent, and make `payNow` refuse when they don't match.
- Benefit: Notification actions can only touch the item they show.
- Complexity: S
- Dependencies: none
- Related: SEC-1, SEC-2, SEC-4

### INT-11: An account can be archived while money from it sits in a goal; giving the money back puts it into the hidden archived account
- Category: Bugs
- Priority: MEDIUM
- Status: Confirmed bug
- Confidence: high
- Files: core/src/main/kotlin/app/simplewallet/core/Ops.kt:533-537 (`canArchive`), :546-549 (`canDeleteAccount` checks only savings-account goals), core/src/main/kotlin/app/simplewallet/core/Goals.kt:192-206 (`giveBack`), :214-226 (`keep`, source side), app/src/main/java/app/simplewallet/ui/Sheets.kt:500, :603
- Problem: `canArchive` requires the account's balance to be 0. It ignores `Goals.heldBy`, which can hold money that came from that account. Emptying an old account into a goal therefore makes it look empty, and Archive is offered. Later, "Take out", "Delete goal", Every-month "keep", or a kind change sends the money back with `GOAL −x` on the **archived** account. It counts in the total but is hidden from every account list.
- Why it matters: The total on Home no longer equals the sum of the visible accounts, with no hint why. The money is only found again via Settings › accounts › "Bring back".
- Evidence: test `IntSeams3Test.int11_archiveSourceOfGoalMoney`: `canArchive(with 400 in a goal)=true; after goal delete: archived balance=40000 total=340000 visibleAccounts=300000 canDelete=false`.
- Fix: In `canArchive`, also require `d.goals.none { Goals.heldBy(d, it).containsKey(id) }`. Better still, in `giveBack` and `keep`, return money to the default account (or the first visible one) when the source is archived, with a toast. Apply the same check in `canDeleteAccount`; it is safe today only because GOAL entries block deletion.
- Benefit: The total always equals what the user can see.
- Complexity: S
- Dependencies: none
- Related: LOG-14, CONS-7, PROD-1

### INT-12: Backup, restore and device transfer cover only wallet.json; state kept in side files falls out of step
- Category: Architecture
- Priority: LOW
- Status: Likely bug (code reading)
- Confidence: medium
- Files: app/src/main/res/xml/backup_rules.xml, app/src/main/res/xml/data_extraction_rules.xml, app/src/main/java/app/simplewallet/WalletViewModel.kt:266-292 (`safety/`), :447-465, app/src/main/java/app/simplewallet/Reminders.kt:79-97 (`reminders` prefs), app/src/main/java/app/simplewallet/AppLock.kt:19, app/src/main/java/app/simplewallet/ViewMemory.kt:11, app/src/main/java/app/simplewallet/StockPrices.kt:58-75, app/src/main/java/app/simplewallet/ui/EntrySheet.kt:66-87 (`draft` prefs)
- Problem: The side state, and what happens to it:

  | State | Backup file | Restore (import) | Device transfer / Auto Backup |
  |---|---|---|---|
  | `safety/` copies | no | kept (old data's) | **lost**; the UI says they're "never removed" |
  | reminders `sent` set | no | **not cleared** (see INT-10) | lost, so due items are announced again |
  | posted notifications and snoozes | n/a | **not cancelled** | n/a |
  | `lock` prefs (PIN, hide recents, notify amounts) | no | kept | lost: lock off on the new phone (probably intended, but not said) |
  | `views`, `draft`, `stock-quotes.json` | no | kept (draft is validated by id, but ids can be reused) | lost (harmless) |

- Why it matters: The user can believe safety copies protect them on a new phone, but they stay on the old one. After a restore, reminders and notification actions can refer to the previous data set.
- Evidence: data_extraction_rules.xml includes only `wallet.json`. `importText` touches no prefs and no NotificationManager.
- Fix: Add one `resetSideState()`, called from `importText` and `deleteAll`: cancel notifications, clear `reminders/sent` and `draft`, and re-schedule alarms. Say in Settings › Backup that safety copies stay on this phone. Optionally include `safety/` in device transfer.
- Benefit: A restore gives a clean, consistent app state.
- Complexity: S
- Dependencies: INT-10
- Related: SEC-12, SEC-13, SEC-4

---

## Disagreements

I found no round-1 finding that is wrong. Two refinements:
- **LOG-6:** correct, and INT-4 confirms that Calendar and Reminders show a paused payment that Budget hides. Pause is only one of five rule differences, though; fixing it alone would leave the other four. Fix INT-4's shared `Upcoming` function instead.
- **SEC-1:** correct as stated (request codes `hash` and `hash+1` collide). INT-10 is a second, independent way for "Mark paid" to hit the wrong item: id reuse after delete-all or restore. Fixing SEC-1 doesn't fix INT-10.

## Not checked / limits

- The app can't be built or run here, so UI claims (INT-3 body text, INT-5 button state, INT-9 sentence, the Home column of INT-4) come from reading the code. Core numbers come from my throwaway tests in `/tmp/int-repo`. They are not committed.
- **Undo against background changes (checked, no defect found).** `refreshRates`, `refreshStocks` and `markBackedUp` go through `remember()`, which revokes an open Undo. `refreshDay()` calls `set()` without revoking it. The only effect is that Undo within 5 seconds of a day change also rolls back that morning's recurring and card bookings, which the next `refreshDay` books again (no loss). "Mark paid" from a notification uses `vm.update` and is undoable.
- **Reminder receiver globals (checked, no defect found).** `Money.currency` and `Tr.lang` are set from the same `wallet.json` the app writes, so they match app state. The thread-safety concern is already ARCH-3/CQ-7.
- **Hide amounts:** notifications follow `settings.hideAmounts`, and toasts go through `maskAmounts`. There are no widgets. Nothing new beyond CQ-9 and SEC-11.
- **Currency switch:** goals and payday amounts (LOG-3) and recurring shares (LOG-4) are already reported. Cash counts, stocks, trip budget, card fee, planned and owed money convert or keep their currency correctly in my reading. A EUR→USD→EUR round trip gave the original values back (`IntSeamsTest.int7_currencyRoundTrip`).
- **Unreachable features:** every public `Ops`, `Goals` and `Cash` function used by a feature has a UI caller. Every JSON key that is written is also read (apart from `version`). One dead settings field was missed by PROD-13: `plusMoreOpen` (Model.kt:372) is saved and loaded but never read or written by the UI.
- Not traced: EntrySheet `save()` currency maths against `Ops.withFx` in detail (that is ARCH-1 territory), the Charts year comparisons, and stock prices against keep mode for past months.
