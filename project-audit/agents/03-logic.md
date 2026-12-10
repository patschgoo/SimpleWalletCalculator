# Logic & Functionality review (prefix LOG)

Repo HEAD 08828b6. All "Confirmed" items come from throwaway tests in `/tmp/logic-repo/core/src/test/kotlin/app/simplewallet/core/LogicAuditTest.kt`, a copy of the repo; the real repo was not touched. Run them with:
`cd /tmp/logic-repo && timeout 580 /opt/gradle/bin/gradle --no-daemon -q -I /tmp/coretest/init.gradle -PcoreOnly=true :core:test --tests 'app.simplewallet.core.LogicAuditTest'`
The printed values are in `core/build/test-results/test/TEST-app.simplewallet.core.LogicAuditTest.xml`.

---

### LOG-1: Goal "Put in" never checks the source account, so it can wipe out savings and make the balance negative
- Category: Bugs
- Priority: HIGH
- Status: Confirmed
- Confidence: high
- Files: core/src/main/kotlin/app/simplewallet/core/Goals.kt:159-166, core/src/main/kotlin/app/simplewallet/core/Goals.kt:105-107, app/src/main/java/app/simplewallet/ui/GoalsUi.kt:367-372, core/src/main/kotlin/app/simplewallet/core/Goals.kt:306-310
- Problem: `putIn` caps the amount only by the goal's `room` (`val a = min(amount, room(Ledger(d, date), g))`). It never looks at the source account's balance or its free money. The UI sheet checks only `cents > room`. `sources()` also offers WHOLE savings accounts and depots. Payday filling (`automatic`) calls the same `putIn`, using `payFrom`, which can be a different account from the one the income arrived in. That account may not have the money.
- Why it matters: Money goes into the goal whether or not it exists. The account goes below zero, and in a PART account the saved part shrinks silently, because `savedParts` lowers the saved part whenever the balance drops below it. The user loses their "kept" money without any message. Payday filling can overdraw an account every payday.
- Evidence: test `putInBeyondBalance`. Giro has 3.000 €, of which 2.500 € is put aside. A 4.000 € Put in into a buy goal gives `giro balance=-100000 saved=0 held=400000`, so the balance is −1.000 € and the 2.500 € saved part is gone.
- Fix: In `putIn` for holding goals, cap at the source's free money (`Ledger.free`, or `asideRoom(...).first` for PART accounts, or the cash part for a depot). Return the actually-booked amount so the UI can say "Only X € free in Giro". Show the same check in GoalPutDialog ("Only %1$s free in %2$s"). For payday filling, skip or partly fill, and add a message such as `payday|short|…`.
- Benefit: Goals can no longer quietly overdraw accounts or eat money the user put aside.
- Complexity: S

### LOG-2: Savings-account goal: "Take out" has no cap, and "Already there" Put in reports more than was saved
- Category: Bugs
- Priority: MEDIUM
- Status: Confirmed
- Confidence: high
- Files: core/src/main/kotlin/app/simplewallet/core/Goals.kt:179-188, core/src/main/kotlin/app/simplewallet/core/Goals.kt:167-172, app/src/main/java/app/simplewallet/ui/GoalsUi.kt:367 (`room = ... else if (holds) ... else null`)
- Problem: For a savings-account goal, the dialog's `room` is `null` on Take out, so there is no limit. `takeOut` moves the full `amount` out of the linked account (`nativeTx(out, MOVE, amount, …)`) even when the account holds less. Put in with "Already there" (fromId = null) calls `putAside(out, linked, a)` and books whatever was typed. The saved part is then clamped to the balance, but the toast still says "Put in <typed amount>".
- Why it matters: Taking out 9.000 € from a 5.000 € Tagesgeld leaves it at −4.000 € and adds 9.000 € to Giro, so money appears from nowhere in the total split. "Already there" shows a success message for money that isn't there.
- Evidence: test `accountGoalTakeOutUncapped` prints `tagesgeld=-400000 giro=1200000`. "Already there" put in of 5.000 € on a 3.000 € giro gives `goal shown=300000 saved=300000`, while the UI says "Put in 5.000 €".
- Fix: In `takeOut`, cap at `accountSavings` (or the balance, for WHOLE accounts). In `putIn` with `fromId == null`, cap at `asideRoom(...).first`. Pass the cap to the dialog so it shows "Only X possible" as it does for holding goals.
- Benefit: Goal actions can't create or destroy money.
- Complexity: S

### LOG-3: Switching the main currency breaks goals: unconverted targets, unconverted payday amounts, and Put in stops working
- Category: Bugs
- Priority: MEDIUM
- Status: Confirmed
- Confidence: high
- Files: core/src/main/kotlin/app/simplewallet/core/Ops.kt:433, core/src/main/kotlin/app/simplewallet/core/Goals.kt:105-107
- Problem: `switchMainCurrency` converts goals only when `g.accountId == null`. An Every-month goal that names an account still holds main-currency money (its GOAL entries are converted), but its `targetCents` and `keptCents` stay in the old currency. `payCents` is converted for no goal at all. After the switch, every account that was in the old main currency gets `currency = old`. `Goals.sources()` for holding goals accepts only `currency == null || == main`, so no account is offered any more.
- Why it matters: (a) An Every-month goal can falsely show as reached or not reached. In the test, a 100 € goal with 50 € in it shows `held=10000 target=10000 reached=true` after an EUR→USD switch at rate 2. (b) Payday filling puts the wrong amount in. (c) Put in and payday filling stop working completely for buy and Every-month goals, because `sources=[]`. Payday filling then fails silently while `paySince` still advances.
- Evidence: test `switchMain_monthlyGoalWithAccount` prints `monthly target=10000 held=10000 room=0 reached=true`, `buy ... pay=1000` (not converted), and `sources for buy after switch=[] accounts=[Giro:EUR, Tagesgeld:EUR]`.
- Fix: Convert `targetCents`, `potCents`, `keptCents` and `payCents` for every goal where `holdsMoney(g)` is true, not only where `accountId == null`. Also convert `payCents` for savings-account goals on main-currency accounts. In `sources()`, accept accounts in any currency and book a GOAL entry with `fx`, or at least accept the old main currency. Otherwise, before switching, warn that goals need money in the new currency.
- Benefit: Goals keep working after a currency switch, which is an advertised feature.
- Complexity: M

### LOG-4: Shared recurring payments: friends' parts are not converted when the main currency changes
- Category: Bugs
- Priority: MEDIUM
- Status: Confirmed
- Confidence: high
- Files: core/src/main/kotlin/app/simplewallet/core/Ops.kt:424-430, core/src/main/kotlin/app/simplewallet/core/Ledger.kt:481, core/src/main/kotlin/app/simplewallet/core/Ops.kt:222-226
- Problem: `switchMainCurrency` changes the recurring payment's currency, and converts `saveCents`, but leaves `shares[].amountCents` as they were. `yourPart = mainAmount - shares.sum` mixes the two currencies, and every new booking creates `Owed` entries with the old-currency number read as the new currency.
- Evidence: test `switchMain_sharesAndPayCents`. Spotify costs 18 €, of which Lena pays 6 €. After EUR→USD at rate 2: `main amount=3600 share=600 yourPart=3000` (expected 2400), and Lena "owes" $6 instead of $12.
- Fix: Add `shares = rc.shares.map { it.copy(amountCents = conv(it.amountCents)) }`. Better: keep shares in the recurring payment's own currency and convert them in `yourPart` and `addShareOwed`.
- Benefit: Correct "what you pay yourself" and correct owed amounts.
- Complexity: S

### LOG-5: Deleting (or later editing) a booked shared payment leaves the friends' "owes you" entries
- Category: Logic problems
- Priority: MEDIUM
- Status: Confirmed
- Confidence: high
- Files: core/src/main/kotlin/app/simplewallet/core/Ops.kt:60-77, core/src/main/kotlin/app/simplewallet/core/Ops.kt:216, core/src/main/kotlin/app/simplewallet/core/Ops.kt:221-226
- Problem: `processRecurring` books the BILL and then, per share, an `Owed` entry (`lent = true`) with no link to that BILL. `deleteTx` for a BILL only reopens a planned payment (`TxKind.BILL, TxKind.OUT -> planned...`). The share owed entries stay open, still count in `openOwedCents`, and are offered as "Lena owes you 6 €".
- Why it matters: If the user deletes a wrongly booked month (for example, they cancelled), the app keeps reporting money owed and "after all" totals that include it. Editing the BILL amount also doesn't touch the shares.
- Evidence: test `deleteSharedBillLeavesOwed` prints `owed after delete=[Lena:600] openOwed=600`.
- Fix: Link each share owed to the bill, for example by giving the Owed `note`/`sourceId` = the bill's tx id, or by storing `"share:<txId>"`. In `deleteTx` for a BILL, delete the owed entries that are still unpaid, and ask about any that are partly paid back.
- Benefit: Shared subscriptions stay consistent with the payments that are really booked.
- Complexity: S

### LOG-6: A paused recurring payment is missing from Budget (and from "count recurring in limit") in the month the pause ends
- Category: Bugs
- Priority: MEDIUM
- Status: Confirmed
- Confidence: high
- Files: core/src/main/kotlin/app/simplewallet/core/Ledger.kt:350-351, core/src/main/kotlin/app/simplewallet/core/Ops.kt:252-258, core/src/main/kotlin/app/simplewallet/core/Ops.kt:224
- Problem: `pauseRecurring` moves `nextDate` past the pause and sets `pausedNext`. `pausedNext` is only cleared once `processRecurring` books the next payment. `comingIn()` returns nothing while `pausedNext != null`, even when `nextDate` is already the real next payment in the month being shown. `stillDueThisMonth()`, `MoneyCalendar` and Reminders don't check `pausedNext`, so they do count it.
- Why it matters: In the month the pause ends, the Budget recurring list and `recurringDueCents` leave the payment out, so "left to spend" is too high when `limitCountsRecurring` is on. Home/keep mode and the calendar meanwhile show it. Different screens give different numbers.
- Evidence: test `pausedRecurringMissingFromBudgetMonth`. A gym payment paused on 8 Dec for 1 month resumes on 20 Jan. On 3 Jan: `Jan recurringOut=[] stillDue=3000 calendar=[Gym]`.
- Fix: In `comingIn`, drop the `pausedNext != null` check, because `nextDate` already skips the paused period. Or clear `pausedNext` once `nextDate` is reached; the RecurringScreen "Starts again" label already uses `r.nextDate.isAfter(today)`.
- Benefit: One consistent answer for "what's still due this month".
- Complexity: S

### LOG-7: Deleting a paid planned payment turns its payment into a "recurring payment" in Budget
- Category: Bugs
- Priority: MEDIUM
- Status: Confirmed
- Confidence: high
- Files: core/src/main/kotlin/app/simplewallet/core/Ledger.kt:347, core/src/main/kotlin/app/simplewallet/core/Ledger.kt:366, core/src/main/kotlin/app/simplewallet/core/Ops.kt:159-160, app/src/main/java/app/simplewallet/ui/MoneyScreen.kt:201-225, app/src/main/java/app/simplewallet/ui/Sheets.kt:194-200
- Problem: `recurringOut` decides that a BILL is recurring with `it.sourceId !in plannedIds`. A paid planned payment stays visible and can be opened (`onOpen = { ui.itemForm = ItemForm.edit(pl) }`), and its Delete calls `deletePlanned`, which removes the planned item but keeps its BILL. From then on that BILL's `sourceId` is unknown, so it is listed as a recurring payment and counted in `recurringCents`. With "count recurring in limit" on, it is taken off what is left. Editing a paid planned item's amount also doesn't change its booked BILL.
- Evidence: test `deletePaidPlannedBecomesRecurring` prints `recurring before=0 after=12000 left before=100000 after=88000 items=[TUV]`.
- Fix: Classify by what the entry is linked to: a BILL is recurring only if `sourceId` starts with "r" or is in `data.recurring`. Better, use a dedicated flag. Also, when a paid planned item is deleted, either keep the planned item in a hidden state or say that the payment stays booked.
- Benefit: Budget's recurring sum and limit stay right.
- Complexity: S

### LOG-8: "Count recurring payments in the limit" also counts savings-plan transfers from locked accounts and friends' shares
- Category: Logic problems
- Priority: MEDIUM
- Status: Confirmed
- Confidence: high
- Files: core/src/main/kotlin/app/simplewallet/core/Ledger.kt:364-369, core/src/main/kotlin/app/simplewallet/core/Ledger.kt:258-260, core/src/main/kotlin/app/simplewallet/core/Ledger.kt:420-421
- Problem: `recurringOut` takes every non-income recurring payment, whatever its account. `stillDueThisMonth` (keep mode) leaves out payments from locked accounts ("Payments from locked accounts don't come out of spendable money"). For a shared payment, the full amount is counted, not `yourPart`. Future payments use `mainAmount(r)` without the card fee, while booked ones include the fee.
- Why it matters: A 200 € ETF savings plan paid from the locked Tagesgeld lowers the everyday "Spend up to" amount by 200 €. Keep mode ignores the same plan. A shared Spotify of 18 € counts 18 € although the user pays 6 €.
- Evidence: test `lockedRecurringCountsInLimit` prints `locked-account recurring: recurringDue=20000 left=80000 stillDue(keep mode)=0`. Test `countsRecurringShared` prints `recurring counted against limit=1800 (your part 600)`.
- Fix: In `recurringOut`, used for the limit, apply the same `counts(accountId)` rule as `stillDueThisMonth`. Use `yourPart(r)` for coming items, and subtract the share for booked BILLs. Add `feeFor(...)` to the coming amount.
- Benefit: Both budget modes agree, and the limit reflects what really comes out of everyday money.
- Complexity: S

### LOG-9: Buying a goal with money saved over months counts fully against this month's spending limit (only in "Spend up to" mode)
- Category: Logic problems
- Priority: MEDIUM
- Status: Confirmed (behaviour), Suggestion (what is right)
- Confidence: high
- Files: core/src/main/kotlin/app/simplewallet/core/Goals.kt:256-268, core/src/main/kotlin/app/simplewallet/core/Ledger.kt:395, core/src/main/kotlin/app/simplewallet/core/Ledger.kt:409-410, core/src/main/kotlin/app/simplewallet/core/Ledger.kt:433-436
- Problem: `Goals.spend` books a normal OUT entry (`sourceId = goal:<id>`). `computeMonthStats` counts every OUT. In SPEND mode, a 1.500 € laptop saved since October puts December 500 € over a 1.000 € limit. In KEEP mode the limit is `spent + keepRoom`, and the purchase doesn't change spendable money (GOAL −x and OUT +x cancel out), so the same purchase is not over. The point of a goal is that the money was already set aside.
- Evidence: test `goalPurchaseBlowsLimit` prints `spent=150000 limit=100000 over=true`, and in keep mode `spent=150000 limit=300000 over=false`.
- Fix: Leave `Goals.isGoalSpend` entries out of `spentCents` and out of the limit, but keep them in the category chart and history. At minimum, show them separately ("from goals"). The existing test `GoalsTest.buyGoalHoldsItsOwnMoney` asserts the current behaviour, so this needs the owner's decision.
- Benefit: Saving for something doesn't punish you in the month you buy it, and both budget modes agree.
- Complexity: S

### LOG-10: Budget "Saved" ignores money put into goals
- Category: Inconsistencies
- Priority: MEDIUM
- Status: Confirmed
- Confidence: high
- Files: core/src/main/kotlin/app/simplewallet/core/Ledger.kt:440-453, app/src/main/java/app/simplewallet/ui/BudgetScreen.kt:95
- Problem: `savedIn` counts only SAVE entries in PART accounts and moves into savings or locked accounts. GOAL entries (Put in) never count. An Every-month goal counts only once it is kept into a PART account (as the SAVE that `keep` creates), and that is dated in the month it is kept, not the month it was put in. If it is kept into a WHOLE account it never counts.
- Evidence: test `savedStatIgnoresGoals` prints `saved stat after 500 put into goal: 0`, then `50000` after a further 500 € plain put-aside.
- Fix: In `savedIn`, add `TxKind.GOAL` amounts (positive in, negative out), excluding `Goals.INTERNAL` give-backs so that keep → SAVE isn't counted twice. Count keep's SAVE only when it doesn't come from a GOAL that was already counted.
- Benefit: The monthly "Saved" figure matches what the user actually did, now that goals are the main way to save.
- Complexity: S

### LOG-11: Deleting the "Family & friends" category turns money received from family into refunds that lower spending
- Category: Bugs
- Priority: MEDIUM
- Status: Confirmed
- Confidence: high
- Files: core/src/main/kotlin/app/simplewallet/core/Ops.kt:577-586, core/src/main/kotlin/app/simplewallet/core/MoneyIn.kt:41, core/src/main/kotlin/app/simplewallet/core/MoneyIn.kt:56-57, app/src/main/java/app/simplewallet/ui/CategoriesScreen.kt:145-150
- Problem: "family" is a spending category whose received money is treated as money in (`IN_SPENDING`). `deleteCategory` moves all its entries to `"other"` (spending), whatever their kind. Received "family" money then becomes money back in Other. It disappears from "Other money in" and is subtracted from spending.
- Evidence: test `deleteFamilyTurnsGiftIntoRefund` prints `family delete: spent 25000->15000 otherIn 10000->0`. 100 € from Oma now makes the month look 100 € cheaper.
- Fix: In `deleteCategory`, move entries according to their kind. IN entries of an `IN_SPENDING` category, or any IN entry where the deleted category was not a refund category, should go to a money-in category (for example `in_gift`, or SALARY as the code says for money-in categories). Only OUT entries go to "other".
- Benefit: Deleting a category never changes the month's totals.
- Complexity: S

### LOG-12: The month's spent total and the category bars disagree when a refund is booked in a category with no spending that month
- Category: Inconsistencies
- Priority: LOW
- Status: Confirmed
- Confidence: high
- Files: core/src/main/kotlin/app/simplewallet/core/Ledger.kt:400-409
- Problem: Each category is clamped at 0 (`max(0, spent - refunds)`), but `spentCents` subtracts all refunds. A refund for last month's restaurant bill, booked this month, lowers the total but not any category.
- Evidence: test `refundSumsDisagree`. 100 € groceries and a 50 € "Eating out" refund give `spent=5000 sumCats=10000`.
- Fix: Compute `spentCents` as the sum of the clamped categories, plus uncategorised spending. Or allow negative category values and show them as "money back".
- Benefit: Numbers on Budget add up.
- Complexity: S

### LOG-13: Payday filling silently skips income in a cash or foreign-currency account, and never tries again
- Category: Bugs
- Priority: LOW
- Status: Confirmed
- Confidence: high
- Files: core/src/main/kotlin/app/simplewallet/core/Goals.kt:302-317, core/src/main/kotlin/app/simplewallet/core/Goals.kt:105-107, core/src/main/kotlin/app/simplewallet/core/Cash.kt:222-224
- Problem: When `payFrom` is null, the source is the account the income arrived in. `putIn` refuses CASH accounts and accounts in another currency (`sources()`), returns the data unchanged, and `paySince` still moves past that income. No message is shown. Also, a cash count that finds extra money and has no category picked becomes `MoneyIn.SALARY`. That counts as income, so it can trigger payday filling and inflates Budget income.
- Evidence: test `paydayIntoCashSkipped` prints `cash income: held=0 msgs=[] paySince=3`.
- Fix: When the income's account can't be used, fall back to the default everyday account, or emit a message such as `payday|skipped|…`. Default a cash surplus to "Other" received money, not Income.
- Benefit: Payday filling doesn't quietly do nothing.
- Complexity: S

### LOG-14: Deleting the purchase of a bought goal leaves the goal "Done" and empty; the money goes to the account, not back to the goal
- Category: Logic problems
- Priority: LOW
- Status: Confirmed
- Confidence: medium
- Files: core/src/main/kotlin/app/simplewallet/core/Ops.kt:60-77, core/src/main/kotlin/app/simplewallet/core/Goals.kt:256-268
- Problem: `deleteTx` has no case for `goal:` sources. Deleting the "from goal" OUT entry (which can be edited and deleted from Recent) gives the money back to the account, but the goal stays `done = true` with 0 held. If the purchase is edited instead (amount or account), the goal doesn't follow.
- Evidence: test `deleteGoalPurchase` prints `giro=300000 goal done=true held=0`.
- Fix: In `deleteTx`, for `Goals.isGoalSpend(t)`, reopen the goal (`done = false`) and put the amount back with a GOAL entry, or ask the user whether it should go back into the goal.
- Benefit: Undoing a purchase by mistake is lossless.
- Complexity: S

### LOG-15: Money-in "still coming" in Budget leaves out expected money that has a date
- Category: Inconsistencies
- Priority: LOW
- Status: Likely
- Confidence: medium
- Files: core/src/main/kotlin/app/simplewallet/core/Ledger.kt:373-381, app/src/main/java/app/simplewallet/ui/EntrySheet.kt:944-952, app/src/main/java/app/simplewallet/ui/Charts.kt:74
- Problem: A received entry typed on + with a later date is stored as an `Owed` (expected money, `addOwed(... day ...)`), not as a scheduled IN. `moneyInItems` only looks at recurring income and scheduled IN entries, so a dated "tax refund on 20th" never appears in Budget's coming money-in or in the chart's "expected". MoneyCalendar does include it.
- Fix: In `moneyInItems`, add open `Owed` items with `!lent && expected in month` (and their `owedLeft`).
- Benefit: Budget, chart and calendar agree on money coming in.
- Complexity: S

### LOG-16: Keep-at-least mode: past months and the current month use different rules
- Category: Inconsistencies
- Priority: LOW
- Status: Likely
- Confidence: medium
- Files: core/src/main/kotlin/app/simplewallet/core/Ledger.kt:430-437, core/src/main/kotlin/app/simplewallet/core/Ledger.kt:216-225
- Problem: The current month's limit is `spent + spendable − keep − stillDue`, where saved parts come from the real history. Past months use `spendableOn(end) − keep`, with today's saved parts ("saved parts are taken as they are now") and no payments still due. If the user puts more aside today, the limit of past months goes down and their over/under verdict can change. Model.kt:251 describes keep as "an amount of all your money", but the code compares it with spendable money only, which excludes savings and locked accounts.
- Fix: Store the month-end figure when a month closes (in `pendingWrapUp`/`dismissWrapUp`), or rebuild saved parts as of the date (`savedParts` already walks the history, so make it take a date). Align the doc comment with the code.
- Benefit: History doesn't change after the fact.
- Complexity: M

---

## Checked and found OK (so others needn't repeat)
- Monthly recurring on the 31st or 29 Feb: `Recur.nth` works from `startDate`, so 31 Jan → 28 Feb → 31 Mar is right. Edits keep `startDate` unless the schedule changes (RecurringScreen.kt:475-478).
- Auto pay-off of a credit card kept in USD (rate 1.0837) leaves no leftover cent across 8 amounts (test `foreignCardPayoffResidue` passes).
- Owed amounts with partial paybacks after a currency switch stay within rounding (`owedRoundingAfterSwitch`: 335 → 363 at rate 1.0837).
- Goals can't be put in twice by payday filling or Undo: `paySince` plus `update()` run `automatic` on every change, and Undo restores both.
- GOAL entries can't be edited or deleted from Recent (EntriesScreen.kt:73, HomeScreen.kt:209), so the "delete put-in after keep creates money" path is not reachable from the UI.
- `Cats.migrate` (PR 58) resets switches only for built-in ids, and every pre-58 built-in is "on" by default, so no category a user relied on gets hidden.

## Not checked / limits
- Nothing was run on a device. UI reachability was checked by reading the code.
- I didn't review StockQuotes/StockPrices maths, Recognition, Json migration of very old files, Backup slimming, or Reminders scheduling.
- The travel-mode trip budget in a trip currency was only read, not tested. The same goes for card fee % on moves and for `withFx` when editing an entry between two foreign accounts.
- Performance: `Recur.after` restarts from `startDate` on every call and runs inside loops (calendar, stillDue). This is fine for years of monthly data but is O(n²) for long weekly series. I didn't measure it.
- Month rollover while the app stays open past midnight: `vm.today` only refreshes in `refreshDay()` (on resume). I didn't trace every screen that uses `vm.today` versus `LocalDate.now()` (for example `Ops.setBalance` and `withFx` call `Ledger(d)`, which uses `LocalDate.now()`).
