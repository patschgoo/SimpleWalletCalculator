# A03 — Logic & Functional Correctness + QA & Testing (round 4)

Agent A03 (pack cards A03 + A08), prefix LOGIC. Baseline `16f780a`. Finding ids start at LOGIC-101 so they don't collide with round 3's LOGIC-001…022, which the C8 table cites.

## 1. What I did

- Read the core money code end to end: Ledger, Ops, Cash, Stocks, Goals (partly), BudgetPeriod, BudgetAlerts, Bulk, BankCsv, BankNotif, Export, Review, WidgetData, HomeWidget, Calendar, Upcoming, Tags/split, Favs, Contracts, the Partner merge and budget paths, and Money formatting. I followed the app-side callers wherever a core rule depends on them: EntrySheet save/refund/split, ExportImport (bulk, CSV import, export), BudgetAlerts posting, QuickAdd.saved, MainActivity, WalletViewModel.
- Wrote **38 JUnit scenario tests** against the real core in my copy `/tmp/audit-run/A03`. Copies are in `tools/A03/` (`AuditA03ScenarioTest`, `AuditA03MoreTest`, `AuditA03WatchlistTest`). Each test asserts the correct behaviour and prints the numbers it saw (`A03[...]` lines). Results: `evidence/A03/scenario-test-results.txt`, plus the JUnit XML.
- **Full core suite in my copy:** 335 product tests, 0 failures (baseline confirmed). With my 38 tests: 373 run, 25 fail. All 25 failures are my tests, and each one is a finding below or an observation folded into one.
- **C8:** re-ran round 3's own test files unchanged against 16f780a (`/tmp/audit-run/A03/r3check`; 388 tests, the 335 product tests green) and checked the app-side items in the source. The table is `evidence/A03/c8-followup.md`; the raw output is `evidence/A03/round3-tests-rerun.txt`.
- **C5:** compared the same figures across Budget (monthStats), Home and widgets (HomeWidget, WidgetData), week view (MoneyCalendar), Review, Export, Coming up and Ledger.stillDueThisMonth, using the core functions those surfaces call. I also checked formatting with `Money.format`.

Rungs: core = **3** (run). App wiring (EntrySheet, ExportImport, notifications, MainActivity) = **5** (source only). The app was never built or run.

## 2. Findings (one line each; detail in the JSON)

| ID | Sev | Type | Conf | Title |
|---|---|---|---|---|
| LOGIC-101 | HIGH | DEFECT | HIGH | Edit many can delete a partner's read-only entry, and the delete travels: the partner's own lend and its "owes you" item vanish on their phone |
| LOGIC-102 | HIGH | DEFECT | HIGH | Money in from bank CSV import or bank notifications with no recognised category is stored with no category and counts as Income: inflates income and fills payday goals once per line (watchlist QA-1 regressed) |
| LOGIC-104 | MEDIUM | DEFECT | HIGH | Bank CSV import doesn't recognise a transfer it already knows (a Move into the account) and books it again as money in |
| LOGIC-103 | MEDIUM | DEFECT | HIGH | The partner's salary into a shared account fills MY payday goals and sets money aside in the shared account |
| LOGIC-105 | MEDIUM | DEFECT | HIGH | Month starts on payday: the 80 %/100 % budget note is sent again after every save from the start day until the calendar month ends |
| LOGIC-106 | MEDIUM | DEFECT | HIGH | Month starts on payday (known gap): concrete wrong numbers in the wrap-up, Every-month goals, Month review, export "this month" and the raise-limit question |
| LOGIC-107 | MEDIUM | DEFECT | HIGH | Deleting cash income whose savings part stayed in the same cash leaves the counted bills 50 € above the balance |
| LOGIC-108 | MEDIUM | DEFECT | HIGH | Cash entries made without bills (savings part moved to a bank, partner entries in shared cash, Edit many → cash) change the balance but not the count, and nothing asks |
| LOGIC-109 | MEDIUM | DEFECT | HIGH | Deleting a buy and then its sale creates 10 ghost shares worth 1.000 € |
| LOGIC-110 | MEDIUM | DEFECT | HIGH | Edit many › Account moves received money but leaves its savings part on the old account (old account −200 €) |
| LOGIC-111 | MEDIUM | DEFECT | HIGH | Deleting a "Borrowed from" entry leaves its "Pay back" item: Free after bills shows −500 € |
| LOGIC-112 | MEDIUM | DEFECT | HIGH | Recurring in the limit (now on by default) counts the wrong things: a savings plan jumps "Left" when booked; partner BILLs outside shared categories count; refunds of recurring payments are lost; round 3 LOGIC-014/018 still open |
| LOGIC-113 | MEDIUM | DEFECT | HIGH | Budget's Spent and its category rows disagree after a refund for last month's purchase (20 € vs 100 €). Round 3 LOGIC-017, now frequent with linked refunds |
| LOGIC-114 | LOW | DEFECT | HIGH | Partner's shared-budget spending counts in categories this phone no longer shares |
| LOGIC-115 | LOW | DEFECT | HIGH | Export: buys show as money in and sales as money out ("TRADE", untranslated); Totals sheet ≠ Budget |
| LOGIC-116 | LOW | RISK | HIGH | CSV export escapes formulas only in name, note and tags, not in category or account names (which a partner can set) |
| LOGIC-117 | MEDIUM | SUSPECTED_DEFECT | MEDIUM | Bank CSV formats: comdirect ("Umsatz in EUR") rejected; old Volksbank debits (unnamed S/H column) imported as money in; "1,234" rejected |
| LOGIC-118 | LOW | DEFECT | HIGH | Bank notifications: "€1,234.56" read as 1,23 €; whole-euro amounts ("12 €") ignored; two equal payments on one day collapse into one |
| LOGIC-119 | LOW | DEFECT | HIGH | Split on +: when the parts use up the whole amount, the split is silently dropped (one entry in the first category) |
| LOGIC-120 | LOW | DEFECT | HIGH | A favourite's fixed price is not converted when the main currency changes |
| LOGIC-121 | LOW | DEFECT | HIGH | Same week, two numbers: week view "Paid this week" 60 € vs week ring widget "This week" 30 € |
| LOGIC-122 | LOW | DESIGN_ISSUE | HIGH | Formatting: Rounding 1 € shows small balances as "0 €" and never marks "≈"; non-euro currencies use their own separators, unlike the profile's "German style always" |
| LOGIC-123 | LOW | DEFECT | MEDIUM | Refund links: no cap at the purchase amount; a refund for a Family & friends purchase lowers Other; Edit many category change leaves the linked refund in the old category |

## 3. Key evidence (numbers the owner would see)

All numbers are from the test stdout in `evidence/A03/scenario-test-results.txt` unless marked static.

- **LOGIC-101** (`AuditA03MoreTest.bulkDeleteOfReadOnlyEntryDoesNotDeletePartnersLend`): Paul lends 50 € from the shared account, and Anna's phone shows it as a read-only correction (`ADJ -5000 ro=true`). Anna selects it in Entries and deletes it with Edit many (Bulk.kt:32-37 has no `ro` check; EntriesScreen.kt:77 and HomeScreen.kt:234 let any row be selected). After the next sync, Paul has `lends=0 owed=0`. `Partner.refresh` (Partner.kt:173) turns the missing ro item into a tombstone, and Paul's `apply` deletes his own entry (Partner.kt:295 → Ops.deleteTx, which also drops the owed item). D-22 says entries arrive "not changeable here". Flag: A12 (merge integrity) and A07.
- **LOGIC-102** (`w3_…`): one incoming CSV line "XY Treuhand / Ruecklastschrift 35,00" has category `null` → `Goals.automatic` returns `payday|1|5000`. The same happens for a notification "Gutschrift 35,00 €". The cause is `Goals.isIncome` (Goals.kt:441), where `categoryId == null` means income ("only very old entries"). BankCsv.kt:105 and BankNotif.kt:73 create new entries with null. Every unrecognised incoming line of an imported statement fills each payday goal again and adds to Income.
- **LOGIC-104** (`csvImportSkipsIncomingMove`): a Move savings → checking booked in the app, then the checking CSV line +500 is planned as `IN family skip=NONE`. The duplicate check (BankCsv.kt:82) requires `t.accountId == accountId`, so a Move where this account is `toAccountId` never matches. ExportImport.kt:353 adds everything not skipped (no per-line untick), so checking ends 500 € too high and the line counts as money in.
- **LOGIC-105** (`budgetAlertSentOncePerMonthWithPaydayStart`): with month start 25, on 27 Dec the key is `2027-01|limit|80` and `prune` (BudgetAlerts.kt:39) keeps only `2026-12|…` keys. The second check announces the same 80 % note again. QuickAdd.saved runs this after every saved change, and the notification has no `setOnlyAlertOnce`.
- **LOGIC-106** (`paydayStartGapNumbers`, `monthlyGoalWithPaydayStart`, `reviewVsBudget`):
  - With start day 5, the budget month "December" ends 4 Dec, but the wrap-up comes on 1 Jan (Ops.kt:790-795, calendar). It then puts aside a 27-day-old leftover.
  - An Every-month goal kept on 26 Dec (budget month Jan) is "not done" again on 1 Jan, still inside the same budget month: room 200 € (Goals.kt:52).
  - Month review "December" (25 Nov-24 Dec) shows Out 910 € but "biggest buy: Bread 10 €" instead of the 900 € TV (Review.kt:94, calendar dates).
  - Export "This month" and the Totals sheet group by calendar month (Export.kt:87, ExportImport.kt:128).
  - `askRaiseLimit` uses `YearMonth.from(today)` (BudgetScreen.kt:329): from the start day on it quotes the previous budget month.
  - Coming up's "Later this month" and the Coming up widget's month total use the calendar month (Upcoming.kt:100, WidgetData.kt:196), while Budget's "still due" uses the budget month.
- **LOGIC-107** (`deleteCashIncomeWithSavedPartKeepsCounts`): counted 10 €; receive 100 € (2×50) with 50 € kept as savings in the same cash → balance 110 = counted 110. Delete the income → balance 10 €, counted 60 €. `undoBills` (Ops.kt:54-62) takes the income's two 50s out of To spend first (clamped at 0 by Cash.kt:230 because one 50 had moved to Set aside), then moves the savings 50 back into To spend.
- **LOGIC-108**: income into cash with 50 € to the savings account (`cashSaveToBank`) gives balance 60, counted 110, unsure 0, move bills `null`. A partner's 20 € spend in a shared counted cash (`sharedCash`) gives balance 30, counted 50, unsure 0. Bulk.kt:26 also sets `bills = null` when moving entries into cash. `Cash.unsure` lists only GUESS/NONE marks, never null, so nothing is shown (D-14: silent drift is a defect).
- **LOGIC-109** (`tradeUndoOrderDoesNotCreateShares`): buy 10, sell 10, delete the buy (shares stay 0 because `max(0, 0-10)`, Stocks.kt:98), delete the sale → shares 10, depot value 3.100 € with only 2.000 € cash and no trades left.
- **LOGIC-110** (`bulkMoveOfIncomeKeepsSavingsPartConsistent`): salary 1.000 € into k1 with 200 € to savings k2, then Edit many › Account → k3. Result: k1 −200 €, k3 +1.000 €. The "Saved from Salary" Move (sourceId `in:<id>`) still leaves k1. `followReceivedPart` is not called (Bulk.kt:20-30). Also seen: a lend moved by bulk keeps its "owes you" item on the old account.
- **LOGIC-111** (`deletingBorrowRemovesPayback`): after deleting "Borrowed from Anna", total 0, still due 500, Free after bills −500 €, and "Pay back Anna" stays in Coming up. `deleteTx` for REPAY only reopens `owed` (Ops.kt:107), but `borrow` links to a Planned (Ops.kt:212-216).
- **LOGIC-112:**
  - `savingsPlanDoesNotJumpLeftToSpend`: on 15 Dec, recurring due 100 € and Left 400 €. After the plan books on 21 Dec, recurring 0 and Left 500 €. `recurringOut` counts the plan while it is due (Ledger.kt:425) but only BILLs once booked (Ledger.kt:423), and a plan books a MOVE + TRADE.
  - `partnerBillOutsideSharedCategoriesNotCounted`: the partner's 90 € gym BILL in "Sport" (not shared) gives recurring 90 € counted. `recurringOut` uses `booked`, not `countsHere`.
  - `refundOfRecurringPaymentLowersCounted`: Netflix 17,99 refunded gives counted 17,99, because `spentCents` is clamped at 0 before recurring is added.
  - Round 3 LOGIC-014 (deleted paid planned → 120 € "recurring") and LOGIC-018 (friends' shares: 218 € counted for a 6 € part) are still open, and all now apply by default (D-07).
- **LOGIC-113** (`categoryRowsAddUpToSpent`): jacket 80 € in Nov, linked refund 80 € on 3 Dec, groceries 100 € in Dec. Budget Dec Spent 20 €, rows: Groceries 100 €, Clothes 0 (Ledger.kt:493 clamps per category, Ledger.kt:500 doesn't). The refund also never lowers November.
- **LOGIC-115** (`exportTradeSigns`): buy 100 € → `TRADE:+10000`, sale 120 € → `TRADE:-12000` (Export.kt:32-39: TRADE falls into `else -> -1`, but its amount is already signed). The type column says "TRADE" in German too. Totals sheet vs Budget for the same month: export out 750 €/in 10 € vs Budget spent 49,90 € + recurring 700 € (trade fee 9,90 € missing, refund not netted).
- **LOGIC-117** (`csvFormats`): the comdirect header gives `noHeader` (AMOUNT_COLS has "umsatz" but not "umsatz in eur"; matching is exact). The old Volksbank layout with an unnamed last column holding S/H gives +23,45 for an "S" (debit) line. `amount("1,234") = null`. Confidence MEDIUM because the bank headers are from memory, not from real files.
- **LOGIC-118** (`notificationAmounts`): Sparkasse "1.234,56 €" → −1.234,56 OK. Revolut "You paid €1,234.56" → −1,23 €. "Du hast 12 € an Max gesendet" → null. The key `pkg|date|amount|name` merges two equal coffees on one day.
- **LOGIC-119** (`splitEdges`): 30 € with parts Groceries 20 + Drugstore 10 (rest 0) is saved as one entry `shop:3000`. Tags.kt:43 falls back silently, and the UI only shows "The parts add up to more than the payment" (also wrong for "equal") without blocking Save (EntrySheet.kt:1075-1082). 10,01 € split in 3,33 € parts sums exactly (OK).
- **LOGIC-121** (`weekViewVsWeekWidget`): Monday shop 50 €, refund 20 €, Spotify BILL 10 €. Week view "Paid this week" shows 60 € (bills in, refunds not netted; Calendar.kt:41). The week ring widget shows 30 € (bills out, refunds netted; WidgetData.kt:14-22). Budget spent 30 €.
- **LOGIC-122** (`formatting`): EURO rounding 0,40 € → "0 €", −0,40 € → "0 €" (Money.kt:123; profile §9 says small balances are never rounded to 0). TEN for 12,34 € → "12 €" with no ≈. USD → "$1,234.50", CHF → "1'234.50 CHF", JPY → "¥1,235". Profile §4 says German style whatever the currency. That is an owner question, not a defect.

## 4. Checks that passed (no finding)

- Trades: totals stay consistent (buy fee 5 € lowers total by 5 €). Sell-more-than-held is capped to the shares held and the full net is booked. A dividend into the depot raises depot cash and counts as other money in, not income (D-15).
- Borrowed money: no income. Free after bills and keep room are neutral after borrowing (`borrowInKeepMode`: keepRoom 500 → 500).
- Split rounding: parts always sum to the total.
- Refund link survives save/load (existing RefundLinkTest). Deleting a purchase unlinks its refunds.
- limitRec2 migration: an old file with neither key gives counts=true, ask=false; a file with limitRec=false asks once (existing test).
- Travel and keep modes switch off recurring-in-limit as designed (counts=false).
- Watchlist: goal money counted once (also after a no-history backup), Correct balance counts as spending, Put in capped to source, currency switch rebases rates (see C8 file).
- Home, Budget, the home widget, top categories and Review use the same `monthStats`, so their month figures agree with each other. The differences are in the surfaces that walk entries themselves (week view, export, Coming up, partner).

## 5. Coverage (for the registry)

| Subsystem | Status | Rung |
|---|---|---|
| Budget maths: limit, recurring in limit, month start, week view, travel | VERIFIED | 3 |
| Entry flows: refunds, split, favourites, borrowed (core); EntrySheet wiring | VERIFIED (core) / INVESTIGATED (UI) | 3 / 5 |
| Cash bills on every entry + guesses | VERIFIED | 3 |
| Stocks and trades | VERIFIED | 3 |
| Bank notifications, bank CSV import, export (core parsing and maths) | VERIFIED | 3 |
| Saving model, goals, cash × goals (watchlist and C8 re-runs only) | VERIFIED (partial) | 3 |
| Partner sharing: budget numbers and payday interaction (not crypto or transport) | VERIFIED (numbers) | 3 |
| C5 formatting & totals | VERIFIED (core) | 3 |
| C8 previous audit follow-up | VERIFIED | 3 / 5 |
| C4 long-run simulation | not run by A03 (A12 owns); targeted drift cases given | — |

## 6. Limits

- Bank CSV headers for comdirect and Volksbank are from knowledge, not from real export files (LOGIC-117 is SUSPECTED for that reason).
- UI behaviour (whether Save is blocked, selection rules, how the refund picker caps amounts) was read, not run.
- The partner tests use the core packet functions directly; no Nearby or folder transport was run.

## 7. Owner questions

1. Profile §4 says numbers are "always in German style whatever the currency", but the code shows $1,234.50, 1'234.50 CHF and ¥1,235. Which is right?
2. Should a refund lower the month it arrives in (today) or the month of the purchase it is linked to? The C5 mismatch in LOGIC-113 depends on this.
3. Should a shared recurring payment (Spotify Family) count in the limit at its full amount or only at your part?
4. Should the partner's salary in a shared account ever fill your payday goals?

## 8. Flags for other agents

- **A12:** LOGIC-101 (tombstones from read-only items delete the partner's real entries) is a merge-integrity issue. LOGIC-107/108/109 are drift cases for the long-run sim (C4). The round 3 A11 sim folder is reusable.
- **A07:** LOGIC-101 (cross-phone delete through a read-only row) and LOGIC-116 (CSV formula injection via names a partner can set).
- **A01 (C6/ARC):** recurring "what is coming" walkers still disagree (LOGIC-106/112/121). Round 3 ARC-05 is still open (widgets don't run day processing).
- **A04:** C8 items marked "fixed-unverified (A04)": Help paths, FitLabel rows, UX-002/006/007/011. The split warning text says "more than" when the parts are equal (LOGIC-119).
