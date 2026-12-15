# 04 Architecture review

Baseline `9f591de`. Based on A01 (architecture + integration), A02, A06, the A10 sweep and the synthesis's own reading of `Ledger.kt`, `Ops.kt`, `Saving.kt`, `Goals.kt`, `Json.kt`, `WalletViewModel.kt`, `Reminders.kt`, `MainActivity.kt` and `build.yml`.

## 1. As it is

```
Android entry points: MainActivity · ReminderReceiver · Widget · QuickTile · shortcuts
        │  loose Intent extras (payPlanned, quickAdd, tag)                    ← RC-07
        ▼
WalletViewModel  = state + file IO + migrations-on-load + save queue + goal automation + rates/stocks HTTP + backups + toasts   ← RC-06
        │ vm.update { Ops.x(d) }  (~124 call sites)
        ▼
core (pure Kotlin): Ops · Goals · Saving · Ledger (read model) · Cash · Cards · Json/Backup
        ▲
        └─ widget / tile / reminders read wallet.json themselves (7 readers, 3 fallback rules)  ← ARC-05, CODE-08
Persistence: one JSON file, "version":1 forever, migrations = flags that run on every load   ← RC-01
Release: every main merge replaces GitHub "latest" → in-app updater                         ← SYN-02
```

## 2. What is good and should stay

- **Core is pure and testable.** No Android imports, 219 tests, all green. Every money bug in this audit could be reproduced on the JVM.
- **Single writer.** Only the ViewModel writes `wallet.json`. Saves are coalesced, atomic (tmp, fsync, rename) and keep a `.bak`.
- **Recovery never overwrites** a file it could not read (A06 §4, A01 §2).
- **Undo is a whole-data snapshot**, so it is correct by construction.
- **Migrations are idempotent** (A03 `migrationIsStableOverRepeatedLoads`, A06 round trip).

## 3. Structural problems, by cost

| Cluster | Problem | Findings | Cost today |
|---|---|---|---|
| RC-02 | Set-aside claims are not one core rule. Caps live partly in composables | RED-01, LOGIC-005, RED-02, ARC-12, UX-003 | Wrong free/set-aside numbers in common cases |
| RC-07 | Commands arrive as extras on one shared Intent shape | PERF-1, PERF-3, CODE-05 | Wrong or missing Mark paid |
| RC-01 | Data has no version. Meaning changes are invisible. No pre-update copy | ARC-02, ARC-06, SYN-01, SYN-02 | Silent number changes after PR 59. No way back |
| RC-06 | No application layer. VM is a god object that swallows errors | ARC-09, CODE-06, LOGIC-006, PERF-2, ARC-05 | Silent failures, cancelled saves, widget ≠ app |
| RC-05 | "Now" used for history. Five copies of the recurring-date loop | LOGIC-001, CODE-03, ARC-08 | Screens disagree. Past months change |
| RC-03 | Derived entries have no typed cause link | ARC-04, PROD-103, LOGIC-012/014 | Leftovers after delete, double counts |
| RC-04 | No registry of money fields | LOGIC-004 | Currency switch breaks goals |
| RC-09 | App layer never run or tested before release | LOGIC-022, SYN-02 | All PR 59/60 Android code reached the phone unrun |
| RC-10 | Typed input lives in composable `remember` state with no owner (update pass) | INV1-02, INV2-05, INV3-01 | Half-typed entries, cash counts and category names lost without a question |
| RC-11 | Shared components lack TalkBack semantics and 48 dp touch size (update pass) | UX-008, INV1-07, INV2-10, INV3-12/13/14 | Every screen inherits the gaps |
| RC-12 | Backups and safety copies are separate flows (update pass) | PROD-104, INV3-04, INV3-05, ADD-04 | Restore paths hidden; "backed up" can mean a copy inside the phone |
| RC-13 | Fixed-width labels have no shrink rule (update pass) | ADD-01, ADD-02, ADD-03, INV1-01, UX-014 | Cut German labels on the owner's phone |

## 4. Target architecture (incremental, no rewrite)

```
IntentRouter (typed commands: Pay(id), QuickAdd(kind), WarnOff; own action + data URI; ignores history/recovery)
        ▼
WalletService  (core-side, pure where possible)
   open(day)      = Day.open: book recurring + cards + goal automation, per-item errors returned
   apply(op)      = op + Goals.automatic → (data, messages, errors)
   health()       = Health.check (SYN-03)
        ▼
WalletRepository (app scope, not viewModelScope)
   load()  = read → versioned one-time migrations → _before-update copy if version changed
   save()  = coalesced atomic write (today's code, ATOMIC start)
   read-only snapshot for widget / tile / reminders
        ▼
core: Ledger with free(account) incl. card debt and claims, asOf(date) reads, Recur.occurrences(from,to),
      MoneyFields registry, typed cause links
ViewModel: UI state only
```

## 5. Order of steps

1. **Repository with app scope** (fixes PERF-2 as a side effect), plus the version stamp and the `_before-update` copy (SYN-01). S–M.
2. **IntentRouter** (PERF-1, PERF-3, CODE-05, RED-06). S.
3. **`Ledger.free` with card debt and claims.** Move the caps from `SetAside.kt`, `GoalsUi.kt` and `EntrySheet` into core (RC-02, ARC-12). M.
4. **`Day.open` + `Recur.occurrences`** used by every reader (RC-05, ARC-05). M.
5. **WalletService** takes over `protectGoals` and the catch-alls (LOGIC-006, CODE-06). M.
6. **Typed cause links** (RC-03) and the **money-field registry** (RC-04). M + S.

Each step can ship on its own and keeps today's file format readable.

## 6. Things not worth doing now

- **A database (Room) instead of JSON.** Load/save is 5–7 ms for a year of use. A heavy 3-year wallet is under 100 ms on the JVM (A06 bench). Only revisit if PERF-4 shows up on the phone.
- **Splitting `Tr.kt`** or adopting Android string resources. It works, and GermanTextTest protects it.
- **A navigation library.** The page stack in `App.kt` is fine now that `configChanges` covers rotation (A01 §4, ARCH-6).
