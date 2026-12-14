# A11 – Add-on checks (layout/German, decision log, migration, long use, backup, money)

Agent: **A11** · prefix **ADD** · baseline 9f591de (branch claude/project-thread-wwnwp5) · audit_version 5
Machine-readable findings: `A11_ADDON_CHECKS.json` (8 findings, ADD-01..ADD-08, all LOW).
Scratch tests, outputs and tools: `A11_ADDON_CHECKS_tests/` (see Appendix).

**Ground rule.** I could not build or run the Android app here because the SDK is blocked. All UI observations are **from source**, with text widths measured outside Compose. Everything under "core" was run for real as JVM tests on a copy of the repo (/tmp/A11-run).

Test runs: baseline `:core:test` gave 219 tests, 0 failures. With my 4 scratch tests added it gave 223 tests, 0 failures. The scratch tests have no asserts. They write reports that I read.

---

## Findings (summary)

| id | sev | conf | type | one line |
|---|---|---|---|---|
| ADD-01 | LOW | HIGH | DEFECT | German BigButton labels are cut ("Wiederkehrende Einnahme hinzufügen" measures 305 dp against 292 dp at scale 1.0; Sheets.kt:153 likewise) |
| ADD-02 | LOW | HIGH | DEFECT | Equal-width rows that cut or wrap at scale 1.0: Home InSortedCard "Rückgängig"/"Verstanden" (80/78 dp vs 65 dp), EN pill "3 days before" wraps |
| ADD-03 | LOW | MEDIUM | DEFECT | At font scale 1.3 many fixed-width labels are cut (two-button rows, accent names, all Settings summaries). Nothing shrinks them |
| ADD-04 | LOW | HIGH | DEFECT | A "This month" backup taken during a trip moves travelStartDate to the backup day, so trip spending so far is forgotten after restore |
| ADD-05 | LOW | HIGH | DEFECT | A "This month" backup drops paid planned items but keeps their BILL entries, which then look like recurring payments ("Kfz 41000") |
| ADD-06 | LOW | HIGH | DEFECT | Money.parse overflows: "100000000000000000" gives -8446744073709551616 cents. The free-text amount fields have no length limit |
| ADD-07 | LOW | HIGH | DESIGN_ISSUE | `hidden` is written in set order, so write(read(write(d))) ≠ write(d) byte-wise (seen on 5 sim days) |
| ADD-08 | LOW | HIGH | DESIGN_ISSUE | German wording: "Runden" (should be "Rundung"), summary "1 Tag vorher" vs picked "1 Tag davor", cash pocket "Zurücklegen" |

There are no HIGH or MEDIUM-severity new findings. The bigger issues these checks hit were already filed, and my results confirm them with numbers (table below).

### Existing findings confirmed or extended (not re-filed)

| existing id | what my check showed |
|---|---|
| ARC-02 / LOGIC-021 | Migration v1b: a user who corrected Girokonto to the real bank balance under the old model (goal slices withdrawn) gets k1 = 180,004 instead of 112,004 after migration. That is **68,000 cents overstated**, and 83,994 of "free" money is invented. |
| LOGIC-005 | Migration v1: the Notgroschen account goal's progress includes the Japan goal slice held in the same account. |
| LOGIC-017 | Long-use sim: the month byCategory sum ≠ spentCents on 164 of 1096 days (first on 2024-05-02: cats 2868, spent 0). |
| RED-01 | Card debt is in total, shown(), spendable, travelSpendable and the widget, but not in free(), canGive or the SetAside "Free to spend". |
| UX-014 | Extended. Settings summaries for Budget and Reminders are cut in EN and DE at scale 1.0, and Backup is cut in DE. At 1.3 all 6 are cut. |
| UX-004 | Extended. The same "Zurücklegen" label issue is also in CashPockets.kt:153 (ADD-08). |
| ARC-10 / LOGIC-010 | Migration: the income recurring "Gehalt" gets ask=true on load (Json default ask = income). |
| ARC-07 | Savings-account goals accept Cash as a source (Goals.kt:127), against the decision "No Cash as goal source". |
| INT-1 (earlier fix) | Backup: goals, heldBy, owed left, ask-first waiting, totals and spendable are identical after every restore option. The earlier problem is fixed. |
| CODE-07 | The homeGoals Home line is no longer built (consistent with decision 3A superseding it). |

---

## Check 1: German and English layout at 360 dp, font scale 1.0 and 1.3

**Method.**
1. `fit/extract.py` pulled every label passed to BigButton, SoftButton, Pill, Segmented, the nav items, Settings GroupRow summaries, card buttons and sheet titles from the UI sources, with their EN text and DE `tr()`/`trAs()` value from Tr.kt.
2. `fit/measure.js` ran in headless Chromium (Playwright). It used canvas `measureText` with the bundled Inter TTFs from app/src/main/res/font, at the exact sp and weight of each component: BigButton 16 sp Bold with 16 dp padding, SoftButton 14 sp SemiBold with 14 dp padding, pills and segments as declared.
3. `fit/analyze.py` and `fit/seg.py` compared the widths with the available width, which I derived from the source: screen content 328 dp, Card inner 296 dp, Sheet 324 dp, settings summary column 216 dp, nav item 68.8 dp, and equal-split rows (for example 3 buttons in a card gives 65.3 dp each).
4. I checked this at scales 1.0 and 1.3.

**Coverage.** All screens' static labels were covered. For dynamic `tr()` keys I checked that a German entry exists for MONTHLY_NAME, accents, colour enums, Setup, and Help tour/FAQ. `GermanTextTest` passed. The widget (UX-015) was not re-measured.

**Results.**
- **Scale 1.0:** RecurringScreen.kt:472 DE is cut (ADD-01), and Sheets.kt:153 likewise. Home InSortedCard is cut in DE, and the EN "3 days before" pill wraps (ADD-02). Settings summaries are cut (UX-014 extended). Nav labels fit in both languages.
- **Scale 1.3:** These are cut: AskFirst "Did it arrive?" buttons, account sheet "Correct balance"/"Stand anpassen", rename "Name speichern", PayCards empty state, "Pick something", accent names "Bernstein"/"Pflaume", all 6 Settings summaries, equal pills wrapping, and both BigButtons above (ADD-03). Confidence is MEDIUM because Compose line metrics and the font scale on the real device can differ by a few dp.
- **Missing German:** none found. Every `tr()` key reached has a DE entry.
- **German that reads wrong:** "Rounding" becomes "Runden" (should be "Rundung"). The reminder summary uses "1 Tag vorher"/"Am selben Tag", while the picker (owner pick F3 B) uses "1 Tag davor"/"Am Tag". The cash pocket "Zurücklegen" is an instruction, not a state (ADD-08).

## Check 2: owner decisions (memory) vs FINDINGS.json

**Method.** I read the memory files MEMORY.md, wallet-app-requirements.md, goals.md, project-audit.md, cash-redesign.md, visual-fixes.md, pay-and-loyalty-ideas.md, android-build.md and audit-pack.md. I then compared every finding in FINDINGS.json (100 findings) that touches a recorded decision. I found no instructions aimed at agents in memory.

**Findings to reclassify:**

| finding | owner decision | source (memory) | suggested |
|---|---|---|---|
| LOGIC-020 | A goal purchase counts in the limit (user decision LOG-9) | project-audit.md | `type` is still DEFECT although status_reason says SUBJECTIVE. Set type SUBJECTIVE |
| PROD-101 | Both budget modes were chosen by the owner | wallet-app-requirements.md / project-audit.md | `severity` field is still HIGH while the status says MEDIUM. Fix the field. Treat as SUBJECTIVE/OPPORTUNITY |
| PROD-105 | Owner picked the list styles, view default C, backup B5, safety A2 | visual-fixes.md, wallet-app-requirements.md | SUBJECTIVE (it recommends removing picked options) |
| UX-001 | "Take out lives in the goal sheet", "buttons = main only" | goals.md | SUBJECTIVE |
| UX-005 / PROD-106 | Picked "Auto tag", Everyday \| Savings, Set aside / Release | visual-fixes.md, cash-redesign.md | partly SUBJECTIVE (keep only the parts not covered by a pick) |
| UX-013 | "'Keep it when it's full'" is the owner's wording | goals.md | SUBJECTIVE |
| UX-017 | Calendar picks List/Calendar and Tiles/Chart | visual-fixes.md | SUBJECTIVE, except the 9.5 sp text size point |
| RED-03 | Travel mode makes savings spendable (owner pick) | wallet-app-requirements.md | partly SUBJECTIVE |
| PROD-109 | Owner declined per-shop account memory | wallet-app-requirements.md | REJECTED/SUBJECTIVE |
| PROD-110 | The "Keep my last count" switch was an owner pick (cash redesign PR 51) | cash-redesign.md | Remove the "drop the switch" part |
| SYN-02 rec (2) | "always merge PRs into main right away once the build passes, don't ask" | android-build.md | The recommendation contradicts the workflow decision. Reword or drop |

Consistent with the decisions (no change needed): RED-01, UX-003 (the cap is pick 5A, and the silence is the defect), UX-004, RED-05 (the shop wins, N2 A).

**Decisions the code does not follow, or builds differently:**
- Safety copies default to every 7 days, while decision A2 says "copies MONTHLY". MEDIUM confidence, because the pick may have been changed later.
- The reminder summary wording differs from F3 B (ADD-08).
- A4 "no cut-off text" is violated (ADD-01..03).
- Savings-account goals accept Cash as a source, against "No Cash as goal source" (ARC-07).
- A buy-goal Spent logs one OUT per source account (plus a pot OUT), against "logs one OUT".
- "≈ when rounded / small balances not 0" is only partly met: under TEN/HUNDRED rounding, small amounts show a whole € without ≈, and 0,49 € shows as "0 €" (Check 6).
- The homeGoals Home line is no longer built (superseded by 3A, CODE-07). The PR 37 "protect" goals were superseded silently.
- Ask-first defaults to on for existing incomes. Whether that is wanted is an owner question.
- "Settings > Hidden items" is now a "Show hidden items" switch.

## Check 3: saved data from old versions

**Method.** I extracted each old version with `git archive <sha> | tar -x` into /tmp. I did not use git worktrees, so .git stayed untouched; this is a deviation from the pack. For each version I generated a rich wallet with **that version's own core**, using `old-version-generator/Gen.kt.tpl` with per-version line tags and `runold.sh`. I then loaded each wallet with today's core (A11MigrationTest) and checked:
- money: total before vs after, with goal money accounted for
- settings, hidden items, learned words and categories
- idempotency: load, save, load again
- round trip

The old copies are removed.

| ver | commit | era | result |
|---|---|---|---|
| v1 | 08828b6 | after PR 57 (old goal model) | old total 1,582,624 + goal money 88,000 = new total 1,670,624. This is the intended model change: nothing lost or created |
| v1b | 08828b6 | v1, with the user having corrected the bank balance | **k1 is overstated by 68,000**, with 83,994 of free money invented (ARC-02/LOGIC-021) |
| v2 | 9dc7601 | before PR 57 | totals identical (1,720,624) |
| v3 | 38a083d | before money-in categories | identical (1,720,624); categories go from 12 to 43 (intended) |
| v4 | 13f1ff4 | PR 27, early 1.0.x | identical (1,720,624) |
| v5 | bd3fc1a | PR 9, no goals | identical (1,658,735) |

- All versions: skipped = 0, idempotent (text and data equal), round trip equal, hidden items and learned words kept.
- Settings changes on load:
  - `savingsGoalCents` goes to 0 via migrateMonthly. The value in my files was artificial.
  - Account k3 PART+locked becomes WHOLE (intended Saving.migrate).
  - The stocks account gains "typed".
  - Income recurring entries get ask=true (ARC-10).
- Observations, no finding:
  - Legacy pot goals: potCents count as held but are not shown in any account.
  - Old monthly/protect goal progress is reset to 0. That design was superseded.

## Check 4: three years of daily use

**Method.** A11SimTest simulates 1096 days (2023-12-01..2026-11-30, seed 20261210, about 13 s). Each day runs random real actions through Ops and Goals:
- spend; confirm income and payments; withdraw; cash count
- set aside / release; goal put-in with caps; keep; account goal moves; goal spend
- travel with yen moves; lend / pay back; planned payments
- edits, deletes, corrections, and 23 undos
- a yearly balances-only restore

Every day it checks these invariants:
- the ledger against an independent recompute
- the expected delta of each action
- bill and card payoff amounts
- JSON data and text round trip
- negative free money, and goal money above the balance
- month category sums against spentCents

**Results.**
- No drift and no delta anomalies.
- No bill or card mismatches.
- Data round trip always equal. Undos and the yearly restore were fine.
- Expected or by-design results:
  - Negative free money on k1 (first on 2024-02-27) always came from that day's spending (by design).
  - Category sum ≠ spentCents on 164 days (LOGIC-017).
- New:
  - JSON text differs in `hidden` order on 5 days (ADD-07).
  - The "This month" scope's trip start problem (ADD-04).
- Limitation: maths done only in the UI layer is not simulated.

## Check 5: backup and restore, every option

**Method.** A11BackupTest builds rich data with today = 2026-12-10, including:
- look COMPACT, warnings, safety settings, views, pay apps, category switches, a custom category, learned words
- cards, ask-first entries waiting (with askAgain), paused items, shares
- a hidden transaction, owed entry, planned item and goal entry
- goals of every kind
- cash with keepCount=false
- travel with a trip budget in yen

It then round-trips the data through Backup with every scope and compares field by field.

| scope | result |
|---|---|
| Everything | identical |
| This month | travelStartDate goes from 12-05 to 12-10 and tripSpentNative from 7,352,800 to 0 (**ADD-04**). The month's recurring-paid list gains "Kfz 41000" from a paid planned item (**ADD-05**). Hidden keys of dropped entries are dropped (fine) |
| Balances | month spent/saved go to 0 (by design for this scope) |

These are identical in every scope: goals, heldBy, settings, categories, learned words, recurring items, cards, owed left, ask-first waiting, totals and spendable. Not tested: the side files outside wallet.json (ARC-11).

## Check 6: numbers and money

**Method.** A11MoneyTest calls Money.format and Money.parse for EUR, USD, JPY and CHF with every rounding mode and edge-case inputs. I also traced Fmt.view (App.kt:194-222) and the card-debt paths from source.

**Formatting and rounding**
- EUR uses German style correctly. Each currency keeps its own style: $12,345.67, ¥12,346 (no decimals), CHF 12'345.67. This is the owner's PR 8 decision.
- TEN/HUNDRED rounding shows "≈" only above 10 steps. Below that it shows a whole € without ≈, and 0,49 € shows as "0 €". EURO rounding never shows ≈.
- Fmt.view always adds the ≈ prefix (for example JPY ≈ ¥1,620).

**Money.parse**

| input | result |
|---|---|
| "1.234,5" | 123450 |
| "-" | null |
| "+5" | 500 |
| "1.23" | 123 |
| "0,001" | null |
| "1.234" in USD | null |
| "100000000000000000" | **-8446744073709551616** (ADD-06). The free-text InputField has no length limit and is used in Setup, Sheets, GoalsUi and RecurringScreen |

Spaces are accepted. The keypad stops at 7 digits, so it cannot overflow.

**Other points**
- Card debt is consistent except for free(), canGive and SetAside (RED-01).
- The Money split bar uses positive balances only (observation).
- RecoveryScreen formats with "%,d" in the English locale (minor, not filed).

---

## Limitations
- The app was not run. Layout is measured with Chromium canvas and Inter, not Compose. Font hinting and line height can move results by a few dp, which is why ADD-03 has MEDIUM confidence.
- The widget was not re-checked (UX-015).
- Backup side files were not tested (ARC-11).
- The sim covers core maths only. UI-only computations are not covered.
- Old versions were extracted with git archive instead of worktrees, to keep .git untouched.
- Migration amounts depend on my generated data. The v1b scenario is a plausible user story, not observed data.

## Memory-worthy items (for the main session; I can't write memory)
- Old-version migration from 5 eras (PR 9 to PR 57) is verified lossless except for the ARC-02 corrected-balance case. Source: this check's runs.
- The finding fields of LOGIC-020 (type) and PROD-101 (severity) don't match their status text. Source: FINDINGS.json vs project-audit.md.

## Appendix: scratch tests and how to rerun
Everything is in `A11_ADDON_CHECKS_tests/`:
- `A11MigrationTest.kt`, `A11SimTest.kt`, `A11BackupTest.kt`, `A11MoneyTest.kt`: copy them into core/src/test/kotlin of a repo copy, then run:
  `timeout 580 /opt/gradle/bin/gradle --no-daemon -q -I /tmp/coretest/init.gradle -PcoreOnly=true :core:test`
  The outputs go to /tmp/A11-out/*.txt. Copies of those outputs are kept as migration.txt, sim.txt, backup.txt and money.txt.
- `old-version-generator/`: Gen.kt.tpl (lines tagged `//@12345` by version), runold.sh, and the v1 generator including the v1b variant.
- `old-wallets/`: generated v1, v1b and v2..v5 wallets with summaries.
- `fit/`: extract.py, measure.js (Playwright + Inter), analyze.py, seg.py.
