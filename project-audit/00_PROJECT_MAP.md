# SimpleWallet: project map (audit round 4, V6 pack)

Written by the orchestrator at Stage 1, from the repository at the baseline below, the round 3 map (`round3/00_PROJECT_MAP.md`, still accurate for everything that existed on 10 Dec) and the project notes. Round 2 and round 3 output is kept unchanged in `round2/` and `round3/`; their findings are **not** accepted as fact in this round.

## 0. Baseline (Principle 5) — item 13

- Audited code: `16f780a` (main after PR #96, 14 Dec 2026 20:06 UTC). Audit branch `claude/project-thread-9nn1aw`, created from that commit.
- `git status --porcelain` outside `project-audit/` at start: empty.
- Round 3 baseline was `9f591de`. `git diff --stat 9f591de 16f780a -- app core`: **227 files changed, 16,971 insertions, 839 deletions.** The app roughly doubled since the last full audit.
- Builds and tests run only in a worktree copy at `/tmp/audit-run/wt` (root `build.gradle.kts` reduced to the Kotlin JVM plugin, `google()` removed, Gradle init script `/tmp/audit-run/init.gradle` → Maven Central mirror, `-PcoreOnly=true :core:test`). Baseline result: **335 tests, 0 failures, 0 skipped** (56 test files).

## 1. Purpose

Personal Android budget and wallet app for one owner (German speaker), replacing a Notes-app money list. Log spending and money in, see what is left of a monthly limit, keep balances per account (bank, savings, cash by bills and coins, stocks depot, credit card), plan recurring and future payments, money owed and borrowed, goals as named set-aside money, trips in other currencies. Since round 3 it has also grown: 18 home-screen widgets, month/year review stories, encrypted backups, a Documents vault, stock trades, bank CSV import, exports, bank-notification logging, favourites, a week view and partner sharing between two phones.

## 2. Technology stack

| Item | Value |
|---|---|
| Language | Kotlin 2.1.0, JVM 17 |
| UI | Jetpack Compose (BOM 2024.12.01), mostly custom components; RemoteViews XML layouts for widgets |
| Android | compileSdk/targetSdk 35, minSdk 26, single Activity |
| Libraries | androidx core/activity/lifecycle/fragment, biometric 1.1.0, zxing core 3.5.3, Play Services code scanner 16.1.0, **Play Services Nearby 19.3.0 (new, PR #96)** |
| Storage | `wallet.json` (hand-written JSON, `.bak`, safety copies, `_before-update-<ver>` copy), side files (stock quotes, learned words, view memory), SharedPreferences ("app", "calcwidget", "widgetlook", "backuplock", "partner", lock), encrypted Documents in `noBackupFilesDir/documents`, receipt photos (new) |
| Crypto | AES-GCM via Android Keystore for Documents, backup lock key, partner key (new) |
| Network | frankfurter.app rates, Yahoo Finance stocks, GitHub Releases updater, Nearby Connections (Bluetooth/Wi-Fi P2P) |
| CI | `.github/workflows/build.yml`: `:core:test` + `:app:assembleRelease`; only main publishes release `latest` |
| Size | core 6.9k lines main (41 files) + 56 test files; app 22.3k lines (21 top-level + 45 in `ui/`). Largest: `ui/Tr.kt` 2.5k lines, `EntrySheet.kt` 1.5k, `SettingsScreen.kt` 1.2k |

## 3. Repository structure — new since round 3 (everything else: see `round3/00_PROJECT_MAP.md` §3)

```
core/ (pure Kotlin)
  BackupLock.kt   password-locked backup format (PR 79)
  BankCsv.kt      bank CSV import parser (PR 92)
  BankNotif.kt    parse bank-app notifications into entries (PR 93)
  BudgetPeriod.kt month starts on payday (PR 91)
  Bulk.kt         edit many entries at once (PR 92)
  CalcPad.kt      calculator widget keypad state (PR 84)
  Contracts.kt    contract end / price-up warnings (PR 91)
  Docs.kt         Documents model (PR 76)
  Export.kt       Excel/CSV/PDF export rows (PR 92)
  Favs.kt         favourites + recent names (PR 95)
  Partner.kt      partner sharing: ShareState, LWW merge, stamps, tombstones, packets (PR 96)
  Review.kt       month / year review data (PR 79)
  Stocks.kt       buy/sell/dividend/savings plan (PR 73)
  Tags.kt         tags (PR 89)
  Trip.kt, Health.kt, WidgetData.kt (PRs 61, 81)
  Cash.kt         grew: bills on every entry, guesses, follow goal money (PRs 65, 68, 69)
app/
  PartnerSync.kt  Nearby + shared folder transport, Keystore partner keys (PR 96)
  BankNotifListener.kt  NotificationListenerService (PR 93)
  DocVault.kt     Keystore AES-GCM documents (PR 76)
  BackupLockStore.kt, AutoBackupFolder.kt   locked + automatic backups
  Receipts.kt     receipt photos (PR 89)
  CalcWidget.kt, MoreWidgets.kt, Widget.kt  18 widget providers (PRs 79-85)
  BillsNote.kt    "bills guessed" notification (PR 69)
  Updater.kt      silent PackageInstaller updates (PR 67)
  ui/ new: BackupLockUi, BankNotifUi, CashBills, Documents, EntryExtras, ExportImport, HealthUi, PartnerUi, ReviewStory, Trades, EntriesScreen, CatArt
```

## 4. Entry points

Launcher activity `MainActivity` (exported); 22 manifest components: ≈18 AppWidgetProviders (each exported to the launcher), `ReminderReceiver` (boot, package replaced), `UpdateReceiver`, `BackupSharedReceiver`, `QuickTile` (tile service), `BankNotifListener` (notification listener service), FileProvider; app shortcuts (`res/xml/shortcuts.xml`); `QuickAdd` intents (`home`, `money`, `calc`, `coming`, `goal:`, `edit:`, `account:`, `log:<cents>:<code>`, `cat:<id>`) from widgets and shortcuts.

Permissions: INTERNET, POST_NOTIFICATIONS, RECEIVE_BOOT_COMPLETED, REQUEST_INSTALL_PACKAGES, UPDATE_PACKAGES_WITHOUT_USER_ACTION, BIND_NOTIFICATION_LISTENER_SERVICE, BIND_QUICK_SETTINGS_TILE, and for Nearby: ACCESS_COARSE/FINE_LOCATION, ACCESS/CHANGE_WIFI_STATE, BLUETOOTH_ADVERTISE/CONNECT/SCAN, NEARBY_WIFI_DEVICES.

## 5. Architecture overview

Unchanged in shape: `WalletViewModel` holds `WalletData` and persists it; pure changes in core `Ops`/`Goals`/`Cash`/`Stocks`/`Partner`; `Ledger` is the read model; Compose screens read `vm.ledger`. Widgets and notifications read `wallet.json` from disk on their own (`WidgetData`, `Reminders`). Partner sync merges another phone's packet into `WalletData` (last-writer-wins with stamps and tombstones).

## 6-9. Modules, dependencies, data flows, user workflows

See round 3 map §3-§4 for the base flows (cold start, change and save, log spending, read model, month rollover, background, update, backup). New flows this round:

1. **Cash bills on every entry:** `Tx.bills` (paid/change/mark) applied and reversed in `Ops.addTx/updateTx/deleteTx`; guesses on one-tap actions → `GuessedBillsHost` dialog / Home card / `BillsNote` notification.
2. **Stock trades:** `TxKind.TRADE` on the depot, `Stocks.buy/sell/dividend/undo`, savings plan via `Recurring.stockId`.
3. **Refund from a purchase:** `Tx.refundOf`, `Ledger.refundedFor/refundable`, picker in EntrySheet.
4. **Recurring in limit:** `Settings.limitCountsRecurring` default true; migration key `limitRec2`; `limitRecAsk`.
5. **Month start (BudgetPeriod):** used by Budget/Ledger month stats; NOT by wrap-up, Goals, Coming up (known gap).
6. **Borrowed, contracts, split, notes/tags/receipts, favourites, bulk edit, CSV import, export.**
7. **Locked backups:** password-derived key, recovery key; automatic backups to a user-picked folder.
8. **Documents:** Keystore key needing biometric auth, files outside `wallet.json`.
9. **Bank notifications:** listener parses notifications from known bank apps into suggested entries (off by default).
10. **Partner sharing:** QR pairing (+ matching pictures), shared key in Keystore-wrapped prefs, AES-GCM packets, Nearby or shared-folder transport, merge with name tags; partner entries count in budget only in shared categories.
11. **Widgets:** each provider reads `wallet.json` via `WidgetData`; calculator keeps its own prefs and rate cache; Quick log books an entry from the widget.
12. **Silent update:** PackageInstaller session, `UpdateReceiver` status.

## 10. External integrations

frankfurter.app, Yahoo Finance (unofficial), api.github.com + release assets, Google Play Services (code scanner, Nearby), Storage Access Framework (auto-backup folder, partner shared folder, CSV import, export), other apps' notifications (bank apps), camera/gallery (receipts, documents).

## 11. Testing infrastructure

56 core test files, 335 JUnit tests, all green at baseline. `GermanTextTest` scans app sources for `tr()`/`trAs()` without a German entry. No app/Compose/instrumented tests. CI runs core tests then builds the release APK.

## 12. How to build, run and test safely

Core: see §0. App: **cannot be built here** (Android SDK and Google Maven blocked by the proxy, verified in rounds 1-3 and in `round3/09`). CI builds it on every push. No emulator or device is reachable from this session.

## 14. Unclear or unexplored areas

- All app runtime behaviour (no device). Partner sharing needs two real phones and was never run anywhere.
- RemoteViews widget layouts render only on a launcher; text fit can only be estimated with the Inter font in a headless browser.
- Nearby Connections behaviour on Android 12-15 permission models.

## 15. Environment limits and verification rungs (C9)

| Area | Highest rung here |
|---|---|
| core money logic, migrations, backups format, partner merge, CSV/notification parsing, review, export rows | 3 (run locally) |
| Compose screens, sheets, widgets (text fit, layout) | 4 (headless render with bundled Inter, rebuilt from source) at best; most items 5 (source) |
| Android services, Keystore crypto, Nearby, PackageInstaller, notification listener, SAF | 5 (source only) |
| Whole app | 2 only if the owner installs a CI build — not done this round |

## 16. Languages and devices

English (code) and German (owner's daily language); German number style everywhere. Owner's phone 360 dp wide, density 3, font scale 1.0; also check font scale 1.3 and the ≥840 dp tablet layout. Owner's launcher: 2 cells ≈ 100 dp, 4 ≈ 215 dp, 5 ≈ 272 dp, 2 rows ≈ 150 dp.

## 17. Persisted data

| What | Where | Version marker |
|---|---|---|
| Wallet | `filesDir/wallet.json` (+ `.bak`, safety copies, `_before-update-<ver>`) | `VERSION=1` never read; migrations are flags/keys in Settings (`moneyIn`, `moneyIn2`, `cats3`, `inSorted`, `limitRec2`, …) |
| Backups | user file / auto-backup folder (SAF), `*-locked.json` when locked | BackupLock header |
| Partner packets | Nearby payload or `SimpleWallet-share-<id>.swshare` in a shared folder | packet format in core Partner.kt |
| Documents | `noBackupFilesDir/documents`, Keystore alias | — |
| Receipts | app storage (see Receipts.kt) | — |
| Widget state | prefs "calcwidget", "widgetlook" | — |
| Keys | Keystore aliases for backup lock, documents, partner | — |
| Android Auto Backup | `wallet.json` only (backup_rules.xml) | — |
