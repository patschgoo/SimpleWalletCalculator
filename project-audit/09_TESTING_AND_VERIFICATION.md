# 09 Testing and verification

Baseline `9f591de`. All runs were made in copies under `/tmp/`. Nothing outside `project-audit/` was changed.

## 1. What could and could not be run

- **Core (pure Kotlin):** compiled and tested on the JVM. Recipe in `/home/claude/audit3/AGENT_COMMON.md`: copy the repo, strip the Android plugins from `build.gradle.kts`, run `gradle -I /tmp/coretest/init.gradle -PcoreOnly=true :core:test`.
- **App (`app/`):** **BLOCKED.** The Android SDK can't be downloaded here (dl.google.com blocked). No APK was built, installed or run, and no screen was seen. UI statements are "from source". UX-014 text widths were measured with Inter in Chromium. UX-007 contrast was computed from the `Theme.kt` tokens.
- **Network, signing:** not exercised. The signing folder was not opened.

## 2. Test runs in this audit

| Who | Run | Result | Sources |
|---|---|---|---|
| Baseline | 219 core tests | 219 pass | repo |
| A01 | + 9 integration scenarios | 228 / 0 failures (each passing test asserts today's defect) | `agents/A01_ARCHITECTURE.md` Appendix A |
| A02 | + 5 scratch tests | 224 / 0 failures | `agents/A02_CODE.md` appendix |
| A03 | + 24 scenario tests | 243: 222 pass, 21 fail on purpose (each failure = a reproduced defect) | `agents/A03_LOGIC_appendix_tests.md` |
| A05 | 4 product scratch tests | 4 pass | `agents/A05_PRODUCT_scratch_test.kt.txt` |
| A06 | + 9 (bench, save race replica, checks) | 228 / 0 failures; save race loses the queued write on coroutines 1.6.4 | `agents/A06_PERFORMANCE_tests/` |
| A10 | + 13 (red team, save race on 1.7.3 and 1.9.0) | 232 / 0 failures | `agents/A10_RED_TEAM_tests/` (README has the re-run steps) |
| **SYN** | + 6 re-checks | **225 / 0 failures** (each passing test reproduces the finding) | `synthesis_tests/SYNCheckTest.kt` |
| A11 (add-on) | + 4 (old-version migration, 3-year simulation, backup round trip, money format/parse) | 223 / 0 failures (report-style, no asserts) | `agents/A11_ADDON_CHECKS_tests/` |
| A12 (inventory 1) | + 2 scratch tests | 2 / 2 pass | `agents/A12_INVENTORY_HOME_BUDGET.md` appendix B |
| A13 (inventory 2) | + 4 scratch tests | 223 / 0 failures | `agents/A13_INVENTORY_ENTRY_MONEY_scratch_test.kt.txt` |
| A14 (inventory 3) | + 1 scratch test, contrast script | 220 / 0 failures | `agents/A14_INVENTORY_SETTINGS_REST_test.kt.txt` |
| **SYN update pass** | + 5 re-checks | **224 / 0 failures** (each passing test reproduces the finding) | `synthesis_tests/SYN2CheckTest.kt` |

### SYN re-checks (output lines from the test XML)

| Test | Finding | Output |
|---|---|---|
| `perf1_requestCodesCollide` | PERF-1 | 89 of 99 neighbouring ids p1..p100 collide |
| `currencySwitch_goalsCannotBeFilledAndPaydayNotConverted` | LOGIC-004 | goal sources 2 → 0 after EUR→CHF, payCents stays 10000 |
| `lockedCashUnlockedOnLoad` | ARC-06 | locked after load = false, spendable 234 050 → 264 050 |
| `receivedDoesNotCloseOwed` | PROD-103 | open owed = [Lena], 4 000 cents still expected |
| `setAsideCapIgnoresCardDebt` | RED-01 | room 234 050 although Visa owes 50 000; after pay-off set aside shrinks to 184 050 without a note |
| `sameEurosInTwoGoals` | LOGIC-005 | goals shown 1 120 000 on an 820 000 account |

New detail from the synthesis run: with a *plain* Set aside (not a goal), the card pay-off doesn't make free negative. It silently shrinks the set-aside part instead (A10 saw free −500 with a goal). Both are the same root cause (RC-02).

### SYN update-pass re-checks (`SYN2CheckTest.kt`, run in `/tmp/syn2/r`)

| Test | Finding | Output |
|---|---|---|
| `inv2_01_cardPositiveOwedBecomesIncome` | INV2-01 | card owes 100 €, typed 100 → booked IN 200 € as income; card −100 → +100; total 1.900 → 2.100 € |
| `inv3_15_deleteTaxBackMakesIncome` | INV3-15 | after deleting "Tax back" its entry has category `income`; goal automation then returns `payday\|1\|20000` |
| `add06_parseOverflow` | ADD-06 | `Money.parse("100000000000000000")` = −8446744073709551616 |
| `inv2_08_sharesAboveTotal` | INV2-08 | 10 € paid, 18 € owed to you |
| `add07_hiddenOrder` | ADD-07 | `"hidden":["t:9","t:10","t:1"]` (insertion order, not sorted) |

App-only findings checked by the synthesis in source (no device): INV1-02 (App.kt:288-291, EntrySheet.kt:210-264, QuickAdd.kt:57-64), INV1-05 (Reminders.kt:157-165, 186; MainActivity payNow), INV3-01 (CategoriesScreen.kt:79-84), INV3-04 (WalletViewModel.kt:420-421, 452-459; SetupScreen.kt:101; SettingsScreen.kt:819-827).

### Extra checks the owner asked for (A11, A12–A14)

| Check | Result |
|---|---|
| German / English layout at 360 dp, font scale 1.0 and 1.3 (Inter widths in Chromium) | At 1.0: 2 cut German main buttons, 1 cut Home card row, 1 wrapping English pill, Settings summaries (ADD-01, ADD-02, UX-014). At 1.3: many more (ADD-03). No missing German text |
| Owner decisions vs findings (project memory) | 11 flags; verdicts in `02_FULL_AUDIT.md` (owner-decision section) and `10_UNRESOLVED_QUESTIONS.md` D6 |
| Data from 5 old versions (PR 9 … PR 57), each generated by its own core and loaded by today's core | Lossless and idempotent in every era, except the known ARC-02 case (corrected balance under the PR 57 model: 680 € overstated) |
| 3 years of daily use (1 096 simulated days, random real actions, invariants every day) | No drift, no wrong deltas; only LOGIC-017 (category sums) and ADD-07 (byte order) |
| Backup round trip, every scope | "Everything" identical; "This month" moves the trip start (ADD-04) and turns paid planned items into "recurring" (ADD-05 → LOGIC-014); round-2 goal-money loss is fixed |
| Numbers and money (format/parse, 4 currencies, all rounding modes) | Correct styles; overflow on 18-digit input (ADD-06); small amounts under 10/100 € rounding show without "≈" (observation) |
| Button-by-button inventory (from source) | A12: 22 screens and surfaces incl. widget, tile, shortcuts, notifications; A13: 27 screens/sheets + 19 dialogs and menus; A14: 14 screens + 31 dialogs, sheets and pickers. 528 element rows traced to their handler (A12 143, A13 210, A14 175); 38 new findings |

**Re-run:** copy the repo to `/tmp/X`, strip the plugins (recipe above), `cp project-audit/synthesis_tests/SYNCheckTest.kt core/src/test/kotlin/app/simplewallet/core/`, run `:core:test`, then `grep -h 'SYN|' core/build/test-results/test/TEST-*SYN*.xml`.

## 3. How to verify each P1 fix

| Finding | Before the fix | After the fix |
|---|---|---|
| PERF-1 | `perf1_requestCodesCollide` passes | Each action has its own action + data URI. A JVM test over the intent-building function shows no two commands with equal filter + code. On a device: two overdue planned payments in a row; each Mark paid books its own payment |
| PERF-2 | A06/A10 save race: v2 lost | Same replica with ATOMIC or app scope: v2 on disk (A06 already showed this) |
| SYN-01 | No `_before-update` copy | After an update, a copy with the old bytes exists and shows in Backup & about |
| RED-01 | SYN and A10 card tests pass | Flip the asserts: room = balance − card debt; after pay-off free ≥ 0 or a note is shown |
| LOGIC-005 | `sameEurosInTwoGoals` passes | Sum of goals shown ≤ account balance |
| PROD-103 | `receivedDoesNotCloseOwed` passes | Received from Lena with the switch on closes the owed item; with it off, nothing changes |
| PROD-104 | Reminder toast without an action | Reminder has "Back up now"; Help names the Android backup state; (if item 6 B is picked) a weekly file appears in the picked folder |

## 4. Tests to add permanently (LOGIC-022)

1. Every scratch test that reproduced a defect becomes a regression test when its fix lands (its assert flipped).
2. Keep `A03JsonRoundTripTest`: it is reflective, so a new field that is not written or read fails without anyone editing the test.
3. One random-operation invariant test: total = Σ balances; free(PART) = balance − savingsOf; goals of an account ≤ what is set aside there; `read(write(d)) == d`; migrate is idempotent. SYN-03's `Health.check` can serve as the oracle.
4. A reflective money-field test for the currency switch (RC-04).
5. A text test for Settings paths, old button names and duplicate German keys (RC-08).
6. In CI (the runner has the SDK): a Robolectric smoke test for load → migrate → save → reload and for intent routing (RC-09).
7. Keep A11's old-version wallets (`agents/A11_ADDON_CHECKS_tests/old-wallets/`) as migration fixtures: each must load, keep its total, and be idempotent.
8. Keep A11's 3-year simulation as a slow nightly test; it checks the ledger against an independent recompute every day.
9. A label-width check (A11 `fit/` scripts) over all DE and EN labels at font scale 1.0 and 1.3 (RC-13).
10. Backup scope tests: trip start, planned items and goal slices survive every scope (ADD-04, LOGIC-014, RC-12).
11. Every update-pass scratch test (A12, A13, A14, SYN2) becomes a regression test when its fix lands (asserts flipped).

## 5. Deliverable consistency check (Gate 9)

A script (`synthesis_tests/check_refs.py`) reads every synthesis-owned .md file (01–10) and checks:
- every finding id (`ARC-`, `CODE-`, `LOGIC-`, `UX-`, `PROD-`, `PERF-`, `RED-`, `SYN-`, `ADD-`, `INV1-`–`INV3-`) and cluster id (`RC-nn`) is in `FINDINGS.json`;
- every `mockups/…` path exists;
- every decision page item number is between 1 and 24.

Round-2 ids (LOG-, INT-, SEC-, …, also old "round 2 UX-6") only appear as history and are not checked. Update pass: the script now also checks the ADD-, INV1-, INV2- and INV3- ids, decision page items 1–24, and that `SYN2CheckTest.kt` exists. Last run: 650 id references checked, 0 problems. `FINDINGS.json` (146 findings, 13 clusters) validates with `python3 -m json.tool`. Render-check pictures for items 21–24 are listed in `FINDINGS.json` only once A04 has made them.

## 6. What stays unverified

- Everything on a device: TalkBack (RC-11), text fit on the real phone (RC-13), app-icon shortcut behaviour (INV1-06), toast under a dialog (INV2-11), widget and tile drawing (UX-015), the lock screen in landscape (UX-009), notification behaviour (PERF-1 on a real NotificationManager; the mechanism is documented Android behaviour), replay from Recents (CODE-05).
- Whether the owner's real data contains ARC-02 or ARC-06 states (see `10_UNRESOLVED_QUESTIONS.md`).
- The coroutines version that lifecycle pulls in (A10 tested 1.7.3 and 1.9.0 to bracket it).
