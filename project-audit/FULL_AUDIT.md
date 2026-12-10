# SimpleWallet: full audit

Audited commit: `08828b6` on `main` (10 Dec 2026). 95 findings after merging duplicates from six reviewers (logic, security, architecture and performance, product, UI/UX and consistency, code quality). The same data is in [FINDINGS.json](FINDINGS.json).

**Status words.** Confirmed = proven by a test or command. Likely = clear from the code, not seen on a phone. Potential = needs a phone to check. Suggestion = a subjective improvement, your call.

**How it was checked.** The 159 core unit tests were run (all pass). Reviewers wrote extra throwaway tests in separate copies of the repo to prove logic bugs; none of those are committed. The Android app itself could not be built or run in this environment (no Android SDK), so every screen finding comes from reading the Compose code. See "What could not be checked" at the end.

## Overview

| Priority | Count |
|---|---|
| CRITICAL | 0 |
| HIGH | 11 |
| MEDIUM | 45 |
| LOW | 39 |

No finding was rated CRITICAL: nothing loses data on its own or exposes it to the internet. The worst items (LOG-1, SEC-1) change balances wrongly after a specific user action.

## All findings at a glance

| ID | Priority | Status | Area | Title |
|---|---|---|---|---|
| [LOG-1](#log-1) | HIGH | Confirmed | Bugs | Goal "Put in" never checks the source account, so it can wipe out savings and make the balance negative |
| [SEC-1](#sec-1) | HIGH | Likely | Bugs | Notification "Mark paid" can mark the WRONG planned payment, or do nothing (PendingIntent request-code clash) |
| [ARCH-1](#arch-1) | HIGH | Confirmed | Architecture | Money logic and data changes live inside 12.6k lines of untested UI code |
| [ARCH-8](#arch-8) | HIGH | Potential | Security | The release fallback signs with a keystore committed to the repo, password "android" |
| [PERF-1](#perf-1) | HIGH | Confirmed | Performance | The whole wallet is serialized to JSON on the main thread for every change, sometimes several times per tap |
| [PROD-3](#prod-3) | HIGH | Suggestion | Product improvements | Seven overlapping ways to "save" money; the core concept is hard to explain |
| [PROD-4](#prod-4) | HIGH | Suggestion | Product improvements | About 70 user choices in Settings, against the stated wish for "FEW settings"; several are settings about settings |
| [PROD-5](#prod-5) | HIGH | Likely | Missing features | No way to log spending without opening the app (no widget, app shortcut or Quick Settings tile) |
| [UX-2](#ux-2) | HIGH | Likely | UI/UX | "See all" and "N more on the Money tab" under Coming up lead to a page that does not have those items |
| [CQ-1](#cq-1) | HIGH | Confirmed | Code quality | Two 600-line composables and very long lines make the main screens hard to change safely |
| [CQ-4](#cq-4) | HIGH | Confirmed | Code quality | Errors are swallowed silently in 38 catch sites and the app has zero logging |
| [LOG-2](#log-2) | MEDIUM | Confirmed | Bugs | Savings-account goal: "Take out" has no cap, and "Already there" Put in reports more than was saved |
| [LOG-3](#log-3) | MEDIUM | Confirmed | Bugs | Switching the main currency breaks goals: unconverted targets, unconverted payday amounts, and Put in stops working |
| [LOG-4](#log-4) | MEDIUM | Confirmed | Bugs | Shared recurring payments: friends' parts are not converted when the main currency changes |
| [LOG-5](#log-5) | MEDIUM | Confirmed | Logic problems | Deleting (or later editing) a booked shared payment leaves the friends' "owes you" entries |
| [LOG-6](#log-6) | MEDIUM | Confirmed | Bugs | A paused recurring payment is missing from Budget (and from "count recurring in limit") in the month the pause ends |
| [LOG-7](#log-7) | MEDIUM | Confirmed | Bugs | Deleting a paid planned payment turns its payment into a "recurring payment" in Budget |
| [LOG-8](#log-8) | MEDIUM | Confirmed | Logic problems | "Count recurring payments in the limit" also counts savings-plan transfers from locked accounts and friends' shares |
| [LOG-9](#log-9) | MEDIUM | Confirmed | Logic problems | Buying a goal with money saved over months counts fully against this month's spending limit (only in "Spend up to" mode) |
| [LOG-10](#log-10) | MEDIUM | Confirmed | Inconsistencies | Budget "Saved" ignores money put into goals |
| [LOG-11](#log-11) | MEDIUM | Confirmed | Bugs | Deleting the "Family & friends" category turns money received from family into refunds that lower spending |
| [SEC-2](#sec-2) | MEDIUM | Likely | Security | Any installed app can mark planned payments paid (exported MainActivity trusts the `payPlanned` extra) |
| [SEC-3](#sec-3) | MEDIUM | Likely | Bugs | A failed save (disk full, I/O error) crashes the app and the change is lost, with no message |
| [SEC-4](#sec-4) | MEDIUM | Likely | Logic problems | Unreadable or partly-read wallet copies are kept but can't be reached; a failed load drops silently into first-run Setup |
| [ARCH-2](#arch-2) | MEDIUM | Confirmed | Architecture | WalletViewModel does everything: state, persistence, HTTP, backups, safety copies, goal messages, and it depends on the UI package |
| [ARCH-3](#arch-3) | MEDIUM | Likely | Architecture | Global mutable singletons are written during composition, and core parsing depends on them |
| [ARCH-4](#arch-4) | MEDIUM | Confirmed | Technical debt | Schema versioning is ad-hoc: VERSION is always 1, migrations are boolean flags inside Settings, and one migration runs on every load |
| [ARCH-5](#arch-5) | MEDIUM | Confirmed | Architecture | Settings has grown to 87 fields that mix preferences, UI memory and caches, and every UI-memory write rewrites the whole wallet and cancels Undo |
| [ARCH-6](#arch-6) | MEDIUM | Likely | Architecture | Navigation is about 30 independent nullable flags with no back stack, kept in a non-saveable `remember` |
| [PERF-3](#perf-3) | MEDIUM | Confirmed | Performance | Cold start does all loading on the main thread and runs the day refresh twice, including network fetches and safety-copy serialization |
| [PERF-4](#perf-4) | MEDIUM | Confirmed | Performance | Home rebuilds the full sorted and filtered entry list (and other scans) on every recomposition, including each search keystroke |
| [PERF-6](#perf-6) | MEDIUM | Confirmed | Performance | Background receivers parse the whole wallet.json on the main thread, up to three times per broadcast |
| [PROD-1](#prod-1) | MEDIUM | Confirmed | Logic problems | Goal "Put in" lowers the account balance, so app balances stop matching the bank (design risk of the chosen goal model) |
| [PROD-2](#prod-2) | MEDIUM | Confirmed | Logic problems | Money › "+ Add planned or owed money" › "I'll get money" for a person books the payback as Income (Salary) |
| [PROD-6](#prod-6) | MEDIUM | Suggestion | Inconsistencies | Planned, expected, owed, lent, recurring and "dated later" are six entry concepts spread over three entry points |
| [PROD-7](#prod-7) | MEDIUM | Confirmed | Inconsistencies | The Help answer for monthly saving describes a switch that no longer exists |
| [PROD-8](#prod-8) | MEDIUM | Likely | Inconsistencies | "Correct balance" books untracked spending as a neutral adjustment, but "Count my cash" books it as spending |
| [PROD-9](#prod-9) | MEDIUM | Likely | Product improvements | Recurring income and bills are booked blindly on their date at the fixed amount; there is no confirm step for variable or late payments |
| [PROD-10](#prod-10) | MEDIUM | Likely | Missing features | No alert when the monthly limit or a category limit is crossed; reminders cover only payments |
| [PROD-12](#prod-12) | MEDIUM | Suggestion | UI/UX | The Money tab has become a catch-all: eight stacked sections |
| [CONS-1](#cons-1) | MEDIUM | Likely | Inconsistencies | The recurring form tells you to set a bank account to "Both", but bank accounts don't have that option |
| [CONS-3](#cons-3) | MEDIUM | Likely | Inconsistencies | Adding and editing the same entry give two different layouts |
| [CONS-4](#cons-4) | MEDIUM | Likely | Inconsistencies | Seven different sheet and dialog implementations |
| [CONS-5](#cons-5) | MEDIUM | Likely | Inconsistencies | Inconsistent buttons, delete actions and "add" affordances |
| [CONS-6](#cons-6) | MEDIUM | Likely | Inconsistencies | Spending shows in red on Home but in black on Budget and Chart |
| [UX-1](#ux-1) | MEDIUM | Confirmed | UI/UX | "+" does not log spending on the Money tab or the Recurring page (by default), and its TalkBack label says it does |
| [UX-4](#ux-4) | MEDIUM | Likely | Inconsistencies | Several texts still say "Recurring payments are not counted" when the new switch counts them |
| [UX-6](#ux-6) | MEDIUM | Likely | UI/UX | Touch targets below 48 dp on main goal actions and several pickers |
| [UX-7](#ux-7) | MEDIUM | Likely | UI/UX | TalkBack gaps on custom controls |
| [UX-8](#ux-8) | MEDIUM | Likely | UI/UX | Goal colours are the dark-mode palette and too pale on the light theme |
| [UX-10](#ux-10) | MEDIUM | Suggestion | UI/UX | Putting money into a goal is deep in the Money tab and can't be done from + |
| [CQ-2](#cq-2) | MEDIUM | Confirmed | Inconsistencies | Duplicate keys in the German map silently override each other ("On +" gets two different translations) |
| [CQ-5](#cq-5) | MEDIUM | Confirmed | Code quality | Domain protocols are stringly typed (hidden keys, sourceId prefixes, calendar sources, goal messages, date style, safety scope) |
| [CQ-6](#cq-6) | MEDIUM | Confirmed | Code quality | System entry titles are stored as English text and parsed back by prefix and suffix |
| [CQ-9](#cq-9) | MEDIUM | Confirmed | Code quality | Hide-amounts is applied by three different mechanisms, and 74 raw Money.format calls bypass Fmt |
| [CQ-11](#cq-11) | MEDIUM | Confirmed | Inconsistencies | wallet.json is read in 5 places with different fallbacks and raw JSON keys |
| [LOG-12](#log-12) | LOW | Confirmed | Inconsistencies | The month's spent total and the category bars disagree when a refund is booked in a category with no spending that month |
| [LOG-13](#log-13) | LOW | Confirmed | Bugs | Payday filling silently skips income in a cash or foreign-currency account, and never tries again |
| [LOG-14](#log-14) | LOW | Confirmed | Logic problems | Deleting the purchase of a bought goal leaves the goal "Done" and empty; the money goes to the account, not back to the goal |
| [LOG-15](#log-15) | LOW | Likely | Inconsistencies | Money-in "still coming" in Budget leaves out expected money that has a date |
| [LOG-16](#log-16) | LOW | Likely | Inconsistencies | Keep-at-least mode: past months and the current month use different rules |
| [SEC-6](#sec-6) | LOW | Likely | Security | Updater checks the download only by file size; cancel then re-download can write to the same file |
| [SEC-7](#sec-7) | LOW | Likely | Security | CI supply chain: production signing key is used on every branch push, actions not pinned, write token on all events |
| [SEC-8](#sec-8) | LOW | Confirmed | Bugs | `Money.parse` overflows silently on long typed numbers |
| [SEC-9](#sec-9) | LOW | Confirmed | Logic problems | Restore accepts nonsense amounts and backups from a newer format |
| [SEC-10](#sec-10) | LOW | Confirmed | Security | Live prices and rates are used with no sanity check; extreme values wrap the depot value |
| [SEC-11](#sec-11) | LOW | Likely | Security | Lock-screen notifications and the recent-apps preview are protected only while the app lock is on |
| [SEC-12](#sec-12) | LOW | Likely | Security | Auto Backup on Android 9-11 uploads wallet.json with no client-side-encryption requirement |
| [SEC-13](#sec-13) | LOW | Suggestion | Product improvements | Backup files are plain JSON with full history, pile up in public Downloads, and are shared to chats unencrypted |
| [SEC-14](#sec-14) | LOW | Likely | Security | App lock details: 4-digit PIN, weak-class biometrics, lockout can be shortened by changing the clock, 10-minute grace after any picker |
| [ARCH-7](#arch-7) | LOW | Confirmed | Technical debt | Translation map keyed by English text: complete today, but nothing checks it |
| [ARCH-9](#arch-9) | LOW | Confirmed | Technical debt | CI release publishing is non-atomic, and the build runs no lint and has no baseline profile |
| [PERF-2](#perf-2) | LOW | Confirmed | Performance | Every save writes about 2× the file size, and wallet.json.bak is always only one change old |
| [PERF-5](#perf-5) | LOW | Confirmed | Performance | Several screens build their own `Ledger`, bypassing the shared cache |
| [PERF-7](#perf-7) | LOW | Confirmed | Performance | In Keep-at-least mode, each past month scans all entries per account |
| [PERF-8](#perf-8) | LOW | Confirmed | Performance | `Recur.after` restarts from the first payment date on every call, so the loops that call it are quadratic in the age of the recurring item |
| [PROD-11](#prod-11) | LOW | Likely | Missing features | No CSV/spreadsheet export; the only export is the app's own JSON backup |
| [PROD-13](#prod-13) | LOW | Likely | Technical debt | Dead or legacy settings and UI paths are still in the model and the code |
| [PROD-14](#prod-14) | LOW | Suggestion | Product improvements | Pay & cards, the currency calculator buttons, live Yahoo stock prices and the self-updater are outside the core job |
| [PROD-15](#prod-15) | LOW | Suggestion | Product improvements | Learned words remember only the category, not the account; cash habits need 3 extra taps each time |
| [PROD-16](#prod-16) | LOW | Suggestion | Product improvements | "Hidden items" is a third visibility concept next to Hide amounts and Show money owed |
| [PROD-17](#prod-17) | LOW | Likely | Logic problems | The month wrap-up offers "Put aside" only to the default account's saved part, not to goals or savings accounts, and nothing in Keep mode |
| [PROD-18](#prod-18) | LOW | Suggestion | Product improvements | Five flags per category, plus a "money-in vs. spending" split, for what the user described as "categories with icons" |
| [CONS-7](#cons-7) | LOW | Likely | Inconsistencies | Account management is split over two different screens, with three ways to reorder |
| [CONS-8](#cons-8) | LOW | Likely | Inconsistencies | Many ways to pick one option, and goal spending ignores the category switches |
| [CONS-9](#cons-9) | LOW | Suggestion | Inconsistencies | Two hero cards for the same number, and a type and radius scale that isn't standardised |
| [UX-9](#ux-9) | LOW | Potential | UI/UX | White text on mid-tone tiles fails contrast |
| [UX-12](#ux-12) | LOW | Suggestion | UI/UX | Budget › Calendar stacks three segmented controls and changes how the month is picked |
| [UX-13](#ux-13) | LOW | Potential | UI/UX | Landscape and tablet: no width cap on main screens, and the lock screen and + sheet don't fit in landscape |
| [UX-14](#ux-14) | LOW | Potential | UI/UX | Large font sizes clip the calendar, and 9.5 sp amounts are too small |
| [UX-15](#ux-15) | LOW | Likely | UI/UX | Tapping a goal entry in Recent or Entries does nothing |
| [UX-17](#ux-17) | LOW | Potential | UI/UX | Categories page: the editor is at the top and the tiles you tap are below it |
| [CQ-12](#cq-12) | LOW | Confirmed | Code quality | The same "walk recurring occurrences with a guard" loop is copied 7 times with different magic caps |
| [CQ-13](#cq-13) | LOW | Confirmed | Code quality | Naming is terse and inconsistent: abbreviated JSON keys, numbered migration flags, single-letter variables |
| [DEBT-4](#debt-4) | LOW | Confirmed | Technical debt | Three hand-rolled HTTP clients with different timeouts and parsing locations |

## Logic & functionality

### LOG-1

**Goal "Put in" never checks the source account, so it can wipe out savings and make the balance negative**

- **Priority:** HIGH · **Category:** Bugs · **Status:** Confirmed · **Confidence:** high · **Complexity:** S
- **Files:** core/src/main/kotlin/app/simplewallet/core/Goals.kt:159-166, core/src/main/kotlin/app/simplewallet/core/Goals.kt:105-107, app/src/main/java/app/simplewallet/ui/GoalsUi.kt:367-372, core/src/main/kotlin/app/simplewallet/core/Goals.kt:306-310
- **Mockup:** [05-goal-put-in-guard.png](mockups/img/05-goal-put-in-guard.png)

**Problem.** `putIn` caps the amount only by the goal's `room` (`val a = min(amount, room(Ledger(d, date), g))`). It never looks at the source account's balance or its free money. The UI sheet checks only `cents > room`. `sources()` also offers WHOLE savings accounts and depots. Payday filling (`automatic`) calls the same `putIn`, using `payFrom`, which can be a different account from the one the income arrived in. That account may not have the money.

**Why it matters.** Money goes into the goal whether or not it exists. The account goes below zero, and in a PART account the saved part shrinks silently, because `savedParts` lowers the saved part whenever the balance drops below it. The user loses their "kept" money without any message. Payday filling can overdraw an account every payday.

**Evidence.** test `putInBeyondBalance`. Giro has 3.000 €, of which 2.500 € is put aside. A 4.000 € Put in into a buy goal gives `giro balance=-100000 saved=0 held=400000`, so the balance is −1.000 € and the 2.500 € saved part is gone.

**Proposed solution.** In `putIn` for holding goals, cap at the source's free money (`Ledger.free`, or `asideRoom(...).first` for PART accounts, or the cash part for a depot). Return the actually-booked amount so the UI can say "Only X € free in Giro". Show the same check in GoalPutDialog ("Only %1$s free in %2$s"). For payday filling, skip or partly fill, and add a message such as `payday|short|…`.

**Benefit.** Goals can no longer quietly overdraw accounts or eat money the user put aside.

### LOG-2

**Savings-account goal: "Take out" has no cap, and "Already there" Put in reports more than was saved**

- **Priority:** MEDIUM · **Category:** Bugs · **Status:** Confirmed · **Confidence:** high · **Complexity:** S
- **Files:** core/src/main/kotlin/app/simplewallet/core/Goals.kt:179-188, core/src/main/kotlin/app/simplewallet/core/Goals.kt:167-172, app/src/main/java/app/simplewallet/ui/GoalsUi.kt:367 (`room = ... else if (holds) ... else null`)
- **Mockup:** [05-goal-put-in-guard.png](mockups/img/05-goal-put-in-guard.png)

**Problem.** For a savings-account goal, the dialog's `room` is `null` on Take out, so there is no limit. `takeOut` moves the full `amount` out of the linked account (`nativeTx(out, MOVE, amount, …)`) even when the account holds less. Put in with "Already there" (fromId = null) calls `putAside(out, linked, a)` and books whatever was typed. The saved part is then clamped to the balance, but the toast still says "Put in <typed amount>".

**Why it matters.** Taking out 9.000 € from a 5.000 € Tagesgeld leaves it at −4.000 € and adds 9.000 € to Giro, so money appears from nowhere in the total split. "Already there" shows a success message for money that isn't there.

**Evidence.** test `accountGoalTakeOutUncapped` prints `tagesgeld=-400000 giro=1200000`. "Already there" put in of 5.000 € on a 3.000 € giro gives `goal shown=300000 saved=300000`, while the UI says "Put in 5.000 €".

**Proposed solution.** In `takeOut`, cap at `accountSavings` (or the balance, for WHOLE accounts). In `putIn` with `fromId == null`, cap at `asideRoom(...).first`. Pass the cap to the dialog so it shows "Only X possible" as it does for holding goals.

**Benefit.** Goal actions can't create or destroy money.

### LOG-3

**Switching the main currency breaks goals: unconverted targets, unconverted payday amounts, and Put in stops working**

- **Priority:** MEDIUM · **Category:** Bugs · **Status:** Confirmed · **Confidence:** high · **Complexity:** M
- **Files:** core/src/main/kotlin/app/simplewallet/core/Ops.kt:433, core/src/main/kotlin/app/simplewallet/core/Goals.kt:105-107

**Problem.** `switchMainCurrency` converts goals only when `g.accountId == null`. An Every-month goal that names an account still holds main-currency money (its GOAL entries are converted), but its `targetCents` and `keptCents` stay in the old currency. `payCents` is converted for no goal at all. After the switch, every account that was in the old main currency gets `currency = old`. `Goals.sources()` for holding goals accepts only `currency == null || == main`, so no account is offered any more.

**Why it matters.** (a) An Every-month goal can falsely show as reached or not reached. In the test, a 100 € goal with 50 € in it shows `held=10000 target=10000 reached=true` after an EUR→USD switch at rate 2. (b) Payday filling puts the wrong amount in. (c) Put in and payday filling stop working completely for buy and Every-month goals, because `sources=[]`. Payday filling then fails silently while `paySince` still advances.

**Evidence.** test `switchMain_monthlyGoalWithAccount` prints `monthly target=10000 held=10000 room=0 reached=true`, `buy ... pay=1000` (not converted), and `sources for buy after switch=[] accounts=[Giro:EUR, Tagesgeld:EUR]`.

**Proposed solution.** Convert `targetCents`, `potCents`, `keptCents` and `payCents` for every goal where `holdsMoney(g)` is true, not only where `accountId == null`. Also convert `payCents` for savings-account goals on main-currency accounts. In `sources()`, accept accounts in any currency and book a GOAL entry with `fx`, or at least accept the old main currency. Otherwise, before switching, warn that goals need money in the new currency.

**Benefit.** Goals keep working after a currency switch, which is an advertised feature.

### LOG-4

**Shared recurring payments: friends' parts are not converted when the main currency changes**

- **Priority:** MEDIUM · **Category:** Bugs · **Status:** Confirmed · **Confidence:** high · **Complexity:** S
- **Files:** core/src/main/kotlin/app/simplewallet/core/Ops.kt:424-430, core/src/main/kotlin/app/simplewallet/core/Ledger.kt:481, core/src/main/kotlin/app/simplewallet/core/Ops.kt:222-226

**Problem.** `switchMainCurrency` changes the recurring payment's currency, and converts `saveCents`, but leaves `shares[].amountCents` as they were. `yourPart = mainAmount - shares.sum` mixes the two currencies, and every new booking creates `Owed` entries with the old-currency number read as the new currency.

**Evidence.** test `switchMain_sharesAndPayCents`. Spotify costs 18 €, of which Lena pays 6 €. After EUR→USD at rate 2: `main amount=3600 share=600 yourPart=3000` (expected 2400), and Lena "owes" $6 instead of $12.

**Proposed solution.** Add `shares = rc.shares.map { it.copy(amountCents = conv(it.amountCents)) }`. Better: keep shares in the recurring payment's own currency and convert them in `yourPart` and `addShareOwed`.

**Benefit.** Correct "what you pay yourself" and correct owed amounts.

### LOG-5

**Deleting (or later editing) a booked shared payment leaves the friends' "owes you" entries**

- **Priority:** MEDIUM · **Category:** Logic problems · **Status:** Confirmed · **Confidence:** high · **Complexity:** S
- **Files:** core/src/main/kotlin/app/simplewallet/core/Ops.kt:60-77, core/src/main/kotlin/app/simplewallet/core/Ops.kt:216, core/src/main/kotlin/app/simplewallet/core/Ops.kt:221-226

**Problem.** `processRecurring` books the BILL and then, per share, an `Owed` entry (`lent = true`) with no link to that BILL. `deleteTx` for a BILL only reopens a planned payment (`TxKind.BILL, TxKind.OUT -> planned...`). The share owed entries stay open, still count in `openOwedCents`, and are offered as "Lena owes you 6 €".

**Why it matters.** If the user deletes a wrongly booked month (for example, they cancelled), the app keeps reporting money owed and "after all" totals that include it. Editing the BILL amount also doesn't touch the shares.

**Evidence.** test `deleteSharedBillLeavesOwed` prints `owed after delete=[Lena:600] openOwed=600`.

**Proposed solution.** Link each share owed to the bill, for example by giving the Owed `note`/`sourceId` = the bill's tx id, or by storing `"share:<txId>"`. In `deleteTx` for a BILL, delete the owed entries that are still unpaid, and ask about any that are partly paid back.

**Benefit.** Shared subscriptions stay consistent with the payments that are really booked.

### LOG-6

**A paused recurring payment is missing from Budget (and from "count recurring in limit") in the month the pause ends**

- **Priority:** MEDIUM · **Category:** Bugs · **Status:** Confirmed · **Confidence:** high · **Complexity:** S
- **Files:** core/src/main/kotlin/app/simplewallet/core/Ledger.kt:350-351, core/src/main/kotlin/app/simplewallet/core/Ops.kt:252-258, core/src/main/kotlin/app/simplewallet/core/Ops.kt:224

**Problem.** `pauseRecurring` moves `nextDate` past the pause and sets `pausedNext`. `pausedNext` is only cleared once `processRecurring` books the next payment. `comingIn()` returns nothing while `pausedNext != null`, even when `nextDate` is already the real next payment in the month being shown. `stillDueThisMonth()`, `MoneyCalendar` and Reminders don't check `pausedNext`, so they do count it.

**Why it matters.** In the month the pause ends, the Budget recurring list and `recurringDueCents` leave the payment out, so "left to spend" is too high when `limitCountsRecurring` is on. Home/keep mode and the calendar meanwhile show it. Different screens give different numbers.

**Evidence.** test `pausedRecurringMissingFromBudgetMonth`. A gym payment paused on 8 Dec for 1 month resumes on 20 Jan. On 3 Jan: `Jan recurringOut=[] stillDue=3000 calendar=[Gym]`.

**Proposed solution.** In `comingIn`, drop the `pausedNext != null` check, because `nextDate` already skips the paused period. Or clear `pausedNext` once `nextDate` is reached; the RecurringScreen "Starts again" label already uses `r.nextDate.isAfter(today)`.

**Benefit.** One consistent answer for "what's still due this month".

### LOG-7

**Deleting a paid planned payment turns its payment into a "recurring payment" in Budget**

- **Priority:** MEDIUM · **Category:** Bugs · **Status:** Confirmed · **Confidence:** high · **Complexity:** S
- **Files:** core/src/main/kotlin/app/simplewallet/core/Ledger.kt:347, core/src/main/kotlin/app/simplewallet/core/Ledger.kt:366, core/src/main/kotlin/app/simplewallet/core/Ops.kt:159-160, app/src/main/java/app/simplewallet/ui/MoneyScreen.kt:201-225, app/src/main/java/app/simplewallet/ui/Sheets.kt:194-200

**Problem.** `recurringOut` decides that a BILL is recurring with `it.sourceId !in plannedIds`. A paid planned payment stays visible and can be opened (`onOpen = { ui.itemForm = ItemForm.edit(pl) }`), and its Delete calls `deletePlanned`, which removes the planned item but keeps its BILL. From then on that BILL's `sourceId` is unknown, so it is listed as a recurring payment and counted in `recurringCents`. With "count recurring in limit" on, it is taken off what is left. Editing a paid planned item's amount also doesn't change its booked BILL.

**Evidence.** test `deletePaidPlannedBecomesRecurring` prints `recurring before=0 after=12000 left before=100000 after=88000 items=[TUV]`.

**Proposed solution.** Classify by what the entry is linked to: a BILL is recurring only if `sourceId` starts with "r" or is in `data.recurring`. Better, use a dedicated flag. Also, when a paid planned item is deleted, either keep the planned item in a hidden state or say that the payment stays booked.

**Benefit.** Budget's recurring sum and limit stay right.

### LOG-8

**"Count recurring payments in the limit" also counts savings-plan transfers from locked accounts and friends' shares**

- **Priority:** MEDIUM · **Category:** Logic problems · **Status:** Confirmed · **Confidence:** high · **Complexity:** S
- **Files:** core/src/main/kotlin/app/simplewallet/core/Ledger.kt:364-369, core/src/main/kotlin/app/simplewallet/core/Ledger.kt:258-260, core/src/main/kotlin/app/simplewallet/core/Ledger.kt:420-421

**Problem.** `recurringOut` takes every non-income recurring payment, whatever its account. `stillDueThisMonth` (keep mode) leaves out payments from locked accounts ("Payments from locked accounts don't come out of spendable money"). For a shared payment, the full amount is counted, not `yourPart`. Future payments use `mainAmount(r)` without the card fee, while booked ones include the fee.

**Why it matters.** A 200 € ETF savings plan paid from the locked Tagesgeld lowers the everyday "Spend up to" amount by 200 €. Keep mode ignores the same plan. A shared Spotify of 18 € counts 18 € although the user pays 6 €.

**Evidence.** test `lockedRecurringCountsInLimit` prints `locked-account recurring: recurringDue=20000 left=80000 stillDue(keep mode)=0`. Test `countsRecurringShared` prints `recurring counted against limit=1800 (your part 600)`.

**Proposed solution.** In `recurringOut`, used for the limit, apply the same `counts(accountId)` rule as `stillDueThisMonth`. Use `yourPart(r)` for coming items, and subtract the share for booked BILLs. Add `feeFor(...)` to the coming amount.

**Benefit.** Both budget modes agree, and the limit reflects what really comes out of everyday money.

### LOG-9

**Buying a goal with money saved over months counts fully against this month's spending limit (only in "Spend up to" mode)**

- **Priority:** MEDIUM · **Category:** Logic problems · **Status:** Confirmed (behaviour), Suggestion (what is right) · **Confidence:** high · **Complexity:** S
- **Files:** core/src/main/kotlin/app/simplewallet/core/Goals.kt:256-268, core/src/main/kotlin/app/simplewallet/core/Ledger.kt:395, core/src/main/kotlin/app/simplewallet/core/Ledger.kt:409-410, core/src/main/kotlin/app/simplewallet/core/Ledger.kt:433-436

**Problem.** `Goals.spend` books a normal OUT entry (`sourceId = goal:<id>`). `computeMonthStats` counts every OUT. In SPEND mode, a 1.500 € laptop saved since October puts December 500 € over a 1.000 € limit. In KEEP mode the limit is `spent + keepRoom`, and the purchase doesn't change spendable money (GOAL −x and OUT +x cancel out), so the same purchase is not over. The point of a goal is that the money was already set aside.

**Evidence.** test `goalPurchaseBlowsLimit` prints `spent=150000 limit=100000 over=true`, and in keep mode `spent=150000 limit=300000 over=false`.

**Proposed solution.** Leave `Goals.isGoalSpend` entries out of `spentCents` and out of the limit, but keep them in the category chart and history. At minimum, show them separately ("from goals"). The existing test `GoalsTest.buyGoalHoldsItsOwnMoney` asserts the current behaviour, so this needs the owner's decision.

**Benefit.** Saving for something doesn't punish you in the month you buy it, and both budget modes agree.

### LOG-10

**Budget "Saved" ignores money put into goals**

- **Priority:** MEDIUM · **Category:** Inconsistencies · **Status:** Confirmed · **Confidence:** high · **Complexity:** S
- **Files:** core/src/main/kotlin/app/simplewallet/core/Ledger.kt:440-453, app/src/main/java/app/simplewallet/ui/BudgetScreen.kt:95

**Problem.** `savedIn` counts only SAVE entries in PART accounts and moves into savings or locked accounts. GOAL entries (Put in) never count. An Every-month goal counts only once it is kept into a PART account (as the SAVE that `keep` creates), and that is dated in the month it is kept, not the month it was put in. If it is kept into a WHOLE account it never counts.

**Evidence.** test `savedStatIgnoresGoals` prints `saved stat after 500 put into goal: 0`, then `50000` after a further 500 € plain put-aside.

**Proposed solution.** In `savedIn`, add `TxKind.GOAL` amounts (positive in, negative out), excluding `Goals.INTERNAL` give-backs so that keep → SAVE isn't counted twice. Count keep's SAVE only when it doesn't come from a GOAL that was already counted.

**Benefit.** The monthly "Saved" figure matches what the user actually did, now that goals are the main way to save.

### LOG-11

**Deleting the "Family & friends" category turns money received from family into refunds that lower spending**

- **Priority:** MEDIUM · **Category:** Bugs · **Status:** Confirmed · **Confidence:** high · **Complexity:** S
- **Files:** core/src/main/kotlin/app/simplewallet/core/Ops.kt:577-586, core/src/main/kotlin/app/simplewallet/core/MoneyIn.kt:41, core/src/main/kotlin/app/simplewallet/core/MoneyIn.kt:56-57, app/src/main/java/app/simplewallet/ui/CategoriesScreen.kt:145-150

**Problem.** "family" is a spending category whose received money is treated as money in (`IN_SPENDING`). `deleteCategory` moves all its entries to `"other"` (spending), whatever their kind. Received "family" money then becomes money back in Other. It disappears from "Other money in" and is subtracted from spending.

**Evidence.** test `deleteFamilyTurnsGiftIntoRefund` prints `family delete: spent 25000->15000 otherIn 10000->0`. 100 € from Oma now makes the month look 100 € cheaper.

**Proposed solution.** In `deleteCategory`, move entries according to their kind. IN entries of an `IN_SPENDING` category, or any IN entry where the deleted category was not a refund category, should go to a money-in category (for example `in_gift`, or SALARY as the code says for money-in categories). Only OUT entries go to "other".

**Benefit.** Deleting a category never changes the month's totals.

### LOG-12

**The month's spent total and the category bars disagree when a refund is booked in a category with no spending that month**

- **Priority:** LOW · **Category:** Inconsistencies · **Status:** Confirmed · **Confidence:** high · **Complexity:** S
- **Files:** core/src/main/kotlin/app/simplewallet/core/Ledger.kt:400-409

**Problem.** Each category is clamped at 0 (`max(0, spent - refunds)`), but `spentCents` subtracts all refunds. A refund for last month's restaurant bill, booked this month, lowers the total but not any category.

**Evidence.** test `refundSumsDisagree`. 100 € groceries and a 50 € "Eating out" refund give `spent=5000 sumCats=10000`.

**Proposed solution.** Compute `spentCents` as the sum of the clamped categories, plus uncategorised spending. Or allow negative category values and show them as "money back".

**Benefit.** Numbers on Budget add up.

### LOG-13

**Payday filling silently skips income in a cash or foreign-currency account, and never tries again**

- **Priority:** LOW · **Category:** Bugs · **Status:** Confirmed · **Confidence:** high · **Complexity:** S
- **Files:** core/src/main/kotlin/app/simplewallet/core/Goals.kt:302-317, core/src/main/kotlin/app/simplewallet/core/Goals.kt:105-107, core/src/main/kotlin/app/simplewallet/core/Cash.kt:222-224

**Problem.** When `payFrom` is null, the source is the account the income arrived in. `putIn` refuses CASH accounts and accounts in another currency (`sources()`), returns the data unchanged, and `paySince` still moves past that income. No message is shown. Also, a cash count that finds extra money and has no category picked becomes `MoneyIn.SALARY`. That counts as income, so it can trigger payday filling and inflates Budget income.

**Evidence.** test `paydayIntoCashSkipped` prints `cash income: held=0 msgs=[] paySince=3`.

**Proposed solution.** When the income's account can't be used, fall back to the default everyday account, or emit a message such as `payday|skipped|…`. Default a cash surplus to "Other" received money, not Income.

**Benefit.** Payday filling doesn't quietly do nothing.

### LOG-14

**Deleting the purchase of a bought goal leaves the goal "Done" and empty; the money goes to the account, not back to the goal**

- **Priority:** LOW · **Category:** Logic problems · **Status:** Confirmed · **Confidence:** medium · **Complexity:** S
- **Files:** core/src/main/kotlin/app/simplewallet/core/Ops.kt:60-77, core/src/main/kotlin/app/simplewallet/core/Goals.kt:256-268

**Problem.** `deleteTx` has no case for `goal:` sources. Deleting the "from goal" OUT entry (which can be edited and deleted from Recent) gives the money back to the account, but the goal stays `done = true` with 0 held. If the purchase is edited instead (amount or account), the goal doesn't follow.

**Evidence.** test `deleteGoalPurchase` prints `giro=300000 goal done=true held=0`.

**Proposed solution.** In `deleteTx`, for `Goals.isGoalSpend(t)`, reopen the goal (`done = false`) and put the amount back with a GOAL entry, or ask the user whether it should go back into the goal.

**Benefit.** Undoing a purchase by mistake is lossless.

### LOG-15

**Money-in "still coming" in Budget leaves out expected money that has a date**

- **Priority:** LOW · **Category:** Inconsistencies · **Status:** Likely · **Confidence:** medium · **Complexity:** S
- **Files:** core/src/main/kotlin/app/simplewallet/core/Ledger.kt:373-381, app/src/main/java/app/simplewallet/ui/EntrySheet.kt:944-952, app/src/main/java/app/simplewallet/ui/Charts.kt:74

**Problem.** A received entry typed on + with a later date is stored as an `Owed` (expected money, `addOwed(... day ...)`), not as a scheduled IN. `moneyInItems` only looks at recurring income and scheduled IN entries, so a dated "tax refund on 20th" never appears in Budget's coming money-in or in the chart's "expected". MoneyCalendar does include it.

**Proposed solution.** In `moneyInItems`, add open `Owed` items with `!lent && expected in month` (and their `owedLeft`).

**Benefit.** Budget, chart and calendar agree on money coming in.

### LOG-16

**Keep-at-least mode: past months and the current month use different rules**

- **Priority:** LOW · **Category:** Inconsistencies · **Status:** Likely · **Confidence:** medium · **Complexity:** M

---
- **Files:** core/src/main/kotlin/app/simplewallet/core/Ledger.kt:430-437, core/src/main/kotlin/app/simplewallet/core/Ledger.kt:216-225

**Problem.** The current month's limit is `spent + spendable − keep − stillDue`, where saved parts come from the real history. Past months use `spendableOn(end) − keep`, with today's saved parts ("saved parts are taken as they are now") and no payments still due. If the user puts more aside today, the limit of past months goes down and their over/under verdict can change. Model.kt:251 describes keep as "an amount of all your money", but the code compares it with spendable money only, which excludes savings and locked accounts.

**Proposed solution.** Store the month-end figure when a month closes (in `pendingWrapUp`/`dismissWrapUp`), or rebuild saved parts as of the date (`savedParts` already walks the history, so make it take a date). Align the doc comment with the code.

**Benefit.** History doesn't change after the fact.


## Security & reliability

### SEC-1

**Notification "Mark paid" can mark the WRONG planned payment, or do nothing (PendingIntent request-code clash)**

- **Priority:** HIGH · **Category:** Bugs · **Status:** Likely (code reading plus hash arithmetic; not seen on a device) · **Confidence:** high · **Complexity:** S
- **Files:** app/src/main/java/app/simplewallet/Reminders.kt:93-94, :136-137, :147-148

**Problem.** Each notification makes its "open" PendingIntent with `requestCode = tag.hashCode()` and its "Mark paid" PendingIntent with `requestCode = tag.hashCode() + 1`. Both point at `MainActivity` with no action and no data, so `Intent.filterEquals` treats them as equal (extras and flags don't count). Both use `FLAG_UPDATE_CURRENT`. Overdue tags are `"overdue:${id}"`. For two planned payments with consecutive ids (`p12`, `p13`, which is normal because one counter hands out all ids) the hashes differ by exactly 1: `"overdue:p12".hashCode() = 1636491447` and `"overdue:p13".hashCode() = 1636491448`. So the "Mark paid" intent of p12 and the "open" intent of p13 are the **same PendingIntent**, and whichever was created last wins:
  - p12 posted, then p13: p13's open intent replaces the extras with none. p12's "Mark paid" now only opens the app.
  - p13 posted, then p12 (for example p12's weekly re-reminder on a later day): tapping the **body of p13's notification** books **p12** as paid ("Marked paid: p12-name").

**Why it matters.** Tapping a notification silently changes balances for a different payment. Two overdue planned payments created one after the other is an ordinary case.

**Evidence.** `val code = tag.hashCode()` / `PendingIntent.getActivity(ctx, code, Intent(ctx, MainActivity::class.java)...` / `PendingIntent.getActivity(ctx, code + 1, Intent(ctx, MainActivity::class.java).putExtra(EXTRA_PAY_PLANNED, plannedId)...`; tag at :93 is `"overdue:${it.id}"`. Hash computed with Java's String.hashCode rule (31·h + c).

**Proposed solution.** Make each PendingIntent unique by intent identity, not just request code. Use `setAction("pay")` vs `setAction("open")` and `setData(Uri.parse("simplewallet://pay/$plannedId"))`, or one stable notification id per item with request codes in separate ranges (e.g. `id*4 + k`). Add a unit test over the tag-to-request-code mapping.

**Benefit.** Notification actions always act on the payment shown.

### SEC-2

**Any installed app can mark planned payments paid (exported MainActivity trusts the `payPlanned` extra)**

- **Priority:** MEDIUM · **Category:** Security · **Status:** Likely · **Confidence:** high · **Complexity:** S
- **Files:** app/src/main/AndroidManifest.xml:37-46, app/src/main/java/app/simplewallet/MainActivity.kt:40, :92-106

**Problem.** `MainActivity` has to be exported (it is the launcher). `handle(intent)` takes `payPlanned` from **any** intent that starts it and calls `Ops.payPlanned`. Planned ids are small, guessable counters (`p12`). With the app lock off (the default), or with "Mark paid without unlocking" on, the payment is booked at once. With the lock on, it is queued in `pendingPay` and booked as soon as the user next unlocks. Also, `removeExtra` only changes the in-memory intent. After process death, or a relaunch from Recents, Android hands back the original base intent with the extra still in it. If the user had undone that "Marked paid", it gets booked again (the `!done` guard only stops a double booking while the payment is still marked done).

**Why it matters.** Another app can change the ledger (integrity), and a booking can come back after Undo.

**Evidence.** `val id = i?.getStringExtra(PaymentReminders.EXTRA_PAY_PLANNED) ?: return` … `payNow(id)`. Repro: `adb shell am start -n app.simplewallet/.MainActivity --es payPlanned p12`.

**Proposed solution.** Send "Mark paid" through a **non-exported** BroadcastReceiver, or a non-exported trampoline activity. A PendingIntent runs with the app's identity, so it can reach non-exported components. Or add a random per-install token to the extra and check it. Ignore the extra when `savedInstanceState != null` or `FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY` is set.

**Benefit.** Only the app's own notifications can book payments.

### SEC-3

**A failed save (disk full, I/O error) crashes the app and the change is lost, with no message**

- **Priority:** MEDIUM · **Category:** Bugs · **Status:** Likely · **Confidence:** high · **Complexity:** S
- **Files:** app/src/main/java/app/simplewallet/WalletViewModel.kt:329-343
- **Mockup:** [09-wallet-recovery.png](mockups/img/09-wallet-recovery.png)

**Problem.** `set()` updates `data` in memory, then writes inside `viewModelScope.launch(io) { withContext(NonCancellable) { … } }` with no try/catch. If `FileOutputStream`, `sync()` or `copyTo` throws (for example `IOException: No space left on device`), nothing catches it. On Android, an uncaught exception in a `viewModelScope` coroutine crashes the process. Everything since the last good save is gone, and the next edit crashes again. A `wallet.json.tmp` can be left half-written (harmless). A smaller gap: the write runs after `update()` returns, so swiping the app away within milliseconds of a change can also lose it.

**Why it matters.** This is a money ledger. A crash loop with silent loss of edits is the worst kind of failure to diagnose for a one-person app.

**Evidence.** `FileOutputStream(tmp).use { out -> out.write(text.toByteArray()); out.fd.sync() }` with no surrounding try. Compare `makeSafetyCopy`, which wraps its write in `try { … } catch (_: Exception) {}`.

**Proposed solution.** Wrap the write in try/catch. On failure keep `data`, set a `saveFailed` state that shows a banner like "Couldn't save – phone storage full?", and retry on the next change or on resume. Optionally check `filesDir.usableSpace` first.

**Benefit.** No crash loop; the user learns about the problem while the data is still in memory.

### SEC-4

**Unreadable or partly-read wallet copies are kept but can't be reached; a failed load drops silently into first-run Setup**

- **Priority:** MEDIUM · **Category:** Logic problems · **Status:** Likely · **Confidence:** high · **Complexity:** M
- **Files:** app/src/main/java/app/simplewallet/WalletViewModel.kt:84-106, :77
- **Mockup:** [09-wallet-recovery.png](mockups/img/09-wallet-recovery.png)

**Problem.** (a) If `readReport` throws on both `wallet.json` and `.bak`, `load()` returns `WalletData.fresh(now)` (`setupDone=false`) and shows **no message**. The user sees the welcome/setup screen as if the app were new. The realistic trigger is not a cut-off file (saves are atomic) but a bug in a migration such as `MoneyIn.migrate`, `Cats.migrate` or `Goals.migrateMonthly`. Those run *outside* the per-entry try in `readReport`, so the same exception hits the `.bak` too. (b) The toast "entries couldn't be read · the original file is kept" points to `wallet.partly-read-*.json`, and the failure path keeps `wallet.unreadable-*.json`. Both sit in private `filesDir`, and nothing in the UI lists, exports or restores them (grep finds them only at :99 and :103). The skipped entries are gone with the next save.

**Why it matters.** After an update with a migration bug, the user may think their data was wiped and set the app up again. Safety copies exist, but only under Settings › Backup, which they can't reach without finishing setup.

**Evidence.** `catch (e: Exception) { file.copyTo(…"wallet.unreadable-…"); try { WalletJson.read(backup.readText(), now) } catch (_: Exception) { WalletData.fresh(now) } }`, with no toast in this branch.

**Proposed solution.** When the load fails, set a flag. The Setup screen should then show "Your wallet couldn't be opened – restore the latest safety copy?" with a one-tap restore of the newest `safety/` copy, or of the `.unreadable` file once a later version can read it. List the `wallet.unreadable-*` and `partly-read-*` files in "Restore an earlier copy", and allow exporting them. Run each migration inside its own try, so a failed migration still leaves the data unmigrated but readable.

**Benefit.** A reader or migration bug no longer looks like data loss to the user.

### SEC-6

**Updater checks the download only by file size; cancel then re-download can write to the same file**

- **Priority:** LOW · **Category:** Security · **Status:** Likely · **Confidence:** medium · **Complexity:** S
- **Files:** app/src/main/java/app/simplewallet/Updater.kt:60-80, :121-162

**Problem.** The only check on what is installed is `out.length() == a.size`, where the size comes from the same GitHub API answer. There is no SHA-256 and no signer pre-check (see SEC-5). Android's same-signature rule is the real protection, and it is sound while the key stays private. The trust chain is therefore GitHub account + CI (see SEC-7). Also: `cancel()` calls `job.cancel()`, but the blocking `input.read` doesn't notice. `download()` then resets `stop = false`, so the old loop keeps writing to `SimpleWallet-<v>.apk` while the new download truncates and writes the same path. The result may be corrupt; the installer rejects it, and the user sees a confusing failure.

**Why it matters.** Defence in depth for a component that installs code, plus an occasional failed update.

**Evidence.** `if (a.size > 0 && out.length() != a.size) { out.delete(); null } else out`; `stop = false` in `download()` while the earlier IO thread is still in its read loop.

**Proposed solution.** Give each download its own token or file name (`…-${System.nanoTime()}.part`), and have the loop check its own cancelled flag. Publish a `.sha256` asset in CI (`sha256sum *.apk > …`) and check it before `install`. Add the signer check from SEC-5.

**Benefit.** Clear errors and a second integrity check.

### SEC-7

**CI supply chain: production signing key is used on every branch push, actions not pinned, write token on all events**

- **Priority:** LOW · **Category:** Security · **Status:** Likely · **Confidence:** medium · **Complexity:** S
- **Files:** .github/workflows/build.yml:3-10, :16-22, :24-35, :41

**Problem.** The workflow runs on `claude/**` pushes and same-repo PRs, decodes the **production** keystore every time, and uploads the signed APK as an artifact. The repo is public, so any signed-in GitHub user can download artifacts. Each one is a valid upgrade (higher versionCode) for the user's installed app. Third-party actions are pinned to moving tags (`@v4`) while signing secrets are in the job environment. `permissions: contents: write` applies to every event, though only the main publish step needs it.

**Why it matters.** Anyone who compromises an action, or anyone with push access, gets a correctly signed APK of work-in-progress code. Fork PRs get no secrets, so outsiders can't trigger this.

**Evidence.** `branches: ["main", "claude/**"]`, `pull_request:`, `uses: gradle/actions/setup-gradle@v4`, `permissions: contents: write`.

**Proposed solution.** Decode the keystore only `if: github.ref == 'refs/heads/main'`; branches sign with the debug key, which can't replace the installed app. Pin actions to commit SHAs. Set `permissions: contents: read` at the top and `contents: write` only on a separate publish job.

**Benefit.** The signing key is only used for what gets released.

### SEC-8

**`Money.parse` overflows silently on long typed numbers**

- **Priority:** LOW · **Category:** Bugs · **Status:** Confirmed (test) · **Confidence:** high · **Complexity:** S
- **Files:** core/src/main/kotlin/app/simplewallet/core/Money.kt:160-180; callers with free text fields: app/src/main/java/app/simplewallet/ui/SetupScreen.kt:78, MoneyScreen.kt:411-412, GoalsUi.kt:273, RecurringScreen.kt:389, EntrySheet.kt:704

**Problem.** `euros * 100 + c` is plain Long arithmetic. The keypad limits input to 7 digits, but text fields (Setup balances, trip budget, "to savings", goal pay) don't limit length.

**Why it matters.** A slip of the finger on a pasted number gives a random huge positive or negative balance instead of an error.

**Evidence.** `SecAuditTest.parseOverflowsSilently`: `Money.parse("200000000000000000") = 1553255926290448384` (expected null).

**Proposed solution.** `if (parts[0].length > 13) return null`, or use `Math.multiplyExact`/`addExact` in a try and return null on overflow. Cap the text field length too.

**Benefit.** Input that makes no sense is refused.

### SEC-9

**Restore accepts nonsense amounts and backups from a newer format**

- **Priority:** LOW · **Category:** Logic problems · **Status:** Confirmed (test) · **Confidence:** high · **Complexity:** S
- **Files:** core/src/main/kotlin/app/simplewallet/core/Json.kt:91-94, :141-155, :169-171, :176-179

**Problem.** `looksLikeBackup` needs only `version` and `accounts` and ignores the version number. A backup written by a newer app (`version: 2`, new fields) restores silently, and everything it doesn't know is dropped. Next to it, a regular entry with a negative or extreme `amt` is accepted (`getLong` with no bounds), and so are planned and owed amounts.

**Why it matters.** Restoring a backup made on another phone running a newer build loses data quietly. A hand-edited or damaged backup can poison totals.

**Evidence.** `SecAuditTest.importIgnoresVersion` fails (`version:99` is accepted). `importAcceptsNegativeAndHugeAmounts`: an `OUT` with `amt:-9223372036854775807` loads (`skipped=0`, `total=9223372036854775807`).

**Proposed solution.** In `looksLikeBackup`/`importText`, if `version > VERSION` show "This backup is from a newer SimpleWallet – update first". In `readReport`, `require(amt in 0..MAX_CENTS)` for OUT/IN/BILL/MOVE/LEND/REPAY, planned and owed (ADJ may be negative; give it a bound too), and count failures as skipped.

**Benefit.** No silent partial restores.

### SEC-10

**Live prices and rates are used with no sanity check; extreme values wrap the depot value**

- **Priority:** LOW · **Category:** Security · **Status:** Confirmed (test) · **Confidence:** medium · **Complexity:** S
- **Files:** core/src/main/kotlin/app/simplewallet/core/StockQuotes.kt:54-68, core/src/main/kotlin/app/simplewallet/core/Model.kt:62, core/src/main/kotlin/app/simplewallet/core/Ledger.kt:103, app/src/main/java/app/simplewallet/WalletViewModel.kt:153-169

**Problem.** Yahoo's API is unofficial. Any finite price above 0 overwrites every linked stock, typed prices included, and the same goes for any rate above 0 from frankfurter. `Stock.valueCents = Math.round(shares * priceCents)` saturates at Long.MAX, and `sumOf` over two such stocks wraps to a negative number. A more realistic failure is a wrong-currency or wrong-listing quote (e.g. a price ×100), which goes straight into net worth.

**Why it matters.** Totals shown to the user depend on a third-party service with no guard rails.

**Evidence.** `SecAuditTest.absurdQuoteOverflowsTotal`: two stocks × 10 shares at 1e18 give `priceCents=9223372036854775807`, `stocksValue=-2`.

**Proposed solution.** Refuse a quote that moves more than ×5 or ÷5 from the stored price (and say so in the toast), and cap `priceCents` (e.g. ≤ 10^11). Do the same for rates against the stored rate. Use saturating addition in `stocksValue`.

**Benefit.** One bad answer can't wreck net worth.

### SEC-11

**Lock-screen notifications and the recent-apps preview are protected only while the app lock is on**

- **Priority:** LOW · **Category:** Security · **Status:** Likely · **Confidence:** high · **Complexity:** S
- **Files:** app/src/main/java/app/simplewallet/Reminders.kt:104, :126-130, :144-145; app/src/main/java/app/simplewallet/MainActivity.kt:59-62; app/src/main/java/app/simplewallet/AppLock.kt (prefs `secure`, `notifyAmounts`)

**Problem.** `lockOn()` returns false whenever the app lock is off (the default). Then no `setPublicVersion` is set, and the default visibility shows "Tomorrow: Rent 1.200 €" in full on the lock screen if the system shows all content (the Android default). Likewise `FLAG_SECURE` is applied only when `lock.on && hideRecents`, so balances show in the recents thumbnail and in screenshots taken by other apps or tools.

**Why it matters.** Amounts on a locked phone's screen are the most common leak in a money app, and most users never turn the app lock on.

**Evidence.** `private fun lockOn(ctx) = … getBoolean("on", false) && … && !getBoolean("notifyAmounts", false)`; `if (vm.lock.on && vm.lock.hideRecents) window.addFlags(FLAG_SECURE)`.

**Proposed solution.** Always set `VISIBILITY_PRIVATE` plus a public version without the amount, unless the user turns "Amounts on lock screen" on (move that switch out from under App lock). Make "Hide in recent apps" independent of the PIN, or at least apply it when "Hide amounts" is on. Subjective: the settings count stays the same, only their dependency changes.

**Benefit.** Privacy by default without needing a PIN.

### SEC-12

**Auto Backup on Android 9-11 uploads wallet.json with no client-side-encryption requirement**

- **Priority:** LOW · **Category:** Security · **Status:** Likely · **Confidence:** medium · **Complexity:** S
- **Files:** app/src/main/res/xml/backup_rules.xml:1-4, app/src/main/res/xml/data_extraction_rules.xml:1-9, app/src/main/AndroidManifest.xml:29-31

**Problem.** On Android 12+, `data_extraction_rules.xml` correctly sets `disableIfNoEncryptionCapabilities="true"`. The `fullBackupContent` rules used on API 26-30 (minSdk is 26) have no `requireFlags="clientSideEncryption"`, so on those phones the whole ledger can go to Google Drive without end-to-end encryption (for example when no screen lock is set). The scope is fine: only `wallet.json`, no lock prefs, no safety copies.

**Why it matters.** Behaviour differs from what Android 12+ users get; it only matters on old devices.

**Evidence.** `<include domain="file" path="wallet.json" />` without `requireFlags`.

**Proposed solution.** `<include domain="file" path="wallet.json" requireFlags="clientSideEncryption" />`; add `deviceToDeviceTransfer` as a separate include if wanted.

**Benefit.** The same privacy on every supported Android version.

### SEC-13

**Backup files are plain JSON with full history, pile up in public Downloads, and are shared to chats unencrypted**

- **Priority:** LOW · **Category:** Product improvements · **Status:** Suggestion (subjective) · **Confidence:** medium · **Complexity:** M
- **Files:** app/src/main/java/app/simplewallet/WalletViewModel.kt:403-444, app/src/main/java/app/simplewallet/ui/SettingsScreen.kt:535-555

**Problem.** "Back up" adds a new `simplewallet-backup-<stamp>.json` to Downloads every time and never removes old ones. By default (`backupHistory=true`) each one holds every entry, the loyalty card numbers and learned words. "Send a backup" pushes the same plain file to Drive, mail or messengers. The app lock protects nothing here.

**Why it matters.** The ledger ends up on shared storage and in chat histories. Files apps, "All files access" apps and cloud sync clients can all read it.

**Evidence.** `put(MediaColumns.RELATIVE_PATH, DIRECTORY_DOWNLOADS)` with a new name each time; `Backup.text(data, today)`.

**Proposed solution.** Offer an optional backup password (AES-GCM, key from PBKDF2; the file stays `.json`-like with a header, and Restore asks for the password). At least keep only the newest N backups the app made in Downloads (MediaStore query on own entries).

**Benefit.** A backup that is safe to share; less clutter.

### SEC-14

**App lock details: 4-digit PIN, weak-class biometrics, lockout can be shortened by changing the clock, 10-minute grace after any picker**

- **Priority:** LOW · **Category:** Security · **Status:** Likely · **Confidence:** medium · **Complexity:** S
- **Files:** app/src/main/java/app/simplewallet/AppLock.kt:45-47, :71-87, :102-108, :115-116; app/src/main/java/app/simplewallet/MainActivity.kt:64, :76

**Problem.** The design is sound overall: salted PBKDF2 with 20k iterations, a constant-time compare, back-off that survives a restart, and nothing drawn while locked (App.kt:261). Small gaps: (a) the PIN is 4 digits, so 10^4 offline guesses are trivial for anyone who can read the `lock` prefs (root or a debug build); (b) `BIOMETRIC_WEAK` accepts Class-2 face unlock (2D camera on many phones); (c) the remaining wait after a restart comes from wall-clock `waitWall`, so moving the clock forward and restarting skips it; (d) any file picker, share sheet or installer grants `max(afterSec, 600)` s grace, so leaving through the share sheet keeps the app unlocked for 10 minutes.

**Why it matters.** Each gap is small; together they make the lock a casual-snooping guard, which is probably what's intended.

**Evidence.** `PBEKeySpec(pin.toCharArray(), salt, 20_000, 256)`; `.setAllowedAuthenticators(BIOMETRIC_WEAK)`; `graceSec = if (ownScreen) maxOf(afterSec, 600) else afterSec`.

**Proposed solution.** Allow 6 digits as an option. Use `BIOMETRIC_STRONG`, falling back to WEAK only if the user agrees. Cap the picker grace at 2 min, or end it when the app gets focus back. Optionally protect the hash with an Android Keystore HMAC key so the prefs alone can't be brute-forced.

**Benefit.** A stronger lock at almost no UX cost.


## Architecture & performance

### ARCH-1

**Money logic and data changes live inside 12.6k lines of untested UI code**

- **Priority:** HIGH · **Category:** Architecture · **Status:** Confirmed (command) · **Confidence:** high · **Complexity:** M (incremental, one screen at a time)
- **Files:** app/src/main/java/app/simplewallet/ui/EntrySheet.kt:159-178, app/src/main/java/app/simplewallet/ui/EntrySheet.kt:866-975, app/src/main/java/app/simplewallet/ui/MoneyScreen.kt:425-432, app/src/main/java/app/simplewallet/ui/CategoriesScreen.kt:135, app/ (no app/src/test); app/src/main/java/app/simplewallet/ui/Rows.kt:144-166; app/src/main/java/app/simplewallet/ui/App.kt:158-205; app/src/main/java/app/simplewallet/Updater.kt:166-177; app/src/main/java/app/simplewallet/WalletViewModel.kt:152-170, :358-374; app/src/main/java/app/simplewallet/ui/Tr.kt:75; core/src/test/kotlin/app/simplewallet/core/BackupTest.kt
- **Also covers duplicate reports:** DEBT-1

**Problem.** `core/` holds 3,554 lines, tested by 159 tests. `app/` holds 12,573 lines and has no tests at all (there is no `app/src/test`). Much of the business logic is in the UI files:
  - There are 118 `vm.update { ... }` call sites across 15 UI files. 37 of them build a new `WalletData` inline with `.copy(...)`.
  - The foreign-amount conversion, the card-fee calculation and the "bank amount" rate derivation are written as extension functions on the UI `Form` class (`Form.convert`, `Form.arrivedFx`). They create `Ledger(d)` inside the UI.
  - Moving the trip budget to a new trip currency is calculated inside a MoneyScreen lambda.
  - `save()` in EntrySheet (110 lines) decides which ops to run, which rates to store and what "last used" to remember.

Merged from duplicate reports:
[DEBT-1, Code quality & tech debt] The app module has no tests, including testable pure logic: All 159 tests are in core. The app module, with 50+ files and about 12k lines, has no unit or UI tests, and CI runs only `:core:test`. These pure functions have no tests: `sysTitle`/`lentName`, `maskAmounts`, `Fmt`, `shortDate`/`dayOrd`, `withCategoryLanguage`, `Updater.newer` (version compare for self-update), the rates JSON parser in VM, goal-message parsing (`protectGoals`), `everyText`/`shortEvery`, and the WalletViewModel load fallbacks. Inside core, some critical areas have thin coverage: Backup (data safety) has 1 test, Calendar 2, Cash 3 and LookSettings 2. Test files named `ReviewTest`, `Review2Test`, `BugHuntTest` and `IdeasTest` are grouped by when they were written, not by feature, so you can't tell what's covered.

**Why it matters.** currency conversion, fees and limit decisions are exactly the code where money bugs hide. Here none of it is covered by tests and none of it can be run in the JVM test setup. Every new feature adds more of this logic to the UI layer, because that is where the pattern already is.

**Evidence.** `find app/src/main/java -name '*.kt' | xargs cat | wc -l` → 12573; `grep -rn "vm.update" ui | wc -l` → 118, of which 37 contain `.copy(`. EntrySheet.kt:166: `val fee = if (kind == TxKind.OUT || kind == TxKind.BILL) Ledger(d).feeFor(acct, conv, c.code) else 0L`. MoneyScreen.kt:428-431: `val lt = Ledger(it, vm.today) ... val nb = if (b > 0) lt.fromMain(lt.toMain(b, lt.tripCur), code?...) else b; it.copy(settings = it.settings.copy(tripCurrency = code, travelBudgetCents = nb))`.

**Proposed solution.** set a rule that a UI lambda calls exactly one `Ops.*` / `Goals.*` function, and that UI code never calls `WalletData.copy` or `Settings.copy`. Move the logic in steps:
  1. Move `Form.convert`, `arrivedFx` and the fee/rate logic into a core `EntryMath` object that takes plain values (typed text, rate, bank amount, account id) and returns the amount and `Fx`.
  2. Move `save()`'s decision tree into `Ops.saveEntry(d, EntryInput) : Result(data, message)`.
  3. Move the trip currency change into `Ops.setTripCurrency`.
  
  Enforce the rule with a CI grep (fail when `ui/` contains `it.copy(settings`).

**Benefit.** the riskiest code becomes testable with the existing 3-minute JVM test setup, and the UI files shrink.

### ARCH-8

**The release fallback signs with a keystore committed to the repo, password "android"**

- **Priority:** HIGH · **Category:** Security · **Status:** Potential (depends on whether the `SIGNING_KEYSTORE_B64` secret is set in the GitHub repo; I can't see that) · **Confidence:** medium · **Complexity:** S
- **Files:** app/build.gradle.kts:24-41, app/debug-shared.keystore, .github/workflows/build.yml:22-34, app/build.gradle.kts:24-41, .github/workflows/build.yml:24-31, :48-56, app/debug-shared.keystore, .gitignore (`!app/debug-shared.keystore`), app/src/main/java/app/simplewallet/Updater.kt:84-101
- **Also covers duplicate reports:** SEC-5

**Problem.** when the `SIGNING_*` secrets are missing, release APKs are signed with `app/debug-shared.keystore` (committed in #8, store and key password `android`). Android only lets an APK update the installed app if the signing certificate matches. Anyone with the repo can therefore build an APK that installs over the user's SimpleWallet as an update, and it then gets the app's private data (`wallet.json`, safety copies). The README says nothing about setting the secret.

Merged from duplicate reports:
[SEC-5, Security & reliability] CI silently signs with the public debug key when the secret is missing; updater gives no pre-check: If `SIGNING_KEYSTORE_B64` is ever empty (secret deleted or renamed, repo forked or moved, workflow copied), the build falls back to `debug-shared.keystore` without saying so. The keystore is committed to a **public** repo with password `android`. On `main` that APK is published as release "latest". The in-app updater then offers it. Android rejects it ("App not installed", conflicting signature), and the usual way out is uninstall + reinstall, which **deletes wallet.json**. (A phone ever running a debug-signed build can also be "updated" by anyone with an APK signed with this public key.)

**Why it matters.** this is a finance app that installs updates from outside the Play Store. Its whole update trust model rests on the signature.

**Evidence.** build.gradle.kts:36-39 `storeFile = file("debug-shared.keystore"); storePassword = "android"; keyAlias = "androiddebugkey"`.

**Proposed solution.** 1. Confirm that the secrets are set. If they are, make CI fail on `main` when they're missing instead of falling back.
  2. If they aren't: generate a private key, store it as a secret, and accept a one-time reinstall (a backup and restore beforehand keeps the data).
  3. Remove the keystore from the repo for release builds and keep it for debug builds only.

**Benefit.** closes a path to replacing the app's code.

### PERF-1

**The whole wallet is serialized to JSON on the main thread for every change, sometimes several times per tap**

- **Priority:** HIGH · **Category:** Performance · **Status:** Confirmed (JVM benchmark); the size of the hitch on a phone is an estimate · **Confidence:** high · **Complexity:** S
- **Files:** app/src/main/java/app/simplewallet/WalletViewModel.kt:329-343, :346-355, :377-382, app/src/main/java/app/simplewallet/ui/EntrySheet.kt:866-905, app/src/main/java/app/simplewallet/WalletViewModel.kt:43, :84-106, :260 & :279, :331, :403-411, :417-444, :447-465; app/src/main/java/app/simplewallet/ui/SettingsScreen.kt:705-716, app/src/main/java/app/simplewallet/WalletViewModel.kt:269-270, :295-298, :403-411, :417-444, app/src/main/java/app/simplewallet/ui/SettingsScreen.kt:536, :547, :603
- **Also covers duplicate reports:** SEC-15, PERF-9

**Problem.** `set(d)` runs `val text = WalletJson.write(d)` on the calling (main) thread, and only the file write goes to `io`. Each `update()`/`remember()` calls `set`. A single "Save" on the + sheet can call `set` up to three times: `remember(lastKind)` (EntrySheet.kt:868), `remember(lastPicked)` (:894), `remember(rate + lastForeign)` (:899) and then `update(...)`. Each call serializes the whole wallet again.

Merged from duplicate reports:
[SEC-15, Security & reliability] Heavy file and JSON work on the main thread (risk of ANRs on a long-used wallet): The main thread does all of the following: loading and parsing the whole wallet (and copying files) in the VM constructor; `WalletJson.write` on every change; `Backup.text`, with a full `Ledger` for history-less copies, in `makeSafetyCopy` from `refreshDay()` on every `onResume` when a copy is due; `exportFile`, `saveToDownloads` and `saveTo`; reading up to 20 MB from the picker; and parsing plus `processRecurring` during restore.
[PERF-9, Architecture & performance] Other user-triggered file work runs on the main thread: the following all run synchronously from click handlers on the main thread:
  - `exportFile()`: deletes old exports, serializes, writes;
  - `saveToDownloads()`: MediaStore insert, serialize, write, update;
  - `saveTo(uri)`;
  - `restoreSafety(f)`: `f.readText()`, then `importText`, which parses and makes a safety copy;
  - `safetyCopies()`: directory listing used by the Settings list.

**Why it matters.** with 6,036 entries (612 KB) one `WalletJson.write` takes 21–27 ms warm and about 131 ms on the first, not yet compiled call on desktop HotSpot. On a mid-range phone it is plausibly 60–200 ms, which is 4–12 dropped frames on every save or toggle, and the save animation hitches right when the user taps. The cost grows linearly with history, so it gets worse every month.

**Evidence.** `BENCH n=6036 SPEND WalletJson.write 21.07 ms`, `(again) 26.04 ms`, `COLD write 131.0 ms`. The full update path is 25.7–38.9 ms, almost all of it the write. Goals.automatic is 0.29 ms in steady state and equality is 0.04 ms.

**Proposed solution.** `WalletData` is immutable, so serializing in the background is safe:
  ```kotlin
  private val pending = AtomicReference<WalletData?>()
  private fun set(d: WalletData) {
      data = d
      if (pending.getAndSet(d) == null) viewModelScope.launch(io) {
          withContext(NonCancellable) { saveLock.withLock {
              val latest = pending.getAndSet(null) ?: return@withLock
              writeAtomically(WalletJson.write(latest))
          } }
      }
  }
  ```
  This merges back-to-back saves so only the newest is written. Also merge the `remember` calls in `save()` into the final `update`, so one action means one change. Flush on `onStop` by joining the pending job.

**Benefit.** the main thread stays free on every change, and disk writes drop by 1–3× per entry.

### ARCH-2

**WalletViewModel does everything: state, persistence, HTTP, backups, safety copies, goal messages, and it depends on the UI package**

- **Priority:** MEDIUM · **Category:** Architecture · **Status:** Confirmed (code reading) · **Confidence:** high · **Complexity:** M
- **Files:** app/src/main/java/app/simplewallet/WalletViewModel.kt:84-106, :112-169, :177-248, :266-311, :329-374, :403-465, app/src/main/java/app/simplewallet/WalletViewModel.kt:85-106, :152-170, :226-248, :270-292, :330-341, :358-374, :420-466
- **Also covers duplicate reports:** CQ-10

**Problem.** one 466-line `AndroidViewModel` does all of the following:
  - loads and migrates the file;
  - writes the save file atomically;
  - makes and prunes safety copies;
  - exports backups and writes to MediaStore;
  - runs its own HTTP client for exchange rates (`fetchRates` with raw `HttpURLConnection`);
  - orchestrates stock prices;
  - runs automatic goal actions;
  - turns goal results into user messages by parsing strings like `"payday|2|5000"`;
  - handles undo and toasts.
  
  It also imports from `app.simplewallet.ui` (`tr`, `withCategoryLanguage`, `goalName`, `EntryDraft`, `fetchedText`: 15 references), so the ViewModel and UI packages depend on each other in both directions. Because it extends `AndroidViewModel` and uses `mutableStateOf`, none of this can be tested on the JVM.

Merged from duplicate reports:
[CQ-10, Code quality & tech debt] WalletViewModel does too much (persistence, HTTP, stocks, backups, MediaStore, goal messages, translations): The 466-line ViewModel does all of these at once:
  - loads the wallet file with three fallbacks
  - writes atomically
  - fetches currency rates over HttpURLConnection, with parsing inline that isn't in core and isn't tested
  - pulls stock prices, returning an `Any` that is `"offline"`, `"none"` or `Pair<*,*>`, then cast unchecked with `@Suppress("UNCHECKED_CAST")` (VM:228-243)
  - manages safety-copy rotation
  - writes backups to MediaStore
  - imports
  - builds goal toast text by calling `app.simplewallet.ui.tr`/`goalName`/`withCategoryLanguage`. That makes the ViewModel depend on the UI package: 20 fully qualified `app.simplewallet.ui.` references in top-level app files.

**Why it matters.** the most important invariants (save order, goals running automatically on every change, the undo snapshot, what happens at start-up) can't be tested. Goal events passed as strings (`"monthEnd|${g.id}|$c"`, Goals.kt:298) break silently if a format changes.

**Evidence.** WalletViewModel.kt:362-371 `val (kind, a, b) = m.split("|").let { Triple(it[0], ...) }`. WalletViewModel.kt:82, 93, 134, 138, 309-310, 323, 361, 366-369 all reach into `app.simplewallet.ui.*`.

**Proposed solution.** extract a pure-Kotlin `WalletStore` into core with three parts:
  - `val data: StateFlow<WalletData>`;
  - `fun update(change): UpdateResult(data, List<GoalEvent>)`, where `GoalEvent` is a sealed class instead of strings;
  - a `Persister` interface (`suspend fun save(d: WalletData)`), with a file implementation in app and an in-memory one in tests.
  
  Move `fetchRates` next to `StockPrices` in an `net/` package. The VM then only maps store state to Compose state, events to translated toasts, and Android services to store calls.

**Benefit.** save, undo, start-up and goal automation become unit-testable, and the dependency cycle goes away.

### ARCH-3

**Global mutable singletons are written during composition, and core parsing depends on them**

- **Priority:** MEDIUM · **Category:** Architecture · **Status:** Likely (code reading) · **Confidence:** high · **Complexity:** S (side-effect move) / M (remove the globals)
- **Files:** app/src/main/java/app/simplewallet/ui/App.kt:215-217, app/src/main/java/app/simplewallet/Reminders.kt:74-75, :172-174, core/src/main/kotlin/app/simplewallet/core/Money.kt:101, :163, core/src/main/kotlin/app/simplewallet/core/Cash.kt:8-11, core/src/main/kotlin/app/simplewallet/core/Money.kt:101; app/src/main/java/app/simplewallet/ui/App.kt:215-217; app/src/main/java/app/simplewallet/ui/Tr.kt:11-13; app/src/main/java/app/simplewallet/ui/Rows.kt:32-33; app/src/main/java/app/simplewallet/Reminders.kt:74-75, :173
- **Also covers duplicate reports:** CQ-7

**Problem.** `WalletApp` assigns `Money.currency = ...`, `Tr.lang = ...` and `Dates.style = ...` directly in the composable body, which is a side effect during composition. The background receiver assigns the same globals: `PaymentReminders.check` runs on a plain `Thread` and writes `Tr.lang`, which is Compose snapshot state, and `Money.currency`. Core behaviour reads these globals:
  - `Money.parse` swaps `.` and `,` depending on `Money.currency.decimal` (Money.kt:163);
  - `Cash.BILLS`/`COINS` and `Cash.currencyOf` use `Money.currency`.
  
  So the result of a core function depends on what the UI last drew.

Merged from duplicate reports:
[CQ-7, Code quality & tech debt] Mutable global singletons (Money.currency, Tr.lang, Dates.style) are set during composition and from background threads: `Money.format`/`Money.parse` read a global `@Volatile var currency`. The UI sets it as a side effect in the body of `WalletApp()` (App.kt:215) along with `Dates.style`, which is a plain non-state `var`. `ReminderReceiver` and `PaymentReminders.check` set `Money.currency` and `Tr.lang`, which is a Compose `mutableStateOf`, from a background `Thread {}` (Reminders.kt:74-75, 173). This can happen while the app is in the foreground. Core tests have to reset the global in `@After` (CurrencyTest.kt:8).

**Why it matters.** core logic is no longer a pure function of `WalletData`. The tests have to reset the global (`CurrencyTest.kt:8 @After fun back() { Money.currency = Currency.EUR }`). A background reminder can write state while the UI is composing. Any future second process or screen preview inherits whatever value was set last.

**Evidence.** App.kt:215 `Money.currency = app.simplewallet.core.Currency.of(d.settings.currency)`; Reminders.kt:178 `Thread { try { PaymentReminders.check(ctx) } ... }`, and `check` runs Reminders.kt:75 `Tr.lang = d.settings.language` on that thread.

**Proposed solution.** in the short term, move the assignments into a `SideEffect`/`LaunchedEffect(d.settings.currency, d.settings.language)`, and give `Money.parse`/`Cash` an explicit `CurrencyInfo` parameter, defaulting to `Currency.of(d.settings.currency)` at the call site. In the medium term, provide the currency, language and date style through a `CompositionLocal` built from `Settings`, and keep core free of globals.

**Benefit.** core becomes deterministic, and a class of "wrong separator or wrong language after a background event" bugs is ruled out.

### ARCH-4

**Schema versioning is ad-hoc: VERSION is always 1, migrations are boolean flags inside Settings, and one migration runs on every load**

- **Priority:** MEDIUM · **Category:** Technical debt · **Status:** Confirmed (code reading) · **Confidence:** high · **Complexity:** M
- **Files:** core/src/main/kotlin/app/simplewallet/core/Json.kt:9, :79, :251-257, core/src/main/kotlin/app/simplewallet/core/Goals.kt:128-133, app/src/main/java/app/simplewallet/ui/EntrySheet.kt:364, :887, core/src/main/kotlin/app/simplewallet/core/Json.kt:9, :13, :93, :172-175, :186-230, :250-256
- **Also covers duplicate reports:** DEBT-3

**Problem.** - `WalletJson.VERSION = 1` is written but never read.
  - Schema state lives as flags inside the user-settings object: `.put("moneyIn", true).put("moneyIn2", true).put("cats3", true)`. The writer always emits `true`, so these flags can never be removed and each new migration adds another one.
  - The order of the migration chain is implicit (`when { !moneyIn -> migrate; !moneyIn2 -> simplify }.let { if cats3 ... }`).
  - `Goals.migrateMonthly` has no flag and runs on every load. It turns the legacy `savingsGoalCents` into an Every month goal. That field is still in `Settings`, still serialized (`.put("goal", ...)`), and still writable by the `Entry.Goal` branch of EntrySheet (lines 364, 887), which nothing opens any more. If anything ever opens it again, the value becomes a goal at the next restart, not right away.
  - Unknown JSON keys are dropped when the file is read and then rewritten, so data written by a newer build is lost if an older build reads it (for example when restoring a newer backup).

Merged from duplicate reports:
[DEBT-3, Code quality & tech debt] Json persistence: hand-written, positional constructors, migrations keyed on boolean flags, and VERSION never bumped: Json.kt maps 87 Settings fields, 18 Goal fields, 19 Account fields and so on by hand. A reflection round-trip test I added (flip every Boolean and enum in Settings, then write and read) **passes**, so today nothing is missed. The structure is still fragile:
  - `Goal(...)` is built with 18 **positional** arguments (line 173-174). A field added to the middle of the data class silently shifts every value after it, and any neighbouring arguments of the same type still compile.
  - `VERSION = 1` is written but never read or bumped. Data migrations are triggered instead by marker booleans stored inside *settings* (`moneyIn`, `moneyIn2`, `cats3`; `plusRemembers2` is a renamed key that resets the setting).
  - Default values are duplicated between `Settings()` and Json literal defaults in 32 places. Only `tourSeen` differs, on purpose.

**Why it matters.** each feature PR (53, 56, 58, 57) added another flag or another always-on migration. Without version numbers you can't tell which old files a migration still has to handle, and there are no golden-file tests of old formats.

**Evidence.** Json.kt:253-257, quoted above. `grep -rn "Entry.Goal\b" app/src` shows only EntrySheet.kt: no caller creates `Entry.Goal`.

**Proposed solution.** write `"schema": N`. Keep `val migrations: List<(JSONObject) -> JSONObject>`, indexed by version, that runs on the raw JSON before mapping. Map the existing flags once (no `moneyIn` → schema 1, `cats3` → schema 4, …). Delete `savingsGoalCents` and `Entry.Goal` after one migration. Add `core/src/test/resources/wallet-v1..vN.json` golden files with a test that loads each one. Optionally keep unknown top-level keys in a `extras: JSONObject` passthrough.

**Benefit.** future data changes become predictable and testable, and dead fields can be removed safely.

### ARCH-5

**Settings has grown to 87 fields that mix preferences, UI memory and caches, and every UI-memory write rewrites the whole wallet and cancels Undo**

- **Priority:** MEDIUM · **Category:** Architecture · **Status:** Confirmed (test + code reading) · **Confidence:** high · **Complexity:** M
- **Files:** core/src/main/kotlin/app/simplewallet/core/Model.kt:255-390, core/src/main/kotlin/app/simplewallet/core/Json.kt:60-80, :186-230, app/src/main/java/app/simplewallet/WalletViewModel.kt:377-382, :119, :195-197, app/src/main/java/app/simplewallet/ui/EntrySheet.kt:868, :894, core/src/main/kotlin/app/simplewallet/core/Model.kt:255-390; app/src/main/java/app/simplewallet/ui/LookPreview.kt; app/src/main/java/app/simplewallet/ui/SettingsScreen.kt
- **Also covers duplicate reports:** DEBT-5
- **Mockup:** [04-settings-diet.png](mockups/img/04-settings-diet.png)

**Problem.** `Settings` has 87 constructor fields (counted by reflection). They mix four different things:
  - real preferences (theme, limitMode, rounding, about 15 "look" styles);
  - UI memory (`lastKind`, `lastPicked`, `lastForeign`, `plusMoreOpen`, `tourSeen`, `calcFrom/To`, `lastSaveCents/To`);
  - fetched caches (`rates`, `ratesDate`, `ratesFetched`);
  - legacy fields (`savingsGoalCents`).
  
  Every write goes through `vm.remember`, which serializes and fsyncs the whole 600 KB wallet and also removes any pending Undo (`toast?.let { if (it.undo != null) toast = it.copy(undo = null) }`). The async rate and stock refreshes (`refreshRates`/`refreshStocks` → `remember { applyFetched / StockQuotes.apply }`) can finish a few seconds after the user adds an entry, and then the "Undo" button disappears from the toast. The JSON mapping is two hand-written lists that have to stay in sync; Json.kt:212 alone is about 600 characters.

Merged from duplicate reports:
[DEBT-5, Code quality & tech debt] Settings has grown to 87 fields, most of them "look" toggles, which spreads conditionals across the UI: `Settings` has 87 properties. Among them are 13 style enums (ComingStyle, RecurringTotalStyle, MoneySummaryStyle, MoneyListStyle, PaidStyle, FxStyle, InColor, OutColor, WarnColor ×2, HomeShows, Rounding ×2) and many on/off flags (colorAcctIcons, colorCatIcons, goalAmountsColored, recentAccount, plusFollowsShown, plusMoreOpen, calcTravel/calcHome/calcList…). Each choice doubles the rendering paths in the screens that use it, and none of these paths are tested (DEBT-1). The user asked for these, but they don't fit well with "simple".

**Why it matters.** this is the main source of complexity growth. Every request for a new "look" choice touches Model, Json write, Json read, Settings UI and LookPreview. The serializer is complete today: my reflection round-trip (`ArchSettingsRoundTrip`) sets each field to a non-default value and reads it back, and all 87 survive except values the reader deliberately validates (invalid currency codes, values outside a whitelist, `defaultAccountId` not among the accounts, `savingsGoalCents` migrated). Nothing guards that for the next field, though.

**Evidence.** `ROUNDTRIP fields=87 lost=13`. All 13 are validation, e.g. `safetyEvery: set=8 read=7` (whitelist 1/7/30) and `tripCurrency: set=x read=null` (unknown code). WalletViewModel.kt:380 removes the Undo; WalletViewModel.kt:197 calls `remember` from the stock refresh that `refreshDay()` starts on every `onResume`.

**Proposed solution.** 1. Group the fields into nested data classes: `Look`, `CurrencyPrefs`, `BackupPrefs`, `Reminders`, `Budget`. Each group gets its own small `toJson`/`fromJson`.
  2. Move pure UI memory (`lastKind`, `plusMoreOpen`, `calcFrom/To`, `tourSeen`) to `ViewMemory`/SharedPreferences. It doesn't belong in backups and doesn't need fsync.
  3. Make `remember` keep the Undo when the change is a cache update (rates or prices): apply the same change to the Undo snapshot, or keep Undo as an inverse op.
  4. Add the reflection round-trip test to the real test suite.

**Benefit.** fewer full-file writes, Undo stays reliable, and each new setting costs less.

### ARCH-6

**Navigation is about 30 independent nullable flags with no back stack, kept in a non-saveable `remember`**

- **Priority:** MEDIUM · **Category:** Architecture · **Status:** Likely (code reading) · **Confidence:** medium · **Complexity:** M
- **Files:** app/src/main/java/app/simplewallet/ui/App.kt:83-139, :234, :270-282

**Problem.** `class Ui` holds `tab`, `page`, `entry`, `entriesFilter`, `accountOpen`, `recurringOpen`, `recurringForm`, `itemForm`, `stockForm`, `cardForm`, `cardShow`, `payAdd`, `payEdit`, `budgetMonth`, `calDay`, `calPicked`, `calYear`, `showAllRecent`, `query`, and more. Each is an independent `mutableStateOf`, and several sheets can be "open" at the same time. Back handling only knows `page → null` and `tab → HOME` (App.kt:281-282); sheets have their own back handlers (11 `BackHandler`s in total). `Ui` is created with plain `remember { Ui(...) }`. `configChanges` stops rotation from recreating the activity, but process death in the background (for example while the user is in the banking app checking an amount) loses everything except the + draft, which `EntryDraft` saves separately.

**Why it matters.** impossible combinations ("account sheet + stock form + entries page") are representable, and every new screen adds another flag and another clearing rule (see `showEntries` resetting `accountOpen`). Coming back from the background can land on Home with a half-edited recurring form lost.

**Evidence.** App.kt:99 `fun showEntries(f: EntryFilter) { entriesFilter = f; page = Page.ENTRIES; accountOpen = null }`; App.kt:234 `val ui = remember { Ui(vm.views) ... }`.

**Proposed solution.** introduce `sealed interface Dest` (Page, Sheet(Account(id)), Form(...)) and keep a `SnapshotStateList<Dest>` back stack in a `rememberSaveable` (with a Saver from ids). One `BackHandler` pops it. Navigation-Compose is not needed; a 60-line back stack is enough for this app. Migrate one sheet at a time.

**Benefit.** Back behaves predictably, UI state survives process death, and invalid states can't be represented.

### PERF-3

**Cold start does all loading on the main thread and runs the day refresh twice, including network fetches and safety-copy serialization**

- **Priority:** MEDIUM · **Category:** Performance · **Status:** Confirmed (code reading + benchmark); start-up time on a device not measured · **Confidence:** medium · **Complexity:** S (1, 2) / M (3, 4)
- **Files:** app/src/main/java/app/simplewallet/WalletViewModel.kt:43, :75-78, :84-106, :251-262, :273-281, app/src/main/java/app/simplewallet/MainActivity.kt:23, :37, :108-111

**Problem.** - `var data by mutableStateOf(load())` reads and parses `wallet.json` synchronously while the ViewModel is being built, which `onCreate` triggers (MainActivity.kt:37 `vm.lock.onUnlock = ...`).
  - `init { refreshDay() }` then runs `processRecurring`, `Goals.automatic`, `makeSafetyCopy` (when a copy is due, `Backup.text(data, ...)` serializes the whole wallet on main, and `safetyCopies()` lists the directory on main) and starts the rate and stock refreshes.
  - `onResume` calls `vm.refreshDay()` again, so at every cold start everything runs twice. Both `refreshStocks()` calls see a stale cache and both go online, giving duplicate Yahoo and frankfurter requests.
  - No baseline profile ships (ARCH-9), so this first-run code is interpreted or JIT-compiled.

**Why it matters.** cold start is the most common interaction ("open, log coffee, close"). Parsing is about 117 ms for the first call and 30 ms warm on desktop for 6k entries. With the second refresh, a due safety copy (about 25–130 ms) and the first Home composition (Ledger 5–7 ms plus list sort 3 ms), several hundred ms of main-thread work before the first frame is plausible on a phone.

**Evidence.** `COLD readReport 117.2 ms`. WalletViewModel.kt:76 `init { refreshDay() ... }` + MainActivity.kt:110 `vm.refreshDay()`. WalletViewModel.kt:279 `val text = app.simplewallet.core.Backup.text(data, today, ...)` runs before `launch(io)`.

**Proposed solution.** 1. Remove `refreshDay()` from `init`; `onResume` covers it. Or debounce it with a "last refreshed at" timestamp, so calls within 1 s are skipped.
  2. Inside `makeSafetyCopy`, move `Backup.text` and `safetyCopies()` into the `launch(io)` block. The data snapshot is immutable.
  3. Load on `Dispatchers.IO` behind a light splash state (`data: WalletData?`), or at least keep the synchronous load but defer `refreshDay` until after the first frame (`LaunchedEffect(Unit)`).
  4. Add a baseline profile.

**Benefit.** noticeably faster cold start and half the network calls at start.

### PERF-4

**Home rebuilds the full sorted and filtered entry list (and other scans) on every recomposition, including each search keystroke**

- **Priority:** MEDIUM · **Category:** Performance · **Status:** Confirmed (benchmark of the same code); jank on a device is Potential · **Confidence:** medium · **Complexity:** S
- **Files:** app/src/main/java/app/simplewallet/ui/HomeScreen.kt:68-91, :101-103, :125-126, :174-176, core/src/main/kotlin/app/simplewallet/core/Ops.kt:608-619

**Problem.** `HomeScreen` reads `vm.data`, `ui.query`, `ui.showAllRecent` and `ui.recentCat`. On each recomposition it does all of the following:
  - `sortedTxs(l, ...)`: a filter that builds a `"t:${id}"` string per entry, then a full sort;
  - the search filter, which concatenates and lower-cases title + category + account per entry, with linear `l.category()`/`l.account()` lookups;
  - `d.txs.count { "t:${it.id}" in d.hidden }`: another string per entry;
  - the "used categories" grouping;
  - `Goals.held` per goal (a scan of all entries each);
  - `Ops.missingRates`;
  - `Ops.pendingWrapUp`, which builds a fresh `Ledger(d)` with `LocalDate.now()` and computes last month's stats while the wrap-up card is pending, bypassing the cached ledger.
  
  None of this is wrapped in `remember`/`derivedStateOf`; the codebase has 0 `derivedStateOf` uses. Typing one character in "Search, e.g. Amazon" recomposes the whole Home screen.

**Why it matters.** per keystroke, desktop costs about 2.5–4 ms (sort) + 1.4–5 ms (search) + 0–8 ms (wrap-up), with 6k entries. On a phone that is plausibly 15–60 ms per keystroke, which is visible lag while typing in search. It also runs on every toast or undo state change that reaches Home.

**Evidence.** `BENCH sortedTxs 2.65 ms`, `Home search filter 1.87–5.20 ms`, `Ops.pendingWrapUp 5.71–7.93 ms`. HomeScreen.kt:81 `val all = sortedTxs(l, ui.showHidden)` sits directly in the composable body.

**Proposed solution.** ```kotlin
  val all = remember(l, ui.showHidden) { sortedTxs(l, ui.showHidden) }
  val searchText = remember(l) { all.associate { it.id to (it.title + " " + ...).lowercase() } }
  val filtered = remember(all, q, rc) { ... }
  val wrap = remember(d, today) { Ops.pendingWrapUp(d, today) }
  val hiddenTx = remember(d) { ... }
  ```
  Better still, put `sortedDesc`, `hiddenTxCount` and `heldByGoal` as `by lazy` values on `Ledger`, which is already cached per data version. In `sortedTxs`, store hidden ids as a `Set<Long>` and avoid building strings per entry.

**Benefit.** smooth search typing; Home recomposition drops to roughly O(visible rows).

### PERF-6

**Background receivers parse the whole wallet.json on the main thread, up to three times per broadcast**

- **Priority:** MEDIUM · **Category:** Performance · **Status:** Confirmed (code reading) · **Confidence:** high · **Complexity:** S
- **Files:** app/src/main/java/app/simplewallet/Reminders.kt:169-196, :66-77, app/src/main/java/app/simplewallet/StockPrices.kt:83-92, :107-111

**Problem.** `ReminderReceiver.onReceive` starts with `org.json.JSONObject(f.readText())` on the main thread, before `goAsync()`, only to read `settings.language`. It does this for every action, including snooze and show. On `ACTION_CHECK` the worker thread then reads and parses the file again with the full `WalletJson.read`, including all migrations. On `BOOT_COMPLETED`/`MY_PACKAGE_REPLACED` the main thread parses the file three times: once for the language, once for `remindOn`, and once in `StockPrices.wantedFromFile`, which is a full `WalletJson.read` with migrations. The morning stock fetch parses it once more. These background paths also write `Tr.lang`/`Money.currency` (ARCH-3).

**Why it matters.** with 600 KB of JSON, a full read is about 30–120 ms on desktop and more on a phone, and here it runs on the main thread of a receiver during boot. That's still under the ANR limit, but it is wasted battery at boot and after every self-update (`MY_PACKAGE_REPLACED`). It also scales with history.

**Evidence.** Reminders.kt:173 `org.json.JSONObject(f.readText()).optJSONObject("settings")?.optString("language")`; Reminders.kt:190-194; StockPrices.kt:109.

**Proposed solution.** write a small `wallet.meta.json` (language, remindOn, liveRates, linked symbols, currency, hideAmounts) next to `wallet.json` on every save, which is cheap. Receivers read only that file, and only inside `goAsync` threads. Do the full parse only in `PaymentReminders.check`, which really needs the ledger. Alternatively, move all receiver work behind `goAsync()`.

**Benefit.** cheap boot, update and alarm handling.

### ARCH-7

**Translation map keyed by English text: complete today, but nothing checks it**

- **Priority:** LOW · **Category:** Technical debt · **Status:** Confirmed (command) · **Confidence:** high · **Complexity:** S
- **Files:** app/src/main/java/app/simplewallet/ui/Tr.kt:16-26, :80-1479, core/src/main/kotlin/app/simplewallet/core/Money.kt:192-197, core/src/test/kotlin/app/simplewallet/core/GermanTextTest.kt:9, :16, :20-23; README.md:15, app/src/main/java/app/simplewallet/ui/Tr.kt (e.g. :731 "Fewer options", :1045 "Own pot", :1049 "Pot", :1440 "Move to keeping")
- **Also covers duplicate reports:** DEBT-2, CQ-3

**Problem.** all German text is in one 106 KB `hashMapOf` with 1,407 pairs, keyed by the exact English sentence. Changing a comma in an English string silently drops its German translation, and the app falls back to English. I extracted every literal `tr("...")` with a script: 1,257 distinct keys are used, 0 are missing in DE, and 150 DE entries are no longer used by a literal `tr` call (they are `trAs` ids or dead). So it is correct today, but no build step or test keeps it that way, and the app module has no tests. Separately, `tr()` calls `Money.localNum` on every call, and for a main currency that doesn't use German number style (USD, CHF…) that builds a new `Regex(...)` on each call.

Merged from duplicate reports:
[DEBT-2, Code quality & tech debt] GermanTextTest can pass vacuously and misses non-literal and duplicate cases: The test the README describes lives in `core/src/test`, not in the app module. It reaches the app sources through the relative path `../app/...`, and `if (!ui.isDirectory) return` makes it **pass silently** if the working directory changes, for example when the module is moved or run from the root with a different Gradle config. Its regex only catches `tr("literal"` and `trAs("id", "literal"`. There are 19 `tr(` calls with non-literal first arguments, such as `tr(a.label)`, `tr(it)`, `tr(k)`/`tr(v)` (Help.kt:128 FAQ) and `tr(v.name.lowercase()...)`, and those aren't checked. It also doesn't catch duplicate keys (CQ-2) or dead keys (CQ-3).
[CQ-3, Code quality & tech debt] About 53 translation entries are dead because the English text is no longer used anywhere: 53 of the 1,395 DE keys don't appear as a string literal or substring in any app or core main source. Examples: "Move to keeping", "Pot", "Own pot", "In this pot: %1$s", "Fewer options", "More ▾", "Less ▴", "Charts", "Recurring & income", "+ Add income", "Follows an account". These are left over from earlier goal and recurring designs.

**Why it matters.** German is the primary language in practice. A missing key shows up as English, and only on screen.

**Evidence.** script output `1407 1257 0` / `unused 150`. Money.kt:196 `return Regex("(?<=\\d)[.,](?=\\d)").replace(text) {...}` runs per `tr()` call when the currency is not EUR-style.

**Proposed solution.** keep the approach. Moving to `strings.xml` would mean churning about 1,400 strings for two languages and gains little. Add a CI step: a small Kotlin or Python script, the same as the one used here, that fails when a `tr("…")` literal has no DE entry, and that lists unused entries. Make the regex in `localNum` a `private val`.

**Benefit.** translation gaps can't ship unnoticed.

### ARCH-9

**CI release publishing is non-atomic, and the build runs no lint and has no baseline profile**

- **Priority:** LOW · **Category:** Technical debt · **Status:** Confirmed (code reading) · **Confidence:** high · **Complexity:** S
- **Files:** .github/workflows/build.yml:3-6, :45-53, app/build.gradle.kts:66-85, build.gradle.kts:1-6

**Problem.** - The publish step runs `gh release delete latest --yes --cleanup-tag || true` and then `gh release create latest ...`. Between those two commands, or for good if `create` fails, there is no `latest` release, so the in-app Updater (which reads `releases/latest`) reports "Failed" or offers nothing.
  - The workflow runs twice for the same commit on `claude/**` branches that have a PR (push + pull_request).
  - It grants `contents: write` to every event.
  - Only `:core:test :app:assembleRelease` run. Android lint never runs, and it would catch things like composition side effects and missing permissions.
  - The toolchain is from about December 2024 (AGP 8.7.3, Kotlin 2.1.0, Compose BOM 2024.12.01, compile/targetSdk 35, biometric 1.1.0, which is older and is why `fragment-ktx` is forced). That's about two years behind as of Dec 2026.
  - There is no `androidx.profileinstaller`/baseline profile, which Compose apps rely on for cold-start and first-scroll speed.

**Why it matters.** if a release breaks, the updater shows a confusing error. Old toolchains get harder to bump the longer they wait.

**Evidence.** build.yml:48-53, quoted above. build.yml:4-6 `push: branches: ["main", "claude/**"]` plus `pull_request:`.

**Proposed solution.** - Publish with `gh release upload latest *.apk --clobber && gh release edit latest --title ... --target $SHA`, and create the release only if it is missing.
  - Add `:app:lintRelease` (with a baseline so it doesn't fail on old warnings).
  - Set `permissions: contents: read` and `contents: write` only on the publish job.
  - Add `androidx.profileinstaller` and a generated baseline profile. Plan one toolchain bump per quarter.

**Benefit.** reliable self-updates and cheaper upgrades.

### PERF-2

**Every save writes about 2× the file size, and wallet.json.bak is always only one change old**

- **Priority:** LOW · **Category:** Performance · **Status:** Confirmed (code reading) · **Confidence:** high · **Complexity:** S
- **Files:** app/src/main/java/app/simplewallet/WalletViewModel.kt:336-339, app/src/main/java/app/simplewallet/StockPrices.kt:66-75

**Problem.** each save does four things:
  1. writes `wallet.json.tmp` and fsyncs it;
  2. `file.copyTo(backup, overwrite = true)`, which reads and writes the full old file without an fsync;
  3. renames the tmp file over the original;
  4. on rename failure, falls back to a non-atomic `file.writeText(text)`.
  
  With 612 KB that is about 1.8 MB of I/O per change, multiplied by the up to 3 changes per tap (PERF-1). The `.bak` is only the previous change, so it protects against a truncated write but not against a logic bug, which the safety copies cover. `stock-quotes.json` is written by both the morning receiver thread and the in-app coroutine, through the same `stock-quotes.json.tmp` name and without a lock.

**Why it matters.** extra flash I/O and battery on every tap. It's small per tap, but the cost grows with history and runs in a loop with PERF-1. The shared tmp name can corrupt the stock cache; the reader then treats it as missing, so the damage is limited.

**Evidence.** WalletViewModel.kt:337-339 quoted above.

**Proposed solution.** rename the current file to `.bak` (`file.renameTo(backup)`), then `tmp.renameTo(file)`. Both are metadata-only and need no copy. Keep the fsync on tmp. If the fallback is still needed, write `tmp` again and retry instead of using `writeText`. For the stock cache, use a unique tmp name (`createTempFile` in `filesDir`) or a `synchronized` writer.

**Benefit.** half the I/O per save.

### PERF-5

**Several screens build their own `Ledger`, bypassing the shared cache**

- **Priority:** LOW · **Category:** Performance · **Status:** Confirmed (code reading) · **Confidence:** high · **Complexity:** S (ledger reuse) / M (splitting EntryContent)
- **Files:** app/src/main/java/app/simplewallet/ui/CalendarView.kt:56, app/src/main/java/app/simplewallet/ui/MoneyScreen.kt:522, app/src/main/java/app/simplewallet/ui/EntrySheet.kt:138, :166, :173, :356, core/src/main/kotlin/app/simplewallet/core/Ops.kt:613

**Problem.** - `MoneyCalendarView` does `MoneyCalendar(Ledger(vm.data, today))` on every recomposition. Each tap on a day or month rebuilds it and re-walks all entries: `items()` scans `l.data.txs`.
  - The + sheet's composable `EntryContent`, about 595 lines in one restart scope (EntrySheet.kt:271-865), calls `fxAllowed`/`convert`/`arrivedFx` on each keystroke, and each builds a new `Ledger(d)`. Those are cheap because they are lazy.
  - The Limit sheet in Keep mode builds `Ledger(d.copy(settings = ...keepCents = keep)).keepRoom()` per keystroke, which computes all balances and `stillDueThisMonth` again (about 5 ms desktop).

**Why it matters.** each one is small, but they add up during typing on the + sheet, the screen used most, and they defeat the cache added for exactly this reason (WalletViewModel.kt:51).

**Evidence.** CalendarView.kt:56 `val cal = MoneyCalendar(Ledger(vm.data, today))`; EntrySheet.kt:356 quoted above.

**Proposed solution.** use `vm.ledger` everywhere it has the same data and today. Add `remember(vm.ledger) { MoneyCalendar(vm.ledger) }`. For Keep mode, compute `spendable - stillDueThisMonth()` once from `vm.ledger` and subtract the typed `keep`, with no new Ledger. Split `EntryContent` into child composables (amount pad, category grid, account/currency row) so typing only recomposes the amount part.

**Benefit.** less work per keystroke on the + sheet, and calendar navigation is faster.

### PERF-7

**In Keep-at-least mode, each past month scans all entries per account**

- **Priority:** LOW · **Category:** Performance · **Status:** Confirmed (benchmark) · **Confidence:** high · **Complexity:** S
- **Files:** core/src/main/kotlin/app/simplewallet/core/Ledger.kt:211-225, :430-437, :248-252

**Problem.** `limitFor` calls `spendableOn(m.atEndOfMonth())` for past months in Keep mode. That calls `balanceOn(a.id, date)` per account, and each `balanceOn` filters all of `data.txs` and calls `nativeEffect`, which does a linear `account(id)` lookup per entry. `savedPart` is also called once per account, but it is cached. The cost is O(accounts × n) per month. `totalOn` has the same shape for foreign-currency wallets.

**Why it matters.** in Keep mode, monthStats for all 37 months takes about 41 ms on desktop against 9–13 ms in Spend mode. It is cached per Ledger, so the cost only shows when browsing months after each change. It's not urgent; listed so the next feature (for example a 12-month trend chart in Keep mode) doesn't multiply it.

**Evidence.** `BENCH n=6036 KEEP Ledger: monthStats all 37 months 41.75 ms` vs `SPEND ... 8.81–12.84 ms`.

**Proposed solution.** one lazy pass over `booked`, sorted by date, that records each account's end-of-month balance (`Map<YearMonth, Map<accountId, Cents>>`). `balanceOn(id, monthEnd)` then becomes a lookup. Also use `accounts.associateBy { it.id }` instead of `firstOrNull` in `account()`.

**Benefit.** Keep mode drops to Spend mode's cost, and multi-month features can scale.

### PERF-8

**`Recur.after` restarts from the first payment date on every call, so the loops that call it are quadratic in the age of the recurring item**

- **Priority:** LOW · **Category:** Performance · **Status:** Confirmed (code reading) · **Confidence:** high · **Complexity:** S
- **Files:** core/src/main/kotlin/app/simplewallet/core/Ledger.kt:512-517, :350-361, :255-272, core/src/main/kotlin/app/simplewallet/core/Calendar.kt:49-56

**Problem.** `Recur.after(r, d)` walks `n = 0, 1, 2, …` from `r.startDate` until it passes `d`. `comingIn`, `stillDueThisMonth` and `MoneyCalendar.items` call it in a loop (`next = Recur.after(r, next)`), so listing k future dates costs O(k × occurrences since start). For a weekly item started 3 years ago that is about 156 steps per call, which is small today. The Calendar's year view runs this for every recurring item on every recomposition (see PERF-5).

**Why it matters.** it's negligible now (calendar plus months is about 2 ms) but grows every year with no upper bound other than the 100,000 guard.

**Evidence.** Ledger.kt:513-516 `var n = 0L; var x = r.startDate; while (!x.isAfter(d) && n < 100_000) { n++; x = nth(r, n) }`.

**Proposed solution.** jump straight to the right `n` (for MONTH: `n = ChronoUnit.MONTHS.between(start, d) / every`, then adjust by ±1; similarly for weeks and years), or give the loops an `occurrences(r, from, to)` sequence that steps with `nth(n+1)`.

**Benefit.** removes a slowly growing cost, and the code becomes simpler.


## Product & features

### PROD-3

**Seven overlapping ways to "save" money; the core concept is hard to explain**

- **Priority:** HIGH · **Category:** Product improvements · **Status:** Suggestion (subjective) · **Confidence:** high · **Complexity:** L
- **Files:** core/src/main/kotlin/app/simplewallet/core/Model.kt:32-40 (SavingsMode), :76 (locked), :86-87 (cash pockets), :170-172 (recurring saveCents), :431-479 (Goal, 3 kinds), :271-276 (KEEP mode); app/src/main/java/app/simplewallet/ui/Sheets.kt:442-453, 513; core/src/main/kotlin/app/simplewallet/core/Ops.kt:608-631 (wrap-up Put aside); app/src/main/java/app/simplewallet/ui/EntrySheet.kt:709 (income split), Sheets.kt:432-455 and 512-516, CashPockets.kt:90-95 and 241-243, EntrySheet.kt:690-736, RecurringScreen.kt:384-391, HomeScreen.kt:255-286, GoalsUi.kt:146-160 and 207-213, BudgetScreen.kt:128, Tr.kt:153, Tr.kt:692, Tr.kt:1462
- **Also covers duplicate reports:** UX-3
- **Mockup:** [03-one-way-to-save.png](mockups/img/03-one-way-to-save.png)

**Problem.** Money can be "saved" by: (1) the saved part inside an everyday account (Put aside / Take out), (2) a Savings account (SavingsMode.WHOLE), (3) the "Counts for spending" lock on any account, (4) the cash "Saved" pocket, (5) a goal (buy / every month with "keeping" / savings account), (6) the income split "How much goes to savings?" on + and on recurring income, (7) the wrap-up "Put aside" leftover. "Keep at least X" is an 8th, budget-level variant, and Travel mode undoes 2+3. Several of these interact: an every-month goal "keeps" money into (1), and Travel mode makes savings spendable again (Ledger.kt:259,282). The Help FAQ needs separate answers for the saved part (Help.kt:107) and goals (Help.kt:109), and the goals answer is already stale (PROD-7).

Merged from duplicate reports:
[UX-3, UI/UX & consistency] Seven overlapping ways to "save", named with overlapping words ("saved", "savings", "put aside", "keep", "keeping", "locked", "put in"): Money can be "saved" in these ways:
  1. The account saved part ("Put aside" / "Take out" in the account sheet).
  2. "Partly savings | All savings" on bank accounts, plus a separate "Counts for spending" switch on the same sheet. The switch can contradict the choice: an "All savings" account can be switched back to "Counts for spending".
  3. Cash pockets ("Spending | Savings | Both", "Move between pockets").
  4. The income split "How much goes to savings?" on + and "To savings each time" on recurring income.
  5. The month wrap-up "Put aside".
  6. Goals of three kinds ("Something to buy": money *leaves* the total; "Savings account"; "Every month", whose "Keep" moves it into the saved part).
  7. Payday filling into goals.

  The words collide. "Keeping" on the Budget card means the keep-at-least limit (BudgetScreen.kt:128). In goals, "keeping" means the account's saved part ("Kept money goes … as savings", "went into keeping"). German uses "Zurücklegen" for both the account "Put aside" and the goal "Keep" (Tr.kt:692, the `goal.keep` entry), and "Behalten" for the budget's "Keeping".

**Why it matters.** The user asked for "simple smart". A new user cannot tell what "Saved", "Keeping", "Locked", "Savings", "in goals" and "Kept" each mean. Every new savings feature has had to be reconciled with the others in code (Goals.kt is 335 lines), and that is where bugs like PROD-1 come from.

**Evidence.** The terms visible in the UI include "Saved in this account" (Sheets.kt:442), "Counts for spending / Locked" (Sheets.kt:513), "Keeping" (BudgetScreen), "Kept this month" and "went into keeping" (GoalsUi), "Saved" pocket (CashPockets.kt:61), "To savings" (EntrySheet.kt:716), "Put aside" (wrap-up and account sheet), "+ X in goals" (HomeScreen.kt:105).

**Proposed solution.** Collapse to two ideas. (a) **Spendable vs. not**: every account is either spending or savings (drop the separate lock flag; a depot is automatically "not spendable"). (b) **Goals as earmarks**: a goal earmarks money inside any account (this replaces the saved part, the cash Saved pocket, the "keeping" mechanics and the wrap-up "Put aside"). The income split and payday filling become "fill goals on payday". Keep "Keep at least" only as a budget mode label.

**Benefit.** One mental model ("this money is for X"), fewer code paths, and simpler Help.

### PROD-4

**About 70 user choices in Settings, against the stated wish for "FEW settings"; several are settings about settings**

- **Priority:** HIGH · **Category:** Product improvements · **Status:** Suggestion (subjective) · **Confidence:** high · **Complexity:** M
- **Files:** app/src/main/java/app/simplewallet/ui/SettingsScreen.kt (22 ToggleRow, 20 Segmented, 5 QuickSwitch, 14 NavRow, 7 ColourChoice), app/src/main/java/app/simplewallet/ui/ViewsUi.kt:83-110, core/src/main/kotlin/app/simplewallet/core/Model.kt:255-400, SettingsScreen.kt:113-603, ViewsUi.kt:72-110, LookPreview.kt:41-85
- **Also covers duplicate reports:** UX-11
- **Mockup:** [04-settings-diet.png](mockups/img/04-settings-diet.png)

**Problem.** Settings has 11 fold sections. Currency alone has main, "next to main", "show amounts in", "+ compares with shown", "new entries start in" (4 options plus a fixed pick), favourites on +, "also for recurring", list style, exchange rates, "ask when rate older than", calculator, plus buttons on the Travel card and on Home. Looks: Home shows, Coming up style, Recurring total style, Money summary style, Money lists style, "Paid" button style, date style, show account in Recent, two rounding rows, coloured account icons, coloured category icons, in/out/over/minus/goal colours, accent plus a custom hue. Screens (ViewsUi.kt) adds Remember vs. Start fresh plus 7 defaults with per-view "Remember this" pins, including whether *Settings sections* start open (Views.SETTINGS). Backup has 4 + 4 sub-options. Privacy has 6.

Merged from duplicate reports:
[UX-11, UI/UX & consistency] Settings sprawl: about 86 controls, 37 of them about looks and remembered views: The count of controls on the Settings tab, from the code:

  | Place | Controls |
  |---|---|
  | top card | 4 |
  | quick card | 3 |
  | Live data | 1 |
  | Currency | 14 |
  | Colours | 8 |
  | Home and lists | 14 |
  | Screens | 15 (1 + 7 defaults + 7 "Remember this" pins) |
  | Adding entries | 4 |
  | Privacy | 7 |
  | Reminders | 3 |
  | Backup | 12 |
  | About | 1 |
  | **Total** | **≈ 86** |

  About 37 are appearance or view-memory (Colours, the look styles, Dates, the two roundings, calculator buttons, Screens).
  - Every look option is settable twice: an inline Segmented control *and* an (i) preview dialog that also changes the setting (SettingsScreen.kt:131-145 vs 402-436).
  - "Show hidden items" looks like a setting but is temporary screen state (`ui.showHidden`) that resets on restart (SettingsScreen.kt:454).
  - More per-feature settings live elsewhere: the account sheet (6), the Travel card (2), Categories › On + (2 × 47), cash (2).

**Why it matters.** Each choice was a reasonable request on its own, but together they make Settings the biggest screen (810 lines), double the test surface, and leave many states the user will never see. Preview dialogs (LookPreview.kt, 274 lines) exist only to explain the choices.

**Evidence.** `grep -c` counts above. The Settings data class has more than 80 fields (Model.kt:255-400).

**Proposed solution.** Pick one default per look choice and remove the others (keep Theme, Accent, Language, Hide amounts, Rounding). Move all currency options behind one "I use other currencies" switch, off for a EUR-only user. Remove Settings › Screens (always remember, Budget always returns to this month). Collapse backup to Back up / Restore / reminder, with safety copies always on. Target: under 20 visible choices.

**Benefit.** Matches the original brief, shrinks the code, and makes each remaining setting findable.

### PROD-5

**No way to log spending without opening the app (no widget, app shortcut or Quick Settings tile)**

- **Priority:** HIGH · **Category:** Missing features · **Status:** Likely (code reading, high confidence) · **Confidence:** high · **Complexity:** S (shortcut) / M (widget)
- **Files:** app/src/main/AndroidManifest.xml:39-48 (only the MAIN/LAUNCHER activity; no `<receiver>` for AppWidgetProvider, no TileService, no `android.app.shortcuts` meta-data), app/src/main/res/xml/ (only backup_rules, data_extraction_rules, file_paths)
- **Mockup:** [06-quick-add.png](mockups/img/06-quick-add.png)

**Problem.** The fastest path to logging is: open the app, unlock (with App lock), tap +. There is no launcher long-press shortcut "Add spending", no home-screen widget showing "Left this month" with a + button, and no QS tile.

**Why it matters.** Logging at the till is the daily habit the app depends on. Missed entries are why balances drift and why the user needs "Correct balance". Every competitor (and the Notes app the user came from) is one tap from the home screen.

**Evidence.** Manifest contents. `grep -rn "AppWidget\|TileService\|shortcut"` finds nothing.

**Proposed solution.** Step 1 (S): a static app shortcut `shortcuts.xml` "Add spending" that deep-links to `Entry.New(fromPlus=true)` (the existing draft and App lock gates still apply). Step 2 (M): a Glance widget with "Left this month" plus a + button (respect `hideAmounts` and App lock by showing •••).

**Benefit.** Fewer missed entries, and a budget glance without opening the app.

### PROD-1

**Goal "Put in" lowers the account balance, so app balances stop matching the bank (design risk of the chosen goal model)**

- **Priority:** MEDIUM · **Category:** Logic problems · **Status:** Confirmed behaviour, but it is the goal model you chose on 10 Dec (PR 57): flagged as a design risk to revisit, not a bug · **Confidence:** high · **Complexity:** M
- **Files:** core/src/main/kotlin/app/simplewallet/core/Ledger.kt:33, core/src/main/kotlin/app/simplewallet/core/Model.kt:24-29, app/src/main/java/app/simplewallet/ui/GoalsUi.kt:359, core/src/main/kotlin/app/simplewallet/core/Ops.kt:166-174, app/src/main/java/app/simplewallet/ui/MoneyScreen.kt:68-72

**Problem.** Since PR 57, Put in on a "Something to buy" or "Every month" goal books a GOAL entry with `effect = -amount` on the source account. The money disappears from the account balance, from Total, and from "Net worth today". In reality it is still in the Girokonto. The account sheet does not say that part of the real balance is in goals. "Set balance" (the user's natural way to match the bank) then books the goal money a second time.

**Why it matters.** The whole point of the app is "balance per account + total" that matches the Notes list and the bank. After the first Put in, the Giro shown in the app is lower than the banking app with no explanation. "Net worth today" also leaves out money the user owns. Fixing the balance by hand silently creates money.

**Evidence.** ProdGoalTest (in /tmp/prod-repo). Giro opening 1000,00 €, Put in 300 € to a buy goal → `balance k1=70000 total=70000 held=30000`. Then `Ops.setBalance(d,"k1",100_000)` → `after set balance: k1=100000 held=30000 total+goal=130000`. That is 1300 € of wealth from 1000 € of real money. UI text at GoalsUi.kt:359: "Leaves the account and is only in the goal. It doesn't count in your total."

**Proposed solution.** Model goal money as earmarked inside the account (like the saved part or a SAVE entry) instead of as an outflow. The balance stays equal to the bank balance, and only "spendable" drops. If keeping the outflow model, then (a) show "incl. X in goals" on each account card and in the account sheet, (b) make Set balance compare against balance + goal money held from that account, and (c) add goal money to "Net worth today".

**Benefit.** Restores trust in the one number the user checks against the bank, and removes a silent double-count.

### PROD-2

**Money › "+ Add planned or owed money" › "I'll get money" for a person books the payback as Income (Salary)**

- **Priority:** MEDIUM · **Category:** Logic problems · **Status:** Confirmed (test/command proves it) · **Confidence:** high · **Complexity:** S
- **Files:** app/src/main/java/app/simplewallet/ui/Sheets.kt:138-141, 234, core/src/main/kotlin/app/simplewallet/core/Ops.kt:102-105, 111-124

**Problem.** The Money-tab form invites "Who or what? e.g. Hans" but always creates `Owed(lent=false)`. When "Got it" is tapped, settleOwed books an IN entry. Its category is guessed from the name and falls back to `MoneyIn.SALARY`. Only the + sheet's "Lent" creates `lent=true`, which is booked as REPAY (not income). Two paths for "Hans owes me 50 €" give different accounting.

**Why it matters.** Paybacks from friends inflate "Income" in Budget › Money in and in the charts. Owed money that never left your account (you paid for Hans's dinner, he owes you) is a very common case, and the form placeholder points straight at it.

**Evidence.** ProdOwedTest: `Ops.addOwed(d,"Hans",5000,...)`, then `settleOwed` → `OWED kind=IN cat=income asIncome=true`.

**Proposed solution.** Split the form's "I'll get money" into two clear choices: "Someone owes me" (a person; payback = REPAY, not income) and "Money I expect" (refund or tax back; category picked). Or default a person-like name (Recognition.peopleOf already exists) to a non-income money-in category such as "Paid back".

**Benefit.** Correct income figures, and one consistent meaning for "owed".

### PROD-6

**Planned, expected, owed, lent, recurring and "dated later" are six entry concepts spread over three entry points**

- **Priority:** MEDIUM · **Category:** Inconsistencies · **Status:** Suggestion (subjective) · **Confidence:** high · **Complexity:** M
- **Files:** app/src/main/java/app/simplewallet/ui/EntrySheet.kt:933-941 (+ with a later date or "Later, no date" → Planned/Owed), app/src/main/java/app/simplewallet/ui/Sheets.kt:133-150 (Money › "+ Add planned or owed money", system keyboard, no currency), app/src/main/java/app/simplewallet/ui/EntrySheet.kt:324 (Lent on +), app/src/main/java/app/simplewallet/ui/EntrySheet.kt:688-697 (the "Make it recurring →" link), app/src/main/java/app/simplewallet/ui/Help.kt:105, EntrySheet.kt:916-923, Sheets.kt:135-158, RecurringScreen.kt:339 and 459, EntrySheet.kt:964-966
- **Also covers duplicate reports:** CONS-2
- **Mockup:** [01-coming-up-one-place.png](mockups/img/01-coming-up-one-place.png)

**Problem.** A future payment can be made on + (Spent + later date, which becomes Planned) or on Money (I'll pay). Expected money can be made on + (Received + later date, which becomes Owed lent=false with a refund category) or on Money (I'll get money, same model but no category picker). A debt can be made on + (Lent, REPAY) or on Money (Owed lent=false, which becomes Income, see PROD-2). The Money form uses a plain text amount field with the system keyboard and no currency; the + sheet has the custom keypad, a currency and recognition. Planned without a category is a BILL (not in the limit) but with one it is spending (Ops.kt:144-150), which the user cannot see.

Merged from duplicate reports:
[CONS-2, UI/UX & consistency] Four different ways (and two data types) to enter a future one-off payment: A one-off future expense can be made:
  - (a) on + with "Later, no date" or a later day, which makes a Planned item;
  - (b) on Money with "+ Add planned or owed money › I'll pay", which makes a Planned item;
  - (c) in the recurring form with Segmented "Recurring | One time", which makes a Planned item;
  - (d) by editing an entry to a future date, which makes a *scheduled transaction*, a different object with different visibility (see UX-2).

  Each path looks different:
  - (a) uses the custom keypad, a guessed category row and a "Change" summary line.
  - (b) and (c) use the system number keyboard, category pills and "No date | Pick a date" pills.
  - (c) asks for "When" with a single date pill.

  Similarly "money I'll get" can be made from + Lent (it books the lending) or from "I'll get money" (expectation only), with no explanation of the difference.

**Why it matters.** The same real-world event gives different data depending on which button the user found first. Help needs a dedicated FAQ ("What's the difference between planned and recurring?").

**Evidence.** As cited.

**Proposed solution.** Make + the only way to create anything. Spent/Received with a date in the future = "Coming up". Received from a person = "owes me". The Money-tab dashed button opens + preset to a later date instead of a separate form. Show "counts in your budget: yes/no" on planned items.

**Benefit.** One mental model ("everything goes through +, the date decides if it's done or coming"), less code (ItemFormSheet), and consistent accounting.

### PROD-7

**The Help answer for monthly saving describes a switch that no longer exists**

- **Priority:** MEDIUM · **Category:** Inconsistencies · **Status:** Confirmed (test/command proves it) · **Confidence:** high · **Complexity:** S
- **Files:** app/src/main/java/app/simplewallet/ui/Help.kt:109, app/src/main/java/app/simplewallet/ui/GoalsUi.kt:239, 310, Help.kt:96, Help.kt:109, Tr.kt:830, Tr.kt:1283
- **Also covers duplicate reports:** UX-5

**Problem.** The FAQ "How do I save a fixed amount each month in one account?" says: "Turn on “Protect it in my budget”: once the account has grown by the target this month, that amount is set aside there". PR 57 removed that switch (GoalsUi now always saves `protect = false`, line 310) and replaced it with Put in / Keep / "Keep it when it's full". Goals.protectReached is a no-op (Goals.kt:115).

Merged from duplicate reports:
[UX-5, UI/UX & consistency] The Help answers describe controls that no longer exist: - "How do I add money I received?" says "For a refund, switch to “Refund” and pick the category". The + sheet has no Refund switch any more: money back is chosen by picking a spending category among the Received chips (MoneyInUi.kt:36-43).
  - "How do I save a fixed amount each month…" says "Turn on “Protect it in my budget”". The goal sheet has no such switch now: it has "Keep it when it's full" (GoalsUi.kt:258-267), and saving always sends `protect = false` (GoalsUi.kt:313).

**Why it matters.** Help is the only manual. It sends the user to a switch that is gone, for the newest and most complex feature.

**Evidence.** `grep -rn "Protect it in my budget"` matches only Help.kt:109 (and Tr.kt), not any UI. GoalsUi.kt:239: "Put money in. Reached, it goes into keeping. Starts again each month."

**Proposed solution.** Rewrite the FAQ around Put in / Keep / payday filling. Add one FAQ for "Something to buy" goals that explains that their money leaves the account total (or fix PROD-1 so it doesn't need explaining). Add a test that each FAQ's quoted “…” UI label exists in the tr() keys.

**Benefit.** Help stays correct. The test prevents the same drift next time.

### PROD-8

**"Correct balance" books untracked spending as a neutral adjustment, but "Count my cash" books it as spending**

- **Priority:** MEDIUM · **Category:** Inconsistencies · **Status:** Likely (code reading, high confidence) · **Confidence:** high · **Complexity:** S
- **Files:** core/src/main/kotlin/app/simplewallet/core/Ops.kt:166-174, core/src/main/kotlin/app/simplewallet/core/Cash.kt:57-65, core/src/main/kotlin/app/simplewallet/core/Model.kt:21

**Problem.** For a bank account, Set balance books `TxKind.ADJ` "Balance corrected", which never counts against the monthly limit. For cash, counting books `TxKind.OUT` "Cash spent" in Other, which does count. The user gets no choice in either case.

**Why it matters.** The commonest reason a bank balance is lower than the app is spending the user forgot to log. With ADJ, that spending vanishes from Budget, so the month looks better than it was, and the Notes-list habit "balance is truth" quietly undermines the limit. The opposite choice was made for cash, so the two behave differently for the same situation.

**Evidence.** Ops.kt:173 `addTx(d, nativeTx(d, TxKind.ADJ, diff, "Balance corrected", ...))` vs Cash.kt:65 `if (diff < 0) TxKind.OUT else TxKind.IN ... "Cash spent"`.

**Proposed solution.** On Correct balance, when the new balance is lower, ask once: "Count the difference as spending (Other)?" with Yes / "No, just correct". Use the same question for the cash count.

**Benefit.** The budget stays honest even when logging is imperfect, and bank and cash work the same way.

### PROD-9

**Recurring income and bills are booked blindly on their date at the fixed amount; there is no confirm step for variable or late payments**

- **Priority:** MEDIUM · **Category:** Product improvements · **Status:** Likely (code reading, high confidence) · **Confidence:** high · **Complexity:** M
- **Files:** core/src/main/kotlin/app/simplewallet/core/Ops.kt:195-225, core/src/main/kotlin/app/simplewallet/core/Model.kt:157-182, app/src/main/java/app/simplewallet/Reminders.kt:120
- **Mockup:** [08-confirm-recurring.png](mockups/img/08-confirm-recurring.png)

**Problem.** processRecurring books every due Recurring as IN or BILL at `amountCents` on `nextDate` as soon as the app opens. There is no "variable amount" flag and no "awaiting confirmation" state. A salary that lands on Monday because the 1st was a Sunday, a final pay with a bonus, or an electricity Abschlag that changed is all wrong until the user finds the auto entry and edits it.

**Why it matters.** Payday is the most important monthly moment. A wrong salary figure ripples into "Left this month" (KEEP mode), Money in, and goals with payday filling (Goal.payIncome is keyed on income entries).

**Evidence.** Ops.kt:200-218, a `while (!next.isAfter(today))` loop that books unconditionally.

**Proposed solution.** Add a per-recurring "Confirm each time" option (default on for income). When due, it shows in Coming up as "Salary expected today · 1.800 € [Got it] [Different amount]", reusing the Owed/Planned "Got it" UI, and books only on confirm. Fixed subscriptions keep auto-booking.

**Benefit.** Accurate payday, a natural daily touchpoint, and payday goal filling runs on real money.

### PROD-10

**No alert when the monthly limit or a category limit is crossed; reminders cover only payments**

- **Priority:** MEDIUM · **Category:** Missing features · **Status:** Likely (code reading, high confidence) · **Confidence:** high · **Complexity:** S
- **Files:** app/src/main/java/app/simplewallet/Reminders.kt:93-123, core/src/main/kotlin/app/simplewallet/core/Model.kt:385-388
- **Mockup:** [07-limit-alerts.png](mockups/img/07-limit-alerts.png)

**Problem.** Notifications exist only for planned and recurring payments and for expected income. Nothing warns at 80% or 100% of the limit or of a category limit, and nothing nudges "you haven't logged anything for 3 days".

**Why it matters.** "Spending limit vs savings" was a core wish. The limit only helps if the user sees it before overspending, and they won't open Budget every day. A logging nudge directly protects data quality.

**Evidence.** Reminder strings in Reminders.kt are all payment or income texts ("Tomorrow: %1$s", "Coming in today", "Not marked paid yet").

**Proposed solution.** After a save on +, show an inline toast when crossing 80% or 100% (no notification needed; cheap). Optionally add one daily evening notification "Nothing logged today?", off by default, in the existing Reminders section.

**Benefit.** The budget actually influences behaviour.

### PROD-12

**The Money tab has become a catch-all: eight stacked sections**

- **Priority:** MEDIUM · **Category:** UI/UX · **Status:** Suggestion (subjective) · **Confidence:** medium · **Complexity:** M
- **Files:** app/src/main/java/app/simplewallet/ui/MoneyScreen.kt:60-281, MoneyScreen.kt:53-281, BudgetMoney.kt:74-115, Tr.kt:435 and 643
- **Also covers duplicate reports:** UX-16
- **Mockup:** [02-money-tab-structure.png](mockups/img/02-money-tab-structure.png)

**Problem.** Money stacks Net worth (+ Savings/Stocks tiles, + "After planned & owed"), the Travel card, Accounts, Pay & cards, Goals, Money in (recurring income), Recurring (link card), Planned one-time payments, and Money coming to you, then a dashed add button. Recurring income shows both as its own "Money in" card here and inside the Recurring page. Coming up items show on Home, Money and Budget › Calendar.

Merged from duplicate reports:
[UX-16, UI/UX & consistency] The Money tab is long and repeats names that mean different things elsewhere: - The Money tab has up to 11 stacked blocks (net worth, travel, accounts, pay & cards, goals, done goals, money in, recurring, planned, owed, add).
  - "Money in" names three different things:
    - Money › Money in: recurring income definitions.
    - Budget › Money in: received this month.
    - Categories › Money in: categories.
  - Paychecks are listed under Money › Money in *and* inside the Recurring card, whose subtitle says "Subscriptions, rent, paychecks".
  - "Money coming to you" is "Schuldet dir" ("owes you") in German, but the section also holds expected tax refunds that nobody "owes".

**Why it matters.** The Notes list was one scrollable page with a clear order. Here "where is X?" has three possible answers, and the key information (accounts) sits below a large summary card.

**Evidence.** Section order from MoneyScreen.kt:60-281.

**Proposed solution.** Money = Accounts (with goals shown as earmarks inside them) + Coming up (planned + expected + owed, one list sorted by date). Move Recurring (in and out) to a single entry row. Move Pay & cards to a long-press on Cash or drop it (PROD-14). Move Travel to a chip that appears only when on.

**Benefit.** Shorter scroll, one place per concept.

### PROD-11

**No CSV/spreadsheet export; the only export is the app's own JSON backup**

- **Priority:** LOW · **Category:** Missing features · **Status:** Likely (code reading, high confidence) · **Confidence:** high · **Complexity:** S
- **Files:** app/src/main/java/app/simplewallet/ui/SettingsScreen.kt:523-557, core/src/main/kotlin/app/simplewallet/core/Backup.kt

**Problem.** Backup / Send a backup write the JSON wallet. There is no "Export entries as CSV" for a month or a year.

**Why it matters.** Within weeks a German user hits a case like the Steuererklärung (donations, work costs), a shared-flat settle-up, or just wanting a spreadsheet. The Notes list was copy-pasteable; the app's data is now locked in.

**Evidence.** `grep -rni csv` over app and core finds nothing.

**Proposed solution.** Settings › Backup › "Export as CSV (Excel)": date; type; account; category; what for; amount (German decimal comma, `;` separator, UTF-8 BOM). Use the year picker from the calendar Year view.

**Benefit.** Data portability and tax use, at small cost.

### PROD-13

**Dead or legacy settings and UI paths are still in the model and the code**

- **Priority:** LOW · **Category:** Technical debt · **Status:** Likely (code reading, high confidence) · **Confidence:** high · **Complexity:** S
- **Files:** core/src/main/kotlin/app/simplewallet/core/Model.kt:279 (savingsGoalCents), :298 (recurringInBudget), :352-353 (fxLent, fxMove); app/src/main/java/app/simplewallet/ui/App.kt:74 (`object Goal : Entry()`); app/src/main/java/app/simplewallet/ui/EntrySheet.kt:245, 313, 364, 813, 829, 887; app/src/main/java/app/simplewallet/ui/SettingsScreen.kt:53-58 (icon map names "Monthly savings goal", "Recurring payments in the Budget tab", "Include history in backups"), app/src/main/java/app/simplewallet/ui/App.kt:74 (+ EntrySheet.kt:245, :313, :364, :813, :829, :887); app/src/main/java/app/simplewallet/ui/Rows.kt:122; core/src/main/kotlin/app/simplewallet/core/Goals.kt:117, :119; core/src/main/kotlin/app/simplewallet/core/Model.kt:416-418; core/src/main/kotlin/app/simplewallet/core/Ledger.kt:243; core/src/main/kotlin/app/simplewallet/core/MoneyIn.kt:44; app/src/main/java/app/simplewallet/ui/Components.kt:409, :417
- **Also covers duplicate reports:** CQ-8

**Problem.** `Entry.Goal` (the old monthly savings goal sheet) is never opened (`grep "= Entry.Goal"` finds nothing) but still has branches in 6 places. `recurringInBudget`, `fxLent` and `fxMove` are saved and loaded in Json but read by no UI. The Settings search/icon map still lists rows that no longer exist.

Merged from duplicate reports:
[CQ-8, Code quality & tech debt] Dead code is left behind by redesigns (Entry.Goal flow, TxRow, Goal.protect, protectReached, …): Nothing ever creates `Entry.Goal` (no `ui.entry = Entry.Goal` anywhere), yet EntrySheet still has 6 branches for it, including "Savings goal set to %1$s", which writes `savingsGoalCents`, a setting that `Goals.migrateMonthly` now zeroes on every load. Other dead code:
  - `TxRow` (Rows.kt:122, about 60 lines): only `TxRowCompact` is used.
  - `Goals.protectReached`: a no-op "kept for older data" with no callers.
  - `Goals.add(..., protect: Boolean)`: the parameter is ignored.
  - `Goal.protect` and `Goal.protectedMonth`: only read and written by Json and never acted on.
  - `Ledger.isHidden`, `MoneyIn.otherCats`, `Dot`, `Centered`: no callers.
  - Stale or dangling KDoc, such as two stacked doc comments at Model.kt:283-284 and Model.kt:365-366, Tr.kt:28 ("Locale for month and day names" above `dayOrd`), and EntrySheet.kt:63 and SettingsScreen.kt:680.

**Why it matters.** This is weight with no user value. It invites bugs when someone "fixes" a path no one can reach, and Settings search may surface ghosts.

**Evidence.** As cited. `grep -rn "recurringInBudget\|fxLent\|fxMove"` finds only Model.kt and Json.kt.

**Proposed solution.** Delete Entry.Goal and its branches. Keep `savingsGoalCents` only for the migration read in Json, and drop the field after one release. Remove the dead flags and the stale icon-map entries.

**Benefit.** Less code, and fewer false leads for future reviewers.

### PROD-14

**Pay & cards, the currency calculator buttons, live Yahoo stock prices and the self-updater are outside the core job**

- **Priority:** LOW · **Category:** Product improvements · **Status:** Suggestion (subjective) · **Confidence:** medium · **Complexity:** S
- **Files:** app/src/main/java/app/simplewallet/ui/PayApps.kt (340 lines), app/src/main/java/app/simplewallet/ui/PayCards.kt (342), core/src/main/kotlin/app/simplewallet/core/Cards.kt, app/src/main/java/app/simplewallet/ui/Calculator.kt, app/src/main/java/app/simplewallet/StockPrices.kt, app/src/main/AndroidManifest.xml:9-27 (package queries incl. all LAUNCHER apps)

**Problem.** Launching Google Wallet or PayPal and showing loyalty barcodes is a different product (Stocard/Google Wallet already do it). It needs a `<queries>` for every launcher app. The calculator gets two extra placement toggles. Stock prices come from an unofficial Yahoo endpoint that can break at any time. All of this is off by default, but each adds code, settings and permissions.

**Why it matters.** Roughly 1,000 lines and several settings for features that don't touch "how much money do I have / can I spend".

**Evidence.** File sizes from `wc -l`. Settings rows at SettingsScreen.kt:322-324,409.

**Proposed solution.** Keep stocks (they were in the Notes list) but treat a quote failure as "price from <date>" and never block. Consider removing Pay & cards and the calculator placement toggles (keep the calculator inside the Travel card only).

**Benefit.** A smaller surface and a smaller permission footprint.

### PROD-15

**Learned words remember only the category, not the account; cash habits need 3 extra taps each time**

- **Priority:** LOW · **Category:** Product improvements · **Status:** Suggestion (subjective) · **Confidence:** medium · **Complexity:** S
- **Files:** core/src/main/kotlin/app/simplewallet/core/Ops.kt:81-92, core/src/main/kotlin/app/simplewallet/core/Model.kt:413, app/src/main/java/app/simplewallet/ui/EntrySheet.kt:663-672, 756-760

**Problem.** `learned: Map<String,String>` maps text → category only. Bäcker, Kiosk and Flohmarkt are paid in cash every time, but the + sheet always starts on the default account. Changing it takes "Change" → pick Cash → Done.

**Why it matters.** It slows down the highest-frequency action. The app already has the recognition machinery to make this smart.

**Evidence.** Ops.learn signature `learn(d, text, categoryId)`.

**Proposed solution.** When an entry is saved with a non-default account and a name, remember name → account too (or the last account used for that category) and preselect it with the same "Remembered from last time" hint.

**Benefit.** Fits "simple smart" directly: logging a cash coffee becomes 4 taps again.

### PROD-16

**"Hidden items" is a third visibility concept next to Hide amounts and Show money owed**

- **Priority:** LOW · **Category:** Product improvements · **Status:** Suggestion (subjective) · **Confidence:** medium · **Complexity:** S
- **Files:** core/src/main/kotlin/app/simplewallet/core/Model.kt:408-409, app/src/main/java/app/simplewallet/ui/SettingsScreen.kt:172, 406, 454, app/src/main/java/app/simplewallet/ui/HomeScreen.kt:89, 237-240, app/src/main/java/app/simplewallet/ui/MoneyScreen.kt:207, 226-233, 243, 268

**Problem.** Entries, planned items and owed items can each be hidden from lists while still counting. Separately, "Show money owed to you" hides the whole owed section, and "Hide amounts" masks numbers. Each comes with its own "N hidden · Show" footer, an "All hidden." empty state and a Settings toggle.

**Why it matters.** It is a niche privacy need served three ways, adding UI states to every list.

**Evidence.** As cited.

**Proposed solution.** Keep Hide amounts (the eye) and the App lock. Drop per-item hiding and the showOwed toggle, or fold per-item hiding into "Delete" for items the user no longer wants to see.

**Benefit.** Fewer states in every list.

### PROD-17

**The month wrap-up offers "Put aside" only to the default account's saved part, not to goals or savings accounts, and nothing in Keep mode**

- **Priority:** LOW · **Category:** Logic problems · **Status:** Likely (code reading, high confidence) · **Confidence:** high · **Complexity:** S
- **Files:** core/src/main/kotlin/app/simplewallet/core/Ops.kt:608-631, app/src/main/java/app/simplewallet/ui/HomeScreen.kt:283-313

**Problem.** `canPutAside` is non-zero only when `limitMode == SPEND`, the default account is PART, main-currency and not a depot. It always targets the saved part of that one account. With goals now the main savings tool (PR 57), the month-end moment, when the user is most motivated to save, can't feed a goal or the Savings account.

**Why it matters.** Month end is the second core flow. In Keep mode the card just says "Got it", and the leftover is not even meaningful.

**Evidence.** Ops.kt:616-618.

**Proposed solution.** Offer "Put <leftover> into: [goal chips] [Savings account]", using Goals.putIn or a MOVE. In Keep mode, show "You stayed X above your keep line" instead of a spend/limit sentence.

**Benefit.** Connects the monthly reset to the savings target, which was the user's original "spending limit vs savings" wish.

### PROD-18

**Five flags per category, plus a "money-in vs. spending" split, for what the user described as "categories with icons"**

- **Priority:** LOW · **Category:** Product improvements · **Status:** Suggestion (subjective) · **Confidence:** medium · **Complexity:** M

---
- **Files:** core/src/main/kotlin/app/simplewallet/core/Model.kt:123-140, app/src/main/java/app/simplewallet/ui/CategoriesScreen.kt

**Problem.** Each Category has `isIncome`, `asIncome`, `spendOnly`, `onSpent`, `onReceived` and `limitCents`. Defaults start most categories switched off (`onSpent=false`) to keep the picker short, so a user who needs "Drugstore" must first find Settings › Categories and switch it on.

**Why it matters.** Wanted: categories with icons, moderate customisation. The switch matrix (PR 58) is a power-user tool, and the defaults hide categories a German household uses weekly (Drogerie, Friseur, Sport).

**Evidence.** Model.kt:479-505: `Category("drug", "Drugstore", ..., onSpent = false, onReceived = false)`.

**Proposed solution.** Show all spending categories on Spent, ordered by use (the picker already has a "faded/off" grid; use it for rarely used ones instead of hiding them). Reduce the flags to "kind: spending | money in (income) | money in (other)", and allow money back for any spending category automatically.

**Benefit.** The picker gets simpler, and there is no hunting in Settings for an everyday category.


## UI/UX & consistency

### UX-2

**"See all" and "N more on the Money tab" under Coming up lead to a page that does not have those items**

- **Priority:** HIGH · **Category:** UI/UX · **Status:** Likely · **Confidence:** high · **Complexity:** M
- **Files:** HomeScreen.kt:394-501 (esp. 409, 440, 501), MoneyScreen.kt:156-281, core/src/main/kotlin/app/simplewallet/core/Ledger.kt:16, EntriesScreen.kt:57
- **Mockup:** [01-coming-up-one-place.png](mockups/img/01-coming-up-one-place.png)

**Problem.** Coming up merges four sources: entries dated in the future (`l.scheduled`), recurring payments and income, planned payments, and money owed. It shows the first 6. "See all" and "N more on the Money tab" switch to the Money tab, but:
  - The Money tab has no "Coming up" list.
  - Recurring payments are only behind the Recurring card (another page).
  - Future-dated entries (`l.scheduled`) are not shown anywhere on Money. They are not in Recent either (`booked` only), nor on the Entries page (`!it.date.isAfter(vm.today)`). Only Home's top 6 and the Calendar show them.

**Why it matters.** The 7th upcoming item has no list at all, and the link text promises one that doesn't exist. An entry moved to a future date while editing (EntrySheet.kt:964 `laterEdit`) can effectively disappear.

**Evidence.** `TextButtonSmall(tr("See all")) { ui.go(Tab.MONEY) }` (HomeScreen.kt:440); `l.scheduled` is used only at HomeScreen.kt:409 (grep over ui/).

**Proposed solution.** Give "See all" a real "Coming up" page (the same rows, grouped by week) or open Budget › Calendar › Month. Show `scheduled` entries in it and in the Entries page.

**Benefit.** Every upcoming item can be found. The link tells the truth.

### CONS-1

**The recurring form tells you to set a bank account to "Both", but bank accounts don't have that option**

- **Priority:** MEDIUM · **Category:** Inconsistencies · **Status:** Likely · **Confidence:** high · **Complexity:** S
- **Files:** RecurringScreen.kt:378-383, Sheets.kt:433, CashPockets.kt:91

**Problem.** When income can't be split, the money-in form says "Nothing can be saved from Girokonto. Pick “Into: Tagesgeld”, or set Girokonto to “Both” under Money." The bank account sheet only offers "Partly savings | All savings". "Both" exists only on *cash* accounts.

**Why it matters.** The instruction can't be followed. The user hunts for a missing option.

**Evidence.** `tr("Nothing can be saved from %1\$s. Pick “Into: %2\$s”, or set %1\$s to “Both” under Money.", …)` (RecurringScreen.kt:380) and (381); Sheets.kt:433 labels; CashPockets.kt:91 is the only "Both".

**Proposed solution.** Use the bank label ("“Partly savings”"), or pick the label from the account kind. Better: unify the labels (see UX-3).

**Benefit.** Instructions that work.

### CONS-3

**Adding and editing the same entry give two different layouts**

- **Priority:** MEDIUM · **Category:** Inconsistencies · **Status:** Likely · **Confidence:** high · **Complexity:** S
- **Files:** EntrySheet.kt:415, EntrySheet.kt:651-681, EntrySheet.kt:690-760, EntrySheet.kt:781-786

**Problem.** A *new* spend or income uses the "light" layout:
  - the keypad is always open;
  - account and date are folded into one "From Girokonto · today · Change" row;
  - the savings split and the recurring link sit under "More options…".

  *Editing* the very same entry (`light` is only `e is Entry.New`) shows a different layout:
  - inline "When" pills and "From" pill rows with 72 dp labels;
  - a grey "Hide number pad to see all options" handle;
  - no "Change" row.

  Move and Lent always use the long layout.

**Why it matters.** Users learn one screen for adding and meet another for fixing a typo. It also doubles the layout paths to test on small phones.

**Evidence.** `val light = e is Entry.New && (f.kind == TxKind.OUT || f.kind == TxKind.IN)` (EntrySheet.kt:415 and again 781); `if (isNewOrEdit && !folded) { … DateRow(…) }` (EntrySheet.kt:670-674).

**Proposed solution.** Use the light layout for editing spending and income too (keep Hide / Delete at the bottom). Optionally use it for Move as well, with "From → To · today · Change".

**Benefit.** One add/edit screen.

### CONS-4

**Seven different sheet and dialog implementations**

- **Priority:** MEDIUM · **Category:** Inconsistencies · **Status:** Likely · **Confidence:** high · **Complexity:** M
- **Files:** Components.kt:355-385, Components.kt:535-562, EntrySheet.kt:992-1010, GoalsUi.kt:179-189, LearnedWords.kt:94, LockScreen.kt:155-191, App.kt:309-319 (and about 10 AlertDialogs)

**Problem.** The implementations are:
  - **`Sheet`:** a custom overlay with a slide animation and BackHandler, radius 28, 18 dp padding, handle.
  - **`BottomChoices`:** a Dialog, radius 28, 18 dp padding, handle, no slide.
  - **`BottomPanel`:** a Dialog, radius 28, **14 dp** padding, handle.
  - **`BottomForm` (goals):** a Dialog, **radius 24**, **no handle**, the only one with max width 560 dp. Its doc comment even says "like every other form in the app".
  - **LearnedWords:** a centred radius-24 card dialog.
  - **Material `AlertDialog`:** confirms, currency list, look previews, pause, fee, no-rate, safety copies, delete-all.
  - **Full-screen PIN dialogs.**

  Animation, scrim, side padding, corner radius and the handle differ between them.

**Why it matters.** The goal sheets (new in PR 57) visibly don't match the + sheet and account sheet. Fixes like the tablet width cap only reached one of them.

**Evidence.** GoalsUi.kt:176-178 doc "A form that comes up from the bottom like every other form in the app" next to `RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)` and no handle (GoalsUi.kt:184-186).

**Proposed solution.** One `BottomSheetScaffold`-like component (`Sheet`) with `modal` and `stacked` variants, a 560 dp max width and a handle. Route BottomPanel, BottomChoices and BottomForm through it.

**Benefit.** Consistent look and behaviour, and one place for tablet and IME fixes.

### CONS-5

**Inconsistent buttons, delete actions and "add" affordances**

- **Priority:** MEDIUM · **Category:** Inconsistencies · **Status:** Likely · **Confidence:** high · **Complexity:** M
- **Files:** Components.kt:114-283, GoalsUi.kt:99 and 169-175, RecurringScreen.kt:517-522 and 223-234, MoneyScreen.kt:302-304 and 275-280 and 165-169 and 108-111, PayCards.kt:118-125, Sheets.kt:182-189 and 472-475, SettingsScreen.kt:780-789, HomeScreen.kt:266-273, CategoriesScreen.kt:160-170, App.kt:314

**Problem.** - **Button styles:** at least nine. BigButton, SoftButton, TextButtonSmall, SmallButton (goals, 32 dp, radius 10), RecButton (a SoftButton that wraps), DialogChoice, the UpdLine outlined button, ItemRow's 40 dp accSoft "Paid" capsule, and the wrap-up "Put aside" hand-built column. Pills are also used as actions ("Pick a date", "+ Add").
  - **Delete:**
    - Half-width orange in Edit entry and recurring "End".
    - Full-width orange in the planned form, goal sheet, stock and category.
    - In Done goals, "Delete" is a plain grey SmallButton without the warning colour, which breaks the rule stated in App.kt:314 ("orange only for deleting or removing").
  - **Add affordances:** six styles.
    - Dashed muted box: "+ Add planned or owed money", "+ Add a payment or money in".
    - `SlimAdd` dashed with *accent* text: Pay & cards.
    - Centred accent text inside a card: "+ Add more money in", "+ Add a stock".
    - Left accent row: "+ Cash in another currency".
    - Header text button: "+ New goal", "Edit limits".
    - Dashed "New" tile: Categories.

**Why it matters.** The visual language for "primary", "destructive" and "add" isn't learnable. New features keep inventing a new variant (SmallButton came with PR 57).

**Evidence.** `SmallButton(tr("Delete"), filled = false) { vm.ask(…) }` (GoalsUi.kt:99) vs `SoftButton(tr("Delete"), Modifier.fillMaxWidth(), fg = p.warn)` (Sheets.kt:182).

**Proposed solution.** - Define four button roles (Primary = BigButton, Secondary = SoftButton, Tertiary = text, Danger = SoftButton with warn) and one "Add row" component (the dashed SlimAdd).
  - Replace SmallButton with a compact SoftButton of 40 dp visual / 48 dp hit area.
  - Always use warn for Delete.

**Benefit.** A learnable UI.

### CONS-6

**Spending shows in red on Home but in black on Budget and Chart**

- **Priority:** MEDIUM · **Category:** Inconsistencies · **Status:** Likely · **Confidence:** high · **Complexity:** S
- **Files:** Rows.kt:94-114, HomeScreen.kt:415, CalendarView.kt:52 and 218-219, RecurringScreen.kt:183, MoneyScreen.kt:220, BudgetScreen.kt:114, BudgetMoney.kt:51 and 131-136, Charts.kt:52 and 143, Theme.kt:109-112
- **Mockup:** [10-contrast-and-touch.png](mockups/img/10-contrast-and-touch.png)

**Problem.** The "Money out" colour (default red #B91C1C) is applied to:
  - Recent and Entries rows
  - Coming up
  - the Recurring list
  - planned rows on Money
  - Calendar amounts

  It is *not* applied to:
  - Budget category amounts (BudgetScreen.kt:114, plain text)
  - recurring-by-category totals (BudgetMoney.kt:51)
  - the Month-sum lines "Everyday spending −…" / "Recurring paid −…" (BudgetMoney.kt:131-132, plain text, while "Money in" in the same card is green)
  - the Chart's out total and bar amounts (Charts.kt:52 and 143)

  There are two more mismatches:
  - The Month-sum "Difference" and closed-month "Saved" use `p.pos` (always green) rather than the Money-in colour setting.
  - The over-budget red (#B91C1C) and the general warning orange (#B03A0B) are two near-identical red-oranges with different meanings.

**Why it matters.** The same 4,50 € coffee appears red on Home and black on Budget. Users who switched Money in to Blue still see green in Budget.

**Evidence.** lines above, e.g. `SumLine(tr("Everyday spending"), "−" + fmt.small(st.spentCents), p.text)` (BudgetMoney.kt:131) next to `SumLine(tr("Money in"), "+" + fmt.small(got), p.moneyIn)` (BudgetMoney.kt:130).

**Proposed solution.** Decide on one rule: signed amounts are coloured by in/out, and plain totals stay text colour. Apply it through a single `AmountText(cents, kind)` composable. Use `moneyIn` for "good" money differences, or keep `pos` only for "saved".

**Benefit.** Colour carries one meaning.

### UX-1

**"+" does not log spending on the Money tab or the Recurring page (by default), and its TalkBack label says it does**

- **Priority:** MEDIUM · **Category:** UI/UX · **Status:** Confirmed (label) / design choice (behaviour) · **Confidence:** high · **Complexity:** S
- **Files:** App.kt:326-335, App.kt:352, core/src/main/kotlin/app/simplewallet/core/Model.kt:296
- **Mockup:** [12-plus-button.png](mockups/img/12-plus-button.png)

**Problem.** `plusFollowsPage` defaults to `true`. On the Money tab the centre "+" then opens the "Add planned or owed money" form instead of the entry sheet. On the Recurring page it opens the recurring form. The button's content description is always "Log spending". The most frequent action in the app (log a coffee) depends on which tab you happen to be on.

Lead check: the behaviour comes from Settings.plusFollowsPage (default true, Model.kt:296), so it is a choice, not a bug. The wrong TalkBack label (App.kt:352 semanticsLabel(tr("Log spending"))) is a real bug.

**Why it matters.** The "+" button is the app's main promise ("Add everything with +", tour card 2, Help.kt:5-8). A user on the Money tab who taps + and types 3,50 creates a *planned payment*, not spending. The budget does not move and nothing says why. TalkBack users are told something false. The Money tab and the Recurring page already have their own add buttons ("+ Add planned or owed money" at MoneyScreen.kt:280 and "+ Add a payment or money in" at RecurringScreen.kt:162), so the contextual + adds nothing there.

**Evidence.** `s.plusFollowsPage && ui.page == null && ui.tab == Tab.MONEY -> ui.itemForm = ItemForm.new(acct)` (App.kt:332); `.semanticsLabel(tr("Log spending"))` (App.kt:352); `val plusFollowsPage: Boolean = true` (Model.kt:296).

**Proposed solution.** Make + always open the entry sheet. Remove the setting, or at least default it to off. If it stays, set the content description from the action ("Add planned payment" and so on).

**Benefit.** One predictable main button, and one fewer setting.

### UX-4

**Several texts still say "Recurring payments are not counted" when the new switch counts them**

- **Priority:** MEDIUM · **Category:** Inconsistencies · **Status:** Likely · **Confidence:** high · **Complexity:** S
- **Files:** RecurringScreen.kt:102, RecurringScreen.kt:121, EntrySheet.kt:373, SettingsScreen.kt:144-147

**Problem.** PR 54 added "Count recurring payments in my limit". Three texts still state the old rule as fixed:
  - The Recurring page total card says "Booked on their day by themselves. Not part of your spending limit." (Tiles style) or "Not part of your spending limit." (Split style).
  - The limit sheet subtitle always says "How much you may spend each month. Recurring payments are not counted." The hint two lines below can say "Recurring payments are counted too."

**Why it matters.** With the switch on, the same sheet contradicts itself, and the Recurring page states the opposite of what the budget does.

**Evidence.** EntrySheet.kt:373 `else tr("How much you may spend each month. Recurring payments are not counted.")` vs EntrySheet.kt:360 `if (d.settings.limitCountsRecurring) tr("Now %1\$s. Recurring payments are counted too.", …)`.

**Proposed solution.** Make all three texts depend on `limitCountsRecurring` (or drop the sentence).

**Benefit.** Correct explanations.

### UX-6

**Touch targets below 48 dp on main goal actions and several pickers**

- **Priority:** MEDIUM · **Category:** UI/UX · **Status:** Likely · **Confidence:** high · **Complexity:** S
- **Files:** GoalsUi.kt:169-175, GoalsUi.kt:99, GoalsUi.kt:290-294, Components.kt:343-346, LookPreview.kt:46, CategoriesScreen.kt:224-229
- **Mockup:** [10-contrast-and-touch.png](mockups/img/10-contrast-and-touch.png)

**Problem.** - The goal buttons "+ Put in", "Keep", "Spent", "Finish", and "Back" / "Delete" in Done goals use `SmallButton` with `heightIn(min = 32.dp)` and no `touch48()`.
  - The six goal colour dots are 32 dp with 10 dp gaps.
  - `RoundIcon` (flip rate ⇄ and today's rate ↻ on +) is 40 dp.
  - The Settings (i) preview buttons are 40 dp.
  - The Spent/Received switch cells on Categories › On + are about 52 × 40 dp.

  Everything else in the app consistently uses `touch48()` or 48 dp.

**Why it matters.** The 32 dp buttons are the *only* way to put money into a goal, and they sit in a FlowRow 6 dp apart. Mis-taps (e.g. "Keep" instead of "+ Put in") move money.

**Evidence.** `Modifier.clip(RoundedCornerShape(10.dp))…heightIn(min = 32.dp).padding(horizontal = 11.dp, vertical = 6.dp)` (GoalsUi.kt:172); `Box(Modifier.size(40.dp)…semanticsLabel(label).tap(onClick)` (Components.kt:344).

**Proposed solution.** Add `.touch48()` (or `heightIn(min = 48.dp)`) to SmallButton, RoundIcon and the TitleInfo (i). Make the colour dots 40 dp with a 48 dp hit area.

**Benefit.** Fewer mis-taps, and it meets the Android 48 dp guideline.

### UX-7

**TalkBack gaps on custom controls**

- **Priority:** MEDIUM · **Category:** UI/UX · **Status:** Likely · **Confidence:** high · **Complexity:** S
- **Files:** SettingsScreen.kt:729, SettingsScreen.kt:683-688, SettingsScreen.kt:691-699, SettingsScreen.kt:268-283, GoalsUi.kt:259-267, GoalsUi.kt:290-294, RecurringScreen.kt:436-444, CategoriesScreen.kt:91-100, CategoriesScreen.kt:118, CashPockets.kt:280-282, LockScreen.kt:89-94, CalendarView.kt:293-312, SetupScreen.kt:221-234

**Problem.** - **Settings fold sections:** `semanticsLabel(title)` replaces the summary, and the expanded/collapsed state is never announced. Help cards *do* set `stateDescription` (Help.kt:142), so the pattern exists but isn't reused.
  - **Switch rows without switch semantics:** `QuickSwitch` (calculator buttons, coloured icons) and the goal row "Keep it when it's full" have no role or state. `ToggleRow` has them.
  - **Choices without a selected state:** ColourChoice, the accent circles and the Setup `ModeCard` radio.
  - **Colour swatches:** every category colour circle is announced only as "Colour". Recurring colours and goal colours have no label at all.
  - **Category picture grid:** 30+ unlabeled icons.
  - **Cash +/−:** announced as "One more" / "One less" with no denomination, 15 times in a row.
  - **PIN dots:** no state ("2 of 4 digits"), and the error slot is not a live region.
  - **Year chart canvas:** no description. The donut has one (Charts.kt:91).

**Why it matters.** Each piece is small, but together they make Settings, Categories, Goals and the cash count hard to use with TalkBack.

**Evidence.** - `Row(Modifier.fillMaxWidth().tap(onToggle).semanticsLabel(title)…` (SettingsScreen.kt:729)
  - `IconButtonBox("plus", tr("One more"), …)` (CashPockets.kt:282)
  - `.semanticsLabel(if (cc == null) tr("Your colour") else tr("Colour"))` (CategoriesScreen.kt:118)

**Proposed solution.** - Reuse `ToggleRow`-style semantics in QuickSwitch and the goal switch row.
  - Add `selected` and `Role.RadioButton` to the colour and mode choices, and colour names ("Green", "Pink"…).
  - Labels: "One more 50 € bill"; `stateDescription` on FoldSection; a description on the year chart.
  - PIN dots: a `contentDescription` like "2 of 4 digits", and `liveRegion` on the error.

**Benefit.** The app becomes usable with a screen reader.

### UX-8

**Goal colours are the dark-mode palette and too pale on the light theme**

- **Priority:** MEDIUM · **Category:** UI/UX · **Status:** Likely · **Confidence:** high · **Complexity:** S
- **Files:** GoalsUi.kt:55, Theme.kt:53-57, Rows.kt:77-85, GoalsUi.kt:133-136, SettingsScreen.kt:301-306
- **Mockup:** [10-contrast-and-touch.png](mockups/img/10-contrast-and-touch.png)

**Problem.** `GOAL_COLORS = F472B6, 60A5FA, 4ADE80, FBBF24, A78BFA, 2DD4BF` are exactly the *dark-mode* values in `DARK_CAT`. `Palette.cat()` returns the colour unchanged in light mode, so these pastel colours are drawn on white. Contrast on white: 2.65, 2.54, 1.74, 1.67, 2.72 and 1.86 to 1. They are used for:
  - the goal ring progress arc (non-text, needs 3:1)
  - the flag badges and icons of goal entries in Recent
  - goal amounts in lists when Settings › Colours › Goal amounts = "Goal colour" (text, needs 4.5:1)
  - the Done-goals dot

**Why it matters.** Yellow and green goal rings and amounts are barely visible on the light theme, which is the default when the phone is light.

**Evidence.** GoalsUi.kt:55 vs Theme.kt:60-65 (the same hexes appear as dark variants); contrast computed with the WCAG formula.

**Proposed solution.** Store the base (light) colours (`0xFFDB2777, 0xFF2563EB, 0xFF16A34A, 0xFFA16207, 0xFF7C3AED, 0xFF0D9488`) and let `p.cat()` lighten them in dark mode, like categories. Migrate existing goals through `DARK_CAT` reversed.

**Benefit.** Readable goals in both themes, and one colour system.

### UX-10

**Putting money into a goal is deep in the Money tab and can't be done from +**

- **Priority:** MEDIUM · **Category:** UI/UX · **Status:** Suggestion · **Confidence:** medium · **Complexity:** M
- **Files:** MoneyScreen.kt:71-156, GoalsUi.kt:146-160, GoalsUi.kt:325-373, HomeScreen.kt:83-87

**Problem.** Tap counts:
  - **Log a coffee:** + → 3 → , → 5 → 0 → Add = 6 taps, with no keyboard needed. This is good.
  - **Edit a recent entry:** Home → row → change → Save changes = 3 taps.
  - **Move money:** + → Move → amount → From/To pills (scrolled above the always-open pad) → Move = about 6–7 taps.
  - **Put 50 € into a goal:**
    1. Money tab.
    2. Scroll past Net worth, the Travel row, Accounts and Pay & cards.
    3. Tap the 32 dp "+ Put in".
    4. Type in the *system* keyboard.
    5. Pick From.
    6. Put in.

    That is 5 taps plus a scroll, there is no path from + or Home, and the pink "in goals" line on Home isn't tappable.

**Why it matters.** PR 57 made goals hold their own money, so Put in becomes a frequent action. It is also the only money form with the system keyboard *and* an account picker (the + sheet uses the custom keypad).

**Evidence.** Money order in MoneyScreen.kt:71-156; `if (inGoals > 0 && s.homeGoals) Row(Modifier.semanticsLabel(...` has no tap (HomeScreen.kt:84).

**Proposed solution.** Move "Goals" above "Accounts" or make it a collapsible top block. Make the Home "in goals" line open the goals. Optionally add "Goal" as a Move target on + ("Move → To: Japan trip").

**Benefit.** Saving becomes as quick as spending.

### CONS-7

**Account management is split over two different screens, with three ways to reorder**

- **Priority:** LOW · **Category:** Inconsistencies · **Status:** Likely · **Confidence:** high · **Complexity:** M
- **Files:** Sheets.kt:387-560, Sheets.kt:565-690 (AccountsScreen), PayCards.kt:331-332, PayApps.kt:277

**Problem.** - Tapping an account on Money opens the account sheet: savings mode, Counts for spending, Show on Home, Currency, Fee, Archive. You can't rename there.
  - "Manage" opens the Accounts page: rename, default, order, remove, archive, add. You can't change the currency there.
  - Archive is in both.
  - Reordering works three ways: accounts with ↑/↓ arrow buttons in the list, loyalty cards with "Move up" / "Move down" buttons inside each card's edit sheet, and pay apps by dragging in Edit mode.

**Why it matters.** The user has to remember which screen holds which property of the same object.

**Evidence.** Sheets.kt:582 "Tap an account to rename it…"; Sheets.kt:619 arrows; PayCards.kt:331; PayApps.kt:277 "Drag to reorder".

**Proposed solution.** Put rename and default into the account sheet (title tap or "Edit"). Make Manage a simple sortable list (drag everywhere, or arrows everywhere).

**Benefit.** One place per object.

### CONS-8

**Many ways to pick one option, and goal spending ignores the category switches**

- **Priority:** LOW · **Category:** Inconsistencies · **Status:** Likely · **Confidence:** high · **Complexity:** S
- **Files:** EntrySheet.kt:1013-1050, MoneyInUi.kt:36-63, GoalsUi.kt:396-404, Components.kt:535-562, GoalsUi.kt:421-437, SetupScreen.kt:221-234, LookPreview.kt:55-85

**Problem.** - **Categories:**
    - Spending on + uses a 4-column icon grid in a bottom panel, opened from a "Change" row.
    - Received on + uses inline chips.
    - Recurring, planned and cash-difference use inline chips.
    - Goal "Spent" uses inline chips listing *all* spending categories in full colour. It ignores the on/off switches from PR 58 (`Cats.spent`/`spentOff`) and the "Coloured category icons" setting (`catColor`).
  - **Radio styles:** three. A ring with a 6 dp border (BottomChoices, FillChoice), a filled accent disc with a white dot (Setup ModeCard), and tiles with a "✓" prefix (LookPreview).

**Why it matters.** Switched-off categories reappear when spending from a goal. Similar choices look different on every screen.

**Evidence.** GoalsUi.kt:396 `val cats = d.categories.filter { !it.isIncome }` and 404 `Pill(c.name, cat == c.id, c.icon, p.cat(c.color))` vs MoneyInUi.kt:55 `catColor(d, c)` with `Cats.spent(...)` used elsewhere.

**Proposed solution.** Use `CatPills(d, Cats.spent(d, cat), Cats.spentOff(d, cat), …)` in GoalSpendDialog. Pick one radio style. Consider the same grid picker for all spending-category choices.

**Benefit.** The switches work everywhere, and choices look the same.

### CONS-9

**Two hero cards for the same number, and a type and radius scale that isn't standardised**

- **Priority:** LOW · **Category:** Inconsistencies · **Status:** Suggestion · **Confidence:** medium · **Complexity:** M
- **Files:** HomeScreen.kt:296-391, BudgetScreen.kt:122-171, all ui/*.kt

**Problem.** - "Left to spend" is drawn twice, with different designs:
    - Home: "Left to spend in December", 44/38/32 sp by length, a 10 dp bar *with* a pace marker, two stat tiles. Tap opens Budget; the pencil opens the limit.
    - Budget: "Left this month", 40 sp fit, a 12 dp bar *without* a pace marker, an inline "Spent … Limit …" line. A tap *anywhere* on the card opens the limit editor.
  - Across ui/ there are **21 distinct corner radii** (1–28 dp, plus 99) and **14 font sizes**. Text mostly uses 12/13/14/15/16 sp (counts: 13 sp ×143, 12 sp ×112, 14 sp ×79, 15 sp ×64, 16 sp ×64). Neighbouring steps 1 sp apart give little hierarchy.
  - Card padding varies: 14/16/18/20. Page gaps vary: 12/14/16.

**Why it matters.** The screens feel "almost the same" rather than one system. Every new feature picks numbers again.

**Evidence.** `grep -oh "RoundedCornerShape([0-9.]*\.dp)" ui/*.kt | sort | uniq -c`; HomeScreen.kt:317 vs BudgetScreen.kt:141; BudgetScreen.kt:134 `.tap { ui.entry = Entry.Limit }`.

**Proposed solution.** - Make one `BudgetHero` composable used on both tabs (Budget can add the Spent/Limit line).
  - Define tokens: radii 8/12/16/20/28; type 12 caption, 14 body, 16 title, 20 heading, 28/40 display; spacing 4/8/12/16/24.

**Benefit.** Visual calm, and faster design work.

### UX-9

**White text on mid-tone tiles fails contrast**

- **Priority:** LOW · **Category:** UI/UX · **Status:** Potential (needs device check) · **Confidence:** medium · **Complexity:** S
- **Files:** HomeScreen.kt:521-524, HomeScreen.kt:446-459, RecurringScreen.kt:3 (REC_COLORS), RecurringScreen.kt:172-178, MoneyScreen.kt:298-302, Components.kt (ProgressBar), Sheets.kt:79
- **Mockup:** [10-contrast-and-touch.png](mockups/img/10-contrast-and-touch.png)

**Problem.** - `inkOn()` picks white when a simple *non-linear* luminance is ≤ 0.6. The default payment colour #E91E63 gets white text (4.35:1). The default income colour #16A34A (REC_COLORS[5]) gets white text (3.3:1). These are used for the 15 sp SemiBold name and 13 sp due text on Coming up tiles, and for the recurring detail header.
  - Unchecked radio rings and tick circles use `dash` #A5A29A on white (2.55:1).

**Why it matters.** Text under 4.5:1 is below WCAG AA. This affects the default colours, not only exotic ones.

**Evidence.** `if (lum > 0.6f) Color(0xFF16171A) else Color.White` (HomeScreen.kt:523); computed ratios as stated.

**Proposed solution.** Use real WCAG contrast (`androidx.compose.ui.graphics.luminance()`), and pick dark ink when white is below 4.5. Darken the income default to #137A38. Use #8A8E96 or darker for unchecked rings.

**Benefit.** Readable tiles.

### UX-12

**Budget › Calendar stacks three segmented controls and changes how the month is picked**

- **Priority:** LOW · **Category:** UI/UX · **Status:** Suggestion · **Confidence:** medium · **Complexity:** S
- **Files:** BudgetScreen.kt:69-78, CalendarView.kt:58, CalendarView.kt:71-75, CalendarView.kt:244-248

**Problem.** - In Calendar view the top month picker (in the title row) is hidden (`if (ui.budgetView != 1)`). A *different* stepper appears below a second Segmented control "Day | Month | Year".
  - In Year view a third Segmented control "Tiles | Chart" follows. "Chart" now means a different thing than the Budget "Chart" two rows above.
  - List and Chart can't go past the current month, but the Calendar stepper can go into the future.

**Why it matters.** Three rows of tabs before any content on a 360 dp phone, two "Chart" labels, and month navigation that moves around.

**Evidence.** BudgetScreen.kt:69 and 78; CalendarView.kt:58 and 248.

**Proposed solution.** Keep one month stepper in the title row for all three views (in Calendar › Year it steps years). Rename the year toggle "Grid | Bars", or drop it (the Chart tab already exists).

**Benefit.** Calmer Budget header.

### UX-13

**Landscape and tablet: no width cap on main screens, and the lock screen and + sheet don't fit in landscape**

- **Priority:** LOW · **Category:** UI/UX · **Status:** Potential (needs device check) · **Confidence:** medium · **Complexity:** S
- **Files:** AndroidManifest.xml:40, LockScreen.kt:85 and 100-102 and 133, EntrySheet.kt:788 and 289, HomeScreen.kt:131-134, BudgetScreen.kt:64-67, MoneyScreen.kt:55-58, SettingsScreen.kt:107-110
- **Mockup:** [11-tablet-landscape.png](mockups/img/11-tablet-landscape.png)

**Problem.** Orientation is not locked.
  - **Lock screen:** a non-scrolling Column with the logo (56 dp), title, dots, and four key rows whose height comes from the width (aspect 1.25 at up to 380 dp, about 75 dp each, plus 12 dp). That is about 500 dp in total, against roughly 330 dp of landscape height, so the bottom rows and "Forgot PIN?" are clipped. The PIN setup and check dialogs are the same.
  - **+ sheet in landscape:** the keypad (180 dp) + header + BigButton + paddings fill the height. The `weight(1f)` area holding the amount and fields shrinks to about 0, so the amount scrolls out of sight while typing.
  - **Tablets:** Home, Budget, Money and Settings have no max width. Cards and rows stretch to full tablet width, and the Home account and Coming up tiles stay 148 dp / 138 dp. Only Setup (560 dp), the goal sheets (560 dp) and the PIN pad (380 dp) are capped.

**Why it matters.** Locked out (keys clipped) in landscape is serious if it happens. Tablets look like a stretched phone.

**Evidence.** LockScreen.kt:133 has no `verticalScroll`; `aspectRatio(1.25f)` at 102.

**Proposed solution.** Lock to portrait (`android:screenOrientation="portrait"`) as the cheap fix, or make the lock column scroll and size keys by `min(width, height)`. Wrap tab content in `Modifier.widthIn(max = 640.dp)` centred.

**Benefit.** Works in every orientation.

### UX-14

**Large font sizes clip the calendar, and 9.5 sp amounts are too small**

- **Priority:** LOW · **Category:** UI/UX · **Status:** Potential (needs device check) · **Confidence:** medium · **Complexity:** S
- **Files:** CalendarView.kt:151 and 160-168, Components.kt:302 (InputField fixed 48 dp), HomeScreen.kt:149, HomeScreen.kt:451

**Problem.** - Month-calendar day cells have a fixed `height(54.dp)` holding three text lines (11 sp + 2 × 9.5 sp), with `TextOverflow.Clip`. From about 1.3× system font the second amount is cut off, and amounts like "−1.234" in a 42 dp-wide cell are cut at the right.
  - 9.5 sp is below the common 11–12 sp minimum.
  - `InputField` is a fixed 48 dp height.
  - The Home account tiles (148 dp) and Coming up tiles (138 dp) are fixed widths, so names ellipsize early at large font.

**Why it matters.** Readability for anyone using a larger system font.

**Evidence.** `modifier.height(54.dp)` and `num(9.5.sp, …), overflow = TextOverflow.Clip` (CalendarView.kt:151 and 167).

**Proposed solution.** Use `heightIn(min = 54.dp)`, show one amount per cell (net), use at least 11 sp, `heightIn(min = 48.dp)` on InputField, and `widthIn(min = …)` on the tiles.

**Benefit.** Works with accessibility font sizes.

### UX-15

**Tapping a goal entry in Recent or Entries does nothing**

- **Priority:** LOW · **Category:** UI/UX · **Status:** Likely · **Confidence:** high · **Complexity:** S
- **Files:** HomeScreen.kt:209, EntriesScreen.kt:73, Rows.kt:166-167

**Problem.** Rows such as "Into goal: Japan trip" show the normal ripple but the click handler is `if (t.kind != TxKind.GOAL) ui.entry = Entry.Edit(t.id)`. Nothing opens and no message appears.

**Why it matters.** It feels broken, and there is no way from the entry to the goal or to undo it.

**Evidence.** quoted lines.

**Proposed solution.** Open the goal's Take out sheet, or show a toast "Change goal money in Money › Goals" with an "Open" action.

**Benefit.** No dead taps.

### UX-17

**Categories page: the editor is at the top and the tiles you tap are below it**

- **Priority:** LOW · **Category:** UI/UX · **Status:** Potential (needs device check) · **Confidence:** medium · **Complexity:** S
- **Files:** CategoriesScreen.kt:60-158 and 160-200

**Problem.** The edit card (name, 30-icon grid, 12 colours, limit, delete) sits above the grid of up to 30+ category tiles. Tapping a tile lower down (`.tap { sel = cat.id }`) changes the editor, which is off-screen. There is no scroll-to-top or highlight. Adding a "New" tile creates "New category" and selects it, also off-screen.

**Why it matters.** It looks as if nothing happened.

**Evidence.** CategoriesScreen.kt:60 `var sel by remember…`, 178 `.tap { sel = cat.id }`, no scroll state handling.

**Proposed solution.** Open the editor in a sheet when a tile is tapped (it matches every other "edit X" in the app), or scroll to the top on selection.

**Benefit.** Visible feedback.


## Code quality & tech debt

### CQ-1

**Two 600-line composables and very long lines make the main screens hard to change safely**

- **Priority:** HIGH · **Category:** Code quality · **Status:** Confirmed (measured) · **Confidence:** high · **Complexity:** L
- **Files:** app/src/main/java/app/simplewallet/ui/SettingsScreen.kt:71, app/src/main/java/app/simplewallet/ui/EntrySheet.kt:271, app/src/main/java/app/simplewallet/ui/MoneyScreen.kt:47, app/src/main/java/app/simplewallet/ui/CashPockets.kt:65, app/src/main/java/app/simplewallet/ui/Sheets.kt:381

**Problem.** Several functions are very large. `SettingsScreen()` is 599 lines, with 14 `remember` states and every Settings section inline. `ColumnScope.EntryContent()` is 594 lines. Seven functions are over 150 lines, including MoneyScreen 236, CashPockets 198, AccountSheet 182 and RecurringFormSheet 173. One `EntrySheet` handles 8 `Entry` modes (New/Edit/SetBalance/Aside/Limit/CategoryLimit/Goal/PayCard), with 74 `is Entry.X` / `Entry.X ->` branches in the file. Its `Form` class has 27 `mutableStateOf` fields. Across main sources, 1,111 lines are longer than 150 characters and 356 are longer than 200. The worst are Tr.kt at 1,038 chars, Json.kt at 655 and Help.kt at 507.

**Why it matters.** Any change to the + sheet or Settings touches one huge recomposition scope with many branches that interact. Diffs are hard to review because one line holds 5–10 property assignments. Compose also recomposes the whole 600-line function when any state it reads changes.

**Evidence.** A brace-matching script over the sources gave `(599, SettingsScreen.kt:71)`, `(594, EntrySheet.kt:271 EntryContent)`, `(236, MoneyScreen.kt:47)` and "functions >150 lines: 7". `awk 'length>200'` over app/core main gives 356.

**Proposed solution.** Split SettingsScreen into one composable per section (Look, Money, Currencies, Backup, Reminders, About). These can live in separate files because the sections are already visually separate. Give Limit/CategoryLimit/SetBalance/Aside/PayCard their own small "amount sheet" and keep EntrySheet for New/Edit only. Turn on ktlint or detekt with `max-line-length=160` as a warning, and reformat Json.kt so each line holds one property.

**Benefit.** Smaller review surface, fewer regressions in the most used screen, cheaper recomposition.

### CQ-4

**Errors are swallowed silently in 38 catch sites and the app has zero logging**

- **Priority:** HIGH · **Category:** Code quality · **Status:** Confirmed (grep); impact Likely · **Confidence:** high · **Complexity:** M
- **Files:** app/src/main/java/app/simplewallet/WalletViewModel.kt:256, :359, :166, :290, :455; app/src/main/java/app/simplewallet/MainActivity.kt:78; app/src/main/java/app/simplewallet/StockPrices.kt:84-85; app/src/main/java/app/simplewallet/Reminders.kt:72, :174; app/src/main/java/app/simplewallet/WalletViewModel.kt:330-341

**Problem.** There are 38 `catch` sites, 10 of them completely empty (`catch (e: Exception) { }`), plus 19 `runCatching`. There are **0** `Log.`/`println`/Timber calls in the code. The worst cases are on core logic paths:
  - `val booked = try { Ops.processCards(Ops.processRecurring(data, today), today) } catch (e: Exception) { data }` (VM:256). If one malformed recurring item or card throws, nothing is booked: every recurring payment and every card payoff stops working, silently, on every start.
  - `try { Goals.automatic(d, today) } catch (e: Exception) { return d to null }` (VM:359) means payday filling, auto-keep and month-end goal logic stop without any message.
  - On the other hand, `set()` (VM:330-341) has no catch at all. A write failure such as a full disk throws inside `viewModelScope.launch(io)`, so it is uncaught and probably crashes the app.

**Why it matters.** The user gets no message and the developer has no logs. Problems show up only as "my rent wasn't booked". The newest and riskiest logic (goals) sits behind a silent catch.

**Evidence.** `grep -rn 'catch' app/src/main core/src/main | wc -l` gives 38, `grep 'Log\.|println|Timber'` gives 0, and the code is quoted above.

**Proposed solution.** (1) Run processRecurring, processCards and Goals.automatic in separate try blocks so one failure doesn't take the others down. Better still, isolate each item inside core (skip and count the broken recurring item, like Json's `Counter.skipped`). (2) When something was skipped, show a toast such as "1 recurring payment couldn't be booked". (3) Add a small `AppLog` that writes the last N errors to a file in filesDir and offer it under Settings › About › "Copy error log". (4) Catch IOException in `set()`, show a toast and keep the in-memory data.

**Benefit.** Failures can be seen and diagnosed. One bad record no longer disables a whole feature.

### CQ-2

**Duplicate keys in the German map silently override each other ("On +" gets two different translations)**

- **Priority:** MEDIUM · **Category:** Inconsistencies · **Status:** Confirmed (script) · **Confidence:** high · **Complexity:** S
- **Files:** app/src/main/java/app/simplewallet/ui/Tr.kt:81, app/src/main/java/app/simplewallet/ui/Tr.kt:974, app/src/main/java/app/simplewallet/ui/Tr.kt:1309, app/src/main/java/app/simplewallet/ui/Tr.kt:1322, RecurringScreen.kt:454, Components.kt:271, Tr.kt:81, Tr.kt:974
- **Also covers duplicate reports:** UX-18

**Problem.** `DE` is built with `hashMapOf(...)`, so a duplicate key quietly wins with its last value. There are 1,397 entries but only 1,395 unique keys. `"On +" to "Auf +"` (line 81) is overridden by `"On +" to "Bei +"` (line 974). The neighbouring entry is `"Off on +" to "Aus auf +"`, which matches the first wording, so German users see "Bei +" next to "Aus auf +". `"1 income"` also appears twice (same value).

Merged from duplicate reports:
[UX-18, UI/UX & consistency] German: a button text is cut off and one key has two translations: - The recurring form's button "Wiederkehrende Einnahme hinzufügen" (35 characters) goes into `BigButton` with `maxLines = 1`, `overflow = Ellipsis`, 16 sp Bold. On a 360 dp phone the text area is about 290 dp, so it ends "…hinzufü…".
  - The DE `hashMapOf` has the key "On +" twice ("Auf +" at Tr.kt:81 and "Bei +" at Tr.kt:974). The later one silently wins, so the Categories tab label may not be the intended word.
  - Otherwise German strings were checked carefully in earlier passes, and no other overflow was found in Segmented or nav labels.

**Why it matters.** The author clearly meant one wording and gets the other. Nothing flags this, and GermanTextTest only checks that a key is missing.

**Evidence.** Script output: `DE keys 1397 unique 1395 dups 2 / DUP 'On +' / DUP '1 income'`. "On +" is used at CategoriesScreen.kt:68 and SettingsScreen.kt:180, 187, 294.

**Proposed solution.** Delete one entry of each pair and decide between "Auf +" and "Bei +" (change "Off on +" to match). Add a duplicate check to GermanTextTest: collect keys with a regex and assert `keys.size == keys.toSet().size`.

**Benefit.** Consistent German wording, and a guard against this happening again.

### CQ-5

**Domain protocols are stringly typed (hidden keys, sourceId prefixes, calendar sources, goal messages, date style, safety scope)**

- **Priority:** MEDIUM · **Category:** Code quality · **Status:** Confirmed (grep) · **Confidence:** high · **Complexity:** M
- **Files:** core/src/main/kotlin/app/simplewallet/core/Model.kt:443 (hidden "t:/o:/p:"), :345 (`safetyScope: Int` 0/1/2), :376 (`dateStyle: String?` "dmy"/"mdy"/"name"), :257 (`accent: String`); core/src/main/kotlin/app/simplewallet/core/Goals.kt:298-327; app/src/main/java/app/simplewallet/WalletViewModel.kt:362-371; core/src/main/kotlin/app/simplewallet/core/Calendar.kt:113; app/src/main/java/app/simplewallet/ui/Rows.kt:31-43; app/src/main/java/app/simplewallet/ui/SettingsScreen.kt:78-109

**Problem.** - Hidden-item keys are built by hand as `"t:${t.id}"`, `"p:${...}"` or `"o:${...}"` in 23 places across 6 files. The helper `Ledger.isHidden` exists but is never used (see CQ-8).
  - Goals.automatic returns `List<String>` such as `"monthEnd|${g.id}|$c"` and `"payday|${n}|$filled"`. The ViewModel splits them on `|` and switches on the kind string (VM:363-371).
  - Calendar items use `source = "planned" | "recurring" | "tx"` (11 + 6 + 2 literals).
  - Category ids appear as bare literals: `"other"` 24 times, `"k1"`/`"k2"` in EntrySheet.kt:105-106 and Model.kt:303. The `MoneyIn.SALARY = "income"` constant already exists, but other ids have none.
  - `safetyScope` 0/1/2 and `dateStyle` "dmy"/"mdy"/"name" use magic values while 20 other settings are proper enums.
  - SettingsScreen keeps dialog state in `String?` vars such as `curDialog = "fav"`/`"favAll"`.

**Why it matters.** A typo compiles and fails silently. Renaming a kind needs a text search, and the compiler can't check that a `when` covers every case.

**Evidence.** `grep -rnoE '"[tpo]:\$\{?'` gives 23 hits. Goals.kt:298 has `msgs += "monthEnd|${g.id}|$c"` and VM:363 has `m.split("|")`.

**Proposed solution.** Add `sealed class GoalEvent { MonthEnd(goalId, cents); Payday(count, cents); AutoKeep(...); AutoFinish(...) }`, a `HiddenKey` helper (`HiddenKey.tx(id)`) in core, an `enum CalSource`, `enum SafetyScope`, `enum DateStyle`, and `object CatIds { OTHER = "other" … }`. Json can keep the same string values on disk, so there is no migration.

**Benefit.** The compiler catches mistakes, and the new Goals feature becomes easier to extend.

### CQ-6

**System entry titles are stored as English text and parsed back by prefix and suffix**

- **Priority:** MEDIUM · **Category:** Code quality · **Status:** Confirmed (code) · **Confidence:** high · **Complexity:** M
- **Files:** app/src/main/java/app/simplewallet/ui/Rows.kt:144-166; core/src/main/kotlin/app/simplewallet/core/Ops.kt:118-119, :331-332, :342; core/src/main/kotlin/app/simplewallet/core/Cash.kt

**Problem.** Core writes titles like `"${o.name} paid back part"`, `"${card.name} paid off"`, `"Saved from ${t.title.ifBlank { "income" }}"` and `"Cash spent"`. The UI `sysTitle()` translates them by matching `startsWith("Lent to ")`, `endsWith(" paid back")` and similar patterns. `lentName()` removes the English and German prefixes. Only `Goals.MOVED` is a shared constant. The 12 other title patterns are copied by hand between core and app with nothing linking them.

**Why it matters.** Changing a core title breaks translation silently. A user's own entry called "Lent to Max" or "Cash spent" also gets "translated". An entry whose own name ends in " (part)" is misread. Nothing tests this.

**Evidence.** Rows.kt:157 `?: after("Saved from ")?.let { tr("Saved from %1\$s", if (it == "income") tr("income") else it) }`. Ops.kt:118 `if (part) "${o.name} paid back part" else "${o.name} paid back"`.

**Proposed solution.** Store a structured marker instead of the English text. For example, use `sourceId`/a new `sys` field such as `sys="repay:part"` with the person's name kept separately, and build the shown text from that. At a minimum, move the patterns into `object SysTitles` in core and use it on both sides, with a unit test for round-tripping.

**Benefit.** No silent breakage, and no mistranslating the user's own text.

### CQ-9

**Hide-amounts is applied by three different mechanisms, and 74 raw Money.format calls bypass Fmt**

- **Priority:** MEDIUM · **Category:** Code quality · **Status:** Confirmed (grep); leaks Potential · **Confidence:** medium · **Complexity:** M
- **Files:** app/src/main/java/app/simplewallet/ui/App.kt:158-174, :177-205; app/src/main/java/app/simplewallet/ui/EntrySheet.kt (32 calls); app/src/main/java/app/simplewallet/ui/Sheets.kt:166, :317-319, :351; app/src/main/java/app/simplewallet/ui/MoneyScreen.kt:402; app/src/main/java/app/simplewallet/ui/CashPockets.kt:68, :99, :127, :154; app/src/main/java/app/simplewallet/Reminders.kt:101

**Problem.** Amounts are formatted in three ways:
  - `Fmt` (small/big/plain/inCur/short) handles hidden amounts and "show in" currency (175 calls).
  - `Money.format` directly (74 calls in app, 32 of them in EntrySheet) handles neither.
  - Some places check `vm.data.settings.hideAmounts` by hand, or call `maskAmounts(text)`, which uses regexes to find and mask money in already formatted strings. Its loop builds those regexes for every currency on every call, and ToastBar calls it on every recomposition (App.kt:385).

  Whether an amount is hidden therefore depends on which helper each call site happened to use. For example, the trip budget in MoneyScreen.kt:402 uses `Money.format` with no hide check, and the stock "Worth" line in Sheets.kt:351 does the same.

**Why it matters.** Privacy settings get applied unevenly, and every new screen has to remember the right helper. Masking with regexes is fragile: if a number format isn't covered, the amount stays visible.

**Evidence.** `grep -rn 'Money\.format(' app | wc -l` gives 74, `grep -o 'fmt\.small('` gives 103, and App.kt:158 is `fun maskAmounts(text: String, hide: Boolean)` with nested loops over `Currency.ALL`.

**Proposed solution.** Make `Fmt` the only formatter the UI uses (add `fmt.money(c, cur)` for the explicit-currency cases) and allow `Money.format` only inside Fmt. A grep test in GermanTextTest style can enforce that. Build the formatted pieces of toast messages through Fmt as well, so the regex masking can go.

**Benefit.** Hidden means hidden on every screen, and the code is simpler.

### CQ-11

**wallet.json is read in 5 places with different fallbacks and raw JSON keys**

- **Priority:** MEDIUM · **Category:** Inconsistencies · **Status:** Confirmed (grep) · **Confidence:** high · **Complexity:** S
- **Files:** app/src/main/java/app/simplewallet/WalletViewModel.kt:31-32, :85-106; app/src/main/java/app/simplewallet/StockPrices.kt:84, :109; app/src/main/java/app/simplewallet/Reminders.kt:68, :172-174, :189-191

**Problem.** The literal `"wallet.json"` appears 7 times in 3 files. Each reader behaves differently:
  - The VM falls back to `.bak` and keeps unreadable copies.
  - `PaymentReminders` tries the file and then `.bak`.
  - `StockPrices.fetchInBackground` and `wantedFromFile` read only the main file, with no `.bak`.
  - `ReminderReceiver` skips WalletJson entirely and reads `JSONObject(...).optJSONObject("settings")?.optString("language")` and `optBoolean("remindOn", true)` by raw key name.

**Why it matters.** If the main file is mid-write or broken, stock prices and reminders reach different conclusions. Renaming a JSON key in Json.kt silently breaks the receiver because the raw-key copies aren't tied to it.

**Evidence.** See the quoted lines. Reminders.kt:190 is `org.json.JSONObject(f.readText()).optJSONObject("settings")?.optBoolean("remindOn", true)`.

**Proposed solution.** Add a single `WalletFiles.readBest(ctx): WalletData?` (main, then .bak, using WalletJson) in the app module and call it from all 5 places. Keep the file names in one `object WalletFiles`.

**Benefit.** One recovery policy, and no duplicate JSON schema knowledge.

### CQ-12

**The same "walk recurring occurrences with a guard" loop is copied 7 times with different magic caps**

- **Priority:** LOW · **Category:** Code quality · **Status:** Confirmed (grep) · **Confidence:** high · **Complexity:** S
- **Files:** core/src/main/kotlin/app/simplewallet/core/Ledger.kt:261-266, :354-359; core/src/main/kotlin/app/simplewallet/core/Ops.kt:198-220, :248-250, :258-260; core/src/main/kotlin/app/simplewallet/core/Calendar.kt:50-55

**Problem.** Every place that walks through a recurring item's occurrences writes its own `var next = r.nextDate; var guard = 0; while (!next.isAfter(x) && guard < N) { …; next = Recur.after(r, next); guard++ }`. The caps differ: 400, 1000, 2000 and 10_000.

**Why it matters.** The limits are inconsistent, so a weekly payment with an old `nextDate` is counted up to 400 times in one view and 1000 in another. Each copy is a separate place for off-by-one bugs, such as `isAfter` versus `isBefore`.

**Evidence.** `grep -rn 'guard' core/src/main` gives 15 lines in 3 files.

**Proposed solution.** Add `fun Recur.occurrences(r, from = r.nextDate, until: LocalDate): Sequence<LocalDate>` with one named cap, `MAX_OCCURRENCES`, and use it in all 7 places.

**Benefit.** One tested implementation, and shorter Ledger and Ops.

### CQ-13

**Naming is terse and inconsistent: abbreviated JSON keys, numbered migration flags, single-letter variables**

- **Priority:** LOW · **Category:** Code quality · **Status:** Confirmed (script) · **Confidence:** high · **Complexity:** S
- **Files:** core/src/main/kotlin/app/simplewallet/core/Json.kt:63-79, :189-230; core/src/main/kotlin/app/simplewallet/core/Model.kt:451

**Problem.** 60 of the 208 JSON keys differ from their property names, such as `limitRec`→`limitCountsRecurring`, `goalAmts`→`goalAmountsColored`, `onS`/`onR`, `exch`, `src` and `hide`. One key is a renamed flag, `"plusRemembers2"` for `plusRemembers`, which got a new key so that it resets. Others are only migration markers (`moneyIn`, `moneyIn2`, `cats3`). `WalletData.inSorted` is an undo map for "received entries that got a category", which the name doesn't say. There are 588 `val`/`var` names of 1–2 letters (`d`, `l`, `f`, `p`, `e`, `s`, `r`, plus `d0`, `d1`, `d2`), and `P` is a global palette.

**Why it matters.** Readers have to keep a mental map from key to field. `inSorted` and `cats3` tell nothing to anyone but the author.

**Evidence.** /tmp/cq_json key-diff list. `grep -rnoE '\b(val|var) [a-z]{1,2}[0-9]? ='` gives 588.

**Proposed solution.** Keep the JSON keys (they're a storage format) but put them in one documented `object Keys`. Rename `inSorted` to `receivedCategoryUndo`. Replace the numbered flags with a schema version (DEBT-3). Use descriptive names for anything that lives longer than one line (`ledger`, `form`, `palette`).

**Benefit.** Easier onboarding and review.

### DEBT-4

**Three hand-rolled HTTP clients with different timeouts and parsing locations**

- **Priority:** LOW · **Category:** Technical debt · **Status:** Confirmed (grep) · **Confidence:** high · **Complexity:** S
- **Files:** app/src/main/java/app/simplewallet/WalletViewModel.kt:152-170; app/src/main/java/app/simplewallet/StockPrices.kt:25-40; app/src/main/java/app/simplewallet/Updater.kt:104-160

**Problem.** Each of the three calls `URL.openConnection() as HttpURLConnection` separately, with timeouts of 8 s, 8 s and 10/15/30 s, different User-Agents, and their own retry-over-hosts loop with an empty `catch (_: Exception) {}`. Stock JSON parsing lives in core (tested), but rates parsing sits inline in the ViewModel (untested).

**Why it matters.** Duplicated network code, inconsistent behaviour on failure, and no tests for rates.

**Proposed solution.** Add one small `Http.getText(urls: List<String>, timeoutMs): String?` helper in the app module, and move the frankfurter response parsing into core (e.g. `Rates.parse(json)`) with tests.

**Benefit.** Less code, and rates handling gets tests.

## What could not be checked

### Logic

- Nothing was run on a device. UI reachability was checked by reading the code.
- I didn't review StockQuotes/StockPrices maths, Recognition, Json migration of very old files, Backup slimming, or Reminders scheduling.
- The travel-mode trip budget in a trip currency was only read, not tested. The same goes for card fee % on moves and for `withFx` when editing an entry between two foreign accounts.
- Performance: `Recur.after` restarts from `startDate` on every call and runs inside loops (calendar, stillDue). This is fine for years of monthly data but is O(n²) for long weekly series. I didn't measure it.
- Month rollover while the app stays open past midnight: `vm.today` only refreshes in `refreshDay()` (on resume). I didn't trace every screen that uses `vm.today` versus `LocalDate.now()` (for example `Ops.setBalance` and `withFx` call `Ledger(d)`, which uses `LocalDate.now()`).

### Architecture & performance

- No device or emulator: every phone-side number is an estimate based on desktop HotSpot measurements (warm and first-call). Real cold start, frame times and recomposition counts need Android Studio's profiler, Layout Inspector recomposition counts, or Macrobenchmark on the user's phone.
- Compose stability: the project uses Kotlin 2.1.0's compose compiler, where strong skipping is on by default. That reduces the usual "unstable lambda/class" recomposition problems (`vm`, `ui`, `Fmt` parameters, lambdas), so I did not report them as findings. I did not inspect generated compiler metrics.
- The synthetic data set is one realistic shape (6 accounts, 10 recurring items, 3 goals, 3k/6k entries). Wallets with many foreign-currency accounts, many owed items, or many goals with payday filling may behave differently. `Goals.automatic` was 0.3 ms in steady state but 5–14 ms on the first pass that catches up on payday fills.
- I did not review the correctness of individual migrations (`MoneyIn.migrate/simplify`, `Cats.migrate`) beyond their structure, nor Updater security beyond signing (left to the security reviewer).
- The CI signing finding (ARCH-8) depends on repo secrets I cannot see.
- Throwaway tests I added, in my copy only: `/tmp/arch-repo/core/src/test/kotlin/app/simplewallet/core/ArchPerfBench.kt`, `ArchColdBench.kt`, `ArchSettingsRoundTrip.kt`.

### Security

- Nothing was run on a device or emulator. The app module can't be built here, so SEC-1/2/3/11/14 come from code reading (SEC-1 hash adjacency computed by hand with Java's String.hashCode rule).
- I couldn't see the repo's Actions secrets settings (proxy blocks that API); signing status was inferred from the published APK's certificate only.
- I did not audit `PayCards` barcode scanning (Play Services scanner) or every `!!` in the UI files beyond the obvious ones (those looked guarded).
- No dependency CVE scan (no network access to Maven here).

### UI/UX

- The app was not run. Everything is reconstructed from code. Font metrics, actual clipping, IME behaviour, landscape and font scaling are estimates (marked Potential).
- Contrast ratios were computed from the hex values with the WCAG formula. Alpha-blended colours (accSoft and similar) were not measured.
- Not read line by line: PayApps.kt (only its structure), Currencies.kt (RatesScreen only skimmed), LearnedWords.kt, Icons.kt. The Reminders notification UI and the Updater dialogs were not reviewed.
- Earlier fixes (PR 40 "one dialog style" for confirms, the no-lone-word / no-split-label passes, German terms) were taken as done. CONS-4 is about the bottom-sheet implementations, not the confirm dialogs.
- Dead code I noticed (not a UX finding): `Entry.Goal` is never opened (EntrySheet.kt:364 and 887). `openRecurring(ui, s)` ignores `s` (RecurringScreen.kt:70). SETTINGS_ICONS has keys for rows that no longer exist ("Monthly savings goal", "Recurring payments in the Budget tab", "Include history in backups", "Update rates now"), so the Settings icon tiles appear on some rows but not on similar rows (e.g. "Hide amounts" has one, "Show money in goals", "Pay & cards", "App lock" and "Payment reminders" don't).

### Code quality

- The app module can't be compiled here (no Android SDK), so I couldn't confirm the dead-code, unused-key and hide-amount findings with a compiler or lint. They come from grep and scripts. Lint or detekt would give exact unused-symbol lists.
- I didn't measure runtime performance, including the recomposition cost of the 600-line composables and the cost of `maskAmounts`.
- The UI wasn't run on a device. I didn't audit whether every Money.format bypass actually shows on screen while amounts are hidden (CQ-9 marks the leaks as Potential).
- The CqRoundTripTest only flipped Booleans and enums in Settings. Strings, numbers and other model classes were checked by script for field coverage, not by a value round-trip.

### Product

- No device run. Flows and tap counts are from code, and actual layout (e.g. whether Save is visible above the IME) was not verified.
- Didn't review CalendarView, Charts, RecurringScreen, CategoriesScreen or LockScreen in depth beyond what each feature offers. Checked as present: year view (Views.CAL Year), search (Home › See all), and Undo (toast, WalletViewModel.kt:346).
- Phone-to-phone sync: absent (backup file + Android cloud backup only). Not listed as a finding because the app is single-user, single-phone by design.
- Didn't check whether the GOAL outflow in PROD-1 also affects KEEP-mode spendable or the card logic. Other reviewers covering Goals.kt may want to.
- Test files for PROD-1/2 are in /tmp/prod-repo/core/src/test/kotlin/app/simplewallet/core/ProdGoalTest.kt and ProdOwedTest.kt.
