# A01 — Architecture, Code and Integration (round 4)

Agent A01 · roles Principal Architect + Senior Code Engineer + Integration Engineer (pack cards A01, A02, A09) · prefix ARC · baseline `16f780a` · owns C6.

## 1. What I inspected and ran

- Source read in full or in the relevant parts: `WalletViewModel.kt`, `ui/App.kt` (Ui state, Fmt, maskAmounts, routing), `QuickAdd.kt`, `MainActivity.kt`, `Widget.kt`, `MoreWidgets.kt`, `CalcWidget.kt`, `QuickTile.kt`, `Reminders.kt`, `BillsNote.kt`, `BudgetAlerts.kt` (app + core), `BankNotifListener.kt`, `PartnerSync.kt`, `AutoBackupFolder.kt`, `StockPrices.kt` (background part), `DocVault.kt`/`BackupLockStore.kt` key specs, `ui/EntrySheet.kt` (save path), `ui/SettingsScreen.kt` (settings plumbing, export/import, bank toggle), `ui/ExportImport.kt`, `ui/BudgetScreen.kt`, `ui/Rows.kt` (Dates), core `WidgetData`, `HomeWidget`, `Calendar`, `Ledger` (monthStats, countsHere, period), `BudgetPeriod`, `Bulk`, `Ops` (updateTx, followReceivedPart, lend), `Review`, `Export`, `Json` (read vs readReport), `Partner` (stamps).
- Ran (rung 3): my own copy `/tmp/audit-run/A01`, `tools/A01/A01ProbeTest.kt` (5 probes driving real core code). Full suite: **340 tests, 0 failures** (335 baseline + 5 probes). Output: `evidence/A01/probe-test-output.txt`.
- Static scans: setting-field usage counts across app/core; unreferenced-function scan (`grep -w` count = 1).
- Not possible here: anything on a device (widget rendering, Nearby, Keystore, SAF, notification listener). App = rung 5.

## 2. Architecture after +17k lines

**Shape is unchanged; the weight moved into three places.**

1. `WalletViewModel` (770 lines) is the only application layer. It owns persistence and recovery, an HTTP rates client, stock prices, day processing, safety copies, backup reminders, the auto-backup scheduler, MediaStore export, restore, and UI state (toast, confirm, guessed bills, moved bills). New features plug in by adding methods here (auto backup) or by reaching into `vm.data`/`vm.update` from UI files (partner sync, bank notifications, CSV import, bulk edit). → ARC-010.
2. `ui/App.kt` `Ui` holds 42 mutable fields; 15 sheets/screens are independent nullable fields, so two can be open at once (e.g. a widget `goal:` while + is open stacks a GoalSheet over the EntrySheet). Workable for one developer, but there is no navigation model.
3. Business rules in UI: `EntrySheet.save` (135 lines) contains editing rules for linked entries that core does not have; the new core `Bulk` re-implemented editing without them → ARC-011, ARC-002.

**How the new features plug in (integration seams):**

| Feature | Reads | Writes | Through VM? | Surfaces refreshed after change |
|---|---|---|---|---|
| Partner sync (folder + Nearby) | `vm.data` | `vm.update` (merge) / `vm.remember` (stamps) | yes, on main thread | yes (save → QuickAdd.saved) |
| Widgets ×18 | wallet.json (+.bak) via `Widget.readWallet`, or in-memory data after each save | nothing in wallet.json | n/a | redrawn after every save and onStop |
| Quick log / calculator ✓ | prefs | nothing — open + via QuickAdd | yes | – |
| Bank notifications | – | own file `bank-notifs.json`, prefs flag | Home "Add" goes through vm.update | – (two flags, ARC-003) |
| BillsNote | data passed by VM | "Looks right" → vm.update | yes | yes |
| AutoBackupFolder | VM data, or wallet.json in the morning job | SAF folder, prefs status | VM part guarded by recovery, background part not (ARC-004) | – |
| Reminders / contracts | wallet.json | prefs "sent" | no | – |
| CSV import, bulk edit, restore | `vm.data` | `vm.update` | yes | yes |
| Documents, receipts | own encrypted files | own files | no (by design D-16) | – |

**Race check (coalesced save vs other writers):** no component other than the VM writes `wallet.json`. Quick log and the calculator only open the app; the bank listener writes its own file; the morning auto backup and stock job only read. Partner merge runs on the main thread inside `vm.update`, so it cannot interleave with an edit. The save path (`pending` AtomicReference + single-thread `io` + Mutex + tmp/fsync/rename) writes only the newest state and then calls `QuickAdd.saved` (widgets + budget warnings) with exactly what is on disk. **No lost-write race found.** Remaining small seams: the non-atomic fallback `file.writeText` when `renameTo` fails (round 3 PERF-11 area), and a widget `onUpdate` that read the file just before a rename can draw one step stale until the next save.

**Does every surface update?** Every in-app change, including partner merge, CSV import, bulk edit, restore, Delete all and recovery choices, goes through `set()` → `save()` → `QuickAdd.saved`. App lock and Hide-amounts changes made while open are pushed in `onStop`. Exceptions: side state that is not in `wallet.json` (bank-notification flag, budget-warning marks, partner key/folder, reminder "sent" set) is not reset by Delete all or restore (ARC-003; round 3 ARC-11 still open). Widgets still show file data without the app's day processing (round 3 ARC-05, still open).

## 3. QuickAdd intent contract

| Intent | Target deleted | Archived / hidden / off | Draft + open | App lock on |
|---|---|---|---|---|
| `goal:<id>` | silently ignored (Home opens) | finished goal still opens | GoalSheet opens on top of the + sheet | waits for unlock |
| `edit:<id>` | silently ignored | hidden entry opens (Recent widget never offers hidden ones) | ignored, draft kept | waits |
| `account:<id>` | silently ignored | archived account sheet would open (cash widget only offers non-archived) | opens on top | waits |
| `cat:<id>` | silently ignored, + not even opened | category switched off on + would still be preselected (widget is redrawn on that save, so only a stale tap) | ignored | waits |
| `log:<cents>:<code>` | code not validated (comes from the widget's own cache) | – | ignored | waits |
| notification `payPlanned`, `billsTx` OK | ignored | – | – | Mark paid waits (unless "pay without unlocking"); **"Looks right" does not wait** (ARC-012) |

Silent no-ops on a deleted target are acceptable UX-wise (the widget redraws on the save that deleted it). The contract is unauthenticated because MainActivity is exported (ARC-012, flagged to A07).

## 4. Findings

| ID | Sev | Type | Conf | Title |
|---|---|---|---|---|
| ARC-001 | MEDIUM | DEFECT | HIGH | Budget warning re-posted on every save from the month start day to the calendar month end (prune by calendar month vs keys by budget month) — core-tested |
| ARC-002 | MEDIUM | DEFECT | HIGH | Edit many › Account leaves an income's savings part (and a lend's owed account) behind — core-tested |
| ARC-003 | MEDIUM | DEFECT | HIGH | Bank-notification switch stored twice; after Delete all/restore the listener keeps reading while Settings says Off |
| ARC-004 | MEDIUM | RISK | HIGH | Morning auto backup writes a silently incomplete copy of a partly unreadable wallet and rotates good ones out, even during recovery |
| ARC-010 | MEDIUM | DESIGN_ISSUE | HIGH | WalletViewModel / Ui god objects; background surfaces depend on ui.* and display globals |
| ARC-011 | MEDIUM | DESIGN_ISSUE | HIGH | Money rules in EntrySheet.save, not in core; other paths diverge |
| ARC-005 | LOW | DEFECT | HIGH | Week ring widget, calendar Week and Budget: three definitions of "spent" — core-tested |
| ARC-006 | LOW | DEFECT | HIGH | Coming-up widget dates ignore the date-style setting after a cold start |
| ARC-007 | LOW | DEFECT | HIGH | "Count recurring in your limit?" dialog leaks amounts with Hide amounts on; uses calendar month |
| ARC-008 | LOW | DESIGN_ISSUE | HIGH | Show amounts in / rounding / theme / money colours stop at the app (D-10, D-03) |
| ARC-009 | LOW | DEFECT | HIGH | Review month card mixes budget-month totals with calendar-month biggest buy/goal moves |
| ARC-012 | LOW | RISK | MEDIUM | Exported MainActivity trusts data-changing extras; "Looks right" ignores App lock |
| ARC-013 | LOW | DESIGN_ISSUE | HIGH | Orphaned settings (incl. replaced `recurringInBudget`) and dead code still shipped (round 3 CODE-07 open) |

Full schema entries in `A01_STRUCTURE.json`. Details of the four MEDIUM defects/risks:

### ARC-001 Budget warnings repeat with a payday month start
`core/BudgetAlerts.kt:38-39` prunes marks to keys starting with `YearMonth.from(today)`, while `key()` uses `l.period.monthOf(today)` (line 44). With month start 25, 27 Dec belongs to budget month 2027-01, so each save drops the mark it just stored. `BudgetWarnings.check` runs after every save. Probe replaying check() three times at 85 %: calendar month `[1, 0, 0]`, month start 25 `[1, 1, 1]`. Fix: prune by the budget month.

### ARC-002 Bulk account change vs linked entries
Probe: salary 2.000 € on A with 500 € set aside in A, moved to B. One-by-one edit → part follows to B (free A 3.000 / B 2.500). Bulk → part stays on A (free A 2.500 / B 3.000). Same gap for LEND (owed.accountId). Root cause ARC-011.

### ARC-003 Two switches for bank notifications
Toggle writes `settings.bankNotifs` (in backups) and prefs `banknotifs/on`; listener checks only the prefs, Home only the setting; `deleteAll()`/`importText()` reset only the setting. After Delete all, payments keep being parsed into `bank-notifs.json` while the app shows the feature Off.

### ARC-004 Lossy background reads
`WalletJson.read()` hides `skipped`; probe: one entry with a broken date → `readReport.skipped=1`, `read()` returns 0 of 1 entries. `AutoBackupFolder.fromFile` uses `read()` and has no recovery guard (the VM path has one), writes weekly and keeps 5 files.

## 5. Code-quality hotspots

- **EntrySheet.kt (1.5k lines):** one composable file holding Form state (60+ fields), draft persistence, FX conversion, refund picker, favourites, split, cash-bill asking and the save rules (ARC-011). `refundLeft` duplicates `Ledger.refundedFor`. 38 direct `Money.format` calls (input UI, acceptable for showing typed amounts).
- **SettingsScreen.kt (1.2k lines):** seven pages with their own `set {}` helpers; mostly declarative toggles — acceptable. Side effects mixed into toggles (bank-notification prefs, folder permissions) are where ARC-003 came from.
- **Hide-amounts implementation:** three mechanisms (Fmt, regex `maskAmounts`, raw `Money.format`). Confirm dialogs are not masked; only one leak found (ARC-007), but every new dialog can add another.
- **Error handling:** SAF (AutoBackupFolder, PartnerFolder, export, CSV) catches everything and reports a boolean — fine for the user, but PartnerKeys.get turns any Keystore exception into `null`, which the Nearby flow reports as "key" (wrong key) instead of a storage problem. DocVault key: `setInvalidatedByBiometricEnrollment(false)`, auth window per use — sensible. Nearby: payload size capped at 20 MB, connections only from the paired endpoint name once known. No unhandled crash paths found in these seams.
- **Dead code / orphaned settings:** ARC-013.

## 6. C6 — Settings × surfaces

Matrix: `evidence/A01/settings-surfaces.md` (rung 5, two rows core-tested). Summary:
- Hide amounts: honoured on all widgets, tile, reminders, BillsNote and budget warnings; one in-app leak (ARC-007). Exports show real amounts by design.
- App lock: widgets show "Unlock to see" (calculator and Quick log work, D-18); notifications use public versions without amounts; "Looks right" acts while locked (ARC-012).
- Show amounts in, rounding, theme/black, money colours: app only (ARC-008, owner question).
- Date style: widget Coming-up list wrong after cold start (ARC-006).
- Month start: correct in Home/Budget/main widgets; wrong in budget warnings (ARC-001), Review (ARC-009), the raise-limit dialog (ARC-007); calendar views and exports use calendar months (owner question).
- Count recurring in limit: consistent through `monthStats.countedCents` (Home, widgets, tile, warnings, Review).
- Orphaned settings: six (ARC-013).

## 7. Round 3 follow-up in my area (not re-filed)

ARC-05 (widgets/tile/warnings use unprocessed file data) still open. ARC-09 (no application layer, ui.* in background) still open and grown → ARC-010. ARC-11 (side state outside wallet.json) still open and grown → ARC-003. CODE-07 (dead code/settings) still open → ARC-013. CODE-08 (wallet.json read in many places) still open; consequence → ARC-004.

## 8. Limits

App never built or run (SDK blocked). Every app-side claim is rung 5 from source; the core parts of ARC-001, -002, -004, -005 are rung 3. Widgets, Nearby, Keystore, SAF and the notification listener were not exercised.
