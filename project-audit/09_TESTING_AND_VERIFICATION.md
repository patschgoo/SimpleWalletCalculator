# 09 Testing and verification — round 4

## What ran (rungs, C9)

| Area | Rung | How | Evidence |
|---|---|---|---|
| Core money logic, Partner merge, BackupLock, BankCsv/BankNotif parsers, Export, Review, Stocks, Cash | 3 | ~100 agent probe tests against the real core, each agent in its own copy | `evidence/A01, A03, A05, A07, A10, A12` |
| SYN re-run | 3 | `/tmp/audit-run/SYN`: 335 product tests + A01, A03, A05, A07, A10 probes = 399 tests. Product tests all green. 25 A03 probes fail, and each failure is a finding | `evidence/SYN/rerun_summary.txt` |
| C2 migration | 3 | Old core from 4 commits writing real files, read by the current core | `evidence/A12/c2_*.txt` |
| C3 backup round trip | 3 | Every scope plus locked backups | `evidence/A12/c3_*.txt` |
| C4 long-run simulation | 3 | 5 seeds × 1,018 days, two phones, 333 syncs | `evidence/A12/c4_simulation.txt` |
| C1 text fit | 4 | Inter in headless Chromium, 536 measurements | `evidence/A04/text-fit-results.md` |
| App screens, widgets, Nearby, Keystore, SAF, notification listener, updater | 5 | Source only | agent reports |
| Whole app | — | **Not run.** No SDK here, and the owner has not installed a CI build since PR #63 | — |

A12's tests were not re-run by SYN, because they write into `evidence/A12`. A10 re-ran them and its output matches (`evidence/A10/rerun_A12_stdout.txt`).

## Results that held

- Totals equal the sum of the parts, with no drift and goal money counted once, over three simulated years on two phones.
- Migrations are lossless and idempotent.
- Locked backups behave correctly with the right and wrong password, the recovery key, and tampered or truncated files.
- The partner joint account converged after every sync, even with clock skew.
- Packets resist tampering and replay.

## Verification plan for the fixes

1. **Make the probes permanent (SYN-102).** For each fix, move its probe into `core/src/test` with a finding-id comment:
   - `AuditA03*` already assert the right result.
   - `A12PartnerTest` P1–P6, `A07PartnerSecTest`, `A01ProbeTest` and `A05ProductTest` print numbers today; turn those prints into asserts.
2. **Re-run the A12 simulation after RC-01 and RC-04.** `cashMatchesStep` and `goalWithinAccount` must hold in all 5 seeds. Add a seed with a mid-run unpair/re-pair and a partial restore while paired.
3. **New tests per cluster:**
   - RC-02: a source-scan test that fails on `YearMonth.from(` outside BudgetPeriod.
   - RC-03: income only with an explicit category, including a migration test from a null-category file.
   - RC-06: week view = week widget = Budget for the same range.
   - RC-09: glossary test (UX-019) and the Inter fit check for German strings.
4. **Two-phone partner run.** This is the only way to check Nearby, the shared folder and pairing. Script: pair → share Gemeinsam → 10 entries each → unshare → re-pair → restore a "This month" backup → compare totals on both phones.
5. **One phone test round (item 30).** Install the CI build on the owner's 360 dp phone, then check Home, +, cash bills, Edit many, bank import, backup and restore, the widgets, and German at font 1.0 and 1.3. About 20 minutes.

## Test gaps that remain

- There are no app or Compose tests. The UI money maths (split, refund cap, borrow wiring, bulk selection) stays untested until RC-05 moves it into core.
- Bank CSV formats need real export files (LOGIC-117).
- Real receipt JPEG sizes are unknown (they set the SEC-002 threshold).
- Time-zone, DST and leap-day cases are not in the simulation.
