# Coverage registry (round 3)

Owner: orchestrator (only writer). Statuses per `00_AUDIT_PACK_v5.md` › 00: NOT_STARTED / IN_PROGRESS / INVESTIGATED / VERIFIED / BLOCKED.

## Team (medium preset, chosen at Stage 2)

The project is one Android app with a pure-Kotlin core (≈4.2k + 14.5k lines), a large custom UI and one owner. That is "medium": several modules, real UI, no backend. Six specialists, then a separate red team and a separate fresh-context synthesis.

| Agent | Roles | Prefix | Report |
|---|---|---|---|
| A01 | Architecture + Integration (A01+A09) | ARC | agents/A01_ARCHITECTURE.md/.json |
| A02 | Code quality | CODE | agents/A02_CODE.md/.json |
| A03 | Logic + QA/testing (A03+A08) | LOGIC | agents/A03_LOGIC.md/.json |
| A04 | UI/UX (investigation, then design studio) | UX | agents/A04_UI_UX.md/.json, mockups/ |
| A05 | Product | PROD | agents/A05_PRODUCT.md/.json |
| A06 | Performance + Security/Reliability (A06+A07) | PERF | agents/A06_PERFORMANCE.md/.json |
| A10 | Red team (after cross-review) | RED | agents/A10_RED_TEAM.md/.json |
| SYN | Final synthesis, fresh context | SYN | 01–10, FINDINGS.json |
| A11 | Extra checks the owner asked for (DE/EN layout, decision log, old-data migration, 3-year simulation, backup round trip, numbers & money) | ADD | agents/A11_ADDON_CHECKS.md/.json |
| A12 | Inventory: app shell, Home, Budget, outside entry points | INV1 | agents/A12_INVENTORY_HOME_BUDGET.md/.json |
| A13 | Inventory: + sheet, Money, account/goal/cash/recurring sheets | INV2 | agents/A13_INVENTORY_ENTRY_MONEY.md/.json |
| A14 | Inventory: Settings and remaining screens | INV3 | agents/A14_INVENTORY_SETTINGS_REST.md/.json |

Runtime inspection: the app cannot be built or run in this environment (Android SDK blocked). App runtime = BLOCKED for everyone. Core logic can be VERIFIED with JVM tests in /tmp copies.

## Subsystems

| Subsystem | Paths | Agent(s) | Status | Testing | Open questions / limits |
|---|---|---|---|---|---|
| Saving model + goals | core Saving.kt, Goals.kt, Ledger.kt; ui/SetAside.kt, GoalsUi.kt | A03, A01, A05, A04 | VERIFIED (core); UI INVESTIGATED | core scenario tests (A01, A03, A05) | UI runtime BLOCKED |
| Budget maths (limit, keep-at-least, travel, month stats) | core Ledger.kt, Ops.kt; ui/Budget*.kt, Charts.kt | A03 | VERIFIED (core); Charts UI NOT covered | core tests | |
| Entry flows (+ sheet, correct balance, refunds, currency) | ui/EntrySheet.kt, core Ops.kt, MoneyIn.kt, PlusCurrency.kt, Recognition.kt | A03, A02, A04 | core VERIFIED; EntrySheet INVESTIGATED; Recognition NOT covered | partial | UI-layer logic untestable here |
| Persistence, migrations, backups, recovery | WalletViewModel.kt, core Json.kt, Backup.kt | A06, A01, A03 | VERIFIED (core + JVM copy of save routine) | core tests, A06 race test | runtime BLOCKED |
| Recurring, ask-first, planned, owed, Coming up | core Ops.kt, AskFirst.kt, Upcoming.kt; ui/RecurringScreen.kt, ComingUpScreen.kt, AskFirstUi.kt | A03, A01 | VERIFIED (core) | core tests | AskFirstUi only from source |
| Android surfaces: reminders, widget, tile, shortcuts, budget alerts, intents, manifest | Reminders.kt, QuickAdd.kt, Widget.kt, QuickTile.kt, BudgetAlerts.kt, MainActivity.kt, AndroidManifest.xml, res/xml | A06, A01, A02 | INVESTIGATED (PendingIntent collision computed in JVM) | static + JVM | runtime BLOCKED |
| Network: rates, stocks, updater, signing, CI | WalletViewModel rates, StockPrices.kt, core StockQuotes.kt, Updater.kt, .github/workflows, build.gradle.kts | A06 | INVESTIGATED | parsing tests | no network calls; secret presence unknown |
| App lock, privacy | AppLock.kt, ui/LockScreen.kt | A06, A04 | INVESTIGATED | static | |
| Settings, look presets, views | ui/SettingsScreen.kt, LookPreview.kt, ViewsUi.kt, core LookStyle.kt, Views.kt | A04, A05, A02 | INVESTIGATED | static | |
| Home, Money, Budget screens, tablet layout | ui/HomeScreen.kt, MoneyScreen.kt, BudgetScreen.kt, App.kt | A04, A06 (perf) | INVESTIGATED | static; core timings | no screenshots of the real app possible |
| Cash, cards, currencies, calculator, pay apps | core Cash.kt, Cards.kt; ui/CashPockets.kt, Currencies.kt, Calculator.kt, PayApps.kt, PayCards.kt | A03, A04, A10 | core VERIFIED; UI NOT covered by specialists → red team sweep | core tests | |
| German texts, help, onboarding | ui/Tr.kt, Help.kt, SetupScreen.kt | A04, A02, A05 | INVESTIGATED (text fit VERIFIED by measurement) | GermanTextTest, Playwright widths | |
| Architecture / module boundaries | whole repo | A01 | INVESTIGATED | — | |

| Categories, learned words, recognition, charts, stocks UI, calculator, pay cards, cash counting UI, help/tour | ui/CategoriesScreen.kt, LearnedWords.kt, Charts.kt, Calculator.kt, PayCards.kt, CashPockets.kt, Help.kt, core Recognition.kt, Names.kt | A10 | Recognition VERIFIED (46-entry sweep); rest INVESTIGATED (source) | A10 tests | large font scale static only |

## Stage notes

- Stage 3 cross-review: 00_CROSS_REVIEW.md.
- Stage 4 red team: agents/A10_RED_TEAM.md (verdicts on HIGHs and D1–D5, 7 new findings).
- Stage 5 runtime: BLOCKED for the app (no Android SDK, no device). Core behaviour exercised by JVM tests (A01, A02, A03, A05, A06, A10). Recorded by orchestrator.
- Stage 6 design studio: A04, mockups/decision-page.html, 20 items, render check clean (06_MOCKUP_INDEX.md), published https://claude.ai/artifact/4tX4ZGeVHawQnQ8LNMtgzT.
- Owner follow-ups (10 Dec, 22:30–22:40 Berlin): extra checks (A11) and a button-by-button inventory of every screen (A12–A14) were added after the first synthesis; a second fresh-context synthesis pass merged them (146 findings). Inventory: 528 elements on 113 screens, sheets and dialogs → INVESTIGATED from source; old-data migration (5 versions), 3-year simulation, backup round trip, money format/parse → VERIFIED in core; German labels: every tr() has German (VERIFIED by script); text fit measured with Inter (not on device); app runtime BLOCKED.
- Design studio second pass: items 21–24 added, render check re-run clean (24 items).
