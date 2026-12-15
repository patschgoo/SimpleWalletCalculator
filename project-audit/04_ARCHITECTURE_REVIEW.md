# 04 Architecture review — round 4

Sources: A01 (architecture, code, integration, C6), A07 (performance), A12 (persistence), with SYN's judgement. The app layer was read only (rung 5). Core ran at rung 3.

## Shape

The shape is the same as in round 3. There is a pure-Kotlin `core` (6.9k lines, 45 files, 335 tests) and an Android `app` (22.3k lines). `WalletViewModel` is the single application layer, and it holds `WalletData`. Changes go through core `Ops`/`Goals`/`Cash`/`Stocks`/`Partner`, and `Ledger` is the read model. Saving is safe: an AtomicReference holds only the newest state, writes run on one io thread under a mutex, and each write is tmp + fsync + rename, with `.bak` and a recovery screen. A01 found **no lost-write race**, because no component other than the ViewModel writes `wallet.json`.

## What holds up well (keep)

- **Core/app split and testability.** Every money finding this round could be reproduced in plain JVM tests.
- **Migrations by settings flags.** Four old versions load with identical derived values, and load → save → load is idempotent (C2).
- **Crypto.** Partner packets use AES-GCM with ids inside the sealed text, which is replay-safe and passed 5,000 fuzzed packets. BackupLock uses PBKDF2-SHA256 at 600k rounds with a recovery key. DocVault uses Keystore with user authentication.
- **Performance of `Ledger`.** It stays at single-digit milliseconds even with 36k entries. The real cost is JSON parsing and partner sync (SEC-011, SEC-012).

## Structural weaknesses (root causes, see `08`)

| Weakness | Evidence | Consequence | Direction |
|---|---|---|---|
| **Money rules in UI code** (ARC-011) | `EntrySheet.save` is 135 lines and holds the savings part, owed, refund link, split and borrow rules. `Bulk` re-implements editing without them | ARC-002, LOGIC-110, LOGIC-111, LOGIC-119, LOGIC-123 | Move each rule into a core `Ops` function with a test. EntrySheet, Bulk, delete and Partner.apply call it. Do this incrementally, one rule per PR |
| **Several definitions of a period and of "spent"** (RC-02, RC-06) | `YearMonth.from(today)` in Ops wrap-up, Goals, Review, Export, BudgetAlerts prune and the BudgetScreen prompt. Week view, widget, export and trip end each walk entries their own way | LOGIC-106, ARC-001, LOGIC-121, LOGIC-112/113, RED-101/102 | Two core entry points: `BudgetPeriod.monthOf(date)` and `Stats.of(range)`. Add a source-scan test that fails on new `YearMonth.from(` outside them |
| **Partner identity** (RC-01) | `findLocal` matches any `<me>:<n>`; unknown account sids become new accounts; `refresh` turns a missing `ro` into a tombstone; re-pairing issues new share ids; restores bring back old `share` state | SEC-001, DATA-001…005, LOGIC-101 | Add a pairing generation id and an owner per entry. Make "stop sharing" explicit. Do a full-compare handshake after restore or re-pair. Last-writer-wins can stay |
| **Background surfaces bypass the app layer** (RC-08, round 3 ARC-05/ARC-09) | 15 widget providers, receivers and the morning auto backup each call `WalletJson.read()` (which hides `skipped`) with no day processing. Widget threads set the `Money.currency`/`Tr.lang` globals. The bank flag lives in prefs and settings | ARC-003, ARC-004, ARC-006, SEC-012 | A small `WalletRepository`: one read per broadcast with `readReport` + `processRecurring`; it owns the side flags; it validates intent extras (SEC-005) |
| **God objects** (ARC-010) | VM is 770 lines (rates, stocks, safety copies, auto backup, export, restore, UI state). `Ui` has 42 mutable fields and 15 nullable sheets, so two can be open at once | Every feature adds a method, and the UI reaches into `vm.data` | No rewrite. Extract the repository (above) and a `Backups` service. Leave Compose state alone until it hurts |

## Integration seams (A01's table, condensed)

| Seam | Status |
|---|---|
| Partner sync, CSV import, bulk, restore, Delete all → `vm.update` → save → widgets and alerts | Consistent. Every change reaches every surface |
| Side state outside `wallet.json` (bank flag, alert marks, partner key, reminder "sent") | Not reset by Delete all or restore (ARC-003, round 3 ARC-11) |
| QuickAdd intent contract | Unauthenticated, because MainActivity is exported (SEC-005). Deleted targets are ignored silently (acceptable) |
| Display settings × surfaces (C6) | Hide amounts and App lock are honoured everywhere except one dialog (ARC-007). "Show amounts in", rounding, theme and colours stop at the app (ARC-008, owner question) |

## Persistence (A12)

The version marker `version: 1` is written but never read. Flags carry migrations, which works but has no single place that answers "what version is this file". **Recommendation (P3):** read the version and log it in the recovery report. Do not build a migration framework.

Partial backups ("This month", "Balances") keep every balance and goal exactly as they were (C3). Their only defect is the calendar-month cut (DATA-010). Receipts are in backup files but not in safety copies (DATA-014). Restore is capped at 20 MB (SEC-002).

## Performance (A07, desktop JVM, so a phone will be several times slower)

| Operation | 6.6k entries | 36.5k entries |
|---|---|---|
| `WalletJson.read` (once per widget provider) | 38 ms | 236 ms |
| `Partner.packet` (every onStop with a folder) | 84 ms | 441 ms |
| `Partner.apply`, first sync | 108 ms | 2,904 ms (quadratic) |

This is fine for the owner's data size (about 3 years). Move partner work off the main thread (SEC-011), and parse once per broadcast for all widgets (SEC-012).

## Target architecture (12-month view)

```
UI (Compose screens, sheets)  ──►  WalletViewModel (UI state only)
                                     │
Widgets / receivers / jobs  ──►  WalletRepository (read+process, side flags, intents)
                                     │
                         core: Ops (all edits incl. linked rules) · Stats(range) · BudgetPeriod
                               Partner (owner + generation) · Cash (unsure marks) · Health (checks)
```

The changes are evolutionary, one cluster at a time, each behind its probe tests.
