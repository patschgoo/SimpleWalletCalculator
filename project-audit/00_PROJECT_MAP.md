# SimpleWallet: project map (audit round 3, v5 pack)

Written by the orchestrator before the round 3 investigation, from the repository at the baseline below, the round 2 map (`round2/PROJECT_MAP.md`) and the project notes. Round 1 and 2 output is kept unchanged in `project-audit/round2/` for reference; its findings are **not** accepted as fact in this round.

## 0. Baseline (Principle 5)

- `git rev-parse HEAD` of the audited code: `9f591deea10aaf47726782b8c5e26ad25795dedd` (main after PR 60, 10 Dec 2026). The audit branch `claude/project-thread-wwnwp5` has the same app/core tree (verified with `git diff --stat 9f591de HEAD -- app core` = empty).
- `git status --porcelain` outside `project-audit/` at start: empty (clean).
- Builds and tests run only in copies under `/tmp/` (core tests: copy repo, strip Android plugins from `build.gradle.kts`, Gradle init script pointing at a Maven Central mirror, `-PcoreOnly=true :core:test`).

## 1. What the project is for

SimpleWallet is a personal Android budget and wallet app for one user (the owner, German speaker), built to replace a German Notes-app money list. It lets you log spending and money in, see what is left of a monthly limit, keep balances per account (bank, savings, cash by bills and coins, stocks, credit card), and plan and track future payments, recurring payments, money owed and goals. UI in English and German; German number style; EUR main currency with other currencies supported. The owner decides every UI change from dark-mode mockups before anything is built.

## 2. Technology and environment


| Item | Value |
|---|---|
| Language | Kotlin 2.1.0, JVM 17 |
| UI | Jetpack Compose (BOM 2024.12.01), Material 3 used only lightly; almost all components are custom |
| Android | compileSdk/targetSdk 35, minSdk 26, single Activity (`MainActivity`) |
| Build | Gradle (wrapper), AGP 8.7.3, R8 minify + resource shrink on release |
| Libraries | androidx core/activity/lifecycle, biometric 1.1.0, fragment-ktx, zxing core (barcodes), Play Services code scanner |
| Storage | One JSON file `wallet.json` in app files, hand-written (de)serialiser, `.bak` copy, safety copies, side files (`stock-quotes.json`, learned words, view memory) |
| Network | frankfurter.app (ECB exchange rates), Yahoo Finance unofficial endpoints (stock search and prices), GitHub Releases API (self-update) |
| CI | `.github/workflows/build.yml`: `:core:test` + `:app:assembleRelease`; only `main` republishes the GitHub release `latest` |
| Tests | 31 test files, 219 tests, all in `core/` and all passing at baseline (run in a separate copy). `app/` has none. `GermanTextTest` (core) reads app sources and fails on any tr() text without a German entry |
| Size | `core/` about 4.2k lines (24 files); `app/` about 14.5k lines (12 top-level files plus 35 in `ui/`); `ui/Tr.kt` (German map) 124 KB, `EntrySheet.kt` 85 KB, `SettingsScreen.kt` 71 KB |

**Development environment limit:** cloud sessions can't download the Android SDK (dl.google.com is blocked). Only `core/` can be compiled and tested here. The app can't be built, installed or run, and no emulator is available.

## 3. Structure

The directory names mostly match what the files contain. Exceptions are noted.

```
core/src/main/kotlin/app/simplewallet/core/   pure Kotlin, no Android imports
  Model.kt        WalletData, Account (5 kinds), Tx (9 kinds), Recurring, Planned, Owed, Goal, Category, Settings (91 fields), enums
  Ledger.kt       read model: balances, totals, spendable, month stats, scheduled entries, recurring and money-in items for Budget
  Ops.kt          pure state changes: add/edit/delete tx, lend/owed, planned, recurring processing, cards, currency switch, travel, setup, categories, wrap-up
  Goals.kt        goal model (buy / savings account / every month). Since PR 59 goal money STAYS in its account as named set-aside money (Ledger.goalIn); Set aside capped to free money (capPutIn/maxPutIn/maxTakeOut), Release, Keep, Spent, payday filling, month end
  Money.kt        Cents = Long, formatting, parsing, global Money.currency (mutable singleton)
  MoneyIn.kt      money-in categories, migration of old income entries
  Cats.kt         per-category Spent/Received switches and migration
  Cash.kt         bill and coin counts, two pockets, saveCount
  Cards.kt        credit-card debt and pay-off helpers
  PlusCurrency.kt rules for which currency the + sheet starts in
  Json.kt         WalletJson read/write, readReport, migrations as flags (moneyIn, moneyIn2, cats3, inSorted)
  Backup.kt       backup and restore format helpers
  Calendar.kt     calendar items (planned, recurring, owed) used by Budget › Calendar and Reminders
  Recognition.kt  category guess from "what for" text (German and English dictionary plus learned words)
  Names.kt        recognises first names → Family & friends
  StockQuotes.kt  URL building and JSON parsing for Yahoo search and prices (no network)
  PayApps.kt      known pay-app package list (no Android calls; the name is misleading)
  Views.kt        per-view defaults and "remember this" logic (Settings › Screens)
  Saving.kt       (new, PR 59) one saving model: Everyday | Savings switch, migration that puts goal money back into accounts
  Upcoming.kt     (new) Ledger.upcoming / Coming groups for the Coming up page
  AskFirst.kt     (new) recurring items that ask before booking (Recurring.ask)
  BudgetAlerts.kt (new) budget warning thresholds
  HomeWidget.kt   (new) widget text model
  LookStyle.kt    (new) look presets Calm / Compact / Colourful / Custom
app/src/main/java/app/simplewallet/
  MainActivity.kt          entry point; handles "Mark paid" intent extras; lifecycle → lock and refresh
  WalletViewModel.kt       state holder AND persistence (since PR 59: coalesced background save via AtomicReference, saveFailed banner, recovery mode when wallet.json can't be read), rates HTTP, stocks, backups, safety copies, goal messages, toasts (god object)
  Reminders.kt             AlarmManager daily check, notifications, snooze, boot receiver
  StockPrices.kt           HTTP for stock search and prices, morning background update
  Updater.kt               checks GitHub "latest", downloads the APK, hands it to the installer
  AppLock.kt               PIN (salted hash) and biometric lock, lockout timer, FLAG_SECURE switch
  ViewMemory.kt            remembered view state per tab
  QuickAdd.kt / Widget.kt / QuickTile.kt  (new) home-screen widget, quick settings tile, app shortcuts; QuickAdd.saved() after each save updates widget + budget warnings
  BudgetAlerts.kt (app)    budget warning notifications
  BackupSharedReceiver.kt  callback after sharing a backup file
  ui/  App.kt (tabs, + button, ~30 nullable sheet flags, page stack incl. Settings pages SET_*, side rail ≥840 dp) · ComingUpScreen · AskFirstUi · RecoveryScreen · SetAside (account Free/Set aside part) · HomeScreen · BudgetScreen/BudgetMoney/Charts/CalendarView
       · EntrySheet (the + sheet, 75 KB, 8 modes) · MoneyScreen · Sheets (account, owed, planned, etc.) · GoalsUi
       · CashPockets · RecurringScreen · SettingsScreen (71 KB; 6 rows + sub-pages since PR 59) · CategoriesScreen · Currencies · PayApps/PayCards
       · SetupScreen · LockScreen · Help · LookPreview · ViewsUi · Rows/Components/Theme/Icons · Tr.kt (German)
```

## 4. Main execution flows

1. **Cold start.**
   - `MainActivity.onCreate` creates `WalletViewModel`. Its `load()` reads `wallet.json` on the main thread (falling back to `.bak`) and runs migrations.
   - `refreshDay()` books due recurring payments and card pay-offs (`Ops.processRecurring`, `Ops.processCards`), runs `Goals.automatic`, and may fetch rates and stocks.
   - Then `App()` composes. With no data, the Setup screen shows instead.
2. **Change and save.**
   - The UI calls `vm.update(message) { d -> Ops.x(d, …) }`. `update` runs the change, then `Goals.automatic`, and stores an Undo snapshot.
   - It then calls `set(d)` → `save(d)`: newest pending data is serialized and written on an IO coroutine (tmp + fsync + rename, `.bak`); a failure sets `saveFailed`. While the recovery screen is up nothing is written.
   - There are about 124 `vm.update` call sites in the app.
3. **Log spending.** + → `EntrySheet` (keypad, "What for?", live category guess, account, date, currency) → `save()` (110 lines in the UI) → `Ops.addTx` (or `Ops.lend` or `Ops.receive`) → `Ops.learn`.
4. **Read model.**
   - `vm.ledger` is a `Ledger(data, today)` cached per data change.
   - Screens read balances, `monthStats`, `scheduled`, and the recurring and money-in lists from it. Some screens build their own `Ledger`.
5. **Month rollover.**
   - `Ops.pendingWrapUp` shows the wrap-up card on Home.
   - `Goals.monthEnd` auto-keeps monthly goals.
   - Budget always opens on the current month.
6. **Background.**
   - **Reminders:** an alarm fires `ReminderReceiver`, which parses `wallet.json`, works out `Reminders.overdue` and coming items, and posts notifications. The "Mark paid" action re-opens `MainActivity` with an extra, which runs `Ops.payPlanned`.
   - **Stocks:** a morning background update. Rates are fetched on open when live data is on.
7. **Update.** Settings › About › Check for updates. The GitHub API finds release `latest`, the APK downloads to `cache/updates/`, and the package installer takes over.
8. **Backup and restore.**
   - Export writes the JSON to Downloads or a share sheet. Import parses it, takes a safety copy, then replaces the data.
   - Safety copies are taken automatically, under 4 settings.

## 5. Interfaces and integrations

- **Android:** launcher Activity (exported), `ReminderReceiver` (BOOT_COMPLETED, MY_PACKAGE_REPLACED), FileProvider (`cache/exports`, `cache/updates`), notifications, the package installer, biometric prompt, Auto Backup and device transfer (`wallet.json` only), and package-visibility queries for pay apps.
- **External HTTP:** frankfurter.app, Yahoo Finance search and chart, api.github.com and GitHub release assets.
- **Other apps:** launches wallet and pay apps; the Play Services code scanner for loyalty cards.
- **Data contract:** `wallet.json`. Keys are abbreviated, `VERSION=1` is never read, and migrations are flags inside Settings.


## 6. What changed since round 2 (PR 59 and PR 60, all merged 10 Dec)

Built from the owner's picks on the round 2 mockups: Coming up page + Money tab segments (Accounts | Goals | Coming up); + always opens a new entry; **one saving model** (every account has Free and Set aside; goals are named parts of Set aside and stay in the total; Everyday | Savings switch; words Set aside / Release; data migration on load); Set aside capped to free money with Max; Settings reduced to 6 rows + pages with look presets; ask-first recurring items; safe saving + recovery screen; tablet side rail + two-column Home with a month card; widget / quick tile / shortcuts + budget warnings; Correct balance asks about the difference; refunds recognised. None of this has run on a device: the app compiles in CI but was never executed by an agent.

## 7. Platforms and devices

Android phones (owner's phone: 360 dp wide, density 3, font scale 1.0) and, since PR 59, tablets/landscape (≥840 dp). Dark and light themes. Mockups are dark mode by the owner's rule.

## 8. Areas needing special investigation (risk ranking)

| Rank | Area | Why |
|---|---|---|
| 1 | One saving model (`Saving.kt`, `Goals.kt`, `Ledger.kt` goalIn/free/spendable, `ui/SetAside.kt`, `GoalsUi.kt`) | Brand new (PR 59), changes where goal money lives, migration on load, touches budget maths, backups, correct balance, cash, cards, travel |
| 2 | New persistence path (`WalletViewModel.save`, recovery, `QuickAdd.saved`) | New concurrency, never run on a device |
| 3 | New app surfaces: widget, quick tile, shortcuts, budget warning notifications, ask-first recurring | New Android entry points; intents, permissions, background work |
| 4 | Settings rewrite (6 rows + pages), look presets, old "Settings › …" texts in Help/MainActivity/Sheets | Navigation and text drift |
| 5 | Cross-feature seams | currency × goals; delete/Undo × linked entries; recurring × Budget × limit; categories × money in |
| 6 | `EntrySheet.save()` and currency maths in the UI | Untested money logic in the UI layer |
| 7 | Reminders, notification intents, updater, signing | Background, exported Activity, APK trust |
| 8 | Tablet layout, accessibility, German text fit | New layout, no runtime screenshots |

## 9. Unclear or unexplored areas

- Runtime behaviour of everything in `app/`: no agent can build or run the APK (Android SDK download blocked). Runtime inspection is `BLOCKED` for the app; core logic can be exercised with JVM tests.
- `/mnt/project-files/signing/` holds the release keystore: never read its contents into reports.
