# A06: Performance + Security & Reliability (round 3, v5 pack)

- Agent: A06 (roles A06 Performance Engineer + A07 Security & Reliability Engineer), finding prefix `PERF`
- Baseline: `9f591de` (app/core tree identical on the audit branch)
- Findings: `agents/A06_PERFORMANCE.json` (14 findings, validated with `python3 -m json.tool`)
- Scratch tests (re-runnable): `agents/A06_PERFORMANCE_tests/` (`A06PerfBench.kt`, `A06SaveRaceTest.kt`, `A06ChecksTest.kt`)
- App runtime: BLOCKED (no Android SDK). Every app-side statement is **from source**. Core logic and an exact JVM copy of the new save routine were run.

## 1. Summary

The new save path (PR 59) fixes the two worst round-2 items. Saving no longer serializes on the main thread (old PERF-1), and a failed write no longer crashes. It now shows a banner and retries (old SEC-3). The recovery screen replaces the silent fall into Setup (old SEC-4, mostly fixed). Migrations on load are idempotent; a JVM round trip `write(read(write(d)))` is stable.

Open problems that matter, in order:

1. **PERF-1 (HIGH, DEFECT):** round-2 SEC-1 is **not fixed**. On overdue reminders, the "Mark paid" PendingIntent of planned payment `p<n>` is the same PendingIntent as the body tap of `p<n+1>`. The hashes were verified: `open(p13) = pay(p12) = 1636491448`. Tapping one note can book the other payment as paid.
2. **PERF-2 (MEDIUM, DEFECT):** a hole in the new save routine. A change queued behind a running write never starts if `viewModelScope` is cancelled, so the newest change is silently lost. This was reproduced with an exact JVM copy of the routine. One `CoroutineStart.ATOMIC` (or an app-wide scope) fixes it, and that fix was verified in the same test.
3. **PERF-3 (MEDIUM, RISK):** round-2 SEC-2 is still open and has grown. The exported `MainActivity` trusts `payPlanned`, `quickAdd=warnOff` and `tag` extras from any app, and planned ids are sequential (`p1`, `p2`, …).
4. **PERF-9 (MEDIUM, RISK):** release trust chain. CI silently falls back to the public debug key and uses the production key on every branch push. It could not be checked whether the secret is set.

The performance items (PERF-4 to PERF-7) are LOW for today's wallet size. Load and save are about 5–7 ms JVM for a year of light use. They grow linearly: a heavy 3-year wallet (6k–17k entries, 0.66–1.8 MB JSON) costs 24–93 ms JVM per full parse or serialize, several times that on a phone.

## 2. What I inspected

| Area | Files (read fully unless noted) |
|---|---|
| Save, load, recovery, safety copies, backups | `WalletViewModel.kt` (all), `core/Json.kt`, `core/Backup.kt`, `core/Saving.kt`, `Goals.migrateMonthly`, `ui/RecoveryScreen.kt` (share part), `ui/SettingsScreen.kt` (backup share) |
| New surfaces | `QuickAdd.kt`, `Widget.kt`, `QuickTile.kt`, `BudgetAlerts.kt` (app + core), `core/HomeWidget.kt`, `res/xml/*`, `AndroidManifest.xml` |
| Intents and receivers | `MainActivity.kt`, `Reminders.kt` (incl. `ReminderReceiver`), `BackupSharedReceiver.kt`, `core/Calendar.kt` (`Reminders.due/overdue`) |
| Lock and privacy | `AppLock.kt`, MainActivity lock and biometric code, `App.kt` gate order (recovery → setup → lock) |
| Network and updates | `Updater.kt`, `StockPrices.kt`, `WalletViewModel.fetchRates`, `core/StockQuotes.kt` (parsing) |
| CI and signing | `.github/workflows/build.yml`, `app/build.gradle.kts` (signing). I only checked that the keystore file exists and read nothing in it. I did not open `/mnt/project-files/signing/`. |
| Read model and UI hot paths | `core/Ledger.kt` (balances, savedParts, monthStats, limitFor, spendableOn), `Ops.pendingWrapUp/processRecurring/addTx`, `Goals.automatic`, `ui/HomeScreen.kt` (body), `ui/App.kt` (`WalletApp`, `Fmt`), `ui/EntrySheet.kt` (Ledger uses, save sequence) |

## 3. What I ran

All runs used a copy at `/tmp/A06-run`, with the Android plugins stripped and `kotlinx-coroutines-core:1.6.4` added as a test dependency only in the copy. Full core suite: **228 tests, 0 failures**. That is the 219 baseline tests plus my 9.

### 3.1 Benchmark (`A06PerfBench`): synthetic 3-year wallets

The generator builds:

- 6 accounts: Everyday, Savings, Cash, a second Everyday, a Depot, and a USD account.
- 5 or 15 spending entries a day, plus monthly salary, 10 bills, transfers, set-asides and goal entries.
- 16 recurring items, 20 planned, 20 owed, 300 learned words, about 0.5 % of entries hidden, and a payday goal.

The JVM is a desktop with warm JIT, so read these as relative costs. A mid-range phone is typically 3–10× slower, and the "first" column (cold JIT) is closer to a cold app start.

| Operation (where it runs) | 578 entries / 80 KB | 6,227 / 660 KB SPEND | 6,227 KEEP | 17,197 / 1.8 MB SPEND | 17,197 KEEP |
|---|---|---|---|---|---|
| `WalletJson.write`: every save, on the io lane | 7.4 ms | 24 ms (first 160) | 36 ms | 71 ms (first 188) | 69 ms |
| `WalletJson.readReport`: load (main thread), tile, widget, reminders | 4.6 ms | 31 ms (first 140) | 37 ms | 93 ms | 82 ms |
| org.json parse only: `ReminderReceiver.onReceive`, main thread | – | 20 ms | 21 ms | 60 ms | 55 ms |
| New `Ledger` + total + spendable | – | 7.1 ms | 4.0 ms | 8.7 ms | 6.5 ms |
| monthStats × 12 past months | – | 11.5 ms | 28 ms | 6.8 ms | 67 ms |
| `QuickAdd.saved` core: `HomeWidget.info` + `BudgetAlerts.due` (2 Ledgers), per save | – | 0.7 ms | 7.5 ms | 2.1 ms | 18.8 ms |
| Home `sortedTxs`, per recomposition | – | 1.1 ms | 0.4 ms | 1.7 ms | 1.4 ms |
| Home search filter, per keystroke | – | 12.4 ms | 7.4 ms | 6.3 ms | 4.9 ms |
| Home `Ops.pendingWrapUp`, while the wrap-up card is pending | – | 5.3 ms | 2.7 ms | 11.6 ms | 11.2 ms |
| `refreshDay` core: processRecurring + processCards + Goals.automatic | – | 0.6 ms | 0.05 ms | 0.4 ms | 0.35 ms |
| `vm.update` core: addTx + Goals.automatic + equals | – | 0.24 ms | 0.05 ms | 0.41 ms | 0.35 ms |
| Whole save path: update + write + saved() | – | 50 ms | 32 ms | 73 ms | 86 ms |
| Safety copy text, scope 1 | – | 13.6 ms | 11.4 ms | 15.8 ms | 11.1 ms |

Values are medians of 30 runs (10 for the heavier rows). Raw output is in the test XML of the run. JVM medians are noisy at the 1 ms level.

**Reading.** The per-change model work is cheap. Ledger is lazy and cached per data version, monthStats is cached per Ledger, and `Goals.automatic` costs under 1 ms. The cost is the whole-document JSON:

- Each save serializes 0.66–1.8 MB and writes it twice: tmp, then a copy to `.bak`.
- Each background reader parses the whole document. Cold start does so on the main thread.

Keep-at-least mode is the one place where model work grows quickly (PERF-7).

### 3.2 Save path (`A06SaveRaceTest`, `A06ChecksTest`)

The replica copies `save()` and `writeAtomically()` line by line, with the same `AtomicReference`, `Mutex`, `limitedParallelism(1)`, `NonCancellable` and tmp + fsync + `.bak` + rename. `viewModelScope` is replaced by a `SupervisorJob` scope, which I cancel the way `onCleared()` would.

- 20 quick changes are coalesced and the newest wins: **PASS**. The coalescing logic is correct and an older version can't land after a newer one.
- `save(v1)` starts an 80 ms write, then `save(v2)`, then scope cancel: **on disk v1, v2 lost**.
- `save(v1)` immediately followed by cancel: **172 of 200 never written**.
- Same as the second case, but launched with `CoroutineStart.ATOMIC`: **v2 written** (the fix works).

### 3.3 Other checks (`A06ChecksTest`)

- PendingIntent request codes: `"overdue:p13".hashCode() == "overdue:p12".hashCode() + 1`, so the codes are equal. Two planned payments added in a row get ids `p1`, `p2`, and `Reminders.overdue` keeps insertion order.
- A file with an unknown entry kind (`"kind":"FUTURE"`, as from a newer version) gives `skipped = 1`, so the recovery screen shows instead of silent loss. Truncated JSON throws, so load falls back to `.bak` and then recovery.
- Load migrations are idempotent: `write(read(x)) == x` after one pass.

## 4. Save, load and recovery: walk-through (new code, PR 59)

- **Coalescing** (`WalletViewModel.kt:472-489`) is correct: one writer, newest data, in order. A failed write sets `saveFailed`, Home shows a banner, and `refreshDay` retries (`:383`). **Round-2 SEC-3 is fixed.**
- **Atomic write** (`:491-496`): the tmp file is written and `fsync`ed, then the main file is copied to `.bak`, then tmp is renamed over the main file. The main file is never left half-written, except in the rename-failure fallback `file.writeText`. Weak spots:
  - `.bak` is a delete-then-copy without sync and is only one change old (PERF-11).
  - Writes queued behind a running one are not protected from scope cancellation (PERF-2).
- **Writes are blocked during recovery** (`set()` returns while `recovery != null`, `:461-466`), and `refreshDay` and `makeSafetyCopy` stop too. This is good: nothing overwrites an unreadable file.
- **Load** (`:110-134`):
  - If the file is missing or empty, `.bak` is used. If `.bak` is also unreadable, the app goes to recovery and never to Setup.
  - A partly read file goes to recovery, offering the partial data.
  - An unreadable file is kept, `.bak` is used, and a toast says so.
  - Broken originals are kept (`keepBroken`, de-duplicated). They stay reachable from the UI only for a while (PERF-10).
  - **Round-2 SEC-4 is mostly fixed.**
- **Migrations:**
  - `Saving.migrate` maps the lock to Savings and cash pockets to the lock, and is idempotent.
  - `Goals.migrateMonthly` runs once, because it zeroes `savingsGoalCents`.
  - The `moneyIn`, `moneyIn2` and `cats3` flags are always written as true.
  - The round trip is stable in test.
- **Restore** (`importText`):
  - A forced full safety copy is taken first. Its text is captured on the main thread and written on the io lane, ahead of the restore's own save, so the order is right.
  - Undo brings back the previous data.
  - "Delete all" also takes a forced copy first.
  - Restoring a safety copy skips the extra copy.
  - The version is never checked (PERF-14).
- **`QuickAdd.saved` inside the save lock:**
  - It runs only after a successful write, which is right: the widget and warnings reflect data that is on disk.
  - It builds two Ledgers. That costs 0.7–2 ms in SPEND mode and 7.5–19 ms in KEEP mode per save, and it lengthens the lane time (PERF-7).
  - Exceptions are swallowed, so it can't break saving.
  - Budget-warning marks are stored even when the app may not post notifications. That is logic, flagged to A03.

## 5. Security walk-through

| Item | Status |
|---|---|
| Exported components | Only `MainActivity` (launcher) and `QuickTile`, which is guarded by `BIND_QUICK_SETTINGS_TILE`. Receivers (`ReminderReceiver`, `BackupSharedReceiver`, `WalletWidget`) and `FileProvider` are `exported=false`. Problem: MainActivity's extras are trusted (PERF-3). |
| PendingIntents | All `FLAG_IMMUTABLE`, except the chooser callback, which is `FLAG_MUTABLE` with an explicit component (needed for `EXTRA_CHOSEN_COMPONENT`; acceptable). Request-code identity clash on overdue reminders (PERF-1). QuickAdd PendingIntents use a distinct action per kind, so there is no clash with reminder intents. |
| FileProvider | Only `cache/exports/` and `cache/updates/`, read grant only. Exports are cleared before each new one. OK. |
| Updater | HTTPS only, https-only redirects (at most 5), file-name regex, size check, then the Android installer, which enforces the same signer. No hash check. Round-2 SEC-6 (cancel then re-download writing the same file) is effectively mitigated: the new download deletes, i.e. unlinks, the old file before creating a new one, and the cancelled job's result is ignored (`!isActive`). Trust depends on the signing setup (PERF-9). |
| Network parsing | Rates: positive and finite only. Stocks: positive and finite, with GBp/ZAc/ILA scaling. All wrapped in try/catch, 8 s timeouts, failures are quiet. No magnitude sanity (PERF-14). No user data is sent beyond currency codes and the stock query or ticker. |
| App lock | Salted PBKDF2-SHA256, 20k iterations, constant-time compare. The gate order in `WalletApp` is recovery (behind the lock), then setup, then lock, so no money is drawn while locked. Quick actions wait for unlock. `FLAG_SECURE` is re-applied whenever the lock or its switch changes. Remaining weaknesses: PERF-13. The widget title leaks the over-budget state while locked (PERF-12). |
| Auto Backup | Android 12+ requires encryption. Android 8–11 does not (PERF-8). |
| CI and signing | PERF-9. The keystore and key material were not opened or printed. |

## 6. Round-1/2 items in my scope: re-check against today's code

| Old id | Today | Evidence / new id |
|---|---|---|
| SEC-1 PendingIntent clash | **Still open** | PERF-1 (hash test) |
| SEC-2 exported `payPlanned` | **Still open, larger** | PERF-3 |
| SEC-3 failed save crashes | **Fixed** | `WalletViewModel.kt:481-482` try/catch, `saveFailed` banner, retry in `refreshDay` |
| SEC-4 unreadable copies / silent setup | **Mostly fixed** | Recovery screen. Residue: PERF-10 |
| SEC-5 / SEC-7 CI signing and supply chain | **Still open** | PERF-9 |
| SEC-6 updater same-file / size only | Mostly mitigated | Unlink semantics plus installer signer check. Hash suggestion folded into PERF-9 |
| SEC-8 `Money.parse` overflow | Unchanged (`Money.kt:173-177`, `euros * 100` unchecked) | Outside my scope: flagged to A03 |
| SEC-9 / SEC-10 restore and live-data sanity | **Still open (partly mitigated)** | PERF-14 |
| SEC-11 privacy only with lock | Still open | PERF-12 |
| SEC-12 Auto Backup Android 9–11 | **Still open** | PERF-8 |
| SEC-13 plain JSON backups with full history | Unchanged | A product decision (backup scope switches exist). Not re-raised; flagged to A05 |
| SEC-14 lock details | Still open | PERF-13 |
| SEC-15 / PERF-3 / PERF-9 main-thread file work | **Still open** | PERF-4 |
| PERF-1 save on main thread | **Fixed** | `save()` serializes on the io lane |
| PERF-2 2× write, `.bak` one change old | Still open | PERF-11 |
| PERF-4 Home recomposition | Still open | PERF-5 (re-measured) |
| PERF-5 own Ledgers | Partly fixed (`vm.ledger` cache). Background ones are unavoidable | Save-path part in PERF-7 |
| PERF-6 receivers parse on main thread | Still open, plus the new tile | PERF-6 |
| PERF-7 KEEP-mode scans | Still open | PERF-7 |
| PERF-8 `Recur.after` quadratic | Unchanged (`Ledger.kt:548-553`) but measured as negligible: `refreshDay` core ≤ 0.6 ms | Not re-raised |

## 7. Findings (details in JSON)

| Id | Sev | Conf | Type | Title |
|---|---|---|---|---|
| PERF-1 | HIGH | HIGH | DEFECT | Overdue "Mark paid" of `p<n>` is the same PendingIntent as the body tap of `p<n+1>` (SEC-1 not fixed) |
| PERF-2 | MEDIUM | MEDIUM | DEFECT | A change queued behind a running write is dropped when `viewModelScope` is cancelled |
| PERF-3 | MEDIUM | HIGH | RISK | Exported MainActivity trusts `payPlanned`/`quickAdd`/`tag` extras; ids are enumerable |
| PERF-9 | MEDIUM | MEDIUM | RISK | Release trust chain: debug-key fallback, production key on branch pushes, tag-pinned actions, updater trusts "latest" |
| PERF-4 | LOW | HIGH | DESIGN_ISSUE | Load, migrations, safety-copy text and backup actions on the main thread; `refreshDay` twice |
| PERF-5 | LOW | MEDIUM | DESIGN_ISSUE | Home recomputes whole-history lists per recomposition; `Fmt` unstable |
| PERF-6 | LOW | HIGH | DESIGN_ISSUE | Receivers, tile and widget re-parse the whole `wallet.json` (main thread in `onReceive`) |
| PERF-7 | LOW | HIGH | DESIGN_ISSUE | KEEP-mode month scans; `QuickAdd.saved` builds 2 Ledgers inside the save lock |
| PERF-8 | LOW | HIGH | RISK | Auto Backup without client-side encryption on Android 8–11 |
| PERF-10 | LOW | HIGH | DESIGN_ISSUE | Kept unreadable files reachable only during recovery / for 30 days |
| PERF-11 | LOW | HIGH | DESIGN_ISSUE | `.bak` by delete-then-copy each save; only one change old |
| PERF-12 | LOW | HIGH | DESIGN_ISSUE | Widget shows "Over budget" while locked; privacy only with the lock on |
| PERF-13 | LOW | HIGH | RISK | App lock details unchanged (4-digit PIN, weak biometrics, wall-clock lockout) |
| PERF-14 | LOW | HIGH | RISK | Restore version and amount checks missing; live prices/rates lack magnitude sanity |

### Suggested fix order (my view; synthesis decides)

1. PERF-1: one line each, giving the PendingIntents distinct actions.
2. PERF-2: `CoroutineStart.ATOMIC` plus a flush in `onCleared`.
3. PERF-3: a non-exported trampoline or a token.
4. PERF-9: fail the build if the secret is missing on main; key only on main.
5. PERF-8: one XML attribute.

Do the performance items when history grows. The cheapest are the `remember` keys on Home (PERF-5) and one Ledger in `QuickAdd.saved` (PERF-7).

## 8. Flags for other specialists

- **A03 (logic):**
  - `Money.parse` overflow, unchanged (`Money.kt:177`).
  - `BudgetWarnings.check` saves "sent" marks before `post()` checks `canNotify` (app `BudgetAlerts.kt:21-29`, `:34`). If notifications are off when the threshold passes, that month's warning never comes after permission is granted.
- **A01 (architecture):** the global mutable `Tr.lang` and `Money.currency` are written from background threads in Widget, Reminders and QuickTile (`Widget.kt:44-45`, `Reminders.kt:74-75, 173`). Today they hold the same values as the UI, but it is shared mutable state across threads. Persistence lives in the ViewModel's lifetime (the root of PERF-2).
- **A08 (QA):** add JVM tests for the PendingIntent identity scheme (PERF-1) and for save-flush on scope cancel (PERF-2), using the replica in `A06_PERFORMANCE_tests/`. Test a device run on Android 11 for the back-press scenario.
- **A05 (product):** whether backups default to full history in plain JSON (old SEC-13) and whether privacy features should exist without App lock (PERF-12) are product choices.
- **A04 (UI):** a loading state would be needed if load moves off the main thread (PERF-4).

## 9. Limitations

- No app build or run: Compose recomposition counts, real phone timings, AlarmManager and notification behaviour, and PendingIntent replacement are reasoned from source and Android's documented `filterEquals` and `FLAG_UPDATE_CURRENT` semantics, not observed.
- PERF-2 is reproduced on a JVM replica using coroutines 1.6.4. The app's coroutine version may be newer, but launch and cancel-before-start semantics are the same. The device timing window was not measured.
- No network calls: updater and API behaviour come from code only. Whether `SIGNING_KEYSTORE_B64` is configured on GitHub is unknown.
- Benchmark wallets are synthetic. The owner's real wallet is probably far smaller today, so performance severities are set for today's size, with the growth stated.
