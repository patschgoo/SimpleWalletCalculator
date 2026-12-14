# Cross-review (Stage 3, orchestrator)

All six reports and JSON files arrived and validate. 108 findings in total (A01 13, A03 23, A04 20, A05 14, A07 12, A12 14 — see table below for counts per file). Every agent ran its tests in its own copy; the 335 product tests stayed green in every copy.

## Overlaps (same root problem, found independently — strong evidence)

| Topic | Findings | Note for synthesis |
|---|---|---|
| Budget alert repeats after every save with month start ≠ 1 | ARC-001, LOGIC-105 | Both reproduced in core. Merge. |
| Month start on payday not used by wrap-up, goals, review, export, backups "This month", raise-limit prompt, Coming up, widget | LOGIC-106, ARC-009, PROD-204, DATA-010, ARC-007 (partly) | One root cause: two month definitions. Owner was told about wrap-up/Goals/Coming up only; review, export, This-month backup, alerts are new. |
| Bulk "change account" leaves the savings part / loan on the old account | ARC-002, LOGIC-110, ARC-011 | Root cause: linked-entry rules live in EntrySheet, not core. |
| Money in with no category counts as income and fills payday goals (QA-1 regressed) | LOGIC-102, DATA-007, LOGIC-103, DATA-006 | Partner and CSV/notification paths. Same cluster. |
| Partner identity breaks on re-pair / unpair / restore / private switch | SEC-001, SEC-004, DATA-001, DATA-002, DATA-003, DATA-004, DATA-005, LOGIC-101 | Biggest cluster this round (D-22: syncing the wrong data is a defect). |
| Cash bill counts drift silently | LOGIC-107, LOGIC-108, DATA-008, DATA-009, PROD-202 | D-14 says silent drift is a defect. |
| Locked backup header with 0 / huge rounds | SEC-010, DATA-013 | Merge. |
| CSV formula escaping misses account/category names | SEC-009, LOGIC-116 | Merge. |
| Week numbers disagree (widget vs week view vs Budget) | ARC-005, LOGIC-121 | Merge; needs an owner rule (count recurring as "spent this week"?). |
| Help/tour miss the 14 Dec features | UX-002, PROD-208 | Merge. |
| Settings growth, bank features under Backup & about | PROD-210, UX-016 | Merge (D-03 cost, owner question). |
| Exported MainActivity accepts data-changing extras | ARC-012, SEC-005 | Round 3 PERF-3 still open. Merge. |

## Disagreements

- Count of widget providers: map said 18, A04 counted 15 manifest providers drawing 33 layouts. A04 is right (counted the manifest); map corrected below.
- Lost-write race between widgets/notifications and the app save: A01 found no other writer of wallet.json (Quick log and calculator only open the app). No finding. Accepted.
- Severity of SEC-002 (backups over 20 MB with receipt photos unrestorable): HIGH from A07, receipt size estimated. Keep HIGH as RISK-level urgency pending owner's receipt count; synthesis decides.

## Conclusions lacking evidence

- LOGIC-117 bank CSV header formats from memory (marked SUSPECTED, confidence MEDIUM) — fine as filed.
- PROD-209 Play Store policy points from model knowledge, not fetched — synthesis should keep as RISK/owner question.
- UX-017 widget long names (launcher font unknown) — LOW confidence, as filed.

## Follow-ups assigned

- Red team (A10): challenge the HIGH items, search areas thinly covered: Documents/receipts UI flows, review stories, calculator widget logic (CalcPad), contracts warnings, favourites × currency, Trades UI, setup flow, travel mode × new features, Undo across new features, tablet layout, D-entries.
