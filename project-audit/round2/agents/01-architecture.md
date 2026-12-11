# Round 1 report: Architecture & system design (ARCH)

Performance findings from the same reviewer are in 05-performance.md.


### ARCH-1: Money logic and data changes live inside 12.6k lines of untested UI code
- Category: Architecture
- Priority: HIGH
- Status: Confirmed (command)
- Confidence: high
- Files: app/src/main/java/app/simplewallet/ui/EntrySheet.kt:159-178, app/src/main/java/app/simplewallet/ui/EntrySheet.kt:866-975, app/src/main/java/app/simplewallet/ui/MoneyScreen.kt:425-432, app/src/main/java/app/simplewallet/ui/CategoriesScreen.kt:135
- Problem: `core/` holds 3,554 lines, tested by 159 tests. `app/` holds 12,573 lines and has no tests at all (there is no `app/src/test`). Much of the business logic is in the UI files:
  - There are 118 `vm.update { ... }` call sites across 15 UI files. 37 of them build a new `WalletData` inline with `.copy(...)`.
  - The foreign-amount conversion, the card-fee calculation and the "bank amount" rate derivation are written as extension functions on the UI `Form` class (`Form.convert`, `Form.arrivedFx`). They create `Ledger(d)` inside the UI.
  - Moving the trip budget to a new trip currency is calculated inside a MoneyScreen lambda.
  - `save()` in EntrySheet (110 lines) decides which ops to run, which rates to store and what "last used" to remember.
- Why it matters: currency conversion, fees and limit decisions are exactly the code where money bugs hide. Here none of it is covered by tests and none of it can be run in the JVM test setup. Every new feature adds more of this logic to the UI layer, because that is where the pattern already is.
- Evidence: `find app/src/main/java -name '*.kt' | xargs cat | wc -l` → 12573; `grep -rn "vm.update" ui | wc -l` → 118, of which 37 contain `.copy(`. EntrySheet.kt:166: `val fee = if (kind == TxKind.OUT || kind == TxKind.BILL) Ledger(d).feeFor(acct, conv, c.code) else 0L`. MoneyScreen.kt:428-431: `val lt = Ledger(it, vm.today) ... val nb = if (b > 0) lt.fromMain(lt.toMain(b, lt.tripCur), code?...) else b; it.copy(settings = it.settings.copy(tripCurrency = code, travelBudgetCents = nb))`.
- Fix: set a rule that a UI lambda calls exactly one `Ops.*` / `Goals.*` function, and that UI code never calls `WalletData.copy` or `Settings.copy`. Move the logic in steps:
  1. Move `Form.convert`, `arrivedFx` and the fee/rate logic into a core `EntryMath` object that takes plain values (typed text, rate, bank amount, account id) and returns the amount and `Fx`.
  2. Move `save()`'s decision tree into `Ops.saveEntry(d, EntryInput) : Result(data, message)`.
  3. Move the trip currency change into `Ops.setTripCurrency`.
  
  Enforce the rule with a CI grep (fail when `ui/` contains `it.copy(settings`).
- Benefit: the riskiest code becomes testable with the existing 3-minute JVM test setup, and the UI files shrink.
- Complexity: M (incremental, one screen at a time)

### ARCH-2: WalletViewModel does everything: state, persistence, HTTP, backups, safety copies, goal messages, and it depends on the UI package
- Category: Architecture
- Priority: MEDIUM
- Status: Confirmed (code reading)
- Confidence: high
- Files: app/src/main/java/app/simplewallet/WalletViewModel.kt:84-106, :112-169, :177-248, :266-311, :329-374, :403-465
- Problem: one 466-line `AndroidViewModel` does all of the following:
  - loads and migrates the file;
  - writes the save file atomically;
  - makes and prunes safety copies;
  - exports backups and writes to MediaStore;
  - runs its own HTTP client for exchange rates (`fetchRates` with raw `HttpURLConnection`);
  - orchestrates stock prices;
  - runs automatic goal actions;
  - turns goal results into user messages by parsing strings like `"payday|2|5000"`;
  - handles undo and toasts.
  
  It also imports from `app.simplewallet.ui` (`tr`, `withCategoryLanguage`, `goalName`, `EntryDraft`, `fetchedText`: 15 references), so the ViewModel and UI packages depend on each other in both directions. Because it extends `AndroidViewModel` and uses `mutableStateOf`, none of this can be tested on the JVM.
- Why it matters: the most important invariants (save order, goals running automatically on every change, the undo snapshot, what happens at start-up) can't be tested. Goal events passed as strings (`"monthEnd|${g.id}|$c"`, Goals.kt:298) break silently if a format changes.
- Evidence: WalletViewModel.kt:362-371 `val (kind, a, b) = m.split("|").let { Triple(it[0], ...) }`. WalletViewModel.kt:82, 93, 134, 138, 309-310, 323, 361, 366-369 all reach into `app.simplewallet.ui.*`.
- Fix: extract a pure-Kotlin `WalletStore` into core with three parts:
  - `val data: StateFlow<WalletData>`;
  - `fun update(change): UpdateResult(data, List<GoalEvent>)`, where `GoalEvent` is a sealed class instead of strings;
  - a `Persister` interface (`suspend fun save(d: WalletData)`), with a file implementation in app and an in-memory one in tests.
  
  Move `fetchRates` next to `StockPrices` in an `net/` package. The VM then only maps store state to Compose state, events to translated toasts, and Android services to store calls.
- Benefit: save, undo, start-up and goal automation become unit-testable, and the dependency cycle goes away.
- Complexity: M

### ARCH-3: Global mutable singletons are written during composition, and core parsing depends on them
- Category: Architecture
- Priority: MEDIUM
- Status: Likely (code reading)
- Confidence: high
- Files: app/src/main/java/app/simplewallet/ui/App.kt:215-217, app/src/main/java/app/simplewallet/Reminders.kt:74-75, :172-174, core/src/main/kotlin/app/simplewallet/core/Money.kt:101, :163, core/src/main/kotlin/app/simplewallet/core/Cash.kt:8-11
- Problem: `WalletApp` assigns `Money.currency = ...`, `Tr.lang = ...` and `Dates.style = ...` directly in the composable body, which is a side effect during composition. The background receiver assigns the same globals: `PaymentReminders.check` runs on a plain `Thread` and writes `Tr.lang`, which is Compose snapshot state, and `Money.currency`. Core behaviour reads these globals:
  - `Money.parse` swaps `.` and `,` depending on `Money.currency.decimal` (Money.kt:163);
  - `Cash.BILLS`/`COINS` and `Cash.currencyOf` use `Money.currency`.
  
  So the result of a core function depends on what the UI last drew.
- Why it matters: core logic is no longer a pure function of `WalletData`. The tests have to reset the global (`CurrencyTest.kt:8 @After fun back() { Money.currency = Currency.EUR }`). A background reminder can write state while the UI is composing. Any future second process or screen preview inherits whatever value was set last.
- Evidence: App.kt:215 `Money.currency = app.simplewallet.core.Currency.of(d.settings.currency)`; Reminders.kt:178 `Thread { try { PaymentReminders.check(ctx) } ... }`, and `check` runs Reminders.kt:75 `Tr.lang = d.settings.language` on that thread.
- Fix: in the short term, move the assignments into a `SideEffect`/`LaunchedEffect(d.settings.currency, d.settings.language)`, and give `Money.parse`/`Cash` an explicit `CurrencyInfo` parameter, defaulting to `Currency.of(d.settings.currency)` at the call site. In the medium term, provide the currency, language and date style through a `CompositionLocal` built from `Settings`, and keep core free of globals.
- Benefit: core becomes deterministic, and a class of "wrong separator or wrong language after a background event" bugs is ruled out.
- Complexity: S (side-effect move) / M (remove the globals)

### ARCH-4: Schema versioning is ad-hoc: VERSION is always 1, migrations are boolean flags inside Settings, and one migration runs on every load
- Category: Technical debt
- Priority: MEDIUM
- Status: Confirmed (code reading)
- Confidence: high
- Files: core/src/main/kotlin/app/simplewallet/core/Json.kt:9, :79, :251-257, core/src/main/kotlin/app/simplewallet/core/Goals.kt:128-133, app/src/main/java/app/simplewallet/ui/EntrySheet.kt:364, :887
- Problem:
  - `WalletJson.VERSION = 1` is written but never read.
  - Schema state lives as flags inside the user-settings object: `.put("moneyIn", true).put("moneyIn2", true).put("cats3", true)`. The writer always emits `true`, so these flags can never be removed and each new migration adds another one.
  - The order of the migration chain is implicit (`when { !moneyIn -> migrate; !moneyIn2 -> simplify }.let { if cats3 ... }`).
  - `Goals.migrateMonthly` has no flag and runs on every load. It turns the legacy `savingsGoalCents` into an Every month goal. That field is still in `Settings`, still serialized (`.put("goal", ...)`), and still writable by the `Entry.Goal` branch of EntrySheet (lines 364, 887), which nothing opens any more. If anything ever opens it again, the value becomes a goal at the next restart, not right away.
  - Unknown JSON keys are dropped when the file is read and then rewritten, so data written by a newer build is lost if an older build reads it (for example when restoring a newer backup).
- Why it matters: each feature PR (53, 56, 58, 57) added another flag or another always-on migration. Without version numbers you can't tell which old files a migration still has to handle, and there are no golden-file tests of old formats.
- Evidence: Json.kt:253-257, quoted above. `grep -rn "Entry.Goal\b" app/src` shows only EntrySheet.kt: no caller creates `Entry.Goal`.
- Fix: write `"schema": N`. Keep `val migrations: List<(JSONObject) -> JSONObject>`, indexed by version, that runs on the raw JSON before mapping. Map the existing flags once (no `moneyIn` → schema 1, `cats3` → schema 4, …). Delete `savingsGoalCents` and `Entry.Goal` after one migration. Add `core/src/test/resources/wallet-v1..vN.json` golden files with a test that loads each one. Optionally keep unknown top-level keys in a `extras: JSONObject` passthrough.
- Benefit: future data changes become predictable and testable, and dead fields can be removed safely.
- Complexity: M

### ARCH-5: Settings has grown to 87 fields that mix preferences, UI memory and caches, and every UI-memory write rewrites the whole wallet and cancels Undo
- Category: Architecture
- Priority: MEDIUM
- Status: Confirmed (test + code reading)
- Confidence: high
- Files: core/src/main/kotlin/app/simplewallet/core/Model.kt:255-390, core/src/main/kotlin/app/simplewallet/core/Json.kt:60-80, :186-230, app/src/main/java/app/simplewallet/WalletViewModel.kt:377-382, :119, :195-197, app/src/main/java/app/simplewallet/ui/EntrySheet.kt:868, :894
- Problem: `Settings` has 87 constructor fields (counted by reflection). They mix four different things:
  - real preferences (theme, limitMode, rounding, about 15 "look" styles);
  - UI memory (`lastKind`, `lastPicked`, `lastForeign`, `plusMoreOpen`, `tourSeen`, `calcFrom/To`, `lastSaveCents/To`);
  - fetched caches (`rates`, `ratesDate`, `ratesFetched`);
  - legacy fields (`savingsGoalCents`).
  
  Every write goes through `vm.remember`, which serializes and fsyncs the whole 600 KB wallet and also removes any pending Undo (`toast?.let { if (it.undo != null) toast = it.copy(undo = null) }`). The async rate and stock refreshes (`refreshRates`/`refreshStocks` → `remember { applyFetched / StockQuotes.apply }`) can finish a few seconds after the user adds an entry, and then the "Undo" button disappears from the toast. The JSON mapping is two hand-written lists that have to stay in sync; Json.kt:212 alone is about 600 characters.
- Why it matters: this is the main source of complexity growth. Every request for a new "look" choice touches Model, Json write, Json read, Settings UI and LookPreview. The serializer is complete today: my reflection round-trip (`ArchSettingsRoundTrip`) sets each field to a non-default value and reads it back, and all 87 survive except values the reader deliberately validates (invalid currency codes, values outside a whitelist, `defaultAccountId` not among the accounts, `savingsGoalCents` migrated). Nothing guards that for the next field, though.
- Evidence: `ROUNDTRIP fields=87 lost=13`. All 13 are validation, e.g. `safetyEvery: set=8 read=7` (whitelist 1/7/30) and `tripCurrency: set=x read=null` (unknown code). WalletViewModel.kt:380 removes the Undo; WalletViewModel.kt:197 calls `remember` from the stock refresh that `refreshDay()` starts on every `onResume`.
- Fix:
  1. Group the fields into nested data classes: `Look`, `CurrencyPrefs`, `BackupPrefs`, `Reminders`, `Budget`. Each group gets its own small `toJson`/`fromJson`.
  2. Move pure UI memory (`lastKind`, `plusMoreOpen`, `calcFrom/To`, `tourSeen`) to `ViewMemory`/SharedPreferences. It doesn't belong in backups and doesn't need fsync.
  3. Make `remember` keep the Undo when the change is a cache update (rates or prices): apply the same change to the Undo snapshot, or keep Undo as an inverse op.
  4. Add the reflection round-trip test to the real test suite.
- Benefit: fewer full-file writes, Undo stays reliable, and each new setting costs less.
- Complexity: M

### ARCH-6: Navigation is about 30 independent nullable flags with no back stack, kept in a non-saveable `remember`
- Category: Architecture
- Priority: MEDIUM
- Status: Likely (code reading)
- Confidence: medium
- Files: app/src/main/java/app/simplewallet/ui/App.kt:83-139, :234, :270-282
- Problem: `class Ui` holds `tab`, `page`, `entry`, `entriesFilter`, `accountOpen`, `recurringOpen`, `recurringForm`, `itemForm`, `stockForm`, `cardForm`, `cardShow`, `payAdd`, `payEdit`, `budgetMonth`, `calDay`, `calPicked`, `calYear`, `showAllRecent`, `query`, and more. Each is an independent `mutableStateOf`, and several sheets can be "open" at the same time. Back handling only knows `page → null` and `tab → HOME` (App.kt:281-282); sheets have their own back handlers (11 `BackHandler`s in total). `Ui` is created with plain `remember { Ui(...) }`. `configChanges` stops rotation from recreating the activity, but process death in the background (for example while the user is in the banking app checking an amount) loses everything except the + draft, which `EntryDraft` saves separately.
- Why it matters: impossible combinations ("account sheet + stock form + entries page") are representable, and every new screen adds another flag and another clearing rule (see `showEntries` resetting `accountOpen`). Coming back from the background can land on Home with a half-edited recurring form lost.
- Evidence: App.kt:99 `fun showEntries(f: EntryFilter) { entriesFilter = f; page = Page.ENTRIES; accountOpen = null }`; App.kt:234 `val ui = remember { Ui(vm.views) ... }`.
- Fix: introduce `sealed interface Dest` (Page, Sheet(Account(id)), Form(...)) and keep a `SnapshotStateList<Dest>` back stack in a `rememberSaveable` (with a Saver from ids). One `BackHandler` pops it. Navigation-Compose is not needed; a 60-line back stack is enough for this app. Migrate one sheet at a time.
- Benefit: Back behaves predictably, UI state survives process death, and invalid states can't be represented.
- Complexity: M

### ARCH-7: Translation map keyed by English text: complete today, but nothing checks it
- Category: Technical debt
- Priority: LOW
- Status: Confirmed (command)
- Confidence: high
- Files: app/src/main/java/app/simplewallet/ui/Tr.kt:16-26, :80-1479, core/src/main/kotlin/app/simplewallet/core/Money.kt:192-197
- Problem: all German text is in one 106 KB `hashMapOf` with 1,407 pairs, keyed by the exact English sentence. Changing a comma in an English string silently drops its German translation, and the app falls back to English. I extracted every literal `tr("...")` with a script: 1,257 distinct keys are used, 0 are missing in DE, and 150 DE entries are no longer used by a literal `tr` call (they are `trAs` ids or dead). So it is correct today, but no build step or test keeps it that way, and the app module has no tests. Separately, `tr()` calls `Money.localNum` on every call, and for a main currency that doesn't use German number style (USD, CHF…) that builds a new `Regex(...)` on each call.
- Why it matters: German is the primary language in practice. A missing key shows up as English, and only on screen.
- Evidence: script output `1407 1257 0` / `unused 150`. Money.kt:196 `return Regex("(?<=\\d)[.,](?=\\d)").replace(text) {...}` runs per `tr()` call when the currency is not EUR-style.
- Fix: keep the approach. Moving to `strings.xml` would mean churning about 1,400 strings for two languages and gains little. Add a CI step: a small Kotlin or Python script, the same as the one used here, that fails when a `tr("…")` literal has no DE entry, and that lists unused entries. Make the regex in `localNum` a `private val`.
- Benefit: translation gaps can't ship unnoticed.
- Complexity: S

### ARCH-8: The release fallback signs with a keystore committed to the repo, password "android"
- Category: Security
- Priority: HIGH
- Status: Potential (depends on whether the `SIGNING_KEYSTORE_B64` secret is set in the GitHub repo; I can't see that)
- Confidence: medium
- Files: app/build.gradle.kts:24-41, app/debug-shared.keystore, .github/workflows/build.yml:22-34
- Problem: when the `SIGNING_*` secrets are missing, release APKs are signed with `app/debug-shared.keystore` (committed in #8, store and key password `android`). Android only lets an APK update the installed app if the signing certificate matches. Anyone with the repo can therefore build an APK that installs over the user's SimpleWallet as an update, and it then gets the app's private data (`wallet.json`, safety copies). The README says nothing about setting the secret.
- Why it matters: this is a finance app that installs updates from outside the Play Store. Its whole update trust model rests on the signature.
- Evidence: build.gradle.kts:36-39 `storeFile = file("debug-shared.keystore"); storePassword = "android"; keyAlias = "androiddebugkey"`.
- Fix:
  1. Confirm that the secrets are set. If they are, make CI fail on `main` when they're missing instead of falling back.
  2. If they aren't: generate a private key, store it as a secret, and accept a one-time reinstall (a backup and restore beforehand keeps the data).
  3. Remove the keystore from the repo for release builds and keep it for debug builds only.
- Benefit: closes a path to replacing the app's code.
- Complexity: S

### ARCH-9: CI release publishing is non-atomic, and the build runs no lint and has no baseline profile
- Category: Technical debt
- Priority: LOW
- Status: Confirmed (code reading)
- Confidence: high
- Files: .github/workflows/build.yml:3-6, :45-53, app/build.gradle.kts:66-85, build.gradle.kts:1-6
- Problem:
  - The publish step runs `gh release delete latest --yes --cleanup-tag || true` and then `gh release create latest ...`. Between those two commands, or for good if `create` fails, there is no `latest` release, so the in-app Updater (which reads `releases/latest`) reports "Failed" or offers nothing.
  - The workflow runs twice for the same commit on `claude/**` branches that have a PR (push + pull_request).
  - It grants `contents: write` to every event.
  - Only `:core:test :app:assembleRelease` run. Android lint never runs, and it would catch things like composition side effects and missing permissions.
  - The toolchain is from about December 2024 (AGP 8.7.3, Kotlin 2.1.0, Compose BOM 2024.12.01, compile/targetSdk 35, biometric 1.1.0, which is older and is why `fragment-ktx` is forced). That's about two years behind as of Dec 2026.
  - There is no `androidx.profileinstaller`/baseline profile, which Compose apps rely on for cold-start and first-scroll speed.
- Why it matters: if a release breaks, the updater shows a confusing error. Old toolchains get harder to bump the longer they wait.
- Evidence: build.yml:48-53, quoted above. build.yml:4-6 `push: branches: ["main", "claude/**"]` plus `pull_request:`.
- Fix:
  - Publish with `gh release upload latest *.apk --clobber && gh release edit latest --title ... --target $SHA`, and create the release only if it is missing.
  - Add `:app:lintRelease` (with a baseline so it doesn't fail on old warnings).
  - Set `permissions: contents: read` and `contents: write` only on the publish job.
  - Add `androidx.profileinstaller` and a generated baseline profile. Plan one toolchain bump per quarter.
- Benefit: reliable self-updates and cheaper upgrades.
- Complexity: S

### ARCH-10 (target architecture): incremental plan, not a rewrite
- Category: Architecture
- Priority: MEDIUM
- Status: Suggestion (subjective)
- Confidence: medium
- Files: whole repo
- Problem: the current shape is a pure, immutable `WalletData` → `Ledger` (read model) → `Ops` (pure transitions) core, which is good. It sits under a god-object ViewModel and large screen composables that also contain business logic. For one user with fewer than 10k entries, a single JSON file is the right persistence choice: the parse costs about 30 ms on a warm JVM. Room, Hilt, multi-module feature splits and Navigation-Compose would all add cost with no benefit here.
- Why it matters: it gives the next 6–12 months of features a direction, so they stop adding coupling.
- Evidence: see ARCH-1…6 and PERF-1…8.
- Fix (ordered; each step ships on its own and keeps behaviour):
  1. **Quick wins (S, 1–2 PRs):**
     - PERF-1: serialize off the main thread, merge back-to-back saves.
     - PERF-3: one `refreshDay` at start.
     - PERF-4: `remember` the Home lists.
     - ARCH-3: move the global assignments into a side effect.
     - ARCH-8: signing.
     - ARCH-7: translation check in CI.
  2. **Safety net (S):** golden JSON files for old formats, the Settings round-trip test, and a store-level test harness.
  3. **`WalletStore` in core (M)** (ARCH-2):
     - holds `StateFlow<WalletData>`, `update()`, goal automation with typed `GoalEvent`s, the Undo snapshot, and the `Persister` interface;
     - the VM becomes an adapter;
     - background receivers use a light `WalletFile.peekSettings()` instead of full parses.
  4. **Move logic out of UI (M, per screen)** (ARCH-1): EntrySheet first (fx/fee/save), then MoneyScreen (trip), then Goals/Recurring forms. Add a CI grep rule against `.copy(` in `ui/`.
  5. **Schema versioning (M)** (ARCH-4): numbered migrations on the raw JSON, then remove the flags and dead fields.
  6. **Settings split (M)** (ARCH-5): nested groups; UI memory goes to ViewMemory.
  7. **Navigation back stack (M)** (ARCH-6).
  8. **Optional later:**
     - if entries grow past about 30k, or the app needs partial writes, switch to an append-only journal (`wallet.json` + `changes.log`, compacted on start) before thinking about SQLite;
     - WorkManager for the stock fetch (network constraint and retry).
- Benefit: testability and maintainability go up without a freeze; each step is a small PR.
- Complexity: L overall, S/M per step

---


## Not checked / limits
- No device or emulator: every phone-side number is an estimate based on desktop HotSpot measurements (warm and first-call). Real cold start, frame times and recomposition counts need Android Studio's profiler, Layout Inspector recomposition counts, or Macrobenchmark on the user's phone.
- Compose stability: the project uses Kotlin 2.1.0's compose compiler, where strong skipping is on by default. That reduces the usual "unstable lambda/class" recomposition problems (`vm`, `ui`, `Fmt` parameters, lambdas), so I did not report them as findings. I did not inspect generated compiler metrics.
- The synthetic data set is one realistic shape (6 accounts, 10 recurring items, 3 goals, 3k/6k entries). Wallets with many foreign-currency accounts, many owed items, or many goals with payday filling may behave differently. `Goals.automatic` was 0.3 ms in steady state but 5–14 ms on the first pass that catches up on payday fills.
- I did not review the correctness of individual migrations (`MoneyIn.migrate/simplify`, `Cats.migrate`) beyond their structure, nor Updater security beyond signing (left to the security reviewer).
- The CI signing finding (ARCH-8) depends on repo secrets I cannot see.
- Throwaway tests I added, in my copy only: `/tmp/arch-repo/core/src/test/kotlin/app/simplewallet/core/ArchPerfBench.kt`, `ArchColdBench.kt`, `ArchSettingsRoundTrip.kt`.
