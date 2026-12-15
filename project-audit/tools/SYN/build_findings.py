#!/usr/bin/env python3
"""SYN round 4: merge agents/*.json into FINDINGS.json with priority, final_status, status_reason, clusters."""
import json, glob, os, sys
ROOT = os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
SHIFTED = {"LOGIC-114", "DATA-004", "DATA-005", "DATA-010", "DATA-012", "DATA-013", "DATA-014"}

C, P, U, R, M = "CONFIRMED", "PARTIALLY_CONFIRMED", "UNVERIFIED", "REJECTED", "MERGED"
# id: (status, priority, reason, {field overrides})
O = {
 # RC-01 partner identity
 "SEC-001": (C, "P0", "Reproduced by A07 and re-run by A10 and SYN (A07PartnerSecTest). Cross-phone silent move of all entries; D-22 names this class a defect.", {}),
 "DATA-003": (C, "P0", "Reproduced (A12 P6, A07 repairAfterRemove; total 5.910 -> 7.770). PartnerUi always runs Partner.remove before join, so any repeat pairing hits it; likely after the vague failure messages (UX-008). Canonical for SEC-004.", {}),
 "SEC-004": (M, "P0", "MERGED into DATA-003: same mechanism (new share ids on re-pair duplicate the shared account).", {}),
 "DATA-001": (C, "P0", "Reproduced (A12 P1, A10 re-run). Needs a non-default 'This month'/'Balances' restore while paired, but deletes history on the other phone with no warning.", {}),
 "LOGIC-101": (C, "P0", "Reproduced by A03, A10, SYN (bulkDeleteOfReadOnlyEntryDoesNotDeletePartnersLend). Single edit blocks ro, Edit many does not; delete travels to the partner.", {}),
 "DATA-002": (C, "P1", "Reproduced (A12 P2). Rare trigger (older full restore while paired, then a new entry), but silent overwrite of a private entry.", {}),
 "DATA-004": (C, "P2", "Reproduced (A12 P3). Field order in the agent JSON was shifted; repaired by SYN.", {"decision_ref": "D-22"}),
 "DATA-005": (C, "P2", "Reproduced (A12 P4). Needs equal stamps after a clock correction; rare. Field order repaired by SYN.", {"decision_ref": "D-22"}),
 "SEC-006": (C, "P2", "Proven from code and A07 test; one future-clock packet freezes the shared budget.", {}),
 "DATA-012": (C, "P3", "Reproduced (A12 P9); only for a shared foreign-currency account. Field order repaired by SYN.", {"decision_ref": "D-22"}),
 "LOGIC-114": (C, "P3", "Reproduced (A03 partnerBudgetFollowsMySharedCategories). Field order repaired by SYN.", {"decision_ref": "D-22"}),
 "RED-103": (C, "P3", "Reproduced by A10 (T4).", {}),
 "UX-008": (C, "P2", "Source read (rung 5). Kept MEDIUM because vague failures push users into Remove + pair again, the DATA-003 path.", {}),
 "SEC-007": (P, "P3", "Mechanism confirmed (20-bit pictures, no FLAG_SECURE on QR, Nearby accepts by name); packets stay sealed, so impact is sync denial or a deliberate in-person swap only.", {}),
 "SEC-011": (C, "P3", "Measured on desktop JVM (A07PerfTest); phone timing unknown. Matters only with very large shared histories.", {}),
 "SEC-003": (P, "P3", "Source only. Depends on whether the owner picks the same folder for both, and A04 found the auto-backup path warns daily when the folder is gone, so 'silent' is overstated.", {"confidence": "LOW"}),
 "PROD-203": (C, "P2", "Confirmed by A05 test 2 and A12 sim (goalWithinAccount on the joint account). Owner design question under D-22. Canonical for DATA-011.", {}),
 "DATA-011": (M, "P2", "MERGED into PROD-203: same cause (set-aside and goal money do not travel with a shared account).", {}),
 "LOGIC-103": (C, "P1", "Reproduced (A03 w3b, A12 P5, SYN re-run). Likely for any couple whose salary lands in the joint account. Canonical for DATA-006.", {}),
 "DATA-006": (M, "P1", "MERGED into LOGIC-103: partner money-in fills this phone's payday goals; the unknown-category path is also covered by LOGIC-102's fix.", {}),
 # RC-03 no category = income, imports
 "LOGIC-102": (C, "P1", "Reproduced (A03 w3, A12 R2/sim seed 2, SYN re-run). Watchlist item QA-1 regressed through new paths. Canonical for DATA-007.", {}),
 "DATA-007": (M, "P1", "MERGED into LOGIC-102: same rule (category null counts as income) on the CSV path.", {}),
 "LOGIC-104": (C, "P2", "Reproduced (csvImportSkipsIncomingMove). Worse than filed: the import list shows only 40 lines (see SYN-101).", {}),
 "LOGIC-117": (U, "P3", "Bank header formats are from memory, not from real export files. Needs a real comdirect/Volksbank file.", {}),
 "LOGIC-118": (C, "P3", "Reproduced (notificationAmounts). Feature is off by default.", {}),
 "SEC-008": (C, "P2", "Reproduced ('Aral Tankstelle' -> null). Fuel payments are common in Germany; feature off by default.", {}),
 "PROD-206": (C, "P3", "Source read. Not the declined per-shop memory (D-12): this is per bank app. Owner choice.", {}),
 "ARC-003": (C, "P2", "Source read and red-team confirmed; listener reads prefs, app reads settings.", {}),
 # RC-02 month definitions
 "LOGIC-106": (C, "P1", "Reproduced (paydayStartGapNumbers, monthlyGoalWithPaydayStart, reviewVsBudget). Owner knew about wrap-up/Goals/Coming up; review, export, raise-limit and alerts are new. Canonical for PROD-204 and ARC-009.", {}),
 "PROD-204": (M, "P1", "MERGED into LOGIC-106: same root cause (two month definitions).", {}),
 "ARC-009": (M, "P1", "MERGED into LOGIC-106: Review month card mixes the two month definitions.", {}),
 "ARC-001": (C, "P1", "Reproduced (A01 probe [1,1,1]; A03 budgetAlertSentOncePerMonthWithPaydayStart). One-line fix, noisy for anyone who sets a payday month start. Canonical for LOGIC-105.", {}),
 "LOGIC-105": (M, "P1", "MERGED into ARC-001: identical mechanism, found independently.", {}),
 "DATA-010": (C, "P2", "Reproduced (A12 MonthStartBackup: 555,66 -> 440,26). Field order repaired by SYN.", {"decision_ref": "D-20"}),
 "ARC-007": (C, "P3", "Source read. One-time dialog; leak only with Hide amounts on.", {}),
 "RED-104": (C, "P3", "Reproduced (A10 T5). Design choice, low impact; not on the decision page.", {}),
 # RC-04 cash drift
 "DATA-008": (C, "P1", "Reproduced in all 5 simulation seeds and by R1; D-14 says silent drift is a defect. Canonical for LOGIC-107.", {}),
 "LOGIC-107": (M, "P1", "MERGED into DATA-008: same lossy reversal of bills on delete (Ops.undoBills).", {}),
 "LOGIC-108": (C, "P1", "Reproduced (cashIncomeSavedToBankKeepsCount, partnerEntryIntoSharedCountedCash). Silent drift (D-14).", {}),
 "DATA-009": (C, "P2", "Reproduced (A12 partner checks, A05 test 2). Canonical for PROD-202.", {}),
 "PROD-202": (M, "P2", "MERGED into DATA-009 (and LOGIC-108 for partner entries into shared cash): same symptom on the partner path.", {}),
 "RED-106": (C, "P3", "Source read (rung 5).", {}),
 # RC-05 linked entries
 "ARC-011": (C, "P2", "Source read; the structural cause of ARC-002, LOGIC-111, LOGIC-119, LOGIC-123. Fix incrementally by moving the save rules into core.", {}),
 "ARC-002": (C, "P2", "Reproduced (A01 probe; A03 bulkMoveOfIncomeKeepsSavingsPartConsistent). Canonical for LOGIC-110.", {}),
 "LOGIC-110": (M, "P2", "MERGED into ARC-002: same Edit many account-move gap.", {}),
 "LOGIC-111": (C, "P2", "Reproduced (deletingBorrowRemovesPayback: Free after bills -500).", {}),
 "LOGIC-109": (C, "P2", "Reproduced (tradeUndoOrderDoesNotCreateShares).", {}),
 "LOGIC-119": (C, "P2", "Reproduced (splitEdges). Silent change of what was typed.", {}),
 "LOGIC-123": (P, "P3", "Cap and Family & friends parts reproduced; the Edit many part is source only.", {}),
 "PROD-205": (C, "P2", "Reproduced (A05 test 3). Same gap round 3 PROD-103 closed for lending, now open for borrowing.", {}),
 "LOGIC-120": (C, "P3", "Reproduced. decision_ref corrected from D-09 (currency favourites) to D-21 (entry favourites).", {"decision_ref": "D-21"}),
 "RED-109": (C, "P3", "Source read (rung 5).", {}),
 "RED-107": (C, "P2", "Source read; typing 0.125 shares gives 125. Visible at once, but easy to miss on a savings plan.", {}),
 "RED-105": (C, "P3", "Reproduced (A10 T6, T7).", {}),
 "RED-108": (C, "P3", "Source read; owner design question (D-15).", {}),
 # RC-06 spent rules
 "LOGIC-112": (C, "P2", "Reproduced (3 tests). Impact grew because D-07 default is now ON. Owner question on shared payments.", {}),
 "LOGIC-113": (C, "P2", "Reproduced (categoryRowsAddUpToSpent). Needs the owner's refund-month rule.", {}),
 "LOGIC-121": (C, "P2", "Reproduced (weekViewVsWeekWidget: 60 vs 30). Canonical for ARC-005. The DEFECT is the disagreement; which number is right is an owner rule.", {}),
 "ARC-005": (M, "P2", "MERGED into LOGIC-121: same three-way disagreement.", {}),
 "LOGIC-115": (C, "P3", "Reproduced (exportTradeSigns).", {}),
 "RED-101": (C, "P2", "Reproduced (A10 T1, T2).", {}),
 "RED-102": (C, "P2", "Reproduced (A10 T3). The year review tells the user they lost money they invested.", {}),
 "PROD-201": (C, "P1", "Reproduced (A05 test, SetupScreen.kt:223 text vs default limitCountsRecurring=true). Severity lowered HIGH->MEDIUM by red team (fresh installs only), but P1: the partner's new phone is exactly a fresh install, and the fix is one line.", {"severity": "MEDIUM"}),
 "LOGIC-122": (C, "P3", "Reproduced. Owner question (profile 4 vs code), not a defect.", {}),
 # RC-07 help/settings/product
 "PROD-208": (C, "P2", "Confirmed by A04 and A05 independently. Canonical for UX-002 (incl. long-press discoverability).", {}),
 "UX-002": (M, "P2", "MERGED into PROD-208: same gap; the long-press hint is part of PROD-208's fix.", {}),
 "PROD-210": (C, "P3", "Counts verified by grep. D-03 cost: owner question. Canonical for UX-016.", {}),
 "UX-016": (M, "P3", "MERGED into PROD-210: where bank features live is part of the Settings filing question.", {}),
 "PROD-212": (P, "P3", "Chips row measured by A04 (UX-011: 3 rows in German); refund row always on Received confirmed in source.", {}),
 "PROD-211": (C, "P3", "Opportunity; owner question (D-18 pick).", {}),
 "PROD-213": (C, "P3", "Opportunity; not on the decision page (low value now).", {}),
 "UX-014": (C, "P3", "Source read.", {}),
 "PROD-209": (P, "P3", "Mechanism true, but no stated Play Store plan; policy points not fetched. Type kept RISK, severity HIGH->MEDIUM, conditional on the owner's answer.", {"severity": "MEDIUM", "confidence": "MEDIUM"}),
 "PROD-214": (C, "P1", "Process risk confirmed by the 25 reproducible core defects and an untested app layer. Phrased as an owner question (it touches the owner's merge rule, profile 7).", {}),
 "PROD-207": (P, "P3", "Source read; MEDIUM confidence, cosmetic.", {}),
 # RC-08 background surfaces
 "ARC-010": (C, "P3", "Structural; enabler for RC-08. No rewrite recommended.", {}),
 "ARC-004": (C, "P2", "Probe shows read() hides skipped entries; background job has no recovery guard.", {}),
 "SEC-005": (C, "P2", "Source read; round 3 PERF-3 still open with more actions. Canonical for ARC-012.", {}),
 "ARC-012": (M, "P2", "MERGED into SEC-005: same exported-activity extras; 'Looks right' ignoring App lock is part of the fix.", {}),
 "ARC-006": (C, "P3", "Source read.", {}),
 "ARC-008": (C, "P3", "Design question under D-10/D-03.", {}),
 "SEC-012": (C, "P3", "Measured parse cost (A07PerfTest).", {}),
 "ARC-013": (C, "P3", "Source scan.", {}),
 "UX-018": (C, "P3", "Source read.", {}),
 # backups
 "SEC-002": (C, "P1", "Mechanism confirmed (no cap on embedded receipts; 20,000,000-byte restore cap; lock adds ~33 %). Type DEFECT->RISK (feature from 14 Dec, nothing fails yet); HIGH kept: the lost-phone restore is the one moment a backup must work.", {"type": "RISK"}),
 "DATA-014": (P, "P3", "Static check of prune vs safety-copy lifetimes.", {}),
 "SEC-010": (C, "P3", "Reproduced (A07, A12). Canonical for DATA-013.", {}),
 "DATA-013": (M, "P3", "MERGED into SEC-010: same damaged-header handling.", {"decision_ref": "D-17"}),
 "SEC-009": (C, "P3", "Reproduced (exportCsvEscapesAllCells). Canonical for LOGIC-116.", {}),
 "LOGIC-116": (M, "P3", "MERGED into SEC-009: same CSV formula escaping gap.", {}),
 # RC-09 German text / layout rules
 "UX-001": (C, "P2", "Measured with Inter (rung 4). The cut words are the pairing safety check.", {}),
 "UX-003": (C, "P2", "A04GlossaryTest (6 real hits). Owner glossary.", {}),
 "UX-004": (P, "P3", "Dialog width estimated (264 dp).", {}),
 "UX-005": (C, "P3", "Measured (rung 4).", {}),
 "UX-006": (C, "P3", "Measured (rung 4).", {}),
 "UX-007": (C, "P3", "Source read.", {}),
 "UX-009": (C, "P3", "Source read; owner layout rule.", {}),
 "UX-010": (C, "P3", "Measured (rung 4).", {}),
 "UX-011": (C, "P3", "Subjective; measured.", {}),
 "UX-012": (U, "P3", "Suspected from source; not measured.", {}),
 "UX-013": (C, "P3", "Measured (rung 4).", {}),
 "UX-015": (C, "P3", "Contrast measured; owner's look (D-20).", {}),
 "UX-017": (U, "P3", "LOW confidence: launcher font unknown; Inter results are an upper bound.", {}),
 "UX-019": (C, "P2", "Opportunity that would have caught UX-003; cheap.", {}),
 "UX-020": (C, "P3", "Measured at font 1.3 (rung 4).", {}),
 # SYN
 "SYN-101": (C, "P2", "SYN source read (ExportImport.kt:333-355).", {}),
 "SYN-102": (C, "P1", "SYN re-run: 399 tests, 25 failing probes, 335 product tests green (evidence/SYN/rerun_summary.txt).", {}),
}

CL = [
 ("RC-01", "Partner sync has no stable idea of which phone and which pairing an entry belongs to",
  ["SEC-001","DATA-003","SEC-004","DATA-001","DATA-002","LOGIC-101","DATA-004","DATA-005","SEC-006","DATA-012","LOGIC-114","RED-103","UX-008","SEC-011","SEC-007","PROD-203","DATA-011"],
  "Give each pairing a generation id and each shared entry an owner + origin that survives restore, unpair and re-pair; on restore or re-pair do a full re-sync handshake (exchange full lists, match by sid, never delete what the other side did not explicitly tombstone); reject edits/deletes of entries this phone does not own; treat 'stop sharing' as an explicit message, not an absence.",
  ["SEC-004","DATA-001","DATA-002","DATA-004","LOGIC-101"]),
 ("RC-02", "Two month definitions: the budget month (month start) and the calendar month",
  ["LOGIC-106","PROD-204","ARC-009","ARC-001","LOGIC-105","DATA-010","ARC-007","RED-104"],
  "One core function (BudgetPeriod) answers 'which month is this date in' for every surface: wrap-up, goals, review, alerts, Coming up, export, partial backups, raise-limit prompt, widgets. Add a test that greps for YearMonth.from(today) outside BudgetPeriod.",
  ["ARC-001","LOGIC-105","ARC-009","PROD-204","DATA-010","ARC-007"]),
 ("RC-03", "Money in with no category counts as income",
  ["LOGIC-102","DATA-007","LOGIC-103","DATA-006","SYN-101","LOGIC-104"],
  "Change Goals.isIncome so only an explicit Income-type category counts (migrate truly old null entries once to Income), and make every new path (CSV, notification, partner) set 'Other money in' when unsure. Payday filling only from this phone's own entries.",
  ["DATA-007","DATA-006"]),
 ("RC-04", "Cash bill counts are changed by a reverse-apply that can't know what happened since",
  ["DATA-008","LOGIC-107","LOGIC-108","DATA-009","PROD-202","RED-106"],
  "When bills can't be followed exactly (delete after the change was spent, no bills given, partner entry), don't guess silently: mark the cash account 'count not sure' with the difference and let the existing Home cash card ask. One core rule: any balance change without bills creates an unsure mark.",
  ["LOGIC-107","PROD-202"]),
 ("RC-05", "Rules for linked entries live in the + sheet's save code, not in core",
  ["ARC-011","ARC-002","LOGIC-110","LOGIC-111","LOGIC-109","LOGIC-119","LOGIC-123","PROD-205","LOGIC-120","RED-109","RED-107","RED-108","RED-105"],
  "Move EntrySheet.save's linked-entry rules (savings part, owed, refund link, split, borrow/payback, trades) into core Ops functions with tests; make Edit many, delete and partner apply call the same functions.",
  ["ARC-002","LOGIC-110","LOGIC-111","LOGIC-123"]),
 ("RC-06", "Each surface walks entries itself to decide what 'spent' means",
  ["LOGIC-112","LOGIC-113","LOGIC-121","ARC-005","LOGIC-115","RED-101","RED-102","PROD-201","LOGIC-122"],
  "One core definition of spent/received/counted per period (Ledger.monthStats extended to any date range), used by week view, widgets, export, trip end and review; owner fixes the open rules (refund month, shared recurring, week).",
  ["ARC-005","LOGIC-121","LOGIC-115","RED-101"]),
 ("RC-07", "Features grow faster than Help, Settings filing and phone testing",
  ["PROD-214","PROD-208","UX-002","PROD-210","UX-016","PROD-212","PROD-211","UX-014","PROD-209","SYN-102"],
  "A short 'finish' step per feature: Help answer, place in Settings by purpose, a core test, and a phone check on a CI build before the next feature.",
  ["UX-002","UX-016"]),
 ("RC-08", "Background surfaces bypass the app layer and keep side state outside wallet.json",
  ["ARC-010","ARC-003","ARC-004","SEC-005","ARC-012","ARC-006","ARC-008","SEC-012","SEC-003","UX-018"],
  "A small shared 'WalletRepository' used by widgets, receivers, auto backup and the activity: reads with readReport and day processing, owns side flags (bank notifications), validates intent extras.",
  ["ARC-003","ARC-004","ARC-006","SEC-012"]),
 ("RC-09", "Owner layout and glossary rules are not enforced by tests",
  ["UX-001","UX-003","UX-004","UX-005","UX-006","UX-007","UX-009","UX-010","UX-011","UX-013","UX-015","UX-017","UX-019","UX-020"],
  "Extend GermanTextTest with the glossary and core texts (UX-019) and add a text-fit check with Inter for every row/pill string in German at 360 dp.",
  ["UX-003"]),
]

SYN = [
 {"id":"SYN-101","agent":"SYN","title":"Bank CSV import: only the first 40 lines can be seen, none can be unticked, and unknown money in is labelled 'Money in' while it is saved as income",
  "type":"DESIGN_ISSUE","severity":"MEDIUM","confidence":"HIGH",
  "locations":[{"path":"app/src/main/java/app/simplewallet/ui/ExportImport.kt","symbol":"import preview","lines":"333-355"}],
  "evidence":"items.sortedByDescending{...}.take(40) (line 333); 'and %1$s more' (line 350); SaveButton applies BankCsv.plan for all lines (352-354); the subtitle shows tr(\"Money in\") when categoryId is null and cents > 0 (line 341), while Goals.isIncome treats null as income (Goals.kt:441).",
  "problem":"A statement of 2-3 months has 100+ lines. The user can't see or untick most of them, can't stop a known transfer being booked again (LOGIC-104), and is told 'Money in' for lines that will count as income and fill payday goals (LOGIC-102).",
  "root_cause":"Preview built as a summary, not as a review list; RC-03.",
  "recommendation":"Show every line in a scrolling list with a tick per line (skipped ones unticked), and show unknown money in as 'Other money in' (after the LOGIC-102 fix it really is).",
  "expected_benefit":"The user can trust an import of a whole statement.","effort":"S",
  "regression_risk":"Low; UI only.","verification":"Import a 60-line CSV: all 60 visible, untick 2, 58 added.",
  "related":["LOGIC-102","LOGIC-104","RC-03"],"mockups":[],"decision_ref":"D-20"},
 {"id":"SYN-102","agent":"SYN","title":"The audit's ~60 probe tests are a ready regression suite; 25 of them fail today and would turn green as the fixes land",
  "type":"OPPORTUNITY","severity":"HIGH","confidence":"HIGH",
  "locations":[{"path":"project-audit/tools/A03, A01, A05, A07, A10, A12","symbol":"probe tests","lines":""}],
  "evidence":"SYN re-run in /tmp/audit-run/SYN: 399 tests, 335 product tests green, 25 A03 probes failing, each one a finding (evidence/SYN/rerun_summary.txt). A01/A05/A07/A10/A12 probes log numbers rather than assert.",
  "problem":"Round 3 C8 shows that fixes without tests drift back (QA-1 regressed through new paths; LOGIC-014/017/018 still open). The app layer has no tests at all.",
  "root_cause":"Tests are written per feature, not per money rule; audit probes stay in project-audit/.",
  "recommendation":"Copy the A03 probes into core tests as they are fixed (they already assert the right result); convert the logging probes of A01/A05/A07/A10/A12 into assertions for the P0/P1 fixes; mark each with the finding id.",
  "expected_benefit":"Each fix is proven and stays fixed; next audit's C8 is mechanical.","effort":"S",
  "regression_risk":"None (tests only).","verification":"After each fix, its probe passes in CI.",
  "related":["PROD-214","RC-07"],"mockups":[],"decision_ref":None},
]

def main():
    out=[]
    for f in sorted(glob.glob(os.path.join(ROOT,"agents","*.json"))):
        for x in json.load(open(f))["findings"]:
            x=dict(x)
            if x["id"] in SHIFTED:
                old=dict(x)
                x["effort"]=old["expected_benefit"]; x["regression_risk"]=old["effort"]; x["verification"]=old["regression_risk"]
                x["related"]=old["verification"] if isinstance(old["verification"],list) else []
                x["decision_ref"]=old["related"] if isinstance(old["related"],str) else None
                x["expected_benefit"]="(not given separately by the agent; field order repaired by SYN) see problem/recommendation"
            out.append(x)
    out += SYN
    ids={x["id"] for x in out}
    assert ids==set(O), (ids-set(O), set(O)-ids)
    memb={}
    for cid,_,fids,_,_ in CL:
        for i in fids:
            assert i in ids, i; memb.setdefault(i,[]).append(cid)
    for x in out:
        st,pr,why,ch=O[x["id"]]
        x.update(ch); x["final_status"]=st; x["priority"]=pr; x["status_reason"]=why
        rel=x.get("related") or []
        if isinstance(rel,str): rel=[rel]
        x["related"]=rel+[c for c in memb.get(x["id"],[]) if c not in rel]
        x.setdefault("mockups",[])
        if not isinstance(x["mockups"],list): x["mockups"]=[]
        x["mockups"]=["mockups/items-spec.json"] if x["id"] in ITEMS else x["mockups"]
        if st==M: assert "MERGED into" in why
    order={"P0":0,"P1":1,"P2":2,"P3":3}
    out.sort(key=lambda x:(order[x["priority"]],x["id"]))
    clusters=[{"id":c,"title":t,"finding_ids":f,"fundamental_fix":fx,"fixes_made_unnecessary":u} for c,t,f,fx,u in CL]
    json.dump({"audit_version":6,"baseline_commit":"16f780a","findings":out,"clusters":clusters},open(os.path.join(ROOT,"FINDINGS.json"),"w"),ensure_ascii=False,indent=1)
    from collections import Counter
    print(len(out), Counter(x["priority"] for x in out), Counter(x["final_status"] for x in out))

ITEMS=set()
if __name__=="__main__":
    spec=os.path.join(ROOT,"mockups","items-spec.json")
    if os.path.exists(spec):
        for it in json.load(open(spec)): ITEMS.update(it["findings"])
    main()
