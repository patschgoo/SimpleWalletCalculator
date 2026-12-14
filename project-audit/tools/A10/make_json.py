import json
F=[]
def f(**k):
    base=dict(agent="A10",mockups=[],priority=None,final_status=None,status_reason=None)
    base.update(k); F.append(base)

f(id="RED-101",title="Ending a trip takes spending that was never paid from free money out of the trip's goal: purchases paid by another goal, and the partner's spending in a shared account",
  type="DEFECT",severity="MEDIUM",confidence="HIGH",
  locations=[{"path":"core/src/main/kotlin/app/simplewallet/core/Ledger.kt","symbol":"tripSpent / tripSpentNative","lines":"338-356"},
             {"path":"core/src/main/kotlin/app/simplewallet/core/Trip.kt","symbol":"end","lines":"105-133"},
             {"path":"core/src/main/kotlin/app/simplewallet/core/Goals.kt","symbol":"spend","lines":"401-417"}],
  evidence="tools/A10/A10RedTeam4Test.kt, evidence/A10/A10RedTeam4Test.txt. T1: Giro 3.000, goals 'Japan trip' 800 and 'Kamera' 500 set aside; trip started using Japan trip; Kamera bought with Goals.spend during the trip -> tripSpent=500 (tripLeft 300 although nothing came out of trip money); Trip.end -> used=500, Japan trip 800 -> 300, free money 1.700 -> 2.200 (should stay 1.700). T2 (paired): Paul's trip uses 'Urlaub' 1.000; Anna pays 400 groceries from the joint account at home; after one sync Paul's tripSpent=400 although Paul spent nothing; Trip.end takes 400 from Urlaub (1.000 -> 600). Cause: tripSpent sums every booked OUT since the start date minus refunds, with no Ledger.countsHere (partner) filter and no exclusion of Goals.isGoalSpend entries, and Trip.end then takes that sum from the ticked goal money. A refund during the trip for a purchase made before it (D-19 link) also lowers tripSpent, so that money ends up in the goal instead of free money.",
  problem="Trip money is set aside goal money. At the end of the trip the app quietly takes the wrong amount out of it: money a different goal already paid for is taken a second time, and so is money the partner spent at home. The goal shrinks, 'free to spend' grows by the same amount, and nothing tells the user. During the trip the trip budget 'left' is also too low by the same amount.",
  root_cause="tripSpent does not reuse the month-stats counting rules (countsHere, goal purchases, refund linking).",
  recommendation="In tripSpent/tripSpentNative: filter with countsHere (or Partner.isPartners), skip Goals.isGoalSpend entries, and count a linked refund only when its purchase is inside the trip. Simplest: one Ledger.spentBetween(from,to) used by tripSpent, the week view and monthStats (see ARC-005/LOGIC-121).",
  expected_benefit="Goal money survives trips intact; free money stays right; trip budget shows the user's own spending.",
  effort="S",regression_risk="Trip budget numbers change for users with shared accounts or goal purchases during trips; GoalSheetTripTest must stay green.",
  verification="Run A10RedTeam4Test.tripEndTakesGoalPurchaseTwice / tripEndTakesPartnersSpending: after the fix Japan trip stays 800 and free stays 1.700; Urlaub stays 1.000.",
  related=["LOGIC-103","LOGIC-114","ARC-005","LOGIC-121"],decision_ref="D-22")

f(id="RED-102",title="Year review: 'Your money went down by' counts money invested this year as a loss (net worth uses today's shares for every month)",
  type="DEFECT",severity="MEDIUM",confidence="HIGH",
  locations=[{"path":"core/src/main/kotlin/app/simplewallet/core/Review.kt","symbol":"year (worthByMonth, worthStart)","lines":"118-125"},
             {"path":"core/src/main/kotlin/app/simplewallet/core/Ledger.kt","symbol":"totalOn / stocksValue","lines":"108, 290-294"}],
  evidence="A10RedTeam4Test.yearReviewWorthWithStockBuy: depot with 10.000 cash on 1 Jan, 50 shares bought at 100 on 5 Oct (Stocks.buy), price unchanged. Review.year: worthStart=15.000, Jan-Sep 15.000, Oct-Dec 10.000, grewCents=-5.000. Real net worth was 10.000 all year. totalOn(date) adds stocksValue(a) = today's holdings x today's price to the cash balance as of [date]; since PR #73 a buy is a TRADE entry that lowers depot cash on its date, so before the buy both the cash and the shares are counted.",
  problem="With trades and savings plans (D-15), every euro invested this year makes the year review say the money went down by that amount, and the net-worth line shows a drop on the buy date. A 200 EUR/month savings plan shows ~2.400 EUR 'loss' for a year in which nothing was lost. The headline card of the year review is wrong for anyone using the depot.",
  root_cause="totalOn mixes dated cash with undated (current) stock holdings.",
  recommendation="Compute holdings as of the date: current shares minus TRADE share deltas after the date (Trade.shares), valued at the trade price or the current price. Simplest: value the depot as cash + cost basis replayed by date, or leave stocks out of the year line and say so.",
  expected_benefit="Year review tells the truth for depot users; the net-worth line has no false drops.",
  effort="S",regression_risk="Year review numbers for depot users change; ReviewTest/Review2Test need a case with trades.",
  verification="A10RedTeam4Test.yearReviewWorthWithStockBuy: after the fix worthByMonth is flat at 10.000 and grewCents = 0.",
  related=["LOGIC-109"],decision_ref="D-17")

f(id="RED-103",title="Partner entries shown as mine on personal surfaces: the month/year review's 'Your biggest buy' and the Recent names on +",
  type="DEFECT",severity="LOW",confidence="HIGH",
  locations=[{"path":"core/src/main/kotlin/app/simplewallet/core/Review.kt","symbol":"biggest","lines":"75-77"},
             {"path":"core/src/main/kotlin/app/simplewallet/core/Favs.kt","symbol":"recent","lines":"34-44"}],
  evidence="A10RedTeam4Test.monthReviewBiggestIsPartnersUncountedEntry: Paul shares no budget categories; Anna buys 'Annas Laptop' 899 from the joint account; after sync Paul's monthStats spent=20 (the laptop is not counted, countsHere) but Review.month.biggest = 'Annas Laptop' 899. Review.biggest filters l.booked without countsHere. Favs.recent filters only sourceId == null, so partner entries (sid set, sourceId null) appear as Recent chips on + and a tap fills the joint account and the partner's category.",
  problem="The month story says 'Your biggest buy: Annas Laptop' while its own spending total excludes it; + suggests the partner's purchases as the user's recent names.",
  root_cause="New surfaces filter Ledger.booked directly instead of the partner-aware rule.",
  recommendation="Use countsHere in Review.biggest (and Review.year's biggest); skip Partner.isPartners entries in Favs.recent.",
  expected_benefit="Reviews and suggestions describe the user's own money.",effort="S",regression_risk="None notable.",
  verification="Re-run the test: biggest = 'Bäcker' 20.",related=["LOGIC-114","ARC-009"],decision_ref="D-22")

f(id="RED-104",title="Year review 'Under your limit in X of Y months' re-judges every past month with today's limit and today's recurring rule",
  type="DESIGN_ISSUE",severity="LOW",confidence="HIGH",
  locations=[{"path":"core/src/main/kotlin/app/simplewallet/core/Ledger.kt","symbol":"limitFor / MonthStats.countsRecurring","lines":"513, 521-528"},
             {"path":"core/src/main/kotlin/app/simplewallet/core/Review.kt","symbol":"year withLimit","lines":"115"}],
  evidence="A10RedTeam4Test.yearReviewUsesTodaysLimitForPastMonths: March 2026 spending 500 + rent 700, limit 800: with 'count recurring' off -> under 11/11 months; with today's default (ON since PR #90) -> 10/11. limitFor returns s.monthlyLimitCents for every past month and countsRecurring reads today's setting.",
  problem="You decided (D-07) to count recurring payments in the limit from 14 Dec. That also rewrites history: months you stayed under now show as over in the year review, and raising the limit after the 'raise it?' prompt makes earlier months look better than they were. Keep it or store the limit per month?",
  root_cause="No per-month record of limit or counting rule.",
  recommendation="Owner question. If history should hold: store {limit, countsRecurring} per budget month at month end (wrap-up already runs then) and use it for past months.",
  expected_benefit="Year review reflects what the user actually saw each month.",effort="M",regression_risk="Budget history screens would also change; needs migration of past months (assume today's values).",
  verification="Toggle the setting; past months' over/under must not change.",related=["LOGIC-112"],decision_ref="D-07")

f(id="RED-105",title="Contract badges: term end drifts to the 28th after a month-end roll-over; 'Price up' fires on variable 'Ask me first' bills",
  type="DEFECT",severity="LOW",confidence="HIGH",
  locations=[{"path":"core/src/main/kotlin/app/simplewallet/core/Contracts.kt","symbol":"status / priceRise","lines":"27-33, 45-53"}],
  evidence="A10RedTeam4Test.contractEndDrift: end 31 Jan, renew 1 month: on 1 Feb end=28 Feb, on 1 Mar end=28 Mar (should be 31 Mar), 1 Apr end=28 Apr (should be 30 Apr): end = end.plusMonths(n) repeatedly loses the 31st. priceUpOnVariableBill: 'Strom' with ask=true booked 87,00 then 91,00 -> priceRise=4,00 ('Price up +4,00' badge in red on the recurring card).",
  problem="The card says the contract ends and must be cancelled by the 28th when it really runs to the 31st (harmless direction, but wrong text). Electricity, phone usage and other variable bills get a red 'Price up' badge whenever this month's bill is higher than last month's, so the badge loses its meaning.",
  root_cause="Iterative plusMonths; priceRise does not know which payments have a fixed price.",
  recommendation="status: end = contractEnd.plusMonths(k * renew) from the original date. priceRise: skip r.ask payments (or compare against the recurring amount the user set).",
  expected_benefit="Correct dates; 'Price up' only for real price rises.",effort="S",regression_risk="ContractsTest cases need the new expectation.",
  verification="Re-run the two tests.",related=[],decision_ref="D-20")

f(id="RED-106",title="'I guessed the bills' notification is posted when the app opens (while you look at Home), and stays in the shade after you check the bills in the app",
  type="DESIGN_ISSUE",severity="LOW",confidence="MEDIUM",
  locations=[{"path":"app/src/main/java/app/simplewallet/WalletViewModel.kt","symbol":"refreshDay","lines":"410-432"},
             {"path":"app/src/main/java/app/simplewallet/BillsNote.kt","symbol":"post / cancel","lines":"34-76"},
             {"path":"app/src/main/java/app/simplewallet/ui/CashBills.kt","symbol":"GuessedBillsHost","lines":"255-262"}],
  evidence="Source (rung 5). Recurring/planned cash payments are booked only in refreshDay (app start/resume; no background booking: Reminders.check only reads), and BillsNote.post is called right there for each new guess. BillsNote.cancel is called only from MainActivity.handle (note tapped) and the Later action; resolving the guess in the app (Home card, bills sheet, editing or deleting the entry) never cancels the note.",
  problem="You decided (D-14) on an Android note for cash payments booked while you were away. Because booking happens when the app opens, the note appears at the moment you are already looking at the app, and it then lingers after you confirm the bills on Home. Its intent (tell me while I'm away) is not met. Keep it, or post it from the daily reminder alarm and cancel it when the guess is resolved?",
  root_cause="Booking is foreground-only; note lifecycle not tied to the guess state.",
  recommendation="Cancel BillsNote for an entry whenever its bills mark leaves GUESS (in vm.set or Ops.setBills callers). Optional: let the daily reminder (Reminders.check) post the note for payments due today in a counted cash account without booking them.",
  expected_benefit="No stale notes; the note means something.",effort="S",regression_risk="Low.",
  verification="On a phone: book a recurring cash payment by opening the app, confirm on Home, the note must disappear.",related=["SEC-005"],decision_ref="D-14")

f(id="RED-107",title="Shares field reads '0.125' or '2.500' as 125 or 2.500 shares",
  type="RISK",severity="LOW",confidence="HIGH",
  locations=[{"path":"app/src/main/java/app/simplewallet/ui/Sheets.kt","symbol":"parseShares","lines":"275-283"},
             {"path":"app/src/main/java/app/simplewallet/ui/Trades.kt","symbol":"Buy/Sell inputs","lines":"199, 234-240"}],
  evidence="Source (rung 5): with no comma, Regex('^\\\\d{1,3}(\\\\.\\\\d{3})+$') treats the dot as a thousands separator, so '0.125' -> '0125' -> 125.0 and '2.500' -> 2500.0. The input filter keeps '.' and ','. Fractional share counts with three decimals are common for savings plans, and broker apps and English keyboards show them with a dot.",
  problem="A buy of 0.125 shares becomes 125 shares at the typed price. The button text ('Buy 125 ETF') shows it and a large buy is blocked when depot cash is short unless 'top up' is on, so it is likely but not certain to be noticed; a sale is capped at the shares held.",
  root_cause="Ambiguous dot handling.",
  recommendation="When there is no comma and the part before the dot is '0' or the number has a fractional-looking pattern, treat the dot as decimal; or show '= 125 shares' in big text under the field. Simplest: treat a single dot as decimal in the shares field only (share counts above 999 are rare).",
  expected_benefit="No 1000x trades from a dot.",effort="S",regression_risk="'1.000' shares would read as 1,0 under the simplest rule; mention in the hint.",
  verification="Unit test parseShares (move it to core).",related=[],decision_ref="D-15")

f(id="RED-108",title="Buys, sales and dividends are always dated today and can't be edited afterwards",
  type="DESIGN_ISSUE",severity="LOW",confidence="HIGH",
  locations=[{"path":"app/src/main/java/app/simplewallet/ui/Trades.kt","symbol":"TradeSheet","lines":"227-284"},
             {"path":"app/src/main/java/app/simplewallet/ui/EntrySheet.kt","symbol":"tradeTx redirect","lines":"274-278"}],
  evidence="Source (rung 5): Stocks.buy/sell/dividend are called with vm.today; the sheet has no date field; opening a TRADE entry from Recent/Entries redirects to the stock page, so the date can never be changed.",
  problem="A dividend paid on 30 Dec and logged on 2 Jan counts in the wrong year ('Dividends this year', export, year review); fees and tax land in the wrong budget month; setting up an existing depot puts all history on one day.",
  root_cause="Trade sheet built without the date pill the + sheet has.",
  recommendation="Add the same date pill as on + (default today) to Buy/Sell/Dividend; allow changing a trade's date from the stock page history.",
  expected_benefit="Correct yearly dividend figures and month spending.",effort="S",regression_risk="Stocks.undo must still find the trade; savings plan unaffected.",
  verification="Log a dividend dated last year; Dividends this year excludes it.",related=["RED-102","LOGIC-115"],decision_ref="D-15")

f(id="RED-109",title="Split (and a favourite's fixed price) disappear on + during a trip abroad, because + starts in the trip currency",
  type="DESIGN_ISSUE",severity="LOW",confidence="HIGH",
  locations=[{"path":"app/src/main/java/app/simplewallet/ui/EntryExtras.kt","symbol":"canSplit, Same price chip","lines":"77, 108"},
             {"path":"core/src/main/kotlin/app/simplewallet/core/PlusCurrency.kt","symbol":"start","lines":"23"},
             {"path":"app/src/main/java/app/simplewallet/ui/EntrySheet.kt","symbol":"fillFav","lines":"174-179"}],
  evidence="Source (rung 5): PlusCurrency.start returns the trip currency in travel mode, autoCur sets f.foreign; canSplit requires f.foreign == null; fillFav fills the amount only when foreign == null; the 'Same price each time' chip needs foreign == null. Same with 'New entries start in' = shown/last/fixed in another currency.",
  problem="The trip is where shared restaurant bills and mixed shopping happen most, but Split is not offered at all while travelling; a favourite with a price fills no amount. Nothing says why.",
  root_cause="Split and favourites were built for main-currency entries only.",
  recommendation="Allow split for foreign entries (split the typed foreign amount, convert each part with the same rate), or at least show the Split chip disabled with 'Split works in EUR only'.",
  expected_benefit="Split usable on trips.",effort="M",regression_risk="Split + fx rounding: parts must add up to the converted total.",
  verification="Travel mode with JPY: Split chip shown and parts saved with fx.",related=["LOGIC-119","LOGIC-120"],decision_ref="D-20")

d={"audit_version":6,"baseline_commit":"16f780a","findings":F,"clusters":[
 {"id":"RC-RED-1","title":"New read paths filter Ledger.booked themselves instead of one partner/refund/goal-aware 'spent' rule","finding_ids":["RED-101","RED-103","LOGIC-114","LOGIC-112","ARC-005","LOGIC-121","LOGIC-113"],"fundamental_fix":"One Ledger.spentBetween(from, to) that applies countsHere, goal purchases and refund links, used by monthStats, week view, widget, trip and reviews.","fixes_made_unnecessary":["RED-101 partner part","RED-103 review part","LOGIC-121"]}]}
json.dump(d,open('/home/claude/repo/project-audit/agents/A10_RED_TEAM.json','w'),ensure_ascii=False,indent=1)
