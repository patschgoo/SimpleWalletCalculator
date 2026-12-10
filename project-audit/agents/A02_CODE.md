# A02 — Senior Code Engineer (CODE) · audit round 3

Agent A02 · prefix CODE · baseline `9f591de` (app/core tree of branch `claude/project-thread-wwnwp5`) · JSON: `agents/A02_CODE.json` (14 findings, validated).

## Scope and method

Scope: how well app/ and core/ are written. That covers duplicated logic, fragile code, dead code (including what PR 59/60 left behind), unused dependencies, conventions, Compose patterns, swallowed exceptions, text drift after the Settings rewrite, and the new UI from PR 59/60: SetAside, GoalsUi, ComingUpScreen, AskFirstUi, RecoveryScreen, QuickAdd, Widget, QuickTile, the App.kt side rail and the HomeScreen panes.

What I did:
- Read every new and changed UI file above in full. Also read: WalletViewModel (load, save, refreshDay, toasts), MainActivity, Reminders and StockPrices (the wallet readers), App.kt, the Settings entry page, the EntrySheet set-up and save, Help.kt and Tr.kt, plus the core files they depend on: Goals, Ledger (saving part), Upcoming, Calendar, Ops.switchMainCurrency/pause/resume, LookStyle and Json (Settings fields).
- Ran scripted scans, all static: Settings fields that nothing reads, unused functions in core and app, unreferenced German keys, duplicate keys, Help/Tour strings against the German map, Settings icon keys against row titles, empty catch blocks, `wallet.json` readers, and function sizes.
- Exercised the suspected bugs in core JVM scratch tests in `/tmp/A02-run`. The full suite ran with them: **224 tests, 0 failures**, which is 219 existing tests plus my 5 scratch tests (A02ScratchTest has 2, A02PauseTest, A02StaleGoalTest and A02SwitchCurrencyTest have 1 each). The sources are in the appendix.
- App runtime is **BLOCKED**: the Android SDK can't be downloaded here. Every UI observation is **from source**.

## Findings (severity order)

| ID | Sev | Type / conf | One line |
|---|---|---|---|
| CODE-01 | MEDIUM | DEFECT / MED | Saving a goal edit writes back a stale Goal object. Payday filling then runs twice (reproduced: 15,000 is set aside twice, held goes to 30,000), and the kept and done state goes back to the old values |
| CODE-02 | MEDIUM | DEFECT / HIGH | `switchMainCurrency` misses `Goal.payCents`, the target and kept amount of an Every-month goal kept in an account, and recurring shares (reproduced: payCents stays 15000 when switching EUR→JPY) |
| CODE-03 | MEDIUM | DEFECT / HIGH | The recurring-date walking loop is copied 5 times. For a paused payment, Budget's list leaves it out, but the limit counts it and Coming up and Calendar show it (reproduced) |
| CODE-04 | MEDIUM | DEFECT / HIGH | Help, toasts and hints name Settings rows that no longer exist (Privacy, Currency, Backup, Adding entries, Live data). They also name buttons that were renamed or removed: "Keep set aside" / „Zurückgelegt lassen“ is now Keep / Behalten, and "Both" no longer exists for bank accounts. Affects EN and DE |
| CODE-05 | MEDIUM | RISK / MED | Widget, shortcut and tile actions, and Mark paid, are replayed when the app is reopened from Recents after process death. There is no LAUNCHED_FROM_HISTORY or restore check |
| CODE-06 | MEDIUM | RISK / HIGH | Daily automation fails silently: one exception in processRecurring/processCards skips **all** bookings, Goals.automatic and safety copies are inside catch-all blocks, and there are 13 empty catch blocks |
| CODE-07 | LOW | DESIGN / HIGH | Dead code and dead stored data: 6 Settings fields still in wallet.json, the Entry.Goal mode, protect/protectReached, TxRow and others, 5 stale icon keys, 176 unreferenced German entries |
| CODE-08 | LOW | DESIGN / HIGH | 7 places read wallet.json with 3 different fallback rules. The new widget and tile readers set `Money.currency` and `Tr.lang` from background threads |
| CODE-09 | LOW | DESIGN / HIGH | The Free / Set aside split is computed three times: SetAside.kt, GoalsUi.kt and Ledger |
| CODE-10 | LOW | DEFECT / HIGH | There is only one toast slot. The month-end goal message and the "opened the older copy" note get overwritten in the same call |
| CODE-11 | LOW | RISK / MED | Compose: list blocks without keys sit before keyed rows on Home, dialogs write state during composition, and goal state is remembered as objects instead of ids |
| CODE-12 | LOW | DESIGN / HIGH | The German key "On +" is duplicated (last one wins). GermanTextTest can't catch duplicates. "Home" is **not** a conflict |
| CODE-13 | LOW | DESIGN / HIGH | `lifecycle-viewmodel-compose` and `lifecycle-runtime-compose` are declared but never used |
| CODE-14 | LOW | DESIGN / HIGH | EntryContent is one 696-line, 52 KB composable that also holds the money decisions of save() |

Details, evidence, fixes and verification steps are in the JSON. Notes:

- **CODE-01: how it is triggered.** GoalsSection keeps `edit = g`. The sheet stays open while the app is in the background. When the app comes back, onResume runs refreshDay, which books the salary and runs Goals.automatic; that sets aside the payday amount and moves `paySince` forward. Save then calls `Goals.update(snapshot.copy(...))`, which restores the old `paySince`, and the next automatic run fills the goal again. Without the app lock this needs nothing unusual. With the app lock on, the lock screen removes the sheet's composition and the bug can't happen. Confidence is MEDIUM only because the UI trigger can't be run here. The core mechanism is reproduced.
- **CODE-02.** The real root cause is that `switchMainCurrency` keeps its own hand-written list of Cents fields. My recommendation is a guard test that sets every Cents field to a non-zero value and checks each one after a switch.
- **CODE-03** is round 2's CQ-12 (still open) showing up as a visible inconsistency. PR 59 added one more copy in `Upcoming.kt`.
- **CODE-04: exact stale texts.** Help.kt lines 101/104/105/108/109/110, MainActivity:30, MoneyScreen:472/479/519, Sheets:347/483, WalletViewModel:441-442, RecoveryScreen:108, RecurringScreen:395-396, and their German values in Tr.kt.

## Round-2 code-quality findings: status today (checked against 9f591de)

| Old ID | Status | Evidence |
|---|---|---|
| CQ-1 long composables | Still open for EntrySheet (CODE-14). Fixed for Settings: the PR 59 split leaves no Settings function over ~190 lines | function scan |
| CQ-2 duplicate German keys | Still open, now only "On +" (CODE-12) | dup scan |
| CQ-5 stringly typed protocols | Still open (not re-examined in depth). Example: goal messages are still `"kind|id|cents"`, split in `WalletViewModel.protectGoals` (WalletViewModel.kt:519-530) | source |
| CQ-6 English system titles | Still open (sysTitle/lentName still parse stored English), not re-examined in depth | EntrySheet.kt:237, 867, 1032 |
| CQ-8 dead code | Still open and grew with PR 59/60 (CODE-07) | scans |
| CQ-9 hide-amounts mechanisms | Still open, not re-examined in depth: 71 raw `Money.format(` calls in ui/, and maskAmounts is still used for toasts | grep |
| CQ-11 wallet.json readers | Still open and worse: Widget.readWallet is a new copy (CODE-08) | grep |
| CQ-12 recurring loop copies | Still open, now with a visible inconsistency (CODE-03) | A02PauseTest |
| CQ-13 naming | Still open (not re-examined) | — |

## Hypotheses checked and rejected

- **`remindedToday` is reset by its initializer after `init` (WalletViewModel.kt:432).** Rejected. The Kotlin compiler drops the `= null` store, so the value set during `init` survives. Scratch test `laterInitializerResetsWhatInitSet`: `remindedToday after constructor = today`, 1 toast. The declaration order is still fragile, but there is no bug.
- **"Home" has two German translations in Tr.kt.** Not a defect. "Wohnen" is in `CATEGORY_NAMES_DE`, which is used only to translate category names, and "Start" is in `DE`. No code calls tr() on a category name.
- **Help FAQ or Tour strings without German.** None. All 17 FAQ pairs and 3 tour cards have German entries (faq_check.py). The problem is that the German text is out of date too (CODE-04).
- **The ask-first cards, recovery screen and side rail look like compile risks.** The code reads consistently and I found no wrong behaviour beyond CODE-11. RecoveryScreen correctly never saves while recovery is up (`set()` checks `recovery`).

## Flags for other specialists

- **A03 (logic):** CODE-01, CODE-02 and CODE-03 are money-logic defects, reproduced in core. Please own the end-to-end impact, for example Budget totals for paused payments and goal amounts after a currency switch.
- **A06 (perf/security/reliability):**
  - CODE-05: intent replay. Also, any app can send `quickAdd=warnOff` to the exported MainActivity, the same pattern as round 2's SEC-2.
  - CODE-06: silent failures.
  - Saves run in `viewModelScope`. If the activity finishes (Back from Home, or a CLEAR_TASK shortcut launch) before the queued IO coroutine starts, the newest change may not be written. The window is tiny and this is from coroutine semantics only; it is not a finding.
  - Per-recomposition work: `ledger.upcoming`, `sortedTxs`, `Ops.missingRates`, `AskFirst.toAsk` (twice), `Goals.heldBy` per goal row, and `vm.safetyCopies()` (disk) in composition.
- **A04 (UX):** CODE-04 (wrong navigation texts in both languages). Toasts sit 88 dp above the bottom even on wide layouts, where there is no bottom bar (App.kt ToastBar).
- **A01 (architecture):** CODE-08 (wallet readers, global singletons; round 2 ARCH-3) and CODE-09 (money maths in the UI).

## Limitations

- No Android build or run was possible. Compose behaviour (CODE-11) and intent replay (CODE-05) are reasoned from source and framework semantics.
- The unused-code scans are regex based. Reflection and XML references were checked by hand only for the manifest and the shortcut/widget XML.
- The 176 "unreferenced" German entries may include a few that are built from parts at runtime. I spot-checked them: the large majority are clearly old wording.
- I did not re-audit CQ-5/6/9/13 in depth.

## Appendix A — scratch test (core), `core/src/test/kotlin/app/simplewallet/core/A02ScratchTest.kt`

How to run: copy the repo to /tmp/X, strip the Android plugins, put this file into core tests, then run `gradle -I /tmp/coretest/init.gradle -PcoreOnly=true :core:test` and read the `A02 ` lines in the XML results.

```kotlin
package app.simplewallet.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * A02 scratch test (audit round 3). Mirrors WalletViewModel's layout: init { refreshDay() } runs remindBackup(),
 * which sets remindedToday, but remindedToday is declared (with "= null") further down the class.
 */
class A02ScratchTest {
    class Vm {
        var toasts = 0
        init { refreshDay() }
        fun refreshDay() { remindBackup() }
        private var remindedToday: String? = null
        private fun remindBackup() { if (remindedToday == "today") return; remindedToday = "today"; toasts++ }
        fun peek() = remindedToday
    }

    @Test fun laterInitializerResetsWhatInitSet() {
        val vm = Vm()
        // If Kotlin keeps the "= null" store, the guard set during init is wiped.
        println("A02 remindedToday after constructor = " + vm.peek())
        vm.refreshDay() // MainActivity.onResume right after onCreate
        println("A02 toasts after init + onResume = " + vm.toasts)
        assertNull(vm.peek().takeIf { false })
    }

    @Test fun deadSettingsStillRoundTrip() {
        val d0 = WalletData.fresh(java.time.LocalDate.of(2026, 12, 10))
        val txt = WalletJson.write(d0)
        for (k in listOf("homeGoals", "plusFollowsPage", "recurringInBudget", "fxLent", "fxMove", "plusMoreOpen")) {
            println("A02 key $k in wallet.json: " + txt.contains("\"$k\""))
        }
        assertEquals(true, txt.contains("\"homeGoals\""))
    }
}

/** A02: the copied "walk recurring occurrences" loops disagree about a paused payment. */
class A02PauseTest {
    @Test fun pausedRecurringSeenDifferently() {
        val dec10 = java.time.LocalDate.of(2026, 12, 10)
        var d = WalletData.fresh(dec10).let { it.copy(settings = it.settings.copy(setupDone = true, monthlyLimitCents = 100_000, limitCountsRecurring = true)) }
        val r = Recurring("r1", "Rent", 50_000, 1, RepeatUnit.MONTH, java.time.LocalDate.of(2026, 12, 20), "k1", 0xFF000000)
        d = d.copy(recurring = listOf(r))
        d = Ops.pauseRecurring(d, "r1", 1, dec10)
        val rr = d.recurring.single()
        println("A02 after pause: nextDate=${rr.nextDate} pausedNext=${rr.pausedNext}")
        val jan5 = java.time.LocalDate.of(2027, 1, 5)
        val l = Ledger(d, jan5)
        val jan = java.time.YearMonth.of(2027, 1)
        println("A02 Budget recurringOut(Jan) = " + l.recurringOut(jan).map { it.name + "@" + it.date })
        println("A02 Coming up upcoming() = " + l.upcoming(jan5.plusMonths(2)).filter { it.id == "r1" }.map { it.date })
        println("A02 Calendar items(Jan) = " + MoneyCalendar(l).items(jan.atDay(1), jan.atEndOfMonth()).filter { it.id == "r1" }.map { it.date })
        println("A02 stillDueThisMonth = " + l.stillDueThisMonth())
    }
}

/** A02: GoalsUi keeps the Goal object from when the edit sheet opened; Save writes it back over newer fields. */
class A02StaleGoalTest {
    private val day = java.time.LocalDate.of(2026, 12, 8)
    @Test fun staleEditSnapshotRefillsPayday() {
        var d = Ops.finishSetup(WalletData.fresh(day),
            listOf(Ops.SetupAccount("Giro", AccountKind.BANK, SavingsMode.PART, 300_000), Ops.SetupAccount("Tagesgeld", AccountKind.BANK, SavingsMode.WHOLE, 500_000)),
            LimitMode.SPEND, 100_000)
        val giro = d.accounts[0].id
        d = Goals.add(d, "Phone", 90_000, null, null, 0)
        val id = d.goals[0].id
        d = Goals.setPayday(d, id, 15_000, null, giro)
        // GoalsSection: edit = g (the sheet opens with this object)
        val snapshot = d.goals.first { it.id == id }
        // Meanwhile (e.g. onResume -> refreshDay books the salary -> Goals.automatic) payday filling runs once.
        d = Ops.addTx(d, Tx(0, TxKind.IN, 237_300, "Arbeit", giro, day, categoryId = MoneyIn.SALARY)).first
        d = Goals.automatic(d, day).first
        println("A02 held after payday = " + Goals.held(Ledger(d, day), d.goals[0]) + " paySince " + snapshot.paySince + " -> " + d.goals[0].paySince)
        // GoalDialog Save (GoalsUi.kt:311): Goals.update(it, g.copy(color = ...)) then extras(): setPayday with the same values
        val saved = Goals.setPayday(Goals.update(d, snapshot.copy(color = 0xFF60A5FA), day), id, 15_000, null, giro)
        // vm.update -> protectGoals -> Goals.automatic
        val (after, msgs) = Goals.automatic(saved, day)
        println("A02 held after editing only the colour = " + Goals.held(Ledger(after, day), after.goals[0]) + " msgs=" + msgs)
    }
}

/** A02: Ops.switchMainCurrency converts money fields from a hand-kept list; newer goal fields are missing. */
class A02SwitchCurrencyTest {
    private val day = java.time.LocalDate.of(2026, 12, 8)
    @Test fun goalFieldsAfterSwitch() {
        var d = Ops.finishSetup(WalletData.fresh(day),
            listOf(Ops.SetupAccount("Giro", AccountKind.BANK, SavingsMode.PART, 300_000), Ops.SetupAccount("Tagesgeld", AccountKind.BANK, SavingsMode.WHOLE, 500_000)),
            LimitMode.SPEND, 100_000)
        val giro = d.accounts[0].id
        d = Goals.add(d, "Buy", 90_000, null, null, 0)
        d = Goals.add(d, "Monthly in Giro", 20_000, null, giro, 0, monthly = true)
        d = Goals.setPayday(d, d.goals[0].id, 15_000, null, giro)
        d = d.copy(settings = d.settings.copy(rates = d.settings.rates + ("JPY" to 160.0)))
        val s = Ops.switchMainCurrency(d, "JPY")
        println("A02 main=" + s.settings.currency + " limit " + d.settings.monthlyLimitCents + " -> " + s.settings.monthlyLimitCents)
        s.goals.zip(d.goals).forEach { (n, o) -> println("A02 goal ${o.name}: target ${o.targetCents} -> ${n.targetCents}, payCents ${o.payCents} -> ${n.payCents}") }
    }
}
```

Output (from `core/build/test-results/test/*.xml`):
```
A02 remindedToday after constructor = today
A02 toasts after init + onResume = 1
A02 key homeGoals|plusFollowsPage|recurringInBudget|fxLent|fxMove|plusMoreOpen in wallet.json: true (each)
A02 after pause: nextDate=2027-01-20 pausedNext=2026-12-20
A02 Budget recurringOut(Jan) = []
A02 Coming up upcoming() = [2027-01-20, 2027-02-20]
A02 Calendar items(Jan) = [2027-01-20]
A02 stillDueThisMonth = 50000
A02 held after payday = 15000 paySince 4 -> 5
A02 held after editing only the colour = 30000 msgs=[payday|1|15000]
A02 main=JPY limit 100000 -> 16000000
A02 goal Buy: target 90000 -> 14400000, payCents 15000 -> 15000
A02 goal Monthly in Giro: target 20000 -> 20000, payCents 0 -> 0
Suite: 224 tests, 0 failures, 0 errors
```

## Appendix B — scan scripts (run with python3 against `app/src/main/java/app/simplewallet`)

`dead_keys.py` (German keys referenced by no source literal):
```python
import re,sys,os
root=sys.argv[1]
tr=open(root+'/ui/Tr.kt').read()
start=tr.index('private val DE')
body=tr[start:]
lit=r'"((?:[^"\\]|\\.)*)"'
keys=[m.group(1) for m in re.finditer(lit+r'\s+to\s+"',body)]
src=''
for dp,dn,fn in os.walk(root):
    for f in fn:
        if f.endswith('.kt') and f!='Tr.kt': src+=open(os.path.join(dp,f)).read()
# also core sources (strings like Goals.MONTHLY_NAME)
croot=root.replace('app/src/main/java/app/simplewallet','core/src/main/kotlin')
for dp,dn,fn in os.walk(croot):
    for f in fn:
        if f.endswith('.kt'): src+=open(os.path.join(dp,f)).read()
dead=[k for k in set(keys) if '"'+k+'"' not in src]
print('DE keys',len(set(keys)),'unreferenced',len(dead))
for k in sorted(dead)[:400]: print(' ',k[:100])
```
`faq_check.py` (FAQ/Tour strings present in the German map):
```python
import re,sys
root=sys.argv[1]
tr=open(root+'/ui/Tr.kt').read()
lit=r'"((?:[^"\\]|\\.)*)"'
keys=set(m.group(1) for m in re.finditer(r'^\s*'+lit+r' to "',tr,re.M))
# also inline pairs
keys|=set(m.group(1) for m in re.finditer(lit+r'\s+to\s+"',tr))
h=open(root+'/ui/Help.kt').read()
faq=re.findall(r'^\s*'+lit+r' to '+lit,h,re.M)
miss=0
for q,a in faq:
    for s in (q,a):
        if s not in keys: miss+=1; print('FAQ missing German:',s[:90])
for m in re.finditer(r'Triple\("\w+",\s*'+lit+r',\s*'+lit,h):
    for s in m.groups():
        if s not in keys: miss+=1; print('TOUR missing German:',s[:90])
print('FAQ pairs',len(faq),'missing',miss)
```
Duplicate-key scan (run on ui/Tr.kt): matches `"key" to "value"` pairs and lists keys that occur twice, with their values. Unused-function and unread-Settings-field scans: regex `fun name(` and `val field` from Settings, counting references in app/src and core/src/main (excluding Model.kt/Json.kt for fields).
