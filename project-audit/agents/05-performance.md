# Round 1 report: Performance (PERF)

Same reviewer as 01-architecture.md.


Reviewer area: architecture (ARCH) and performance (PERF). The repo was only read. Measurements come from my copy (`/tmp/arch-repo`) with three throwaway tests:
- `core/src/test/kotlin/app/simplewallet/core/ArchPerfBench.kt`: a synthetic wallet with 6 accounts, 10 recurring items, 3 goals and 3,036 or 6,036 entries spread over 3 years (85% spending, plus moves, put-asides, refunds, bills and monthly salary).
- `ArchColdBench.kt`: the first, not-yet-JIT-compiled calls.
- `ArchSettingsRoundTrip.kt`: a reflection round-trip of all 87 `Settings` fields.

Numbers are desktop JVM (HotSpot) milliseconds. A mid-range phone running ART is usually several times slower, so phone numbers below are estimates and should be checked with a profiler or Macrobenchmark.

Headline benchmark (6,036 entries, wallet.json = 612 KB):

| Operation | warm JVM | first call |
|---|---|---|
| `WalletJson.write` (runs on **main thread** at every change) | 21–27 ms | ~131 ms |
| `WalletJson.readReport` (cold start, main thread) | 28–31 ms | ~117 ms |
| full `update()` path (addTx + Goals.automatic + equals + write) | 26–39 ms | – |
| Ledger total + spendable + shown(all accounts) (once per data change, cached) | 4–7 ms | – |
| `monthStats(current)` | 0.2–0.3 ms | – |
| `monthStats` for all 37 months, Spend mode / Keep mode | 9–13 ms / 41 ms | – |
| Home `sortedTxs` (per recomposition) | 2.5–4 ms | – |
| Home search filter (per keystroke) | 1.4–5 ms | – |
| `Ops.pendingWrapUp` (per Home recomposition while wrap-up is pending) | 5.7–8 ms | – |
| `Goals.automatic` (steady state) | 0.3 ms | – |
| `processRecurring + processCards` (nothing due) | 0.2–0.7 ms | – |

Conclusion: the money logic (Ledger, MonthStats, Goals) is **not** the bottleneck. The cached `vm.ledger` already prevents a full-ledger rebuild on every recomposition. The real costs are three:
1. Serializing the whole wallet to JSON on the main thread for every change.
2. Loading synchronously at cold start.
3. A few uncached list computations in composables.

### PERF-1: The whole wallet is serialized to JSON on the main thread for every change, sometimes several times per tap
- Category: Performance
- Priority: HIGH
- Status: Confirmed (JVM benchmark); the size of the hitch on a phone is an estimate
- Confidence: high (cost exists) / medium (phone magnitude)
- Files: app/src/main/java/app/simplewallet/WalletViewModel.kt:329-343, :346-355, :377-382, app/src/main/java/app/simplewallet/ui/EntrySheet.kt:866-905
- Problem: `set(d)` runs `val text = WalletJson.write(d)` on the calling (main) thread, and only the file write goes to `io`. Each `update()`/`remember()` calls `set`. A single "Save" on the + sheet can call `set` up to three times: `remember(lastKind)` (EntrySheet.kt:868), `remember(lastPicked)` (:894), `remember(rate + lastForeign)` (:899) and then `update(...)`. Each call serializes the whole wallet again.
- Why it matters: with 6,036 entries (612 KB) one `WalletJson.write` takes 21–27 ms warm and about 131 ms on the first, not yet compiled call on desktop HotSpot. On a mid-range phone it is plausibly 60–200 ms, which is 4–12 dropped frames on every save or toggle, and the save animation hitches right when the user taps. The cost grows linearly with history, so it gets worse every month.
- Evidence: `BENCH n=6036 SPEND WalletJson.write 21.07 ms`, `(again) 26.04 ms`, `COLD write 131.0 ms`. The full update path is 25.7–38.9 ms, almost all of it the write. Goals.automatic is 0.29 ms in steady state and equality is 0.04 ms.
- Fix: `WalletData` is immutable, so serializing in the background is safe:
  ```kotlin
  private val pending = AtomicReference<WalletData?>()
  private fun set(d: WalletData) {
      data = d
      if (pending.getAndSet(d) == null) viewModelScope.launch(io) {
          withContext(NonCancellable) { saveLock.withLock {
              val latest = pending.getAndSet(null) ?: return@withLock
              writeAtomically(WalletJson.write(latest))
          } }
      }
  }
  ```
  This merges back-to-back saves so only the newest is written. Also merge the `remember` calls in `save()` into the final `update`, so one action means one change. Flush on `onStop` by joining the pending job.
- Benefit: the main thread stays free on every change, and disk writes drop by 1–3× per entry.
- Complexity: S

### PERF-2: Every save writes about 2× the file size, and wallet.json.bak is always only one change old
- Category: Performance
- Priority: LOW
- Status: Confirmed (code reading)
- Confidence: high
- Files: app/src/main/java/app/simplewallet/WalletViewModel.kt:336-339, app/src/main/java/app/simplewallet/StockPrices.kt:66-75
- Problem: each save does four things:
  1. writes `wallet.json.tmp` and fsyncs it;
  2. `file.copyTo(backup, overwrite = true)`, which reads and writes the full old file without an fsync;
  3. renames the tmp file over the original;
  4. on rename failure, falls back to a non-atomic `file.writeText(text)`.
  
  With 612 KB that is about 1.8 MB of I/O per change, multiplied by the up to 3 changes per tap (PERF-1). The `.bak` is only the previous change, so it protects against a truncated write but not against a logic bug, which the safety copies cover. `stock-quotes.json` is written by both the morning receiver thread and the in-app coroutine, through the same `stock-quotes.json.tmp` name and without a lock.
- Why it matters: extra flash I/O and battery on every tap. It's small per tap, but the cost grows with history and runs in a loop with PERF-1. The shared tmp name can corrupt the stock cache; the reader then treats it as missing, so the damage is limited.
- Evidence: WalletViewModel.kt:337-339 quoted above.
- Fix: rename the current file to `.bak` (`file.renameTo(backup)`), then `tmp.renameTo(file)`. Both are metadata-only and need no copy. Keep the fsync on tmp. If the fallback is still needed, write `tmp` again and retry instead of using `writeText`. For the stock cache, use a unique tmp name (`createTempFile` in `filesDir`) or a `synchronized` writer.
- Benefit: half the I/O per save.
- Complexity: S

### PERF-3: Cold start does all loading on the main thread and runs the day refresh twice, including network fetches and safety-copy serialization
- Category: Performance
- Priority: MEDIUM
- Status: Confirmed (code reading + benchmark); start-up time on a device not measured
- Confidence: medium
- Files: app/src/main/java/app/simplewallet/WalletViewModel.kt:43, :75-78, :84-106, :251-262, :273-281, app/src/main/java/app/simplewallet/MainActivity.kt:23, :37, :108-111
- Problem:
  - `var data by mutableStateOf(load())` reads and parses `wallet.json` synchronously while the ViewModel is being built, which `onCreate` triggers (MainActivity.kt:37 `vm.lock.onUnlock = ...`).
  - `init { refreshDay() }` then runs `processRecurring`, `Goals.automatic`, `makeSafetyCopy` (when a copy is due, `Backup.text(data, ...)` serializes the whole wallet on main, and `safetyCopies()` lists the directory on main) and starts the rate and stock refreshes.
  - `onResume` calls `vm.refreshDay()` again, so at every cold start everything runs twice. Both `refreshStocks()` calls see a stale cache and both go online, giving duplicate Yahoo and frankfurter requests.
  - No baseline profile ships (ARCH-9), so this first-run code is interpreted or JIT-compiled.
- Why it matters: cold start is the most common interaction ("open, log coffee, close"). Parsing is about 117 ms for the first call and 30 ms warm on desktop for 6k entries. With the second refresh, a due safety copy (about 25–130 ms) and the first Home composition (Ledger 5–7 ms plus list sort 3 ms), several hundred ms of main-thread work before the first frame is plausible on a phone.
- Evidence: `COLD readReport 117.2 ms`. WalletViewModel.kt:76 `init { refreshDay() ... }` + MainActivity.kt:110 `vm.refreshDay()`. WalletViewModel.kt:279 `val text = app.simplewallet.core.Backup.text(data, today, ...)` runs before `launch(io)`.
- Fix:
  1. Remove `refreshDay()` from `init`; `onResume` covers it. Or debounce it with a "last refreshed at" timestamp, so calls within 1 s are skipped.
  2. Inside `makeSafetyCopy`, move `Backup.text` and `safetyCopies()` into the `launch(io)` block. The data snapshot is immutable.
  3. Load on `Dispatchers.IO` behind a light splash state (`data: WalletData?`), or at least keep the synchronous load but defer `refreshDay` until after the first frame (`LaunchedEffect(Unit)`).
  4. Add a baseline profile.
- Benefit: noticeably faster cold start and half the network calls at start.
- Complexity: S (1, 2) / M (3, 4)

### PERF-4: Home rebuilds the full sorted and filtered entry list (and other scans) on every recomposition, including each search keystroke
- Category: Performance
- Priority: MEDIUM
- Status: Confirmed (benchmark of the same code); jank on a device is Potential
- Confidence: medium
- Files: app/src/main/java/app/simplewallet/ui/HomeScreen.kt:68-91, :101-103, :125-126, :174-176, core/src/main/kotlin/app/simplewallet/core/Ops.kt:608-619
- Problem: `HomeScreen` reads `vm.data`, `ui.query`, `ui.showAllRecent` and `ui.recentCat`. On each recomposition it does all of the following:
  - `sortedTxs(l, ...)`: a filter that builds a `"t:${id}"` string per entry, then a full sort;
  - the search filter, which concatenates and lower-cases title + category + account per entry, with linear `l.category()`/`l.account()` lookups;
  - `d.txs.count { "t:${it.id}" in d.hidden }`: another string per entry;
  - the "used categories" grouping;
  - `Goals.held` per goal (a scan of all entries each);
  - `Ops.missingRates`;
  - `Ops.pendingWrapUp`, which builds a fresh `Ledger(d)` with `LocalDate.now()` and computes last month's stats while the wrap-up card is pending, bypassing the cached ledger.
  
  None of this is wrapped in `remember`/`derivedStateOf`; the codebase has 0 `derivedStateOf` uses. Typing one character in "Search, e.g. Amazon" recomposes the whole Home screen.
- Why it matters: per keystroke, desktop costs about 2.5–4 ms (sort) + 1.4–5 ms (search) + 0–8 ms (wrap-up), with 6k entries. On a phone that is plausibly 15–60 ms per keystroke, which is visible lag while typing in search. It also runs on every toast or undo state change that reaches Home.
- Evidence: `BENCH sortedTxs 2.65 ms`, `Home search filter 1.87–5.20 ms`, `Ops.pendingWrapUp 5.71–7.93 ms`. HomeScreen.kt:81 `val all = sortedTxs(l, ui.showHidden)` sits directly in the composable body.
- Fix:
  ```kotlin
  val all = remember(l, ui.showHidden) { sortedTxs(l, ui.showHidden) }
  val searchText = remember(l) { all.associate { it.id to (it.title + " " + ...).lowercase() } }
  val filtered = remember(all, q, rc) { ... }
  val wrap = remember(d, today) { Ops.pendingWrapUp(d, today) }
  val hiddenTx = remember(d) { ... }
  ```
  Better still, put `sortedDesc`, `hiddenTxCount` and `heldByGoal` as `by lazy` values on `Ledger`, which is already cached per data version. In `sortedTxs`, store hidden ids as a `Set<Long>` and avoid building strings per entry.
- Benefit: smooth search typing; Home recomposition drops to roughly O(visible rows).
- Complexity: S

### PERF-5: Several screens build their own `Ledger`, bypassing the shared cache
- Category: Performance
- Priority: LOW
- Status: Confirmed (code reading)
- Confidence: high
- Files: app/src/main/java/app/simplewallet/ui/CalendarView.kt:56, app/src/main/java/app/simplewallet/ui/MoneyScreen.kt:522, app/src/main/java/app/simplewallet/ui/EntrySheet.kt:138, :166, :173, :356, core/src/main/kotlin/app/simplewallet/core/Ops.kt:613
- Problem:
  - `MoneyCalendarView` does `MoneyCalendar(Ledger(vm.data, today))` on every recomposition. Each tap on a day or month rebuilds it and re-walks all entries: `items()` scans `l.data.txs`.
  - The + sheet's composable `EntryContent`, about 595 lines in one restart scope (EntrySheet.kt:271-865), calls `fxAllowed`/`convert`/`arrivedFx` on each keystroke, and each builds a new `Ledger(d)`. Those are cheap because they are lazy.
  - The Limit sheet in Keep mode builds `Ledger(d.copy(settings = ...keepCents = keep)).keepRoom()` per keystroke, which computes all balances and `stillDueThisMonth` again (about 5 ms desktop).
- Why it matters: each one is small, but they add up during typing on the + sheet, the screen used most, and they defeat the cache added for exactly this reason (WalletViewModel.kt:51).
- Evidence: CalendarView.kt:56 `val cal = MoneyCalendar(Ledger(vm.data, today))`; EntrySheet.kt:356 quoted above.
- Fix: use `vm.ledger` everywhere it has the same data and today. Add `remember(vm.ledger) { MoneyCalendar(vm.ledger) }`. For Keep mode, compute `spendable - stillDueThisMonth()` once from `vm.ledger` and subtract the typed `keep`, with no new Ledger. Split `EntryContent` into child composables (amount pad, category grid, account/currency row) so typing only recomposes the amount part.
- Benefit: less work per keystroke on the + sheet, and calendar navigation is faster.
- Complexity: S (ledger reuse) / M (splitting EntryContent)

### PERF-6: Background receivers parse the whole wallet.json on the main thread, up to three times per broadcast
- Category: Performance
- Priority: MEDIUM
- Status: Confirmed (code reading)
- Confidence: high
- Files: app/src/main/java/app/simplewallet/Reminders.kt:169-196, :66-77, app/src/main/java/app/simplewallet/StockPrices.kt:83-92, :107-111
- Problem: `ReminderReceiver.onReceive` starts with `org.json.JSONObject(f.readText())` on the main thread, before `goAsync()`, only to read `settings.language`. It does this for every action, including snooze and show. On `ACTION_CHECK` the worker thread then reads and parses the file again with the full `WalletJson.read`, including all migrations. On `BOOT_COMPLETED`/`MY_PACKAGE_REPLACED` the main thread parses the file three times: once for the language, once for `remindOn`, and once in `StockPrices.wantedFromFile`, which is a full `WalletJson.read` with migrations. The morning stock fetch parses it once more. These background paths also write `Tr.lang`/`Money.currency` (ARCH-3).
- Why it matters: with 600 KB of JSON, a full read is about 30–120 ms on desktop and more on a phone, and here it runs on the main thread of a receiver during boot. That's still under the ANR limit, but it is wasted battery at boot and after every self-update (`MY_PACKAGE_REPLACED`). It also scales with history.
- Evidence: Reminders.kt:173 `org.json.JSONObject(f.readText()).optJSONObject("settings")?.optString("language")`; Reminders.kt:190-194; StockPrices.kt:109.
- Fix: write a small `wallet.meta.json` (language, remindOn, liveRates, linked symbols, currency, hideAmounts) next to `wallet.json` on every save, which is cheap. Receivers read only that file, and only inside `goAsync` threads. Do the full parse only in `PaymentReminders.check`, which really needs the ledger. Alternatively, move all receiver work behind `goAsync()`.
- Benefit: cheap boot, update and alarm handling.
- Complexity: S

### PERF-7: In Keep-at-least mode, each past month scans all entries per account
- Category: Performance
- Priority: LOW
- Status: Confirmed (benchmark)
- Confidence: high
- Files: core/src/main/kotlin/app/simplewallet/core/Ledger.kt:211-225, :430-437, :248-252
- Problem: `limitFor` calls `spendableOn(m.atEndOfMonth())` for past months in Keep mode. That calls `balanceOn(a.id, date)` per account, and each `balanceOn` filters all of `data.txs` and calls `nativeEffect`, which does a linear `account(id)` lookup per entry. `savedPart` is also called once per account, but it is cached. The cost is O(accounts × n) per month. `totalOn` has the same shape for foreign-currency wallets.
- Why it matters: in Keep mode, monthStats for all 37 months takes about 41 ms on desktop against 9–13 ms in Spend mode. It is cached per Ledger, so the cost only shows when browsing months after each change. It's not urgent; listed so the next feature (for example a 12-month trend chart in Keep mode) doesn't multiply it.
- Evidence: `BENCH n=6036 KEEP Ledger: monthStats all 37 months 41.75 ms` vs `SPEND ... 8.81–12.84 ms`.
- Fix: one lazy pass over `booked`, sorted by date, that records each account's end-of-month balance (`Map<YearMonth, Map<accountId, Cents>>`). `balanceOn(id, monthEnd)` then becomes a lookup. Also use `accounts.associateBy { it.id }` instead of `firstOrNull` in `account()`.
- Benefit: Keep mode drops to Spend mode's cost, and multi-month features can scale.
- Complexity: S

### PERF-8: `Recur.after` restarts from the first payment date on every call, so the loops that call it are quadratic in the age of the recurring item
- Category: Performance
- Priority: LOW
- Status: Confirmed (code reading)
- Confidence: high
- Files: core/src/main/kotlin/app/simplewallet/core/Ledger.kt:512-517, :350-361, :255-272, core/src/main/kotlin/app/simplewallet/core/Calendar.kt:49-56
- Problem: `Recur.after(r, d)` walks `n = 0, 1, 2, …` from `r.startDate` until it passes `d`. `comingIn`, `stillDueThisMonth` and `MoneyCalendar.items` call it in a loop (`next = Recur.after(r, next)`), so listing k future dates costs O(k × occurrences since start). For a weekly item started 3 years ago that is about 156 steps per call, which is small today. The Calendar's year view runs this for every recurring item on every recomposition (see PERF-5).
- Why it matters: it's negligible now (calendar plus months is about 2 ms) but grows every year with no upper bound other than the 100,000 guard.
- Evidence: Ledger.kt:513-516 `var n = 0L; var x = r.startDate; while (!x.isAfter(d) && n < 100_000) { n++; x = nth(r, n) }`.
- Fix: jump straight to the right `n` (for MONTH: `n = ChronoUnit.MONTHS.between(start, d) / every`, then adjust by ±1; similarly for weeks and years), or give the loops an `occurrences(r, from, to)` sequence that steps with `nth(n+1)`.
- Benefit: removes a slowly growing cost, and the code becomes simpler.
- Complexity: S

### PERF-9: Other user-triggered file work runs on the main thread
- Category: Performance
- Priority: LOW
- Status: Confirmed (code reading)
- Confidence: high
- Files: app/src/main/java/app/simplewallet/WalletViewModel.kt:269-270, :295-298, :403-411, :417-444, app/src/main/java/app/simplewallet/ui/SettingsScreen.kt:536, :547, :603
- Problem: the following all run synchronously from click handlers on the main thread:
  - `exportFile()`: deletes old exports, serializes, writes;
  - `saveToDownloads()`: MediaStore insert, serialize, write, update;
  - `saveTo(uri)`;
  - `restoreSafety(f)`: `f.readText()`, then `importText`, which parses and makes a safety copy;
  - `safetyCopies()`: directory listing used by the Settings list.
- Why it matters: each is one full serialize or parse (25–130 ms on desktop for 6k entries) plus I/O, which is a visible freeze on the tap. These actions are rare, so the priority is LOW, but the fix shares code with PERF-1.
- Evidence: SettingsScreen.kt:536 `val name = vm.saveToDownloads()` in a click lambda; WalletViewModel.kt:408 `f.writeText(Backup.text(data, today))`.
- Fix: make these `suspend` (or callback-based) and run them on `io`, with a short "Saving…" state on the button.
- Benefit: no freezes on backup actions.
- Complexity: S

---


## Not checked / limits
- No device or emulator: every phone-side number is an estimate based on desktop HotSpot measurements (warm and first-call). Real cold start, frame times and recomposition counts need Android Studio's profiler, Layout Inspector recomposition counts, or Macrobenchmark on the user's phone.
- Compose stability: the project uses Kotlin 2.1.0's compose compiler, where strong skipping is on by default. That reduces the usual "unstable lambda/class" recomposition problems (`vm`, `ui`, `Fmt` parameters, lambdas), so I did not report them as findings. I did not inspect generated compiler metrics.
- The synthetic data set is one realistic shape (6 accounts, 10 recurring items, 3 goals, 3k/6k entries). Wallets with many foreign-currency accounts, many owed items, or many goals with payday filling may behave differently. `Goals.automatic` was 0.3 ms in steady state but 5–14 ms on the first pass that catches up on payday fills.
- I did not review the correctness of individual migrations (`MoneyIn.migrate/simplify`, `Cats.migrate`) beyond their structure, nor Updater security beyond signing (left to the security reviewer).
- The CI signing finding (ARCH-8) depends on repo secrets I cannot see.
- Throwaway tests I added, in my copy only: `/tmp/arch-repo/core/src/test/kotlin/app/simplewallet/core/ArchPerfBench.kt`, `ArchColdBench.kt`, `ArchSettingsRoundTrip.kt`.
