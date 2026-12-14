# 02 Full audit — SimpleWallet round 4

Baseline `16f780a`. All findings that were not rejected, grouped by area and ordered by priority. Every finding has full fields (evidence, locations, fix, verification) in `FINDINGS.json`, and the agent reports in `agents/` hold the long-form evidence. Counts: 107 findings, of which 91 are open (P0 4, P1 11, P2 29, P3 47), 16 merged and 0 rejected. Status of the open findings: 80 CONFIRMED, 8 PARTIALLY_CONFIRMED, 3 UNVERIFIED.

**How the evidence was judged.** Every core claim behind a HIGH finding or a MEDIUM DEFECT was reproduced at least twice: once by its author and once by A10, who re-ran all 78 probes. SYN re-ran the A01, A03, A05, A07 and A10 probes in its own copy: 399 tests, 335 product tests green, and 25 A03 probes failing. Each of those 25 failures is a reproduced finding (`evidence/SYN/rerun_summary.txt`). Everything in `app/` is rung 5 (read from source only), because the app was never built or run.

**Owner decisions (C7).** No finding treats a logged decision as a defect. Findings that touch a decision carry `decision_ref`, and a fix to how a decision was implemented is never a reversal of it. Two items would change a decision and are put to the owner as questions:
- Setup option B, which would turn recurring off for new installs (D-07).
- Placing the bank features in Settings (D-03).

## Findings by area

### Partner sharing (RC-01)

| Pri | ID | Type / Sev / Conf | Status | Title | Decision |
|---|---|---|---|---|---|
| P0 | DATA-001 | DEFECT / HIGH / HIGH | CONFIRMED | Restoring a 'This month' or 'Balances' backup or safety copy while paired makes the partner's phone delete the shared history, including the partner's own entries | D-22 |
| P0 | DATA-003 | DEFECT / HIGH / HIGH | CONFIRMED | Unpair and pair again (or a new phone restored from a backup) duplicates the shared account and all its entries; totals count it twice | D-22 |
| P0 | LOGIC-101 | DEFECT / HIGH / HIGH | CONFIRMED | Edit many can delete a partner's read-only entry, and the delete travels: the partner's own lend and its 'owes you' item vanish on their phone | D-22 |
| P0 | SEC-001 | DEFECT / HIGH / HIGH | CONFIRMED | Switching a shared account back to 'Only on this phone' makes the next sync move all its entries into a new duplicate account (and lets the partner delete them) | D-22 |
| P1 | DATA-002 | DEFECT / HIGH / HIGH | CONFIRMED | After restoring an older full backup while paired, a new private entry reuses an id the partner knows and the next sync overwrites it with the old shared entry | D-22 |
| P2 | DATA-004 | DEFECT / MEDIUM / HIGH | CONFIRMED | Moving an entry out of a shared account is silently undone at the next sync | D-22 |
| P2 | DATA-005 | DEFECT / MEDIUM / HIGH | CONFIRMED | Equal version stamps never converge: after a clock correction both phones keep their own edit for good | D-22 |
| P2 | PROD-203 | DESIGN_ISSUE / MEDIUM / HIGH | CONFIRMED | Partner sharing sends entries only: set-aside, goal money and recurring payments of a joint account stay on one phone, so the two phones disagree about what is free | D-22 |
| P2 | SEC-006 | DEFECT / LOW / HIGH | CONFIRMED | One packet from a phone whose clock was ahead freezes the shared budget; packet times and versions are not sanity-checked | D-22 |
| P2 | UX-008 | DESIGN_ISSUE / MEDIUM / MEDIUM | CONFIRMED | Partner sharing: three failure states say nothing useful | D-22 |
| P3 | DATA-012 | DEFECT / LOW / HIGH | CONFIRMED | Shared account kept in another currency: entries travel as main-currency amounts and are re-converted at the receiver's rate, so the two copies differ | D-22 |
| P3 | LOGIC-114 | DEFECT / LOW / HIGH | CONFIRMED | Partner's shared-budget spending counts in categories this phone no longer shares | D-22 |
| P3 | RED-103 | DEFECT / LOW / HIGH | CONFIRMED | Partner entries shown as mine on personal surfaces: the month/year review's 'Your biggest buy' and the Recent names on + | D-22 |
| P3 | SEC-007 | RISK / LOW / MEDIUM | PARTIALLY_CONFIRMED | Pairing and Nearby trust: QR with the raw key is not screen-protected, the 4 pictures carry only 20 bits, and Nearby accepts by self-declared name | D-22 |
| P3 | SEC-011 | DESIGN_ISSUE / LOW / HIGH | CONFIRMED | Partner sync runs on the main thread and scales badly: full packet build + Keystore + seal on every app leave, quadratic first merge (2.9 s on a desktop JVM for 18k shared entries) | D-22 |

### Money in, bank import and notifications (bank-parser items carry no cluster) (RC-03)

| Pri | ID | Type / Sev / Conf | Status | Title | Decision |
|---|---|---|---|---|---|
| P1 | LOGIC-102 | DEFECT / HIGH / HIGH | CONFIRMED | Money in from bank CSV import or bank notifications with no recognised category is stored with no category and counts as Income: inflates income and fills payday goals once per line | D-02 |
| P1 | LOGIC-103 | DEFECT / MEDIUM / HIGH | CONFIRMED | The partner's salary into a shared account fills MY payday goals and sets money aside in the shared account | D-22 |
| P2 | LOGIC-104 | DEFECT / MEDIUM / HIGH | CONFIRMED | Bank CSV import doesn't recognise a transfer it already knows (a Move into the account) and books it again as money in | D-20 |
| P2 | SEC-008 | DEFECT / MEDIUM / HIGH | CONFIRMED | Bank notifications: payments mentioning a word that starts with 'tan', 'code' or 'login' are dropped (Tankstelle, Tanja), and any Google Play Services note with a euro amount becomes a suggestion | D-20 |
| P2 | SYN-101 | DESIGN_ISSUE / MEDIUM / HIGH | CONFIRMED | Bank CSV import: only the first 40 lines can be seen, none can be unticked, and unknown money in is labelled 'Money in' while it is saved as income | D-20 |
| P3 | LOGIC-117 | SUSPECTED_DEFECT / MEDIUM / MEDIUM | UNVERIFIED | Bank CSV formats: comdirect ('Umsatz in EUR') rejected; old Volksbank debits (unnamed S/H column) imported as money in; '1,234' rejected | D-20 |
| P3 | LOGIC-118 | DEFECT / LOW / HIGH | CONFIRMED | Bank notifications: '€1,234.56' read as 1,23 EUR; whole-euro amounts ('12 €') ignored; two equal payments on one day collapse into one | D-20 |
| P3 | PROD-206 | DESIGN_ISSUE / MEDIUM / HIGH | CONFIRMED | 'Add' on a bank-notification payment always books into the default account | D-20 |

### Month start (RC-02)

| Pri | ID | Type / Sev / Conf | Status | Title | Decision |
|---|---|---|---|---|---|
| P1 | ARC-001 | DEFECT / MEDIUM / HIGH | CONFIRMED | Budget warning is posted again on every save in the last days of the month when the month starts after the 1st | D-20 |
| P1 | LOGIC-106 | DEFECT / MEDIUM / HIGH | CONFIRMED | Month starts on payday (known gap): concrete wrong numbers in the wrap-up, Every-month goals, Month review, export 'this month' and the raise-limit question | D-20 |
| P2 | DATA-010 | DEFECT / MEDIUM / HIGH | CONFIRMED | 'This month' backups and safety copies cut at the calendar month, so with month start on payday the current budget month loses its first days of spending | D-20 |
| P3 | ARC-007 | DEFECT / LOW / HIGH | CONFIRMED | 'Count recurring in your limit?' dialog shows the limit and recurring totals with Hide amounts on, and reads the calendar month instead of the budget month | D-07 |
| P3 | RED-104 | DESIGN_ISSUE / LOW / HIGH | CONFIRMED | Year review 'Under your limit in X of Y months' re-judges every past month with today's limit and today's recurring rule | D-07 |

### Cash bills (RC-04)

| Pri | ID | Type / Sev / Conf | Status | Title | Decision |
|---|---|---|---|---|---|
| P1 | DATA-008 | DEFECT / MEDIUM / HIGH | CONFIRMED | Deleting a cash entry whose change was spent since puts back bills that aren't there: count and balance drift apart silently | D-14 |
| P1 | LOGIC-108 | DEFECT / MEDIUM / HIGH | CONFIRMED | Cash entries made without bills (savings part moved to a bank, partner entries in shared cash, Edit many into cash) change the balance but not the count, and nothing asks | D-14 |
| P2 | DATA-009 | DEFECT / LOW / HIGH | CONFIRMED | Shared cash account: partner edits drop the bills of an entry and partner cash entries arrive without bills, so counts drift | D-14 |
| P3 | RED-106 | DESIGN_ISSUE / LOW / MEDIUM | CONFIRMED | 'I guessed the bills' notification is posted when the app opens (while you look at Home), and stays in the shade after you check the bills in the app | D-14 |

### Linked entries, borrowed, trades, split (RC-05)

| Pri | ID | Type / Sev / Conf | Status | Title | Decision |
|---|---|---|---|---|---|
| P2 | ARC-002 | DEFECT / MEDIUM / HIGH | CONFIRMED | Edit many › Account moves an income but leaves its savings part (and a lend's 'owes you' account) on the old account | D-20 |
| P2 | ARC-011 | DESIGN_ISSUE / MEDIUM / HIGH | CONFIRMED | Money rules live in UI code: editing rules in EntrySheet.save are not in core, so other edit paths diverge | — |
| P2 | LOGIC-109 | DEFECT / MEDIUM / HIGH | CONFIRMED | Deleting a buy and then its sale creates 10 ghost shares worth 1.000 EUR | D-15 |
| P2 | LOGIC-111 | DEFECT / MEDIUM / HIGH | CONFIRMED | Deleting a 'Borrowed from' entry leaves its 'Pay back' item: Free after bills shows -500 EUR | D-20 |
| P2 | LOGIC-119 | DEFECT / LOW / HIGH | CONFIRMED | Split on +: when the parts use up the whole amount, the split is silently dropped (one entry in the first category) | D-20 |
| P2 | PROD-205 | DESIGN_ISSUE / MEDIUM / HIGH | CONFIRMED | Paying back borrowed money on + counts as spending and leaves 'Pay back X' open; borrowed money can't be paid back in parts | D-20 |
| P2 | RED-107 | RISK / LOW / HIGH | CONFIRMED | Shares field reads '0.125' or '2.500' as 125 or 2.500 shares | D-15 |
| P3 | LOGIC-120 | DEFECT / LOW / HIGH | CONFIRMED | A favourite's fixed price is not converted when the main currency changes | D-21 |
| P3 | LOGIC-123 | DEFECT / LOW / MEDIUM | PARTIALLY_CONFIRMED | Refund links: no cap at the purchase amount; a refund for a Family & friends purchase lowers Other; Edit many category change leaves the linked refund in the old category | D-19 |
| P3 | RED-105 | DEFECT / LOW / HIGH | CONFIRMED | Contract badges: term end drifts to the 28th after a month-end roll-over; 'Price up' fires on variable 'Ask me first' bills | D-20 |
| P3 | RED-108 | DESIGN_ISSUE / LOW / HIGH | CONFIRMED | Buys, sales and dividends are always dated today and can't be edited afterwards | D-15 |
| P3 | RED-109 | DESIGN_ISSUE / LOW / HIGH | CONFIRMED | Split (and a favourite's fixed price) disappear on + during a trip abroad, because + starts in the trip currency | D-20 |

### Budget numbers (what counts as spent) (RC-06)

| Pri | ID | Type / Sev / Conf | Status | Title | Decision |
|---|---|---|---|---|---|
| P1 | PROD-201 | DEFECT / MEDIUM / HIGH | CONFIRMED | Setup says recurring payments are not counted, but they are by default: a new user with rent opens on 'Over budget' | D-07 |
| P2 | LOGIC-112 | DEFECT / MEDIUM / HIGH | CONFIRMED | Recurring in the limit (now on by default) counts the wrong things: a savings plan jumps 'Left' when booked; partner BILLs outside shared categories count; refunds of recurring payments are lost; round 3 LOGIC-014/018 still open | D-07 |
| P2 | LOGIC-113 | DEFECT / MEDIUM / HIGH | CONFIRMED | Budget's Spent and its category rows disagree after a refund for last month's purchase (20 EUR vs 100 EUR); round 3 LOGIC-017, now frequent with linked refunds | D-19 |
| P2 | LOGIC-121 | DEFECT / LOW / HIGH | CONFIRMED | Same week, two numbers: week view 'Paid this week' 60 EUR vs week ring widget 'This week' 30 EUR | D-21 |
| P2 | RED-101 | DEFECT / MEDIUM / HIGH | CONFIRMED | Ending a trip takes spending that was never paid from free money out of the trip's goal: purchases paid by another goal, and the partner's spending in a shared account | D-22 |
| P2 | RED-102 | DEFECT / MEDIUM / HIGH | CONFIRMED | Year review: 'Your money went down by' counts money invested this year as a loss (net worth uses today's shares for every month) | D-17 |
| P3 | LOGIC-115 | DEFECT / LOW / HIGH | CONFIRMED | Export: buys show as money in and sales as money out ('TRADE', untranslated); Totals sheet differs from Budget | D-12 |
| P3 | LOGIC-122 | DESIGN_ISSUE / LOW / HIGH | CONFIRMED | Formatting: Rounding 1 EUR shows small balances as '0 €' and never marks '≈'; non-euro currencies use their own separators, unlike the profile's 'German style always' | — |

### Product, Help, Settings, process (RC-07)

| Pri | ID | Type / Sev / Conf | Status | Title | Decision |
|---|---|---|---|---|---|
| P1 | PROD-214 | RISK / HIGH / HIGH | CONFIRMED | 33 PRs and about 17k lines since the last phone test: freeze features and run a phone test pass before the next feature | — |
| P1 | SYN-102 | OPPORTUNITY / HIGH / HIGH | CONFIRMED | The audit's ~60 probe tests are a ready regression suite; 25 of them fail today and would turn green as the fixes land | — |
| P2 | PROD-208 | DESIGN_ISSUE / MEDIUM / HIGH | CONFIRMED | Help, README and tour stop at PR #88: none of the 14 Dec features is explained, and two answers are now wrong | — |
| P3 | PROD-207 | DEFECT / LOW / MEDIUM | PARTIALLY_CONFIRMED | Empty 16 dp gap above the hero on Home whenever bank notifications are on and none wait | D-26 |
| P3 | PROD-209 | RISK / MEDIUM / MEDIUM | PARTIALLY_CONFIRMED | Not ready for the Play Store: self-updater, no privacy policy, undeclared sensitive permissions, dated mock screenshots | D-24 |
| P3 | PROD-210 | DESIGN_ISSUE / MEDIUM / HIGH | CONFIRMED | Settings keeps growing (30 switches, 24 choices, 109 settings fields) and new features are filed by when they were built, not by what they do | D-03 |
| P3 | PROD-211 | OPPORTUNITY / MEDIUM / HIGH | CONFIRMED | Four overlapping shortcuts prefill + (category guess, recent names, favourites, Quick log widget), and the widget uses the weakest one | D-18 |
| P3 | PROD-212 | DESIGN_ISSUE / MEDIUM / MEDIUM | PARTIALLY_CONFIRMED | The + sheet got heavier: a favourites row, a 5-chip row (likely two lines in German at 360 dp), an always-on refund row on Received, and a sticky tag | D-21 |
| P3 | PROD-213 | OPPORTUNITY / LOW / HIGH | CONFIRMED | Travel mode and tags both group a trip but don't know each other; the trip's total is lost when travel mode ends | — |
| P3 | UX-014 | DESIGN_ISSUE / MEDIUM / MEDIUM | CONFIRMED | Accessibility gaps in new controls: review story, long-press chips, Money ▾ | D-17 |

### Background surfaces, intents, side state (RC-08)

| Pri | ID | Type / Sev / Conf | Status | Title | Decision |
|---|---|---|---|---|---|
| P2 | ARC-003 | DEFECT / MEDIUM / HIGH | CONFIRMED | Bank-notification switch is stored twice; after Delete all or a restore the listener keeps reading bank notifications while Settings shows it Off (or shows On while nothing arrives) | D-20 |
| P2 | ARC-004 | RISK / MEDIUM / HIGH | CONFIRMED | Morning auto backup writes a silently incomplete copy of a partly unreadable wallet and rotates good backups out, even while the app shows the recovery screen | — |
| P2 | SEC-005 | RISK / MEDIUM / HIGH | CONFIRMED | Exported MainActivity still acts on 'Mark paid', bills and quick-action extras from any app (round 3 PERF-3 still open; new actions added since) | — |
| P3 | ARC-006 | DEFECT / LOW / HIGH | CONFIRMED | Coming-up widget dates ignore the date-style setting when Android started the app for the widget | — |
| P3 | ARC-008 | DESIGN_ISSUE / LOW / HIGH | CONFIRMED | Display settings stop at the app: widgets, tile and notifications ignore 'Show amounts in', rounding, the app's theme/black theme and money colours | D-10 |
| P3 | ARC-010 | DESIGN_ISSUE / MEDIUM / HIGH | CONFIRMED | WalletViewModel and the Ui holder have become god objects; background surfaces depend on UI code and process-wide globals | — |
| P3 | ARC-013 | DESIGN_ISSUE / LOW / HIGH | CONFIRMED | Orphaned settings and dead code from replaced features are still shipped (round 3 CODE-07 still open) | — |
| P3 | SEC-003 | RISK / MEDIUM / LOW | PARTIALLY_CONFIRMED | Shared partner folder and automatic-backup folder share one Android folder permission: removing one silently cuts off the other | — |
| P3 | SEC-012 | DESIGN_ISSUE / LOW / HIGH | CONFIRMED | Each widget provider re-reads and parses wallet.json and then redraws every placed widget, so k placed widgets cost k full parses (and k x all redraws) at each update/boot | D-18 |
| P3 | UX-018 | RISK / LOW / HIGH | CONFIRMED | Widget and shortcut taps are silently dropped while a restored draft is open | — |

### Backups and export (no cluster)

| Pri | ID | Type / Sev / Conf | Status | Title | Decision |
|---|---|---|---|---|---|
| P1 | SEC-002 | RISK / HIGH / HIGH | CONFIRMED | Backups with receipt photos grow without limit, but restore refuses any file over 20 MB: after roughly 40-60 receipts the backup can no longer be restored | D-20 |
| P3 | DATA-014 | RISK / LOW / MEDIUM | PARTIALLY_CONFIRMED | Receipt photos are not in safety copies; restoring one after the photo was pruned brings entries back without their receipt | D-20 |
| P3 | SEC-009 | DEFECT / LOW / HIGH | CONFIRMED | CSV export neutralises formulas only in name, note and tags; account and category names (including ones that came from the partner) are written raw | D-20 |
| P3 | SEC-010 | RISK / LOW / HIGH | CONFIRMED | Locked backups: a damaged header (iter <= 0) crashes the app on Unlock, no upper bound on rounds, and passwords of 6 characters are allowed | D-17 |

### German text, layout, accessibility (RC-09)

| Pri | ID | Type / Sev / Conf | Status | Title | Decision |
|---|---|---|---|---|---|
| P2 | UX-001 | DEFECT / MEDIUM / HIGH | CONFIRMED | Partner pairing: the German picture words are cut off on the safety check | D-22 |
| P2 | UX-003 | DEFECT / LOW / HIGH | CONFIRMED | German glossary slips: 'Einstellungen', 'Backups' and two reminder wordings | — |
| P2 | UX-019 | OPPORTUNITY / LOW / HIGH | CONFIRMED | GermanTextTest misses core-side texts and the glossary | — |
| P3 | UX-004 | DEFECT / LOW / MEDIUM | PARTIALLY_CONFIRMED | Lock-backups dialog: 'Als Datei speichern' shrinks both recovery-key buttons to 74 % | D-17 |
| P3 | UX-005 | DEFECT / LOW / HIGH | CONFIRMED | Refund rows on + are cut with '…' in German | D-19 |
| P3 | UX-006 | DEFECT / LOW / HIGH | CONFIRMED | Settings tab summaries end in '…' in German | D-07 |
| P3 | UX-007 | DEFECT / LOW / HIGH | CONFIRMED | '1 entries' / '1 Einträge' in bulk edit, export and partner messages | — |
| P3 | UX-009 | DESIGN_ISSUE / LOW / HIGH | CONFIRMED | Buttons in one row are not the same size (owner rule) | D-14 |
| P3 | UX-010 | DESIGN_ISSUE / LOW / HIGH | CONFIRMED | Settings › Budget › 'My month starts' choices wrap onto two lines | D-20 |
| P3 | UX-011 | SUBJECTIVE / LOW / HIGH | CONFIRMED | Chip rows leave one chip alone on the last line ('Aufteilen', 'Wählen…') | D-20 |
| P3 | UX-012 | SUSPECTED_DEFECT / LOW / MEDIUM | UNVERIFIED | Stock page gain line: the gain is squeezed into a narrow column | D-15 |
| P3 | UX-013 | DESIGN_ISSUE / LOW / HIGH | CONFIRMED | Titles have no lone-word protection (sheet, panel and page titles) | — |
| P3 | UX-015 | DESIGN_ISSUE / LOW / HIGH | CONFIRMED | Pure black: outlines of unselected pills and dividers are nearly invisible (1.3:1) | D-20 |
| P3 | UX-017 | SUSPECTED_DEFECT / LOW / LOW | UNVERIFIED | Quick log widget: long category names hit the 8 sp floor or end in '…' at 5 cells | D-18 |
| P3 | UX-020 | DESIGN_ISSUE / LOW / HIGH | CONFIRMED | At font 1.3 many German controls wrap, shrink or turn unequal | — |

## Merged findings (16) and rejected findings (0)

No finding was rejected. The red team challenged every HIGH finding, and each one reproduced; disagreements changed only type or severity (SEC-002, PROD-201, PROD-209). Merged findings keep their IDs in FINDINGS.json:

| ID | Merged into | Reason |
|---|---|---|
| SEC-004 | DATA-003 | same mechanism (new share ids on re-pair duplicate the shared account). |
| ARC-009 | LOGIC-106 | Review month card mixes the two month definitions. |
| DATA-006 | LOGIC-103 | partner money-in fills this phone's payday goals; the unknown-category path is also covered by LOGIC-102's fix. |
| DATA-007 | LOGIC-102 | same rule (category null counts as income) on the CSV path. |
| LOGIC-105 | ARC-001 | identical mechanism, found independently. |
| LOGIC-107 | DATA-008 | same lossy reversal of bills on delete (Ops.undoBills). |
| PROD-204 | LOGIC-106 | same root cause (two month definitions). |
| ARC-005 | LOGIC-121 | same three-way disagreement. |
| ARC-012 | SEC-005 | same exported-activity extras; 'Looks right' ignoring App lock is part of the fix. |
| DATA-011 | PROD-203 | same cause (set-aside and goal money do not travel with a shared account). |
| LOGIC-110 | ARC-002 | same Edit many account-move gap. |
| PROD-202 | DATA-009 | same symptom on the partner path. |
| UX-002 | PROD-208 | same gap; the long-press hint is part of PROD-208's fix. |
| DATA-013 | SEC-010 | same damaged-header handling. |
| LOGIC-116 | SEC-009 | same CSV formula escaping gap. |
| UX-016 | PROD-210 | where bank features live is part of the Settings filing question. |

## Status and type changes made by the synthesis

| ID | Change | Why |
|---|---|---|
| SEC-002 | DEFECT → RISK (HIGH kept) | The feature dates from 14 Dec, so nothing fails yet. It will fail exactly when a lost phone needs the backup. |
| PROD-201 | HIGH → MEDIUM, still P1 | Only fresh installs are affected, but the partner's phone is one. The fix is one line. |
| PROD-209 | HIGH → MEDIUM, conditional | There is no stated Play Store plan, and the policy points were not fetched. Turned into an owner question. |
| SEC-003 | confidence MEDIUM → LOW, PARTIALLY_CONFIRMED | The auto-backup path warns every day when its folder is gone, so 'silent' is overstated. |
| LOGIC-120 | decision_ref D-09 → D-21 | D-09 covers currency favourites, D-21 covers entry favourites (red team). |
| DATA-004/005/010/012/013/014, LOGIC-114 | Repaired field order; decision_ref set | Agent JSON had effort, regression_risk, verification, related and decision_ref shifted by one field. |

## Independent synthesis findings (SYN)

- **SYN-101** (P2): the bank CSV import preview shows only 40 lines, none can be unticked, and unknown money in is labelled "Money in" even though it is saved as income. This makes LOGIC-102 and LOGIC-104 invisible to the user at the one moment they could catch them.
- **SYN-102** (P1): the audit probes already form a regression suite. Adopting them is the cheapest way to make the fixes stick. Round 3 showed that untested fixes slide back: QA-1 regressed, and LOGIC-014, 017 and 018 are still open.

Checked by SYN and not filed:
- **Delete all** clears the wallet but keeps the partner key in prefs. That is harmless on its own; re-pairing then goes down the DATA-003 path, which is covered by RC-01.
- **`importText`** restores receipts before it checks the parse. That is harmless, because the prune step removes orphans.

## C8 — follow-up of round 3 (baseline 9f591de)

IDs in this section are round 3 IDs and resolve in `round3/FINDINGS.json`. Source: `evidence/A03/c8-followup.md`. Method: round 3's own tests re-run unchanged at rung 3, plus a source read (rung 5).

| Round 3 group | Fixed and verified | Fixed, unverified (app only) | Partly fixed | Still open | Regressed | No longer relevant / not re-checked |
|---|---|---|---|---|---|---|
| P1 (7) | 2 (LOGIC-005, RED-01) | 5 (PROD-103 core verified + UI, PROD-104, PERF-1, PERF-2, SYN-01) | — | 0 | — | — |
| P2 (39 canonical rows) | 1 (SYN-03) | 9 (CODE-04, UX-002, UX-006, UX-011, RED-03, ADD-01/02, INV1-01, INV1-02, INV2-01) | 3 (ARC-08, LOGIC-022, PROD-102) | 21 (incl. ARC-01 currency switch, ARC-03 keep-limit rewrite, ARC-04, ARC-05 widgets without day processing, ARC-06, CODE-05/06, LOGIC-003/006/011, RED-02, INV2-05, INV3-01/04/05/15, SYN-02) | — | PROD-101 no longer relevant (D-23); UX-005, UX-007 not re-checked; PERF-3 still open (→ SEC-005); PERF-9 unchanged (A07) |
| P3 logic (9 re-run) | — | — | — | 9 (LOGIC-008, 009, 010, 012, 014, 015, 017, 018, 019). LOGIC-014, 017 and 018 now matter more, because recurring counts by default (→ LOGIC-112, LOGIC-113) | — | — |

**Regression watchlist (owner profile §10):**

| Watch item | Result |
|---|---|
| Goal money counted twice, or lost after a restore | **OK.** Simulation, w1 and the C2/C3 checks all pass. |
| "Correct balance" counts as spending | **OK** |
| Refunds booked as income fill payday goals (QA-1) | **REGRESSED** through new paths: bank CSV and notifications (LOGIC-102), partner salary (LOGIC-103) |
| Put in / payday with no cap on the source | **OK** |
| "Mark paid" hitting the wrong item | Fixed, unverified (rung 5) |
| Currency switch keeps old-base rates | **OK** for rates; goals and favourites are still not converted (ARC-01 open, LOGIC-120) |
| Long-run balance drift | **OK** for totals. Cash bill counts drift (DATA-008) |
| German words split or wrapped | No mid-word splits. New "…" cuts and two-line pills found (RC-09) |

Owner-known gap: wrap-up, Goals and Coming up ignore the payday month start. Still open, and wider than the owner was told (LOGIC-106 adds review, export, alerts, partial backups and the raise-limit prompt).
