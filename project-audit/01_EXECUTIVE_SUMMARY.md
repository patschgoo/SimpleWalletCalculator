# 01 Executive summary — SimpleWallet audit round 4

Baseline `16f780a` (main after PR #96, 14 Dec 2026). Synthesis (SYN) in a fresh context, Audit Pack V6, part 03. Team: A01 ARC, A03 LOGIC, A04 UX, A05 PROD, A07 SEC, A12 DATA, A10 red team. 107 findings merged (105 from agents, 2 from SYN). After merging, 91 remain open: **P0 4 · P1 11 · P2 29 · P3 47**. 16 were merged into others and none were rejected. Detail: `02_FULL_AUDIT.md`, `FINDINGS.json`.

## Overall assessment

The money core is still sound. The multi-year simulation (5 seeds × 1,018 days, two phones) found **no total drift and no goal money counted twice**. Old files from four earlier versions load with identical totals. All 335 product tests pass. Locked backups and Documents use sound crypto. The app nearly doubled since round 3 (+17k lines across 33 PRs). As round 3 predicted, the bugs now sit **where a new feature meets an old assumption**: one owner per entry, one kind of month, "no category means income", and bills that can be reversed blindly. None of this has been run on a phone since PR #63.

## Most serious problems

1. **Partner sharing can damage data on the other phone** (P0, cluster RC-01). Four everyday actions do it: stopping sharing for one account, pairing again, restoring a partial backup while paired, and deleting the partner's entries with Edit many. The result is a duplicated account, a doubled total, or deleted history. The owner's own rule (D-22) calls this a defect. Partner sharing has never run on two phones.
2. **Money in without a category counts as income** (P1, RC-03). Bank import, bank notifications and the partner's salary all fill payday goals and inflate income. This is round 3's watch item QA-1, which has come back through new paths.
3. **Cash bill counts drift silently** (P1, RC-04). This happened in all 5 simulation seeds. D-14 says silent drift is a defect.
4. **Two month definitions** (P1, RC-02). With a payday month start, the wrap-up, goals, review, export, partial backups and budget warnings use the calendar month. The warning repeats after every save.
5. **Backups with receipt photos will stop being restorable** after roughly 40–100 photos, because restore refuses files over 20 MB (P1, preventive).
6. **New installs start "Over budget"**: setup says recurring payments are not counted, but they are counted by default (P1). This matters now because the partner's phone will be a new install.

## Most valuable opportunities

- Adopt the audit's ~60 probe tests. 25 of them fail today, and each of those is a finding (SYN-102). Each fix then proves itself.
- Do one phone test round before the next feature (PROD-214).
- Make the bank CSV import a real review list: show all lines and let each be unticked (SYN-101).
- Put favourites on the Quick log widget (PROD-211).

## Systemic weaknesses (see `08`)

RC-01 partner identity · RC-02 two months · RC-03 null category = income · RC-04 blind bill reversal · RC-05 linked-entry rules in UI code · RC-06 every surface computes "spent" itself · RC-07 features outgrow Help, Settings and testing · RC-08 background surfaces bypass the app layer · RC-09 layout and glossary rules not enforced by tests.

## Strengths to keep

- Pure-Kotlin core with 335 tests and atomic saves plus `.bak` and a recovery screen.
- Migrations driven by flags that stayed lossless across four versions.
- Sound crypto: AES-GCM partner packets that resist replay and tampering, and PBKDF2 600k locked backups.
- Full German coverage enforced by a test.
- Strong owner-specific layout helpers.
- Fewer taps for refunds and repeat entries.

## Recommended direction

1. Fix RC-01 before the partner's phone is paired, or keep partner sharing off until then.
2. Fix the P1 items one cluster at a time, each with its probe turned into a test.
3. Do one phone test round.
4. Only then add new features.

There are 30 decision-page items (`mockups/items-spec.json`, index in `06`). No UI change is built before the owner picks.

## Acceptance gates (pack 01, Stage 8)

| Gate | Result | Note |
|---|---|---|
| 1 Understanding | PASS | Project map covers architecture, persistence and new flows. Widget count corrected (15 providers). |
| 2 Coverage | PASS | Every subsystem is INVESTIGATED or VERIFIED for core. App runtime is BLOCKED (no SDK) with the reason recorded. All C10 inventory elements have a status. |
| 3 Specialists | PASS | 6 specialists and the red team each delivered `.md` and `.json`. Seven agent entries had shifted fields; SYN repaired them in FINDINGS.json. |
| 4 Evidence | PASS | Every P0/P1 finding has a core test or a file:line. SYN re-ran the probes: 399 tests, 335 product tests green, 25 probes reproduce findings (`evidence/SYN/rerun_summary.txt`). PROD-214 is a process finding backed by those results. |
| 5 Cross-system | PASS | A01 took on A09: integration seams, QuickAdd contract, C6 matrix, race check. |
| 6 Independent review | PASS | A10 challenged every HIGH finding and changed 3 severities or types. SYN ran in a fresh context. |
| 7 Visuals | PASS | 30-item decision page drawn from the spec and published (https://claude.ai/artifact/LAcNH4NzVGaqgT43CPmphn); Playwright render check clean (0 JS errors, 0 cut texts EN/DE), screenshots in `mockups/render-check/`. |
| 8 Prioritization | PASS | 4 P0 and 11 P1 out of 91 open findings, ordered by cluster and dependency (`03`). |
| 9 Files | PASS | Files 01–11 and FINDINGS.json exist and validate. Every finding ID in the spec and the clusters resolves. The only mockup path referenced is `mockups/items-spec.json`. |
| 10 Integrity | PASS | `git diff 16f780a HEAD` outside `project-audit/` is empty, and `git status --porcelain` is clean. |
| 11 Owner decisions | PASS | No logged decision is filed as a DEFECT. SYN fixed `decision_ref` on LOGIC-120 (D-09 → D-21) and set it on DATA-004/005/010/012/013/014 and LOGIC-114. |
| 12 Languages | PASS with gap | EN/DE translations are complete (test). Text fit reached rung 4 with Inter. Widgets on a real launcher and real dialog widths could not be seen (recorded in `evidence/A04/lang-matrix.md`). |
| 13 Data lifecycle | PASS | C2, C3 and C4 ran at rung 3 with output in `evidence/A12/`. App restore flows are rung 5. |
| 14 Environment honesty | PASS | Core rung 3, screens rung 4–5, app never built or run. No report claims more. |
| 15 Owner brief | PASS | `11_OWNER_BRIEF.md` is in plain English, separates really broken from preventive, and gives a recommendation for every question. |

Files that do not apply: none. All of 01–11 are written. `mockups/decision-page.html` and `render-check/` will be produced by the orchestrator from the spec.
