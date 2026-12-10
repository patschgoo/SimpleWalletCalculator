# SimpleWallet: project map

Written before the round 2 investigation, from reading the repository at `08828b6`, the round 1 reports, and the project notes. Every reviewer was given this map.

## 1. What the project is for

SimpleWallet is a personal Android budget and wallet app for one user, built to replace a German Notes-app money list. It lets you:
- log spending and income;
- see what is left of a monthly limit;
- keep balances per account (bank, savings, cash by bills and coins, stocks, credit card);
- plan and track future payments, recurring payments, money owed and goals.

The UI is in English and German. Amounts use German number style, and EUR is the main currency, with other currencies supported.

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
| Tests | 24 test files, 159 tests, all in `core/` and all passing. `app/` has none |
| Size | `core/` about 3.5k lines (18 files); `app/` about 12.6k lines (8 top-level files plus 34 in `ui/`); `ui/Tr.kt` (German map) 106 KB |

**Development environment limit:** cloud sessions can't download the Android SDK (dl.google.com is blocked). Only `core/` can be compiled and tested here. The app can't be built, installed or run, and no emulator is available.

## 3. Structure

The directory names mostly match what the files contain. Exceptions are noted.

```
core/src/main/kotlin/app/simplewallet/core/   pure Kotlin, no Android imports
  Model.kt        WalletData, Account (5 kinds), Tx (9 kinds), Recurring, Planned, Owed, Goal, Category, Settings (87 fields), enums
  Ledger.kt       read model: balances, totals, spendable, month stats, scheduled entries, recurring and money-in items for Budget
  Ops.kt          pure state changes: add/edit/delete tx, lend/owed, planned, recurring processing, cards, currency switch, travel, setup, categories, wrap-up
  Goals.kt        goal model (buy / savings account / every month), put in, take out, keep, spend, payday filling, month end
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
app/src/main/java/app/simplewallet/
  MainActivity.kt          entry point; handles "Mark paid" intent extras; lifecycle → lock and refresh
  WalletViewModel.kt       state holder AND persistence, rates HTTP, stocks, backups, safety copies, goal messages, toasts (god object)
  Reminders.kt             AlarmManager daily check, notifications, snooze, boot receiver
  StockPrices.kt           HTTP for stock search and prices, morning background update
  Updater.kt               checks GitHub "latest", downloads the APK, hands it to the installer
  AppLock.kt               PIN (salted hash) and biometric lock, lockout timer, FLAG_SECURE switch
  ViewMemory.kt            remembered view state per tab
  BackupSharedReceiver.kt  callback after sharing a backup file
  ui/  App.kt (tabs, + button, ~30 nullable sheet flags) · HomeScreen · BudgetScreen/BudgetMoney/Charts/CalendarView
       · EntrySheet (the + sheet, 75 KB, 8 modes) · MoneyScreen · Sheets (account, owed, planned, etc.) · GoalsUi
       · CashPockets · RecurringScreen · SettingsScreen (63 KB) · CategoriesScreen · Currencies · PayApps/PayCards
       · SetupScreen · LockScreen · Help · LookPreview · ViewsUi · Rows/Components/Theme/Icons · Tr.kt (German)
```

## 4. Main execution flows

1. **Cold start.**
   - `MainActivity.onCreate` creates `WalletViewModel`. Its `load()` reads `wallet.json` on the main thread (falling back to `.bak`) and runs migrations.
   - `refreshDay()` books due recurring payments and card pay-offs (`Ops.processRecurring`, `Ops.processCards`), runs `Goals.automatic`, and may fetch rates and stocks.
   - Then `App()` composes. With no data, the Setup screen shows instead.
2. **Change and save.**
   - The UI calls `vm.update(message) { d -> Ops.x(d, …) }`. `update` runs the change, then `Goals.automatic`, and stores an Undo snapshot.
   - It then calls `set(d)`: the whole wallet is serialized on the main thread, then written in the background (tmp + fsync + rename, `.bak`).
   - There are 118 `vm.update` call sites in the UI; 37 of them build `WalletData` inline.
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

## 6. Areas needing special investigation (risk ranking)

| Rank | Area | Why |
|---|---|---|
| 1 | Goals (`Goals.kt`, `GoalsUi.kt`) | Newest (PR 57), moves money out of balances, interacts with currency, payday, keep mode, Budget |
| 2 | Cross-feature seams | Currency switch × goals and shares; delete or Undo × linked entries; recurring × Budget × limit; categories × money in |
| 3 | `EntrySheet.save()` and currency maths in the UI | Untested money logic in the UI layer |
| 4 | Persistence and start-up (`WalletViewModel`, `Json.kt`) | Main-thread work, silent fallbacks, migrations by flag |
| 5 | Reminders and notification intents | Background, PendingIntent identity, exported Activity |
| 6 | Signing, CI and updater | Debug key fallback, trust of downloaded APK |
| 7 | Settings and UI breadth | 87 settings fields, about 86 controls, 7 sheet styles |
| 8 | Cash pockets, credit cards, travel mode | Complex but older; covered by tests and the PR 40 review |

## 7. Coverage tracker

| Area | Round 1 reviewer | Round 2 |
|---|---|---|
| Core money logic | Logic (16 findings) | QA scenario tests, integration |
| Goals | Logic, Product | Integration, red team |
| Persistence and start-up | Architecture, Security | QA (JSON fuzz and round trip) |
| UI screens | UI/UX (from code) | Dark-mode mockups; no runtime screenshots possible |
| Reminders and intents | Security | Integration |
| CI, signing, updater | Security, Architecture | Red team |
| Settings | Product, UI/UX, Code quality | Red team |
| Recognition (category guess) | Product (light) | QA (dictionary tests) |
| Stocks and rates parsing | Security | QA |
| Calendar, Charts | Light coverage | Integration |
| German texts | Code quality, Architecture | Covered |
