# 01 Executive summary (audit round 3, final synthesis)

Baseline: main `9f591de` (after PR 59 and PR 60). Written by the synthesis (SYN) in a fresh context, then updated the same day in a second fresh-context pass after the extra checks the owner asked for (A11–A14). Details: `02_FULL_AUDIT.md`, all fields: `FINDINGS.json`.

## Overall assessment

SimpleWallet is in good shape for a one-person app. It covers every line of the owner's old Notes list, the daily actions are short (log spending = 2 taps plus digits), and the pure-Kotlin core is clean and well tested (219 tests, all green). PR 59 fixed most round-2 problems: goal money now stays in accounts, Set aside is capped, saving no longer blocks the screen, and an unreadable file leads to a recovery screen instead of a fresh start.

The weak spots are **where the new saving model meets older features** (cards, moves, other goals, people who owe you), **Android entry points** (reminder buttons), and **safety around updates** (no copy before a migration, no way back to the last APK). Nothing is CRITICAL. There is no P0. Seven findings are P1. All are small or medium fixes. The extra checks found no new HIGH problem, but many small ones the owner would notice every day: typed input that is lost, cut German labels, a sign trap on credit cards, and a hidden restore path.

Numbers: 146 findings (143 from agents, of them 46 from the extra checks; 3 from the synthesis). 15 merged as duplicates, 1 rejected (the owner had declined it). Open: **P0 0 · P1 7 · P2 40 · P3 83**. Status of all 146: CONFIRMED 104, PARTIALLY_CONFIRMED 22, UNVERIFIED 4, MERGED 15, REJECTED 1.

## Most serious problems (P1)

1. **Reminder "Mark paid" can hit the wrong payment** (PERF-1). Two planned payments made one after the other share one Android PendingIntent. Usually "Mark paid" then does nothing; after a re-post, tapping one note books the other payment. Checked in source and by test: 89 of 99 neighbouring ids collide. Fix: give each action its own Intent action or data (S).
2. **Set-aside money is not one rule in core** (RED-01, LOGIC-005). Set aside ignores what a credit card will take from the account. A savings-account goal counts money that another goal already holds (in the test, goals show 11.200 € on an 8.200 € account). Both reproduced again by the synthesis.
3. **Paying back through + › Received leaves "Lena owes you" open** (PROD-103). The money is counted twice in Coming up and in "After planned & owed".
4. **Backups do not leave the phone, and Help says the data is "only on your phone"** (PROD-104). The backup reminder has no button and names a Settings row that no longer exists.
5. **The newest change can be lost when the screen closes for good** (PERF-2). One line fixes it (`CoroutineStart.ATOMIC` or an app-wide scope).
6. **No safety copy before an update changes the data** (SYN-01). PR 59's migrations rewrote data on load. The original survives only until the second save.

Most serious new problems from the extra checks (all P2, all small fixes):
- **Credit card "Correct balance"** (INV2-01): typing what you owe as a plus number (as the card sheet shows it) books twice that amount as income. Reproduced by the synthesis. Decision page item 22.
- **Typed input lost without a question** (INV3-01, INV2-05, INV1-02): a new category name, a cash count after "Done", a half-typed entry when the app lock starts.
- **"Delete all data" can't be undone from where you land** (INV3-04): its safety copy can be restored only after doing setup again. And restoring an in-app copy counts as "backed up today" (INV3-05).
- **Deleting a money-in category** (INV3-15) turns refunds into income and can fill payday goals. Reproduced by the synthesis.
- **Cut German labels on your phone** (ADD-01, ADD-02, INV1-01): measured with the app's fonts. Decision page items 23 and 24.

## Most valuable opportunities

- A **"check my data" card** (SYN-03) that finds broken money states (free below 0, goals above the balance, cash count mismatch) and repairs them with one tap. It would also answer questions no agent could answer without the real file. Decision page item 21.
- A **month-end forecast line** (PROD-102, decision page item 4) and one muted "free after bills" line in Spend mode (PROD-101, item 3).
- **Weekly automatic backup to a synced folder** (PROD-104, item 6), with one restore path for every kind of copy (RC-12).

## Main systemic weaknesses (see `08_ROOT_CAUSE_ANALYSIS.md`)

RC-01: the data file has no version, and migrations run silently on every load. RC-02: set-aside claims are not one core rule. RC-03: linked entries have no typed link. RC-05: screens compute "now" and "coming" separately. RC-06/RC-07: no application layer, and commands arrive as loose Intent extras. RC-09: the app layer is never run or tested before it reaches the phone. New in the update pass: RC-10 typed input has no owner, RC-11 accessibility gaps sit in the shared components, RC-12 backups and safety copies are separate flows, RC-13 labels have no shrink rule.

## Strengths to keep

The pure core with no Android imports. Data from five old app versions (PR 9 to PR 57) loads without loss (one known exception, ARC-02). Three simulated years of daily use showed no drift in the numbers. Undo as a whole-data snapshot. Atomic save (tmp, fsync, rename) with a recovery screen that never overwrites an unreadable file. German number style and full German texts, checked by a test. The mockups-first process. Short daily paths. Base colours with good contrast in both themes.

## Recommended direction

Do one **stability release** before new features: the 7 P1 items, then RC-02 (one free-money rule), RC-07 (intent router) and RC-01 (versioned data). Add the cheap update-pass fixes to that release (card sign, keep typed input, restore after Delete all data). After that, the owner picks on the decision page (24 items, https://claude.ai/artifact/4tX4ZGeVHawQnQ8LNMtgzT; items 21–24 are new). No UI change is built before a pick. No rewrite is needed. See `03_ACTION_PLAN.md`.

## Extra checks the owner asked for (update pass)

| Check | What was done | Result |
|---|---|---|
| German / English layout | Every button, pill, tab and summary label measured with the app's Inter fonts at 360 dp, font size 1.0 and 1.3 (A11, A12) | At 1.0: 2 German main buttons, a Home card row, the Budget top card (Keep at least mode) and the Settings summaries are cut; one English pill wraps. At 1.3: many more. No German text is missing |
| Owner decisions | All findings compared with the decisions in project memory (A11); the synthesis read each quoted line again | 11 flags. Accepted: 3 findings are now SUBJECTIVE, 1 REJECTED (you had declined it), parts of 5 recommendations withdrawn. Kept: PROD-101 (one valid point no pick covers). 6 decisions the code does not follow → questions Q15–Q20 in `10_UNRESOLVED_QUESTIONS.md` (for example safety copies weekly, but you picked monthly) |
| Old versions | Wallets made by 5 old app versions (PR 9 … PR 57), loaded by today's app core | No money lost or created, loading twice changes nothing. Only exception: the known ARC-02 case (a balance corrected under the PR 57 model) |
| 3 years of use | 1 096 simulated days of real actions, checked every day | No drift. Two small findings (ADD-07, plus the known LOGIC-017) |
| Backup round trip | Every backup option, field by field | "Everything" is exact. "This month" moves the trip start (ADD-04) and makes paid planned items look recurring (merged into LOGIC-014). The round-2 goal-money loss is fixed |
| Numbers and money | Format and typing for EUR, USD, JPY, CHF, every rounding mode | Correct. A typed 18-digit number overflows to a negative amount (ADD-06) |
| Button-by-button inventory | Every screen, sheet, dialog and outside entry point (widget, tile, shortcuts, notifications), each element followed to its code (A12–A14) | 528 elements on 113 screens, sheets and dialogs checked from source. 38 new findings (3 MEDIUM, 35 LOW). Nothing in the inventory contradicted an earlier finding |

**BLOCKED in the extra checks:** the app could not be run (no Android SDK), so nothing was seen on a screen. Text fit was measured from font files, not on the phone. TalkBack, touch sizes, shortcuts, notifications and the widget were judged from source only. Backup side files outside wallet.json were not tested. Four findings need a device (UNVERIFIED: UX-009, UX-015, INV1-06, INV2-11).

## Acceptance gates (pack 01, Stage 8)

| Gate | Result | Evidence |
|---|---|---|
| 1 Understanding | PASS | `00_PROJECT_MAP.md` covers architecture, flows, integrations, risks |
| 2 Coverage | PASS | Every subsystem in `00_COVERAGE_REGISTRY.md` is INVESTIGATED or VERIFIED. Update pass: A12–A14 traced every screen, sheet, dialog and outside entry point from source (528 elements, 113 screens/sheets/dialogs). App runtime is BLOCKED for everyone (no Android SDK). The registry rows for A11–A14 are the orchestrator's to add (handoff) |
| 3 Specialists | PASS | A01, A02, A03, A04, A05, A06, A10 and the add-on agents A11, A12, A13, A14 each delivered a report and a valid JSON |
| 4 Evidence | PASS | Every P1 has file:line evidence and a test. First pass: PERF-1, PERF-2, RED-01, LOGIC-005, PROD-103 and SYN-01 re-checked in source, 6 findings by core test (225 tests, 0 failures). Update pass: INV2-01, INV3-15, ADD-06, INV2-08, ADD-07 reproduced by `SYN2CheckTest` (224 tests, 0 failures); INV1-02, INV1-05, INV3-01, INV3-04 checked in source |
| 5 Cross-system | PASS | A01 also held the integration role (A09). Seams are listed in A01 §3 and the A10 sweep |
| 6 Independent review | PASS | A10 red team challenged all HIGH findings and D1–D5. Both synthesis passes ran in a fresh context. The owner-decision flags of A11 were checked against memory by the synthesis itself (D6) |
| 7 Visuals | PASS | 24 items on one decision page (21–24 added by A04 in the update pass). A04's second render check: 96 screenshots, 0 JS errors, nothing pre-picked. The synthesis re-checked headless at 1400 and 390 px: 24 items, 4 fonts loaded, 0 errors, no sideways scroll, "0 of 24 picked". Frames are rebuilt from source, not captured. The published link still shows the 20-item version until the orchestrator republishes |
| 8 Prioritization | PASS | 0 P0, 7 P1, 40 P2, 83 P3 open. The action plan is ordered by value and dependencies |
| 9 Files | PASS | 01–10 and `FINDINGS.json` (146 findings, 13 clusters) exist. JSON validates. `check_refs.py` (now also the ADD and INV ids and items 1–24): all id references resolve, 0 problems; every mockup path resolves (`09_TESTING_AND_VERIFICATION.md` §5) |
| 10 Integrity | PASS | `git status --porcelain -- . ':!project-audit'` is empty, re-checked in the update pass. The only changes are inside `project-audit/` (round-2 files moved into `round2/` as staged renames, new audit files). No production code was changed |

No file was left out: the project has a UI, so `05` and `mockups/` apply.
