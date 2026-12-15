# Coverage registry (round 4)

Owner: orchestrator (only writer). Statuses per `00_AUDIT_PACK_v6.md` › 00.

## Team (medium preset, chosen at Stage 2)

One Android app with a pure-Kotlin core (6.9k + 22.3k lines), large custom UI, two languages, one owner. Medium preset, with A11 L10N joined to UX because there are only two languages, and A12 DATA as its own agent because persistence grew a lot (locked backups, partner packets, documents, migrations). Red team and synthesis are separate fresh agents.

| Agent | Roles | Prefix | Report | Checks owned |
|---|---|---|---|---|
| A01 | Architecture + Code + Integration (A01+A02+A09) | ARC | agents/A01_STRUCTURE.md/.json | C6 |
| A03 | Logic + QA (A03+A08) | LOGIC | agents/A03_LOGIC.md/.json | C5, C8, joins C4 |
| A12 | Data lifecycle | DATA | agents/A12_DATA.md/.json | C2, C3, C4 |
| A07 | Security + Reliability + Performance (A07+A06) | SEC | agents/A07_SECURITY_PERF.md/.json | — |
| A04 | UI/UX + Languages (A04+A11) | UX | agents/A04_UI_LANG.md/.json, evidence/A04/interface-inventory.md | C1, C10 |
| A05 | Product | PROD | agents/A05_PRODUCT.md/.json | — |
| A10 | Red team (after cross-review) | RED | agents/A10_RED_TEAM.md/.json | C7 check |
| SYN | Final synthesis, fresh context | SYN | 01–11, FINDINGS.json | — |

Runtime: the app cannot be built or run here (Android SDK blocked). App runtime = BLOCKED for everyone. Core = rung 3.

## Subsystems (statuses filled in after hand-offs)

| Subsystem | Agent(s) | Status | Rung | Notes |
|---|---|---|---|---|
| Saving model, goals, cash × goals | A03, A12 | INVESTIGATED / VERIFIED (core) | 3 core, 5 app | see agent reports |
| Budget maths: limit, recurring in limit, month start, week view, travel | A03 | INVESTIGATED / VERIFIED (core) | 3 core, 5 app | see agent reports |
| Entry flows: +, refunds, split, favourites, notes/tags/receipts, borrowed | A03, A04 | INVESTIGATED / VERIFIED (core) | 3 core, 5 app | see agent reports |
| Cash bills on every entry + guesses | A03, A12 | INVESTIGATED / VERIFIED (core) | 3 core, 5 app | see agent reports |
| Stocks and trades | A03 | INVESTIGATED / VERIFIED (core) | 3 core, 5 app | see agent reports |
| Persistence, migrations, backups, locked backups, auto backup, safety copies | A12, A07 | INVESTIGATED / VERIFIED (core) | 3 core, 5 app | see agent reports |
| Partner sharing (core merge, crypto, transport) | A12, A07, A01 | INVESTIGATED / VERIFIED (core) | 3 core, 5 app | see agent reports |
| Documents vault, receipts storage | A07 | INVESTIGATED / VERIFIED (core) | 3 core, 5 app | see agent reports |
| Bank notifications, bank CSV import, export | A03, A07, A12 | INVESTIGATED / VERIFIED (core) | 3 core, 5 app | see agent reports |
| Widgets (18), quick tile, shortcuts, QuickAdd intents | A01, A04, A07 | INVESTIGATED / VERIFIED (core) | 3 core, 5 app | see agent reports |
| Reminders, BillsNote, budget alerts, contracts warnings | A01, A07 | INVESTIGATED / VERIFIED (core) | 3 core, 5 app | see agent reports |
| Updater (silent install), CI, signing | A07 | INVESTIGATED / VERIFIED (core) | 3 core, 5 app | see agent reports |
| Settings and all pages, look, Help, tour | A04, A05 | INVESTIGATED / VERIFIED (core) | 3 core, 5 app | see agent reports |
| Home, Budget, Money, Coming up, Recurring, Review stories, tablet | A04, A05 | INVESTIGATED / VERIFIED (core) | 3 core, 5 app | see agent reports |

## Check matrix

| Check | Owner | Status | Evidence | Rung |
|---|---|---|---|---|
| C1 languages & layout | A04 | VERIFIED (translations) / INVESTIGATED (fit) | evidence/A04/lang-matrix.md, text-fit-results.md | 3 / 4 |
| C2 migration | A12 | VERIFIED | evidence/A12/c2_*.txt, fixtures/ | 3 |
| C3 backup round-trip | A12 | VERIFIED (core) | evidence/A12/c3_*.txt | 3 (app restore flow 5) |
| C4 long-run simulation | A12 (+A03) | VERIFIED, 5 seeds × 1018 days, two phones | evidence/A12/c4_simulation.txt | 3 |
| C5 formatting & totals | A03 | VERIFIED, partly fails | agents/A03_LOGIC.md, evidence/A03/ | 3 |
| C6 settings × surfaces | A01 | INVESTIGATED | evidence/A01/settings-surfaces.md | 5 (2 rows 3) |
| C7 owner decisions | all, A10 checks | INVESTIGATED / VERIFIED (core) | 3 core, 5 app | see agent reports |
| C8 previous audit follow-up | A03 | VERIFIED where core | evidence/A03/c8-followup.md | 3 / 5 |
| C9 verification ladder | all | Done: every report names its rung | each report | — |
| C10 interface inventory | A04 | INVESTIGATED | evidence/A04/interface-inventory.md | 5 (fit 4) |


Correction (cross-review): the manifest declares 15 widget providers (33 layouts), not 18.
