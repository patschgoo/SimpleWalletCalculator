# A12 Data Lifecycle (DATA): round 4 report

Agent A12, role Data Lifecycle Engineer. Baseline `16f780a`. Owns C2 (migration), C3 (backup round-trip), C4 (long-run simulation), plus a data-integrity review of partner sharing (`core/Partner.kt`).

Everything here ran on rung 3: the real `:core` code in my own copy `/tmp/audit-run/A12`, plus four old-version copies in `/tmp/audit-run/A12-old/<commit>` (core source from `git archive`). App-side behaviour (restore flow, delete toast, partner UI, unlock dialog) is rung 5, from source only. Full core suite in my copy: **343 tests, 0 failures** (the 335 baseline tests plus my 8 A12 tests, which log results and assert nothing). Test sources: `project-audit/tools/A12/current/` (current tree) and `tools/A12/oldgen/` (old trees). Evidence: `project-audit/evidence/A12/`.

## 1. Persisted formats (C2.1)

| What | Where | Version marker | Notes |
|---|---|---|---|
| Wallet | `filesDir/wallet.json`, `.bak` (previous write), `.tmp` | `version: 1`, written but never read. Migrations are keyed by settings flags: `moneyIn`, `moneyIn2`, `cats3`, `limitRec2`, `goalAmts2`, `plusRemembers2`, `look` | Atomic write (tmp + fsync + rename), `.bak` fallback, recovery screen when anything is skipped |
| Safety copies | `filesDir/safety/copy-<stamp>[_before-restore/-delete/-update-<ver>/-partly-read/-unreadable].json` | as wallet | Scope 0/1/2 (Everything / This month / Balances). Plain, never locked. No receipts |
| Backup files | Downloads / SAF / share sheet / auto folder `simplewallet-auto-*.json` | as wallet, plus `receipts` (base64) | Locked when the lock is on: `{"format":"simplewallet-locked","v":1,"made","lock":{iter,pwSalt,pwKey,rkSalt,rkKey},"data"}` |
| Backup lock | prefs `backuplock` (header JSON + file key wrapped by a Keystore key) | none | Never in wallet.json |
| Partner state | `wallet.json › share` (me, partner, names, cats, stamps, gone, budget, seen…) | none | Travels in backups |
| Partner key / folder | prefs `partner` (Keystore-wrapped) | none | Never in backups |
| Partner packets | Nearby payload or `SimpleWallet-share-<id>.swshare`: `SWS1` + nonce + AES-GCM(JSON `v:1`) | `v: 1` (newer → "newer app") | |
| Documents | `noBackupFilesDir/documents`, Keystore | none | Never in backups (D-16) |
| Receipts | `filesDir/receipts/r<ms>.jpg` | none | In backup files, not in safety copies, pruned after 1 day unreferenced |
| App lock, widget prefs (`calcwidget`, `widgetlook`), `app` prefs (`lastVersion`, auto-backup status) | SharedPreferences | none | Not in backups (D-11) |

## 2. What changed in saved data since 9f591de (C2.2)

From `git log 9f591de..HEAD` on `Json.kt`/`Model.kt`/`Partner.kt` (13 commits):
- **Tx**: `bills` {paid, change, mark} (PR #68/#69), `trade` (PR #73), `memo`, `tags`, `photo`, `group` (PR #89), `refundOf` (PR #90), `sid`, `ro` (PR #96). New `TxKind.TRADE` (PR #73).
- **Account**: `shareId` (PR #96), stock `cost`. **Recurring**: `stock`/`depot` (PR #73), `cEnd`/`notice`/`noticeUnit`/`renew` (PR #91).
- **WalletData**: `favs` (PR #95), `share` (PR #96).
- **Settings**: `cashBillsCard`, `guessMode`, `goalAmts2`+`goalAmtColor` (replaces boolean `goalAmts`), `inColor` BLUE→GREY, `catIconStyle`, `widgetClear`, `limitRec2`+`limitRecAsk`+`barRec`/`barSpent` (D-07), `monthStart`/`monthStartPay`, `black`, `bankNotifs`, `documents`, `abOn/abUri/abName`, `look`.

## 3. C2 results: old versions' own writers → current reader

I didn't hand-craft fixtures. For each old commit I compiled that commit's core and ran one generator (`A12GenBase` + a per-version extra) through the **old** `Ops/Goals/Cash/Stocks` APIs and the **old** `WalletJson.write`. The generator also recorded the old code's derived values (`A12Metrics`: total, spendable, balance, native, savedPart, goalIn, cash counts, stocks value, Home "shown" per account, held and progress per goal, owed left, and spent/income/saved/bills for three months). The rich data covers 7 accounts (PART, WHOLE, cash counted, depot with stock, card with pay day, USD account, archived), foreign spending, lent and partly paid back, money owed, planned paid and open, balance correction, set-aside, 4 goals (buy from Giro and cash, monthly, savings account, bought), 4 recurring (shares, paused, USD), hidden items and learned words. Per-version extras: bills including a GUESS (b43b73c), trades/dividend/refund/split/tags/borrowed/contract/favourites/monthStart 25 (30732c0).

| Fixture | Commit | Skipped | Derived values | load→save→load | Tx fields lost |
|---|---|---|---|---|---|
| Round-3 baseline | 9f591de | 0 | identical | identical data and text | 0 |
| Before cash bills (PR 68) | d5fe368 | 0 | identical | identical | 0 |
| Before trades (PR 73) | b43b73c | 0 | identical | identical | 0 |
| Before partner (PR 96) | 30732c0 | 0 | identical | identical | 0 |

Migrations seen: `inColor BLUE` → GREY; `goalAmts=true` → COLOR with colour 0 (each goal's own colour); `limitRec=false` without `limitRec2` → counting on, `limitRecAsk=true` (D-07, once only); look → CUSTOM or CALM by matching. Output: `evidence/A12/c2_old_fixtures.txt`.

**Older app reading a newer file** (`A12ReadNewTest` run in the old trees on a 16f780a file): 30732c0 reads everything (drops `share`/`sid` when it saves). 9f591de and b43b73c skip the 2 TRADE entries (`skipped=2`), so the app opens the recovery screen instead of losing them silently. **Unknown fields and values** (`c2_forward_compat.txt`): no crash; an unknown TxKind is skipped and goes to recovery; an unknown AccountKind silently becomes BANK/PART (future risk only, not filed); a packet with `v:2` gets the error "newer app"; an unknown item kind in a `v:1` packet is skipped silently.

Corrupt or half-written files: handled by the `.bak` plus recovery screen design (read in `WalletViewModel.load`, rung 5). Not re-tested beyond `skipped>0`.

## 4. C3 results: backup round-trip

`A12BackupTest` builds the rich wallet plus travel mode on, a receipt photo name, hidden planned item, card debt and **partner state** (shared Giro, shared category). Every mode is written, then read back, then compared field by field on derived values (`c3_backup_roundtrip.txt`):
- **Everything** (scope 0 / history on): no differences; idempotent.
- **This month** (scope 1 / history off + month kept) and **Balances** (scope 2): every balance, saved part, goal money per account and per goal, cash counts, stock values, card debt, owed left and the total are **identical**. Only history differs, plus DATA-010: with month start 25, "This month" loses the budget month's days before the 1st (555,66 → 440,26 spent).
- Deleting the cash goal after a partial restore gives the same cash counts and total as on the original (goal slices keep the right amount).
- Old 9f591de and 30732c0 backups through the import path (`processRecurring`+`processCards`): nothing booked twice, totals unchanged.
- **BackupLock**: right password, recovery key (lower case, spaces), wrong password → null, tampered data → null, truncated file and truncated data → null. Password change: old files open with the old password, new files with the new one, and the recovery key opens both. `made` isn't authenticated (cosmetic only). `iter` ≤ 0 throws → DATA-013.
- **What stays out:** documents, the partner key, the backup-lock key and the app lock are outside wallet.json (confirmed in source). The `documents` on/off flag and `share` state *are* in backups. Receipts are in backup files but **not** in safety copies (DATA-014). `abUri` (the auto-backup folder) travels with the file, so on another phone it points to a folder that phone can't write. Low: the remind toast covers it.
- **ShareState restored onto the same or another phone:** this is where the real damage is: DATA-001 (partial restore → partner deletes history), DATA-002 (full restore → id reuse overwrites a private entry), DATA-003 (another phone has no key → must re-pair → duplicates).

## 5. C4 results: long-run simulation

`A12SimTest`: seeds 1-5, 2024-03-01 to 2026-12-13 (1 018 days; the end date stays at or before the real date because several core functions use `LocalDate.now()`). Two phones run on the real core. Phone A has Giro, Tagesgeld, counted cash, depot, card (pay day 28), and a joint account shared with phone B. Month start is on payday (25). Recurring in limit is on, with salary, rent, card subscription and a bill on the joint account. Goals: buy goal with payday filling, monthly goal, savings-account goal and cash goal. Daily use per seed: about 800 spends, 230 cash spends with bills, about 80 refunds (`refundOf`), about 100 edits, about 65 deletes, moves, about 35 balance corrections, about 35 cash counts, goal put-in and take-out (also cash with pieces), buy/sell/dividend, lend/settle, bulk category and bulk account, wrap-ups, a 2-week USD trip, a bank CSV import (2025-09-10), a full backup and restore (2025-12-31), and 333 syncs with B's clock 90 s ahead and about 35 concurrent edits of the same entry. After every day: total = sum of accounts, no drift (total = openings + external flows + stock value), goal money counted once, goal money ≤ account, ids unique, nextId above all ids, bill counts ≥ 0, cash count = cash balance while tracked (also checked after every step), card paid on pay day, dates in range. Every third day the joint account must match on both phones. At the end, save→load is idempotent.

**Held for all seeds over the whole run:** total = sum; **no drift**; **goal money counted once**; ids unique; nextId; counts never negative; dates; card paid; restore midway identical; **partner joint account converged after every sync** (despite concurrent edits and clock skew of 90 s); slowest simulated day 40-105 ms at ~1 900 entries.

**Broke (first failure, replay with the seed):**
- `cashMatchesStep` in all 5 seeds, first at a `delete` of an old cash entry (seed 1 2024-06-09, seed 2 2024-06-12, seed 3 2024-05-24, seed 4 2024-04-16, seed 5 2024-07-25) → DATA-008 (deterministic repro R1).
- `goalWithinAccount` on the joint account after a sync (seed 3 2024-05-18, seed 4 2024-04-15) → DATA-011. The cash case (seed 2) is a result of DATA-008.
- CSV import: an unknown money-in line has `cat=null` and filled the payday goal in seed 2 → DATA-007.
- `idempotentA` on text only (seeds 4, 5): data equal, map key order in the JSON differs. Harmless, not filed.

Output: `evidence/A12/c4_simulation.txt`. Sim artifacts I removed while building it: my first version called `Ops.guessNew` after every change, which the app doesn't do; the card check now ignores credits from refunds.

## 6. Partner.kt merge semantics: data-integrity review

Model: each shared entry has a sid (`<phone>:<id>`) and a stamp (hash, ver = max(now, old ver+1, tombstone+1)). Tombstones (`gone`) are kept 400 days. Apply takes an item only when its ver > max(local stamp, tombstone). Non-full entries (lend, a move to a non-shared account, corrections) travel as read-only ADJ.

| Case | Result (A12PartnerTest, `partner_checks.txt`) |
|---|---|
| Concurrent edits, different clocks | Higher ver wins (a fast clock always wins). Converged in the sim |
| Equal ver after a clock correction | **Never converges** (DATA-005) |
| Delete here vs later edit there | Edit wins, entry comes back with a new id, converges (P8). Acceptable LWW |
| Move from a private account into the shared one, then delete | Arrives as read-only ADJ, deletion propagates (P10). OK |
| Entry moved out of the shared account | **Edit silently undone** (DATA-004) |
| Partner's money-in with an unknown category, or partner salary on the joint account | **Fills this phone's payday goals** (DATA-006) |
| Shared cash account | **Bills drift** (DATA-009) |
| Shared foreign-currency account | Native balances differ (DATA-012) |
| Goal money on the shared account | Partner can spend it unknowingly (DATA-011) |
| Unpair → re-pair, or a new phone | **Duplicate account, totals doubled** (DATA-003) |
| Restore a partial backup while paired | **Partner deletes history** (DATA-001) |
| Restore an older full backup | **Id reuse overwrites a private entry** (DATA-002) |
| Entries in non-shared accounts | Never sent; budget-only spending travels as `budget` rows (replaced wholesale when newer). OK |

## 7. Findings

| ID | Sev | Type | Conf | Title |
|---|---|---|---|---|
| DATA-001 | HIGH | DEFECT | HIGH | Partial backup/safety copy restore while paired → partner deletes shared history incl. its own entries |
| DATA-002 | HIGH | DEFECT | HIGH | Older full restore while paired → reused id → sync overwrites a private entry |
| DATA-003 | HIGH | DEFECT | HIGH | Unpair/re-pair or new phone → duplicate shared account, totals doubled |
| DATA-004 | MEDIUM | DEFECT | HIGH | Moving an entry out of a shared account is undone at next sync |
| DATA-005 | MEDIUM | DEFECT | HIGH | Equal stamps never converge (clock correction) |
| DATA-006 | MEDIUM | DEFECT | HIGH | Partner money-in with unknown category → income → payday goal filling |
| DATA-007 | MEDIUM | DEFECT | HIGH | CSV import money-in without category → income → payday goal filling |
| DATA-008 | MEDIUM | DEFECT | HIGH | Deleting a cash entry after its change was spent → silent count drift |
| DATA-010 | MEDIUM | DEFECT | HIGH | "This month" backup ignores payday month start |
| DATA-009 | LOW | DEFECT | HIGH | Shared cash account: bills drift on partner edits |
| DATA-011 | LOW | RISK | HIGH | Goal money in a shared account is spendable by the partner |
| DATA-012 | LOW | DEFECT | HIGH | Shared foreign-currency account copies differ by rate |
| DATA-013 | LOW | DEFECT | HIGH | Damaged lock header throws (likely crash) or freezes unlock |
| DATA-014 | LOW | RISK | MEDIUM | Receipts lost when a safety copy is restored after pruning |

Clusters: RC-A12-1 (sync identity across restore/unpair: 001-004), RC-A12-2 (null category = income: 006, 007), RC-A12-3 (lossy bill reversal: 008, 009). Every finding was checked against the decision log: D-14, D-17, D-20 and D-22 are implemented decisions, and the findings are bugs in how they were implemented, not reversals.

## 8. Not verified / limits

- No app runtime. The restore paths (`importText`, `restoreSafety`, recovery), the delete toast, `PartnerUi` pairing and the unlock-dialog crash are read from source (rung 5).
- I didn't drive Nearby or shared-folder transport, AES-GCM packet sealing on Android, or Keystore behaviour (A07).
- The sim doesn't cover a time-zone or DST change, a leap day (none in range except 2024-02-29, before the start), switching the main currency midway, or AskFirst confirmations.
- `-Da12.seed` isn't passed to the test JVM by Gradle; the seeds are 1-5 by default (edit the list to replay others).
