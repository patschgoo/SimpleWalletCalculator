# SimpleWallet: architecture review

## The project in one picture

```
┌──────────────────────────── app/ (Android, Jetpack Compose, ~12.6k lines, no tests) ────────────────────────────┐
│ MainActivity ── App.kt (tabs, ~30 nullable "open sheet" flags) ── ui/*.kt screens and sheets                    │
│        │                                │  118 vm.update{…} call sites, 37 build WalletData inline with .copy     │
│        ▼                                ▼                                                                       │
│ WalletViewModel: state + JSON save + rates/stock HTTP + backups + safety copies + goal messages + toasts       │
│ Reminders (AlarmManager receivers) · StockPrices · Updater (GitHub release) · AppLock (biometric/PIN)          │
└─────────────────────────────────────────────────┬──────────────────────────────────────────────────────────────┘
                                                  │ calls
┌─────────────────────────── core/ (pure Kotlin, ~3.5k lines, 159 tests, all pass) ──────────────────────────────┐
│ Model (WalletData, Settings with 87 fields) → Ledger (read model) → Ops / Goals / Cash / MoneyIn (pure changes) │
│ Json (hand-written read/write, VERSION=1, migrations as flags) · Recognition · StockQuotes · Calendar · Backup  │
└────────────────────────────────────────────────────────────────────────────────────────────────────────────────┘
Persistence: one wallet.json (atomic tmp + fsync + rename, .bak, safety copies). CI: GitHub Actions → release "latest".
```

## What is good and should stay

- **A pure, immutable core.** `WalletData` → `Ledger` → `Ops` has no Android dependency, is easy to test, and already has 159 tests.
- **One JSON file is the right storage for one user.** With a synthetic 3-year wallet (6,036 entries, 612 KB), reading takes about 30 ms and the money logic 4 to 7 ms on a desktop JVM. Room, Hilt, Navigation-Compose or a multi-module split would add cost with no benefit at this size.
- **Careful saving.** Writes are atomic with a backup copy and readers skip a broken entry instead of failing the whole file.
- **`Cents = Long` everywhere.** There are no floating-point money values; only rates, share counts and fee % are Double.

## Problems

| ID | Priority | Problem | Proposal |
|---|---|---|---|
| ARCH-1 (+DEBT-1) | MEDIUM | Money logic (currency conversion, card fees, entry save rules, trip budget) lives in untested UI files | Move it into core (`EntryMath`, `Ops.saveEntry`, `Ops.setTripCurrency`); a UI lambda calls exactly one core function |
| ARCH-2 (+CQ-10) | MEDIUM | WalletViewModel does state, saving, HTTP, stocks, backups, safety copies, goal messages and translations, and imports the UI package | A `WalletStore` in core (StateFlow, update, Undo snapshot, `Persister` interface); the ViewModel becomes an adapter |
| ARCH-3 (+CQ-7) | LOW | `Money.currency`, `Tr.lang`, `Dates.style` are global and written during composition and from receiver threads; core parsing depends on them | Pass them as values, or set them once in a side effect when settings change |
| ARCH-4 (+DEBT-3) | MEDIUM | `VERSION` is always 1 and never read; migrations are boolean flags (`moneyIn2`, `cats3`); one migration runs on every load | Numbered migrations on the raw JSON with golden test files per old format |
| ARCH-5 (+DEBT-5) | MEDIUM | Settings has 87 fields mixing preferences, remembered UI and caches; every UI-memory write rewrites the whole wallet and cancels Undo | Split into `Prefs` / `ViewMemory` (its own small file) / caches |
| ARCH-6 | LOW | Navigation is about 30 nullable flags with no back stack, in plain `remember` (lost when Android kills the app) | A small saveable back stack (`rememberSaveable` list of routes) |
| DEBT-2 (+ARCH-7, CQ-3) | LOW | German map keyed by English text; complete today (0 missing) but 53 to 150 entries are dead and duplicates slip through | Make GermanTextTest catch duplicates and unused keys; run it in CI |
| SEC-5 (+ARCH-8, RT-10) | MEDIUM | Without the secret, release builds fall back to a keystore committed to the public repo (password "android") | Fail main builds without the secret; the updater checks the APK's signer before installing |
| ARCH-9 | LOW | Release publishing deletes then recreates "latest" (a gap with no APK); no lint; no baseline profile | Upload first then swap; add lint and a baseline profile |
| PERF-1 (+SEC-15, PERF-9, RT-11) | MEDIUM | The whole wallet is turned into JSON **on the main thread** for every change, up to 3 times per Save (21 to 27 ms warm, about 131 ms cold on desktop) | Serialize in the background and keep only the newest pending save (about 10 lines, shown in FULL_AUDIT) |
| PERF-3 | LOW | Cold start loads on the main thread and runs the day refresh twice (double network calls) | Load in the background with a splash; one refresh |
| PERF-4 | LOW | Home re-sorts and filters every entry on each recomposition and keystroke | `remember(data)` / `derivedStateOf` |
| CQ-11 (+PERF-6) | LOW | Reminder receivers parse all of wallet.json on the main thread, up to 3 times, to read the language | `WalletFile.peekSettings()` inside `goAsync` |
| CQ-1 | MEDIUM | `SettingsScreen()` is 599 lines and `EntryContent()` 594; EntrySheet has 8 modes and 74 branches | Split per section and mode; follows ARCH-1 |
| SEC-3 (+CQ-4, RT-15) | MEDIUM | 38 catch sites (10 empty), zero logging; one bad recurring item silently stops all bookings | A small logger and visible messages; catch per item, not around the whole batch |
| CQ-5, CQ-6 | LOW | Stringly typed ids and events; system titles stored in English and parsed back by prefix | Enums and sealed classes; titles as codes translated at display time |

Performance summary: the money logic is **not** the bottleneck. The costs are saving on the main thread, synchronous start-up and a few uncached lists. All measurements are from a desktop JVM; phone numbers are estimates.

## Target architecture: change step by step, don't rewrite

```
app/  UI only: screens read state, call one core function per action
      WalletViewModel (thin) ── adapts WalletStore to Compose
      Platform: AndroidPersister · Http (one client) · Reminders · Updater
core/ WalletStore (StateFlow<WalletData>, update, undo, typed GoalEvents, Persister interface)
      Ops / Goals / Cash / MoneyIn / EntryMath (pure)
      Ledger (read model) · Json with numbered migrations · Prefs | ViewMemory split
```

## Migration path

Each step ships on its own and keeps behaviour the same.

1. **Quick wins (S, 1 to 2 PRs):**
   - Background save (PERF-1).
   - One start-up refresh (PERF-3).
   - Remembered Home lists (PERF-4).
   - Globals set in a side effect (ARCH-3).
   - Signing guard (ARCH-8).
   - German duplicate check in CI (ARCH-7).
2. **Safety net (S):**
   - Golden JSON files for every old format.
   - A Settings round-trip test (the reviewers' reflection test passed today).
   - A store-level test harness.
3. **`WalletStore` in core (M):** move state, update, Undo and goal automation out of the ViewModel. Receivers use a light settings reader.
4. **Logic out of the UI (M, one screen per PR):**
   - First EntrySheet (fx, fee, save), then MoneyScreen (trip), then the goal and recurring forms.
   - Add a CI check that `ui/` never calls `it.copy(settings`.
5. **Numbered schema migrations (M):** then delete the flags and dead fields (`Entry.Goal`, `Goal.protect`, `recurringInBudget`, `fxLent`, `fxMove` and others; see PROD-13).
6. **Settings split (M):** Prefs / ViewMemory / caches. This fits with the Settings diet in [Mockup 4](mockups/img/04-settings-diet.png).
7. **Saveable back stack (M).**
8. **Later, only if needed:**
   - If history grows past about 30k entries, use an append-only change log next to wallet.json, compacted on start, before considering SQLite.
   - WorkManager for the morning stock update.

## Round 2 additions

These came from the integration, QA, red-team and cross-check reports.

- **Data contract seams are now the top architecture risk.** The worst bugs are not inside a module but between them:
  - backups vs goals (INT-1);
  - payday filling vs income entries (INT-6);
  - five separate "still coming" rules (INT-4);
  - the success messages in `vm.update` vs what core actually did (INT-5).
- **Fix for these seams:**
  - Give core one place for each rule: one `Upcoming` function, one `Backup.slice` that keeps goal balances.
  - Make core operations return a result: `Changed(data, message)` or `Refused(reason)`. Then the UI can't announce success for a no-op.
- **Priorities after the cross-check.**
  - ARCH-1, ARCH-2, PERF-1 and CQ-4 are MEDIUM, not HIGH: no money bug was traced to the UI-layer logic yet.
  - ARCH-3 and ARCH-6 are LOW.
  - ARCH-8 is merged into SEC-5, because the released APK is correctly signed with the private key.
- **Testing gap (QA-4).** The core tests use a different `org.json` than Android does, so a persistence test can pass on the JVM and behave differently on the phone. Run the JSON tests against Android's implementation (Robolectric), or add a shared contract test.
- **No launch check before release (QA-5).** CI publishes "latest" to the self-updater without ever starting the app. A smoke test on an emulator in CI (the runner has the SDK) would stop a crash-on-start release.
- **Single-writer assumption (RT-15).** Saves assume only the app writes the wallet. Background receivers only read today, but nothing enforces that. A version counter in the file would make it explicit.
- **Clock trust (RT-8).** Booking recurring payments when the app opens trusts the device clock. One jump forward books up to years of payments and silences the backup reminder. Cap the backfill per open and ignore future-dated "last run" stamps.
- **Confirmed sound by QA:**
  - a 2-year simulator held every money invariant;
  - 300 random wallets round-tripped exactly;
  - 405 truncated files were rejected cleanly;
  - 3,000 random byte flips caused no crash.
  The core design is worth keeping.

## Testing strategy

- Keep the fast JVM core tests and grow them.
  - Every bug in LOG-1 to LOG-16 gets a regression test first.
  - The reviewers' throwaway tests are a ready starting point; they lived in separate copies of the repo and are not committed.
- After step 4, most remaining app logic is in core and testable. For the rest, add a few Robolectric or Compose UI tests for the + sheet save path.
- Add `:app:lint` and the German text test to CI.
