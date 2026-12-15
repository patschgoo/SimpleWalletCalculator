# A10 — Independent Red-Team Investigator (round 4)

Baseline `16f780a`. Prefix `RED`, numbered from RED-101. Runs in my own copy `/tmp/audit-run/A10` (rung 3 for core). App code: source only (rung 5). Nothing outside `project-audit/` was changed.

## 1. What I did

1. Read the brief, pack parts 00/02/04/C7/C9, owner profile (decision log D-01…D-26), project map, registry, cross-review, and all six agent JSON files.
2. **Re-ran every specialist probe** in my copy (A01ProbeTest, A03 Scenario/More/Watchlist, A05ProductTest, A07 Fuzz/Parse/PartnerSec, A12 Backup/Forward/Migration/MonthStartBackup/Partner/Repro/Sim/WriteCurrent): 78 tests, 25 "failures" which are each a bug the test was written to show. Every core claim behind a HIGH or MEDIUM DEFECT reproduced. Evidence: `evidence/A10/rerun_all_probes_summary.txt`, `rerun_A12_stdout.txt`, `rerun_other_agents_and_A10.txt`.
3. Re-read the source behind the claims that are app-only (SEC-002, PROD-201, PROD-209, ARC-003, LOGIC-101's UI path, LOGIC-104's import list).
4. Hunted in the thin areas the brief named, with my own core probes: `tools/A10/A10RedTeam4Test.kt` (7 tests) → `evidence/A10/A10RedTeam4Test.txt`.

## 2. Challenge: verdicts on HIGH findings and MEDIUM DEFECTs

| Finding | Verdict | Reason (my own check) |
|---|---|---|
| SEC-001 | **Confirmed** | Re-ran A07PartnerSecTest (3 tests). `Partner.refresh` only forgets stamps when an account stops sharing (no tombstone), and `findLocal` matches any local entry by id. HIGH is right. |
| SEC-002 | **Confirmed mechanism, type overstated → RISK HIGH** | `Receipts.addToBackup` base64-embeds every receipt of every entry in the file, with no cap. Default backup scope is "Everything" (`backupHistory=true`), so all receipts go in. `rememberBackupPicker` (the only restore path: Settings, Setup, Recovery) refuses more than 20,000,000 bytes. `BackupLock.lock` does not compress: 15 MB → 20 MB, re-run. Photos are max 1600 px JPEG q80; 150–400 KB is a fair range, so the limit is about 40–100 receipts unlocked and 30–75 locked. The size estimate is reasonable. But the feature is from 14 Dec, so nothing fails today. That makes it a RISK, still HIGH. Fallback: safety copies have no photos (DATA-014), so they stay restorable inside the app. Only the lost-phone or new-phone path breaks. |
| DATA-001 | **Confirmed**, likelihood lower than implied | Re-ran A12PartnerTest P1: partner loses 4 entries, balances differ by 140,00. It needs a non-default scope: a "This month" or "Balances" backup or safety copy (defaults are "Everything"). HIGH is OK because it loses data on another phone. |
| DATA-002 | **Confirmed**, rare trigger | P2 reproduced: a private entry with reused id 100 becomes the shared "Baumarkt". It needs a restore of an older full backup while paired, then a new entry before the next sync. HIGH (silent corruption) is defensible. |
| DATA-003 | **Confirmed** | P6 and A07 repairAfterRemove reproduced (total 5.910 → 7.770). `PartnerUi.kt:208` always runs `Partner.remove` before `join`, so any repeat pairing from the joining side also duplicates. That is likely after the vague failure messages (UX-008). |
| LOGIC-101 | **Confirmed** | Test re-run (Paul's lend and "owes you" vanish). `EntriesScreen.kt:77` lets any row be selected, and `Bulk.delete` has no `ro` check. The single-edit path blocks `ro` (`EntrySheet.kt:317`), so this is a gap in Edit many only. |
| LOGIC-102 | **Confirmed**, HIGH at the upper edge | w3 re-run plus A12 R2. Money is not lost: it is set aside and counted as income. HIGH is justified mainly because this is the regressed watch item QA-1 and CSV import adds many lines at once. |
| PROD-201 | **Confirmed, severity overstated → MEDIUM** | `SetupScreen.kt:223` text and default `limitCountsRecurring=true`. A05 test re-run: Left −113,99, over. Only fresh installs are affected (the owner's phone migrates with a prompt, D-07). In practice that means the partner's new phone. The recommendation keeps D-07's default, so C7 is fine. |
| PROD-209 | **Overstated / conditional** | Nothing in the decision log, the profile or the notes says the app goes to the Play Store. A `store-assets` folder with a 1024×500 feature graphic exists, but there is no stated plan. The policy points were not fetched. It should be an owner question ("Is Play a goal?"): MEDIUM if yes, LOW or drop if no. The recommendation correctly keeps D-24 for the GitHub build. |
| PROD-214 | **Confirmed as a process RISK** | My re-run shows 25 reproducible core defects and the whole app layer is untested. It is valid, but it is a process recommendation, not a code finding. "No new features until done" goes against the owner's process rule (§7). Phrase it as a question. |
| ARC-001 / LOGIC-105 | Confirmed (duplicates) | A01 probe: alerts per save [1,1,1] with start 25. Only with a non-default month start. |
| ARC-002 / LOGIC-110 | Confirmed (duplicates) | Both re-ran (k1 −200 €). |
| ARC-003 | Confirmed (source) | Listener reads prefs `banknotifs/on`. Home and Settings read `settings.bankNotifs`. deleteAll and import reset only the latter. |
| LOGIC-103, DATA-006 | Confirmed (overlap) | w3b and P5 re-ran. |
| LOGIC-104 | Confirmed, **worse than filed** | It is not only that there is no per-line untick: the import list shows only the first 40 lines ("and N more"), and Add imports all of them. The user cannot even review lines past 40 (`ExportImport.kt:336-355`). |
| LOGIC-106 | Confirmed; partly known | Owner was told about wrap-up, Goals and Coming up. Review, export, alerts and raise-limit are new. |
| LOGIC-107, LOGIC-108, DATA-008, PROD-202 | Confirmed | All re-ran (count − balance = 50,00 / 20,00 / 20,00). PROD-202 duplicates LOGIC-108 and DATA-009. |
| LOGIC-109 | Confirmed | Needs the delete order buy → sale. The UI's own warning text invites deleting. MEDIUM OK. |
| LOGIC-111, LOGIC-112, LOGIC-113 | Confirmed | Re-ran (−500 Free after bills; plan jump 400→500, partner BILL 90, refund 17,99; 20 vs 100). |
| UX-001 | Not re-measured | Rung 4 Inter measurement by A04 accepted as filed. The cause is in the code: `maxLines=1` with no fitting. |
| SEC-008 | Confirmed | 'Aral Tankstelle' → null, re-run. |
| DATA-004, DATA-005, DATA-007, DATA-010 | Confirmed | P3, P4, R2 and the MonthStartBackup outputs all reproduced. |

### C7: owner decisions reported as defects

No finding reports a logged decision itself as a DEFECT. Smaller points:
- **ARC-005 / LOGIC-121 (DEFECT, D-21):** the inconsistency is real. Which number is "right" for this week depends on an owner rule that is not in the log. Keep DEFECT only for "three surfaces disagree" and leave the rule as an owner question. Both reports already say this.
- **Wrong or missing `decision_ref`:** LOGIC-120 cites D-09, but D-09 is about currency favourites. Entry favourites are D-21. DATA-004 and DATA-005 have no ref but touch D-22. DATA-010 has no ref but touches D-20 (month start).
- **PROD-214** asks to stop new features, which conflicts with the owner's process rule (§7, merge as soon as the build passes). That rule is not a decision-log entry, so it is fine as a RISK, but it should be put as a question.
- PROD-209 and PROD-201 recommendations respect D-24 and D-07.

## 3. New findings (nobody had them)

| ID | Sev | Type | Conf | Title |
|---|---|---|---|---|
| RED-101 | MEDIUM | DEFECT | HIGH | Ending a trip takes spending that was never paid from free money out of the trip goal: another goal's purchase (taken twice) and the partner's spending in a shared account |
| RED-102 | MEDIUM | DEFECT | HIGH | Year review: money invested this year shows as "Your money went down by" (net worth uses today's shares for every month) |
| RED-103 | LOW | DEFECT | HIGH | Partner entries shown as mine: review "Your biggest buy" (not even counted in Spent) and Recent names on + |
| RED-104 | LOW | DESIGN_ISSUE | HIGH | Year review "Under your limit X of Y" judges past months with today's limit and recurring rule (D-07 flip rewrites history) |
| RED-105 | LOW | DEFECT | HIGH | Contracts: term end drifts to the 28th after a month-end roll-over; "Price up" fires on variable "Ask me first" bills |
| RED-106 | LOW | DESIGN_ISSUE | MEDIUM | "I guessed the bills" note is posted when the app opens and is never withdrawn when bills are checked in the app |
| RED-107 | LOW | RISK | HIGH | Shares field reads "0.125" or "2.500" as 125 or 2.500 shares |
| RED-108 | LOW | DESIGN_ISSUE | HIGH | Buys, sales and dividends are always dated today and can't be edited (dividends land in the wrong year) |
| RED-109 | LOW | DESIGN_ISSUE | HIGH | Split and a favourite's fixed price disappear on + during a trip abroad (+ starts in the trip currency) |

Key evidence (details in the JSON):
- **RED-101** (T1): goals Japan trip 800 and Kamera 500. The trip uses Japan trip. Kamera is bought during the trip, and at the trip's end Japan trip drops to 300 and free money rises from 1.700 to 2.200. (T2): Anna spends 400 from the joint account at home, Paul's `tripSpent` = 400, and his Urlaub goal drops from 1.000 to 600. Cause: `Ledger.tripSpent` (338-356) has no `countsHere` filter, does not skip `Goals.isGoalSpend`, and has no refund-link rule. `Trip.end` then takes that sum from the goal.
- **RED-102** (T3): a 500,00 ETF buy in October at an unchanged price gives worth 1.500,00 for Jan–Sep, 1.000,00 for Oct–Dec, and grew = −500,00. `totalOn` adds today's `stocksValue` to the cash as of each date.
- **RED-103** (T4): Paul's spent = 20, review biggest = "Annas Laptop" 899.
- **RED-104** (T5): March 2026 is under the limit with recurring off and over with recurring on. The year review shows 11/11 vs 10/11.
- **RED-105** (T6, T7): term ends 31 Jan → 28 Feb → 28 Mar → 28 Apr. Strom 87 → 91 gives "Price up +4,00".

## 4. Thin areas checked with no new finding

- **Undo across new features:** undo is a whole-`WalletData` snapshot (`WalletViewModel.update`), so refund links, trades, Edit many, cash bills and goal entries all come back together. Partner merges and pairing are `undoable=false` and end any open undo. `billsAsk` keeps stale ids after an undo, but `GuessedBillsHost` filters by the GUESS mark, so this is harmless. `refreshDay` sets new data without ending an open undo, but it only books on a new day, so the risk is negligible.
- **Calculator widget (CalcPad + CalcWidget):** the rate direction is consistent, the pick is reset when the main currency changes (`fix`), and the trip currency is offered first. ✓ logs into + in the typed currency. No finding.
- **Updater failure paths:** offline gives Failed. Size mismatch deletes the file. Cancel stops the loop. A failed install falls back to Ready, and pending-user-action shows Android's dialog. Minor: Android's failure message (for example a signature mismatch) is discarded, so Install can loop with no explanation. Not filed (rare).
- **Contract notifications:** sent once per cancel-by date, 14 days ahead, only when payment reminders are on (the form says so).
- **Documents and receipts UI:** DocVault keys survive new fingerprints, and losing the screen lock is explained in the UI. Receipt drafts (6 h) are shorter than the prune age (24 h). Covered by A07 and DATA-014.
- **Setup:** only PROD-201. **Tablet:** new sheets use the side panel. The review story is full width without a cap on tablets (cosmetic, not filed).

## 5. Limits

Core is rung 3. Everything in `app/` is rung 5, including RED-106 to RED-109 and the UI parts of other agents' findings. I did not re-measure text fit (UX-*). I did not re-check widget layouts or Nearby/Keystore behaviour.
