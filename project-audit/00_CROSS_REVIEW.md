# Stage 3: cross-review (orchestrator)

All six specialist JSON files validate (`python3 -m json.tool`) and carry every schema field, audit_version 5, baseline 9f591de. 90 findings: 4 HIGH (ARC-02, PROD-101, PROD-102, PERF-1), 43 MEDIUM, 43 LOW, 0 CRITICAL. Core test runs reported by agents: A01 228/0 fail, A02 224/0, A03 243 with 21 intended failures (each a reproduced defect), A05 4 scratch pass, A06 228/0. Nobody ran the app (BLOCKED for all).

## Overlaps (same problem, several ids) — for the synthesis to MERGE

| Topic | Ids | Note |
|---|---|---|
| Main-currency switch leaves amounts unconverted, goals lose sources | ARC-01, LOGIC-004, CODE-02 | three independent reproductions |
| Keep-at-least: set aside today rewrites past months' limits | ARC-03, LOGIC-001 | both reproduced |
| Migration unlocks locked cash accounts | ARC-06, LOGIC-002 | both reproduced |
| Old goal entries change meaning; old corrections double count | ARC-02, LOGIC-021 | severity differs, see D1 |
| Linked entries not cleaned up on delete (shared bill → owed; income → payday fill) | ARC-04, LOGIC-013, LOGIC-007 | |
| Every-month goal kept into cash creates phantom cash | ARC-07, LOGIC-008 | |
| Recurring date walkers disagree (paused payments) | CODE-03, LOGIC-016, A04 flag | |
| Stale "Settings › …" texts and old button names | CODE-04, UX-012, PROD-111 | |
| Exported MainActivity trusts extras; replay after process death | PERF-3, CODE-05 | different mechanisms, same entry point |
| wallet.json read in many places, globals set from background threads | CODE-08, ARC-05, PERF-6, ARC-09 | |
| Saving words split across screens | UX-005, PROD-106 | |
| Free/Set aside maths duplicated in UI | CODE-09, ARC-12 | |
| Dead Entry.Goal mode / dead settings | CODE-07 (+ flags from A04, A05) | |
| Goal money vs. set-aside presentation | UX-001, UX-002, LOGIC-005, LOGIC-009 | related, not identical |

## Disagreements and open points (resolve by evidence, not vote)

- **D1 — ARC-02 (HIGH, DEFECT) vs LOGIC-021 (MEDIUM, RISK).** Both reproduce double counting for data written by the pre-PR-59 Correct balance. Exact point: how likely such data exists. Neither could read real data. Assigned to red team: inspect git history for when "Correct balance" could write a correction that included goal money, and whether the backup/restore path amplifies it.
- **D2 — PROD-101 (HIGH, DESIGN_ISSUE).** "Spend up to" mode: setting money aside does not lower "Left to spend". Point: defect, or intended (a fixed monthly cap is about spending, and set-aside money is not spending)? The owner chose both budget modes. Red team to judge; synthesis may reclassify as SUBJECTIVE/OPPORTUNITY.
- **D3 — PERF-1 (HIGH).** Round 2 SEC-1/INT-10 was listed as HIGH but PR 59 did not include a fix. Red team to confirm the request-code collision independently.
- **D4 — Owner-decision questions flagged by A03:** LOGIC-010 (late-confirmed salary month), LOGIC-011 (goal set-asides as "Saved"), LOGIC-020 (goal purchase in limit). Synthesis lists them in 10_UNRESOLVED_QUESTIONS.
- **D5 — PERF-2 (save lost on cancel)** reproduced on a JVM copy with coroutines 1.6.4; app uses a newer coroutines version through lifecycle. Red team to check the version and whether NonCancellable/ATOMIC semantics differ.

## Coverage gaps after the specialists

Not or barely covered: Categories screen, PayCards/PayApps, Currencies/rates page UI, Calculator, Learned words, cash counting screen UI, Charts, Recognition/Names quality, StockQuotes UI, large font scales, Help/tour content beyond stale paths. Assigned to the red team for a sweep.

## Suspected root-cause clusters (for synthesis)

RC candidates from A01 §5: data contract without versioning (ARC-02, ARC-06, ARC-11, LOGIC-021); no list of money fields (ARC-01 group); no explicit cause links between entries (ARC-04 group); "now" values used for history + several schedule walkers (ARC-03, ARC-05, ARC-08, CODE-03); no service/application layer (ARC-09, ARC-12, CODE-08, CODE-09, LOGIC-006, PERF-2); a stale-text problem from the Settings rewrite with no link check (CODE-04 group); two vocabularies for saving (UX-005 group).
