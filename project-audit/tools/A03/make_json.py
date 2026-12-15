import json
E="project-audit/evidence/A03/scenario-test-results.txt"
T="project-audit/tools/A03/"
def F(id,title,typ,sev,conf,locs,evidence,problem,root,rec,benefit,effort,risk,verif,related=[],dref=None):
    return {"id":id,"agent":"A03","title":title,"type":typ,"severity":sev,"confidence":conf,
      "locations":[{"path":p,"symbol":s,"lines":l} for p,s,l in locs],"evidence":evidence,"problem":problem,
      "root_cause":root,"recommendation":rec,"expected_benefit":benefit,"effort":effort,"regression_risk":risk,
      "verification":verif,"related":related,"mockups":[],"decision_ref":dref,"priority":None,"final_status":None,"status_reason":None}
C="core/src/main/kotlin/app/simplewallet/core/"
A="app/src/main/java/app/simplewallet/"
f=[]
f.append(F("LOGIC-101","Edit many can delete a partner's read-only entry, and the delete travels: the partner's own lend and its 'owes you' item vanish on their phone","DEFECT","HIGH","HIGH",
 [(C+"Bulk.kt","delete","32-37"),(C+"Partner.kt","refresh","157-177"),(C+"Partner.kt","apply (gone)","290-299"),(A+"ui/EntriesScreen.kt","row onLongClick","77")],
 "AuditA03MoreTest.bulkDeleteOfReadOnlyEntryDoesNotDeletePartnersLend: Paul lends 50 EUR from the shared account; Anna sees 'ADJ -5000 ro=true'; Bulk.delete on it; after sync Paul has lends=0 owed=0 and k1=0. Bulk has no ro check; Partner.refresh line 173 writes a tombstone for the missing ro sid; Partner.apply line 295 runs Ops.deleteTx on Paul's own entry (which also drops the owed item). See "+E,
 "Read-only partner entries are meant to be unchangeable here (D-22), but Edit many lets you select and delete them. Deleting one silently deletes the partner's real entry on the other phone (a lend, a goal move, a trade correction), with its linked items. Money records are lost on a phone whose owner did nothing.",
 "Bulk.* and the selection UI ignore Tx.ro; Partner.refresh treats any vanished shared item as a deletion, including items this phone never owned.",
 "Simplest: Bulk.canCategory/canAccount/delete skip entries with ro (and the selection bar says how many were left as they were). Also in Partner.refresh: never write a tombstone for a sid that is not this phone's own when the stored item was ro; and in apply ignore a 'gone' for our own entry if we sent it as ro.",
 "Partner's data can't be destroyed from the other phone by a normal action.","S","Low; bulk counts change for mixed selections.","Re-run the test: Paul still has 1 lend after the sync.",["LOGIC-114"],"D-22"))
f.append(F("LOGIC-102","Money in from bank CSV import or bank notifications with no recognised category is stored with no category and counts as Income: inflates income and fills payday goals once per line","DEFECT","HIGH","HIGH",
 [(C+"Goals.kt","isIncome","440-441"),(C+"BankCsv.kt","apply","100-109"),(C+"BankNotif.kt","toTx","72-75"),(C+"MoneyIn.kt","countsAsIncome","112-115")],
 "AuditA03WatchlistTest.w3_refundsAndImportedMoneyDoNotFillPaydayGoals: CSV line 'XY Treuhand / Ruecklastschrift +35,00' -> categoryId=null -> Goals.automatic returns payday|1|5000; notification 'Gutschrift 35,00 EUR von XY Treuhand' -> categoryId=null -> payday|1|5000. Goals.isIncome: categoryId == null counts as income ('only very old entries'); BankCsv.apply line 105 and BankNotif.toTx line 73 store null for money in. monthStats counts null-category money in as Income (MoneyIn.countsAsIncome).",
 "An imported statement adds every unrecognised incoming line (transfers from your own accounts, refunds, returned debits, cash deposits) as Income, and each one sets the payday amount aside for every payday goal. This is the round 3 watch item 'refunds booked as income triggering payday goal filling' (QA-1) coming back through the two new import paths.",
 "The legacy rule 'no category = income' (kept for pre-category data) also applies to entries the new features create.",
 "Give imported money in a category: MoneyIn.guessReceived, else 'other' (money back) or a non-income money-in category such as the old in_other; never null. Optionally show 'Income?' as a pick on the import list. Narrow Goals.isIncome's null rule to entries older than the money-in migration.",
 "Correct income figures, no surprise set-asides after an import.","S","Only new entries change; old null-category entries keep counting.","Re-run w3: no payday message; Budget income unchanged after import.",["LOGIC-104","LOGIC-103"],"D-02"))
f.append(F("LOGIC-104","Bank CSV import doesn't recognise a transfer it already knows (a Move into the account) and books it again as money in","DEFECT","MEDIUM","HIGH",
 [(C+"BankCsv.kt","plan","75-97"),(A+"ui/ExportImport.kt","CSV import apply","353")],
 "AuditA03ScenarioTest.csvImportSkipsIncomingMove: Move savings->checking 500 EUR on 10.12.; checking CSV line +500,00 on 10.12. is planned as 'IN family skip=NONE'. The match requires t.accountId == accountId (BankCsv.kt:82), but for an incoming Move the account is toAccountId. ExportImport.kt:353 adds every non-skipped item (no per-line untick).",
 "Every transfer between your own accounts that you booked in the app is imported again on the receiving account's statement: that balance is too high by the amount, and the line counts as money in (and with LOGIC-102 possibly as income).",
 "The duplicate check looks only at entries whose accountId is the imported account.",
 "Match also t.kind == MOVE && t.toAccountId == accountId for incoming lines (and card pay-offs into a card). Simplest alternative: let the user untick lines on the import list.",
 "No double-counted transfers after an import.","S","Could mark a real incoming line as duplicate if amount and date coincide (same risk as today for outgoing).","Re-run the test: skip=DUPLICATE.",["LOGIC-102","LOGIC-117"],"D-20"))
f.append(F("LOGIC-103","The partner's salary into a shared account fills MY payday goals and sets money aside in the shared account","DEFECT","MEDIUM","HIGH",
 [(C+"Goals.kt","isPayday / automatic","433-470"),(C+"Ledger.kt","countsHere","467-471")],
 "AuditA03WatchlistTest.w3b_partnerSalaryFillsMyPaydayGoal: partner IN 2.500 EUR 'Gehalt Anna' (sid of the partner, category income) in shared k1 -> Goals.automatic returns payday|1|5000, held 50 EUR, while my Budget income for the month is 0 (countsHere excludes it).",
 "Payday filling treats every income entry as mine. With sharing on, each partner payday sets my goal amount aside from the shared account, and the Budget and goal screens disagree on whether it was income.",
 "Goals.isPayday ignores Tx.sid / Ledger.countsHere.",
 "In isPayday skip entries where Partner.isPartners(d, t) (or reuse Ledger.countsHere's rule).",
 "Payday goals follow only your own income.","S","None expected.","Re-run w3b: no payday message.",["LOGIC-102","LOGIC-112"],"D-22"))
f.append(F("LOGIC-105","Month starts on payday: the 80 %/100 % budget note is sent again after every save from the start day until the calendar month ends","DEFECT","MEDIUM","HIGH",
 [(C+"BudgetAlerts.kt","prune / due","39-47"),(A+"BudgetAlerts.kt","BudgetWarnings.check","21-29"),(A+"QuickAdd.kt","saved","104-108")],
 "AuditA03ScenarioTest.budgetAlertSentOncePerMonthWithPaydayStart: monthStart 25, 27 Dec, spent 90 of 100 EUR: first check posts 2027-01|limit|80; prune(sent, 27 Dec) keeps only '2026-12|' keys -> afterPrune=[]; second check posts 2027-01|limit|80 again. QuickAdd.saved calls BudgetWarnings.check after every saved change; the note has no setOnlyAlertOnce.",
 "With a custom month start, from the start day (e.g. the 25th) to the last day of the calendar month, every change in the app re-posts the budget warning with sound, and a dismissed warning comes back.",
 "prune uses the calendar month (YearMonth.from(today)) while due() keys by the budget month (period.monthOf).",
 "prune with Ledger(d, today).period.monthOf(today) (or keep marks for the current and previous budget month). Add setOnlyAlertOnce(true).",
 "One note per threshold per budget month, as designed.","S","None.","Re-run the test: second result empty.",["LOGIC-106"],"D-20"))
f.append(F("LOGIC-106","Month starts on payday (known gap): concrete wrong numbers in the wrap-up, Every-month goals, Month review, export 'this month' and the raise-limit question","DEFECT","MEDIUM","HIGH",
 [(C+"Ops.kt","pendingWrapUp","789-801"),(C+"Goals.kt","keptThisMonth","52"),(C+"Review.kt","month","87-97"),(C+"Export.kt","totals","85-89"),(A+"ui/BudgetScreen.kt","askRaiseLimit","329"),(C+"Upcoming.kt","Coming.group","96-102"),(C+"WidgetData.kt","chargesThisMonth","195-196")],
 "paydayStartGapNumbers: start day 5, budget month 'December' = 5 Nov-4 Dec; wrap-up returns null on 20 Dec and month 2026-12 on 1 Jan (27 days after it ended). monthlyGoalWithPaydayStart: goal kept 26 Dec (budget month 2027-01) -> doneThisMonth true; 1 Jan (same budget month) -> false, room 200 EUR. reviewVsBudget: start 25, Budget Dec spent 910 EUR incl. a 900 EUR TV on 28 Nov; Month review 'biggest buy' = Bread 10 EUR. Export rows/Totals and ExportImport 'this month' use calendar months; askRaiseLimit uses YearMonth.from(today), i.e. the previous budget month from the start day on.",
 "The owner was told the wrap-up, Goals and Coming up don't follow the month start yet. Concretely the owner would see: the month summary weeks late (and its 'put aside' offered on a stale leftover); an Every-month goal asking for a second month's saving inside one budget month; a review whose 'biggest buy' isn't the biggest; export months that don't match Budget months; Coming up 'Later this month' and the widget's month total covering different days from Budget's 'still due'.",
 "Each feature computes its month from LocalDate/YearMonth instead of Ledger.period.",
 "Route every 'this month' through BudgetPeriod: pendingWrapUp (lastSeenMonth = period.monthOf), Goals.keptMonth keys, Review.month date range = period.start..end, Export month ranges, askRaiseLimit (l.curMonth), Coming.group and chargesThisMonth. One helper Ledger.monthRange(m).",
 "One month definition across the app.","M","Every-month goal state stored as calendar keys needs a one-time mapping.","Re-run the three tests with the fix; add tests per surface.",["LOGIC-105","LOGIC-121"],"D-20"))
f.append(F("LOGIC-107","Deleting cash income whose savings part stayed in the same cash leaves the counted bills 50 EUR above the balance","DEFECT","MEDIUM","HIGH",
 [(C+"Ops.kt","undoBills / deleteTx","54-62, 91-98"),(C+"Cash.kt","applyBills","223-235")],
 "AuditA03ScenarioTest.deleteCashIncomeWithSavedPartKeepsCounts: counted 10 EUR; receive 100 EUR as 2x50 with 50 EUR kept as savings in the same cash -> balance 110, counted 110 (spend {10,50}, saved {50}). Delete the income -> balance 10, counted 60 (spend {10,50}). undoBills removes the income's 2x50 from To spend first (clamped at 0: only one 50 is there), then moves the saved 50 back to To spend.",
 "The counted cash silently says 50 EUR more than the app's balance after a normal delete (D-14: silent drift is a defect). The next count books a phantom difference.",
 "Order of reversal plus the max(0, ...) clamp in applyBills.",
 "In deleteTx reverse the savings part (SAVED->SPEND) before the income's bills, i.e. reverse in the opposite order of booking; and do not clamp silently (if a piece is missing, mark the account 'count again').",
 "Counts stay equal to the balance.","S","Cash tests cover the paths (CashBillsTest).","Re-run the test: counted == balance after delete.",["LOGIC-108"],"D-14"))
f.append(F("LOGIC-108","Cash entries made without bills (savings part moved to a bank, partner entries in shared cash, Edit many into cash) change the balance but not the count, and nothing asks","DEFECT","MEDIUM","HIGH",
 [(C+"Ops.kt","bookReceived","466-477"),(C+"Bulk.kt","setAccount","20-30"),(C+"Partner.kt","apply","270-286"),(C+"Cash.kt","unsure","335-337")],
 "AuditA03MoreTest.cashIncomeSavedToBankKeepsCount: cash income 100 EUR with 50 EUR to savings k2 -> balance 60, counted 110, unsure 0, move bills=null. partnerEntryIntoSharedCountedCash: partner 20 EUR in shared counted cash -> balance 30, counted 50, unsure 0. Bulk.setAccount sets bills=null (Bulk.kt:26). Cash.unsure lists only GUESS/NONE marks; null is 'not tracked'.",
 "D-14 promises bills on every cash flow and calls silent drift a defect. These three paths create untracked cash entries after the cash was counted, so the count and the balance part ways with no Home card, pop-up or note.",
 "Only entries created through the + sheet or bookRecurring get bills or a guess; bookReceived's Move, Partner.apply and Bulk.setAccount don't call guessNew.",
 "Call Ops.guessNew for entries these paths create when the cash was counted (or mark them BillsMark.NONE so Home asks). For partner entries in a shared cash, mark NONE.",
 "Counted cash stays honest.","S","More 'check bills' prompts.","Re-run both tests: unsure > 0 or counted == balance.",["LOGIC-107","LOGIC-110"],"D-14"))
f.append(F("LOGIC-109","Deleting a buy and then its sale creates 10 ghost shares worth 1.000 EUR","DEFECT","MEDIUM","HIGH",
 [(C+"Stocks.kt","undo","92-104")],
 "AuditA03ScenarioTest.tradeUndoOrderDoesNotCreateShares: buy 10 @100, sell 10, delete the buy -> shares max(0, 0-10)=0; delete the sale -> shares 0-(-10)=10, cost 1.001 EUR, depot value 3.100 EUR with 2.000 EUR cash, no trades left.",
 "Cleaning up trade history in the 'wrong' order invents shares and net worth; the error is silent and stays in every total.",
 "undo clamps the buy reversal at 0 and later adds the sale's shares back unconditionally.",
 "Recompute a stock's shares and cost from its remaining TRADE entries (plus the opening holding) instead of incremental undo; or refuse to delete a buy whose shares were sold later (ask to delete the sale first).",
 "Holdings always equal the trade history.","M","Stocks without trade history (typed holdings) need an opening-shares baseline.","Re-run the test: 0 shares at the end.",[],"D-15"))
f.append(F("LOGIC-110","Edit many > Account moves received money but leaves its savings part on the old account (old account -200 EUR)","DEFECT","MEDIUM","HIGH",
 [(C+"Bulk.kt","setAccount","20-30"),(C+"Ops.kt","followReceivedPart","457-464")],
 "AuditA03ScenarioTest.bulkMoveOfIncomeKeepsSavingsPartConsistent: salary 1.000 EUR into k1 with 200 EUR moved to savings k2; Bulk.setAccount(income, k3) -> k1 = -200 EUR, k2 = 200, k3 = 1.000. The 'Saved from Salary' Move (sourceId in:<id>) still leaves k1. bulkOnLinkedEntriesObservations: a lend moved to cash keeps its 'owes you' item on k1 (payback goes to the old account).",
 "Linked entries are left behind by Edit many: an account goes negative by money it never had; a repayment lands in the wrong account.",
 "Bulk.setAccount calls Ops.updateTx only; the single-entry edit path (EntrySheet) also calls followReceivedPart and syncs the lend's owed item.",
 "Move the EntrySheet follow-ups into one core Ops.editTx (followReceivedPart, lend->owed, borrow->planned) and call it from both EntrySheet and Bulk.",
 "Edit many is as safe as editing one entry.","S","Shared code path for single edits; covered by tests.","Re-run the test: k1 stays 0.",["LOGIC-111","LOGIC-108"],"D-20"))
f.append(F("LOGIC-111","Deleting a 'Borrowed from' entry leaves its 'Pay back' item: Free after bills shows -500 EUR","DEFECT","MEDIUM","HIGH",
 [(C+"Ops.kt","borrow","212-216"),(C+"Ops.kt","deleteTx","99-111")],
 "AuditA03ScenarioTest.deletingBorrowRemovesPayback: borrow 500 EUR from Anna -> total 500, still due 500, Free after bills 0. Delete the REPAY entry -> total 0, still due 500, Free after bills -500, 'Pay back Anna' still open. deleteTx's REPAY branch reopens owed items only, but borrow links the REPAY to a Planned (sourceId p<n>).",
 "Correcting a mistyped borrow (delete and re-enter) leaves a debt in Coming up and takes 500 EUR off 'Free after bills' and keep-at-least room until noticed. Bulk delete does the same.",
 "Borrow reuses REPAY with a Planned link that deleteTx doesn't know.",
 "In deleteTx: REPAY whose sourceId is an open Planned -> delete that Planned (ask if it was partly paid). Better: a TxKind or flag for borrowed money.",
 "Borrow can be undone cleanly.","S","None.","Re-run the test: no open planned after delete.",["LOGIC-110"],"D-20"))
f.append(F("LOGIC-112","Recurring in the limit (now on by default) counts the wrong things: a savings plan jumps 'Left' when booked; partner BILLs outside shared categories count; refunds of recurring payments are lost; round 3 LOGIC-014/018 still open","DEFECT","MEDIUM","HIGH",
 [(C+"Ledger.kt","recurringOut","421-427"),(C+"Ledger.kt","computeMonthStats","483-515"),(C+"Stocks.kt","bookPlan","149-163")],
 "savingsPlanDoesNotJumpLeftToSpend: 15 Dec recurringDue=100, left=400 EUR; after the plan books (MOVE+TRADE) on 21 Dec recurring=0, left=500. partnerBillOutsideSharedCategoriesNotCounted: partner's 90 EUR BILL in Sport (not shared) -> recurring 90 counted (recurringOut uses booked, not countsHere). refundOfRecurringPaymentLowersCounted: Netflix 17,99 refunded -> counted 17,99 (spentCents clamped at 0 before recurring is added). Round 3 tests re-run: deletedPaidPlannedIsNotRecurring fails (120 EUR counted), countRecurringInLimitUsesYourPartOnly fails (218 EUR counted for a 6 EUR part).",
 "Since 14 Dec (D-07, pick 1B) every user counts recurring payments in the limit. These cases now move 'Left to spend', the Budget bar, budget warnings and widgets: Left jumps up on the day a savings plan books; a partner's non-shared bills eat my limit; money back for a subscription never shows.",
 "recurringOut mixes two definitions (due = every non-income Recurring; done = BILL entries) and doesn't apply countsHere; refunds only net against everyday spending.",
 "Exclude savings plans (stockId != null) from 'coming' (or count their MOVE once booked, consistently); filter done BILLs with countsHere; net refunds whose category matches a recurring payment against recurringCents (or apply refunds after summing); fix LOGIC-014 (keep plannedIds for deleted planned) and decide LOGIC-018 (your part only).",
 "The limit means the same thing before and after a payment books.","M","Budget figures change for users with plans, sharing or refunds; tests exist (BudgetRecurringTest).","Re-run the three tests plus round 3 LOGIC-014/018 tests.",["LOGIC-103","LOGIC-113"],"D-07"))
f.append(F("LOGIC-113","Budget's Spent and its category rows disagree after a refund for last month's purchase (20 EUR vs 100 EUR); round 3 LOGIC-017, now frequent with linked refunds","DEFECT","MEDIUM","HIGH",
 [(C+"Ledger.kt","computeMonthStats","491-500")],
 "AuditA03ScenarioTest.categoryRowsAddUpToSpent: jacket 80 EUR in Nov, linked refund 80 EUR on 3 Dec, groceries 100 EUR in Dec -> Dec spentCents=2.000 (20 EUR), sum(byCategory)=10.000 (Groceries 100, Clothes 0). Per category the refund is clamped at 0 (line 493), the total is not (line 500). November keeps 80 EUR (the refund never lowers the purchase month).",
 "Budget headline, Review, widgets and alerts use 20 EUR spent while the category rows (and category limits/warnings) show 100 EUR. With 'refund from a purchase' (D-19) refunds for an earlier month's purchase are the normal case, so this is no longer rare.",
 "Refund netting is applied differently to the total and to categories; refunds land in the month received.",
 "Make the total the sum of clamped categories (simplest), or let a linked refund lower the purchase's month (owner question). Either way total == sum of rows.",
 "Numbers on one screen add up.","S","Monthly totals change slightly for months with stray refunds.","Re-run the test: spent == sum(categories).",["LOGIC-112","LOGIC-123"],"D-19"))
f.append(F("LOGIC-114","Partner's shared-budget spending counts in categories this phone no longer shares","DEFECT","LOW","HIGH",
 [(C+"Ledger.kt","partnerBudget","474-476"),(C+"Partner.kt","apply (budget)","300-310")],
 "AuditA03ScenarioTest.partnerBudgetFollowsMySharedCategories: ShareState.cats = {} and a partner budget item Groceries 120 EUR -> Dec spentCents = 12.000. countsHere filters partner entries by cats, partnerBudget does not; apply never reads the packet's 'cats'.",
 "After switching a category off the shared budget on one phone, the partner's spending in it from their own accounts keeps counting here, while their entries in shared accounts stop counting: the same category is half shared.",
 "partnerBudget lacks the sh.cats filter.",
 "Filter partnerBudget by data.share.cats (and/or sync cats both ways).","S","None.","Re-run the test: spent 0.",["LOGIC-101"],"D-22"))
f.append(F("LOGIC-115","Export: buys show as money in and sales as money out ('TRADE', untranslated); Totals sheet differs from Budget","DEFECT","LOW","HIGH",
 [(C+"Export.kt","rows","29-45"),(C+"Export.kt","typeName","49-59"),(C+"Export.kt","totals","85-89")],
 "AuditA03ScenarioTest.exportTradeSigns: buy 100 EUR -> TRADE:+10000, sale 120 EUR -> TRADE:-12000 (TRADE goes to 'else -> -1' but its amount is already signed). typeName has no TRADE case -> 'TRADE' in German files too. exportTotalsVsBudget: Totals sheet out 750 / in 10 EUR vs Budget spent 49,90 + recurring 700 EUR (trade fee 9,90 missing, refund not netted, calendar months). GOAL put-ins export as money out although goal money stays in the account (D-01).",
 "Anyone checking the export against the bank or the app sees depot money going the wrong way and totals that don't match Budget (C5).",
 "Sign table predates TRADE; Totals sheet re-derives spending from rows.",
 "TRADE: cents = amountCents, type 'Trade' (translated); leave GOAL rows out or export 0; build the Totals sheet from Ledger.monthStats (with a note when refunds/fees apply).",
 "Exports agree with the app.","S","Export format change (fine, no reader depends on it).","Re-run exportTradeSigns; compare Totals with monthStats.",["LOGIC-116","LOGIC-106"],"D-12"))
f.append(F("LOGIC-116","CSV export escapes formulas only in name, note and tags, not in category or account names (which a partner can set)","RISK","LOW","HIGH",
 [(C+"Export.kt","csv / safe","70-80"),(C+"Partner.kt","apply (accounts)","210-222")],
 "AuditA03ScenarioTest.exportCsvEscapesAllCells: account named '=HYPERLINK(\"http://x\",\"a\")' -> CSV cell '\"=HYPERLINK(\"\"http://x\"\",\"\"a\"\")\"' (quoted but not neutralised; Excel evaluates it). safe() is applied to title, note, tags only. Shared account names arrive from the partner's packet.",
 "A formula in an account or category name runs when the export is opened in Excel. Low likelihood (own data, paired partner), but the protection exists and is incomplete.",
 "safe() not applied to every text cell.","Apply safe() to every text cell (category, account, type too).","Complete CSV injection protection.","S","None.","Re-run the test.",["LOGIC-115"],None))
f.append(F("LOGIC-117","Bank CSV formats: comdirect ('Umsatz in EUR') rejected; old Volksbank debits (unnamed S/H column) imported as money in; '1,234' rejected","SUSPECTED_DEFECT","MEDIUM","MEDIUM",
 [(C+"BankCsv.kt","AMOUNT_COLS / parse","21, 34-58"),(C+"BankCsv.kt","amount","150-167")],
 "AuditA03ScenarioTest.csvFormats: header '\"Buchungstag\";\"Wertstellung (Valuta)\";\"Vorgang\";\"Buchungstext\";\"Umsatz in EUR\"' -> error=noHeader (exact column match, 'umsatz in eur' not listed). Old VR layout '...;\"Umsatz\";\" \"' with 'S' in the last column -> +23,45 (sign column found only when named 's/h' or 'soll/haben'). BankCsv.amount('1,234') = null. Header layouts are from knowledge of the banks' exports, not from real files here.",
 "The KDoc names comdirect and Volksbank as supported. If the layouts are as assumed, comdirect users can't import at all, and old-format Volksbank debits become money in (and with LOGIC-102, income).",
 "Exact header matching and a sign column recognised only by name.",
 "Match columns by prefix ('umsatz', 'betrag'); treat a last column whose values are only S/H as the sign column; accept 1,234 as thousands when the file's other amounts use '.' decimals. Add fixture files from real exports (owner can export one month).",
 "Import works for the banks it names.","S","Header heuristics could pick a wrong column; fixtures guard it.","Run parse on real exports from each bank.",["LOGIC-104","LOGIC-102"],"D-20"))
f.append(F("LOGIC-118","Bank notifications: '€1,234.56' read as 1,23 EUR; whole-euro amounts ('12 €') ignored; two equal payments on one day collapse into one","DEFECT","LOW","HIGH",
 [(C+"BankNotif.kt","AMOUNT / parse / Pending.key","39, 44-62, 61")],
 "AuditA03ScenarioTest.notificationAmounts: Sparkasse 'Kartenzahlung über 1.234,56 € bei MediaMarkt' -> -123456 (OK); Revolut 'You paid €1,234.56 at IKEA' -> -123 (1,23 EUR); N26 'Du hast 12 € an Max gesendet' -> null; key = pkg|date|amount|name, so a second identical coffee replaces the first (BankNotif.add).",
 "English-language apps (Revolut, Wise, PayPal in English) suggest a wrong amount for anything from 1.000; round-euro transfers are not offered; repeated equal purchases are offered once. The user still confirms each, so it's visible.",
 "Thousands group regex accepts only '.' or space; decimals mandatory; key has no time.",
 "Accept ',' as a thousands separator when a '.' decimal follows; make decimals optional when a currency sign is adjacent; add the notification's post time to the key.",
 "Correct suggestions.","S","Regex changes need the existing BankNotifTest plus these cases.","Re-run the test.",[],"D-20"))
f.append(F("LOGIC-119","Split on +: when the parts use up the whole amount, the split is silently dropped (one entry in the first category)","DEFECT","LOW","HIGH",
 [(C+"Tags.kt","addSplit","40-50"),(A+"ui/EntryExtras.kt","split rows","119-148"),(A+"ui/EntrySheet.kt","ok / save","1075-1082, 1306-1308")],
 "AuditA03ScenarioTest.splitEdges: 30 EUR in Shopping with parts Groceries 20 + Drugstore 10 -> one entry shop:3000. addSplit returns a plain addTx when rest <= 0; the sheet shows 'The parts add up to more than the payment' (also for 'equal') but Save stays enabled. 10,01 split into 3,33 + 3,33 sums exactly (OK).",
 "The user's split is lost without notice; all money lands in the first category.",
 "Fallback instead of refusal; UI doesn't block.",
 "Disable Save while rest <= 0 (text: 'Leave something for <first category> or remove a part'), or let rest 0 drop the first part.",
 "Splits are saved as shown.","S","None.","Re-run the test; check the sheet blocks Save.",[],"D-20"))
f.append(F("LOGIC-120","A favourite's fixed price is not converted when the main currency changes","DEFECT","LOW","HIGH",
 [(C+"Ops.kt","switchMainCurrency","531-587"),(C+"Favs.kt","Favourite","")],
 "AuditA03ScenarioTest.favouritePriceAfterCurrencySwitch: Deutschlandticket 58 EUR, switch main to USD at 1.10 -> favourite price 5800 (58 USD) while the limit became 1.100 USD.",
 "After a main-currency switch, one tap on the favourite logs the wrong amount. Same family as round 3 LOGIC-004 (fields added later are forgotten by the switch).",
 "switchMainCurrency converts a hand-kept list of fields.",
 "Convert favs.amountCents (and ShareState.budget amounts) in switchMainCurrency; add a reflective test that every Cents field of WalletData is either converted or explicitly exempt.",
 "Favourites stay right after a switch.","S","None.","Re-run the test.",[],"D-09"))
f.append(F("LOGIC-121","Same week, two numbers: week view 'Paid this week' 60 EUR vs week ring widget 'This week' 30 EUR","DEFECT","LOW","HIGH",
 [(C+"Calendar.kt","items / week / vsLastWeek","35-103"),(C+"WidgetData.kt","week","14-22")],
 "AuditA03ScenarioTest.weekViewVsWeekWidget: Monday shop 50, refund 20 (Shopping), Spotify BILL 10 -> MoneyCalendar week spent 6.000, WidgetData.week 3.000, Budget spent 3.000. The calendar counts BILLs and doesn't net refunds (refund shows as received); the widget nets refunds and leaves bills out. 'vs last week' uses the calendar rule. Neither applies the partner rule (countsHere).",
 "Two 'this week' figures for the same days (C5). 'vs last week' can say 'more than last week' only because a refund came in.",
 "Each surface walks entries itself.",
 "One core 'spent in range' function (same rules as monthStats: refunds netted, recurring shown separately, partner rule) used by the week view, vsLastWeek and the widget.",
 "Week figures agree with Budget.","S","Week view numbers change.","Re-run the test: equal figures.",["LOGIC-106"],"D-21"))
f.append(F("LOGIC-122","Formatting: Rounding 1 EUR shows small balances as '0 €' and never marks '≈'; non-euro currencies use their own separators, unlike the profile's 'German style always'","DESIGN_ISSUE","LOW","HIGH",
 [(C+"Money.kt","format","117-145"),(C+"Money.kt","Currency.ALL","17-80")],
 "AuditA03ScenarioTest.formatting: EURO 40 cents -> '0 €', -40 -> '0 €'; TEN 12,34 -> '12 €' (no ≈); TEN 1.234,56 -> '≈ 1.230 €'; USD -> '$1,234.50'; CHF -> \"1'234.50 CHF\"; JPY 1.234,56 yen -> '¥1,235'; 0 -> '0 €'.",
 "Profile §9: 'small balances are never rounded to 0' and '≈ when rounded'. With Rounding 1 € a 0,40 € balance shows 0 € with no marker. Profile §4: numbers always German style whatever the currency, but the code uses each currency's separators (since PR #8). Either the profile or the code is out of date.",
 "Rounding rules apply the 'never 0' guard only for TEN/HUNDRED.",
 "Show amounts under 1 unit exactly when rounding to whole units (or '≈ 0 €' with the marker); confirm the separator rule with the owner and update profile or code.",
 "Rounded figures never hide money.","S","Display only.","Re-run formatting with expectations from the owner's answer.",[],None))
f.append(F("LOGIC-123","Refund links: no cap at the purchase amount; a refund for a Family & friends purchase lowers Other; Edit many category change leaves the linked refund in the old category","DEFECT","LOW","MEDIUM",
 [(A+"ui/EntrySheet.kt","refundLeft / refundCat / fillRefund","181-199"),(C+"Ledger.kt","refundedFor / refundable","451-461"),(C+"Bulk.kt","setCategory","13-18")],
 "AuditA03ScenarioTest.refundEdges: refund 70 EUR linked to a 50 EUR purchase -> refundedFor 7.000 > 5.000 (core has no cap; the sheet pre-fills the rest but accepts more). A purchase in Family & friends gets refund category 'other' (refundCat) -> family stays 50, Other lowered. Bulk category shop->clothes on a refunded purchase -> clothes 40 EUR, shop 0, spent 0 (refund still nets Shopping).",
 "Linked refunds can lower the wrong category, or more than was spent, so category rows and limits drift from what really happened.",
 "Refund category is copied once at creation; no core validation.",
 "Cap refunds at refundLeft in core (Ops), keep refund category in step with the linked purchase (Bulk.setCategory and single edits update linked refunds), and treat a refund for a Family & friends purchase as money back in that category.",
 "Linked refunds stay consistent.","S","Small.","Extend RefundLinkTest with these cases.",["LOGIC-113"],"D-19"))
order={"HIGH":0,"MEDIUM":1,"LOW":2,"CRITICAL":-1}
f.sort(key=lambda x:(order[x["severity"]],x["id"]))
out={"audit_version":6,"baseline_commit":"16f780a","findings":f,"clusters":[]}
json.dump(out,open("/home/claude/repo/project-audit/agents/A03_LOGIC.json","w"),ensure_ascii=False,indent=1)
print(len(f))
