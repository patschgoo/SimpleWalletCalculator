# Code Quality & Engineering review (CQ = code quality, DEBT = technical debt)

Repo: /home/claude/SimpleWalletCalculator @ 08828b6 (read-only). Measurements came from grep and small Python scripts run on the repo. I ran the tests in a copy (/tmp/cq-repo).

**Test run:** `gradle :core:test` in /tmp/cq-repo → exit 0, **159 tests in 24 files, 0 failures**. GermanTextTest ran and passed (it finds the app sources through `../app` because Gradle runs tests from `core/`). I also added a throwaway reflection test, `CqRoundTripTest`, which flips every Boolean and enum field in `Settings` and does a Json write→read. It **passed**, so Json.kt currently covers every field (see DEBT-3).

Overall: the core is in reasonable shape. `Cents = Long` is used consistently, there are only 9 `!!` in the codebase (all guarded), there is just 1 TODO (and it's in a test), and there are no unused resources. The debt sits in the app module. It has very large files and functions, stringly-typed protocols, globals that are mutated, silent error handling, and no tests.

---

### CQ-1: Two 600-line composables and very long lines make the main screens hard to change safely
- Category: Code quality
- Priority: HIGH
- Status: Confirmed (measured)
- Confidence: high
- Files: app/src/main/java/app/simplewallet/ui/SettingsScreen.kt:71, app/src/main/java/app/simplewallet/ui/EntrySheet.kt:271, app/src/main/java/app/simplewallet/ui/MoneyScreen.kt:47, app/src/main/java/app/simplewallet/ui/CashPockets.kt:65, app/src/main/java/app/simplewallet/ui/Sheets.kt:381
- Problem: Several functions are very large. `SettingsScreen()` is 599 lines, with 14 `remember` states and every Settings section inline. `ColumnScope.EntryContent()` is 594 lines. Seven functions are over 150 lines, including MoneyScreen 236, CashPockets 198, AccountSheet 182 and RecurringFormSheet 173. One `EntrySheet` handles 8 `Entry` modes (New/Edit/SetBalance/Aside/Limit/CategoryLimit/Goal/PayCard), with 74 `is Entry.X` / `Entry.X ->` branches in the file. Its `Form` class has 27 `mutableStateOf` fields. Across main sources, 1,111 lines are longer than 150 characters and 356 are longer than 200. The worst are Tr.kt at 1,038 chars, Json.kt at 655 and Help.kt at 507.
- Why it matters: Any change to the + sheet or Settings touches one huge recomposition scope with many branches that interact. Diffs are hard to review because one line holds 5–10 property assignments. Compose also recomposes the whole 600-line function when any state it reads changes.
- Evidence: A brace-matching script over the sources gave `(599, SettingsScreen.kt:71)`, `(594, EntrySheet.kt:271 EntryContent)`, `(236, MoneyScreen.kt:47)` and "functions >150 lines: 7". `awk 'length>200'` over app/core main gives 356.
- Fix: Split SettingsScreen into one composable per section (Look, Money, Currencies, Backup, Reminders, About). These can live in separate files because the sections are already visually separate. Give Limit/CategoryLimit/SetBalance/Aside/PayCard their own small "amount sheet" and keep EntrySheet for New/Edit only. Turn on ktlint or detekt with `max-line-length=160` as a warning, and reformat Json.kt so each line holds one property.
- Benefit: Smaller review surface, fewer regressions in the most used screen, cheaper recomposition.
- Complexity: L

### CQ-2: Duplicate keys in the German map silently override each other ("On +" gets two different translations)
- Category: Inconsistencies
- Priority: MEDIUM
- Status: Confirmed (script)
- Confidence: high
- Files: app/src/main/java/app/simplewallet/ui/Tr.kt:81, app/src/main/java/app/simplewallet/ui/Tr.kt:974, app/src/main/java/app/simplewallet/ui/Tr.kt:1309, app/src/main/java/app/simplewallet/ui/Tr.kt:1322
- Problem: `DE` is built with `hashMapOf(...)`, so a duplicate key quietly wins with its last value. There are 1,397 entries but only 1,395 unique keys. `"On +" to "Auf +"` (line 81) is overridden by `"On +" to "Bei +"` (line 974). The neighbouring entry is `"Off on +" to "Aus auf +"`, which matches the first wording, so German users see "Bei +" next to "Aus auf +". `"1 income"` also appears twice (same value).
- Why it matters: The author clearly meant one wording and gets the other. Nothing flags this, and GermanTextTest only checks that a key is missing.
- Evidence: Script output: `DE keys 1397 unique 1395 dups 2 / DUP 'On +' / DUP '1 income'`. "On +" is used at CategoriesScreen.kt:68 and SettingsScreen.kt:180, 187, 294.
- Fix: Delete one entry of each pair and decide between "Auf +" and "Bei +" (change "Off on +" to match). Add a duplicate check to GermanTextTest: collect keys with a regex and assert `keys.size == keys.toSet().size`.
- Benefit: Consistent German wording, and a guard against this happening again.
- Complexity: S

### CQ-3: About 53 translation entries are dead because the English text is no longer used anywhere
- Category: Technical debt
- Priority: LOW
- Status: Confirmed (script)
- Confidence: medium (a few could be reached through non-literal `tr(x)` calls, but I counted literals in both app and core)
- Files: app/src/main/java/app/simplewallet/ui/Tr.kt (e.g. :731 "Fewer options", :1045 "Own pot", :1049 "Pot", :1440 "Move to keeping")
- Problem: 53 of the 1,395 DE keys don't appear as a string literal or substring in any app or core main source. Examples: "Move to keeping", "Pot", "Own pot", "In this pot: %1$s", "Fewer options", "More ▾", "Less ▴", "Charts", "Recurring & income", "+ Add income", "Follows an account". These are left over from earlier goal and recurring designs.
- Why it matters: Tr.kt is 106 KB, the largest file. Dead entries make it harder to tell which German text is live, and translators fix strings nobody sees. The map is one `hashMapOf` vararg in a static initializer at roughly 14 bytes of bytecode per entry, so it sits at about 20 KB of the JVM's 64 KB method limit. That's fine today, but the space is finite.
- Evidence: /tmp/cq_tr.py reports "unused even counting core literals and substrings: 53". `grep -rn '"Pot"\|Own pot\|Move to keeping' app core` matches only Tr.kt (and a comment in a test).
- Fix: Add the opposite check to GermanTextTest: report DE keys that no `tr`/`trAs` literal uses. Allow-list the few keys used through `tr(variable)`, such as FAQ in Help.kt:128, ACCENTS labels and enum names. Then delete the dead entries.
- Benefit: A smaller, trustworthy translation table.
- Complexity: S

### CQ-4: Errors are swallowed silently in 38 catch sites and the app has zero logging
- Category: Code quality
- Priority: HIGH
- Status: Confirmed (grep); impact Likely
- Confidence: high
- Files: app/src/main/java/app/simplewallet/WalletViewModel.kt:256, :359, :166, :290, :455; app/src/main/java/app/simplewallet/MainActivity.kt:78; app/src/main/java/app/simplewallet/StockPrices.kt:84-85; app/src/main/java/app/simplewallet/Reminders.kt:72, :174; app/src/main/java/app/simplewallet/WalletViewModel.kt:330-341
- Problem: There are 38 `catch` sites, 10 of them completely empty (`catch (e: Exception) { }`), plus 19 `runCatching`. There are **0** `Log.`/`println`/Timber calls in the code. The worst cases are on core logic paths:
  - `val booked = try { Ops.processCards(Ops.processRecurring(data, today), today) } catch (e: Exception) { data }` (VM:256). If one malformed recurring item or card throws, nothing is booked: every recurring payment and every card payoff stops working, silently, on every start.
  - `try { Goals.automatic(d, today) } catch (e: Exception) { return d to null }` (VM:359) means payday filling, auto-keep and month-end goal logic stop without any message.
  - On the other hand, `set()` (VM:330-341) has no catch at all. A write failure such as a full disk throws inside `viewModelScope.launch(io)`, so it is uncaught and probably crashes the app.
- Why it matters: The user gets no message and the developer has no logs. Problems show up only as "my rent wasn't booked". The newest and riskiest logic (goals) sits behind a silent catch.
- Evidence: `grep -rn 'catch' app/src/main core/src/main | wc -l` gives 38, `grep 'Log\.|println|Timber'` gives 0, and the code is quoted above.
- Fix: (1) Run processRecurring, processCards and Goals.automatic in separate try blocks so one failure doesn't take the others down. Better still, isolate each item inside core (skip and count the broken recurring item, like Json's `Counter.skipped`). (2) When something was skipped, show a toast such as "1 recurring payment couldn't be booked". (3) Add a small `AppLog` that writes the last N errors to a file in filesDir and offer it under Settings › About › "Copy error log". (4) Catch IOException in `set()`, show a toast and keep the in-memory data.
- Benefit: Failures can be seen and diagnosed. One bad record no longer disables a whole feature.
- Complexity: M

### CQ-5: Domain protocols are stringly typed (hidden keys, sourceId prefixes, calendar sources, goal messages, date style, safety scope)
- Category: Code quality
- Priority: MEDIUM
- Status: Confirmed (grep)
- Confidence: high
- Files: core/src/main/kotlin/app/simplewallet/core/Model.kt:443 (hidden "t:/o:/p:"), :345 (`safetyScope: Int` 0/1/2), :376 (`dateStyle: String?` "dmy"/"mdy"/"name"), :257 (`accent: String`); core/src/main/kotlin/app/simplewallet/core/Goals.kt:298-327; app/src/main/java/app/simplewallet/WalletViewModel.kt:362-371; core/src/main/kotlin/app/simplewallet/core/Calendar.kt:113; app/src/main/java/app/simplewallet/ui/Rows.kt:31-43; app/src/main/java/app/simplewallet/ui/SettingsScreen.kt:78-109
- Problem:
  - Hidden-item keys are built by hand as `"t:${t.id}"`, `"p:${...}"` or `"o:${...}"` in 23 places across 6 files. The helper `Ledger.isHidden` exists but is never used (see CQ-8).
  - Goals.automatic returns `List<String>` such as `"monthEnd|${g.id}|$c"` and `"payday|${n}|$filled"`. The ViewModel splits them on `|` and switches on the kind string (VM:363-371).
  - Calendar items use `source = "planned" | "recurring" | "tx"` (11 + 6 + 2 literals).
  - Category ids appear as bare literals: `"other"` 24 times, `"k1"`/`"k2"` in EntrySheet.kt:105-106 and Model.kt:303. The `MoneyIn.SALARY = "income"` constant already exists, but other ids have none.
  - `safetyScope` 0/1/2 and `dateStyle` "dmy"/"mdy"/"name" use magic values while 20 other settings are proper enums.
  - SettingsScreen keeps dialog state in `String?` vars such as `curDialog = "fav"`/`"favAll"`.
- Why it matters: A typo compiles and fails silently. Renaming a kind needs a text search, and the compiler can't check that a `when` covers every case.
- Evidence: `grep -rnoE '"[tpo]:\$\{?'` gives 23 hits. Goals.kt:298 has `msgs += "monthEnd|${g.id}|$c"` and VM:363 has `m.split("|")`.
- Fix: Add `sealed class GoalEvent { MonthEnd(goalId, cents); Payday(count, cents); AutoKeep(...); AutoFinish(...) }`, a `HiddenKey` helper (`HiddenKey.tx(id)`) in core, an `enum CalSource`, `enum SafetyScope`, `enum DateStyle`, and `object CatIds { OTHER = "other" … }`. Json can keep the same string values on disk, so there is no migration.
- Benefit: The compiler catches mistakes, and the new Goals feature becomes easier to extend.
- Complexity: M

### CQ-6: System entry titles are stored as English text and parsed back by prefix and suffix
- Category: Code quality
- Priority: MEDIUM
- Status: Confirmed (code)
- Confidence: high
- Files: app/src/main/java/app/simplewallet/ui/Rows.kt:144-166; core/src/main/kotlin/app/simplewallet/core/Ops.kt:118-119, :331-332, :342; core/src/main/kotlin/app/simplewallet/core/Cash.kt
- Problem: Core writes titles like `"${o.name} paid back part"`, `"${card.name} paid off"`, `"Saved from ${t.title.ifBlank { "income" }}"` and `"Cash spent"`. The UI `sysTitle()` translates them by matching `startsWith("Lent to ")`, `endsWith(" paid back")` and similar patterns. `lentName()` removes the English and German prefixes. Only `Goals.MOVED` is a shared constant. The 12 other title patterns are copied by hand between core and app with nothing linking them.
- Why it matters: Changing a core title breaks translation silently. A user's own entry called "Lent to Max" or "Cash spent" also gets "translated". An entry whose own name ends in " (part)" is misread. Nothing tests this.
- Evidence: Rows.kt:157 `?: after("Saved from ")?.let { tr("Saved from %1\$s", if (it == "income") tr("income") else it) }`. Ops.kt:118 `if (part) "${o.name} paid back part" else "${o.name} paid back"`.
- Fix: Store a structured marker instead of the English text. For example, use `sourceId`/a new `sys` field such as `sys="repay:part"` with the person's name kept separately, and build the shown text from that. At a minimum, move the patterns into `object SysTitles` in core and use it on both sides, with a unit test for round-tripping.
- Benefit: No silent breakage, and no mistranslating the user's own text.
- Complexity: M

### CQ-7: Mutable global singletons (Money.currency, Tr.lang, Dates.style) are set during composition and from background threads
- Category: Architecture
- Priority: MEDIUM
- Status: Likely (code reading)
- Confidence: medium
- Files: core/src/main/kotlin/app/simplewallet/core/Money.kt:101; app/src/main/java/app/simplewallet/ui/App.kt:215-217; app/src/main/java/app/simplewallet/ui/Tr.kt:11-13; app/src/main/java/app/simplewallet/ui/Rows.kt:32-33; app/src/main/java/app/simplewallet/Reminders.kt:74-75, :173
- Problem: `Money.format`/`Money.parse` read a global `@Volatile var currency`. The UI sets it as a side effect in the body of `WalletApp()` (App.kt:215) along with `Dates.style`, which is a plain non-state `var`. `ReminderReceiver` and `PaymentReminders.check` set `Money.currency` and `Tr.lang`, which is a Compose `mutableStateOf`, from a background `Thread {}` (Reminders.kt:74-75, 173). This can happen while the app is in the foreground. Core tests have to reset the global in `@After` (CurrencyTest.kt:8).
- Why it matters: Side effects during composition break Compose's rules. The same goes for `Dates.style`: it isn't state, so screens that are already drawn won't redraw when it changes and can show a mix of date styles until something else triggers a redraw. A write from a background thread can race with the UI. The hidden dependency also makes core functions behave differently depending on global state, which can make tests flaky if they ever run in parallel.
- Evidence: App.kt:215 `Money.currency = app.simplewallet.core.Currency.of(d.settings.currency)` sits directly in the @Composable body. Reminders.kt:74 `Money.currency = Currency.of(d.settings.currency)` runs in the receiver's worker thread.
- Fix: Pass a `CurrencyInfo` (or a small `Locale`-like `Fmt` context) explicitly into Money.format/parse. Defaults already exist on most call sites. Provide the language and date style through a `CompositionLocal` or `derivedStateOf` from `vm.data.settings`. In the receivers, use local values and don't write to the globals.
- Benefit: Pure, thread-safe core with no ordering hazards.
- Complexity: M

### CQ-8: Dead code is left behind by redesigns (Entry.Goal flow, TxRow, Goal.protect, protectReached, …)
- Category: Technical debt
- Priority: LOW
- Status: Confirmed (grep)
- Confidence: high
- Files: app/src/main/java/app/simplewallet/ui/App.kt:74 (+ EntrySheet.kt:245, :313, :364, :813, :829, :887); app/src/main/java/app/simplewallet/ui/Rows.kt:122; core/src/main/kotlin/app/simplewallet/core/Goals.kt:117, :119; core/src/main/kotlin/app/simplewallet/core/Model.kt:416-418; core/src/main/kotlin/app/simplewallet/core/Ledger.kt:243; core/src/main/kotlin/app/simplewallet/core/MoneyIn.kt:44; app/src/main/java/app/simplewallet/ui/Components.kt:409, :417
- Problem: Nothing ever creates `Entry.Goal` (no `ui.entry = Entry.Goal` anywhere), yet EntrySheet still has 6 branches for it, including "Savings goal set to %1$s", which writes `savingsGoalCents`, a setting that `Goals.migrateMonthly` now zeroes on every load. Other dead code:
  - `TxRow` (Rows.kt:122, about 60 lines): only `TxRowCompact` is used.
  - `Goals.protectReached`: a no-op "kept for older data" with no callers.
  - `Goals.add(..., protect: Boolean)`: the parameter is ignored.
  - `Goal.protect` and `Goal.protectedMonth`: only read and written by Json and never acted on.
  - `Ledger.isHidden`, `MoneyIn.otherCats`, `Dot`, `Centered`: no callers.
  - Stale or dangling KDoc, such as two stacked doc comments at Model.kt:283-284 and Model.kt:365-366, Tr.kt:28 ("Locale for month and day names" above `dayOrd`), and EntrySheet.kt:63 and SettingsScreen.kt:680.
- Why it matters: Readers have to work out whether this code matters. The Entry.Goal branch writes a field that no longer has any effect, which is a trap for future edits.
- Evidence: /tmp/cq_dead.py lists functions referenced only at their own declaration. `grep -rn 'Entry\.Goal' app | grep -v '->'` returns no constructions.
- Fix: Delete Entry.Goal and its branches, TxRow, protectReached, the `protect` parameter, Dot, Centered, isHidden (or use it, see CQ-5) and otherCats. Keep Json read-tolerance for `protect`/`protectedMonth` while dropping the model fields, and fix the dangling KDoc.
- Benefit: About 150 fewer lines, and the intent is clearer.
- Complexity: S

### CQ-9: Hide-amounts is applied by three different mechanisms, and 74 raw Money.format calls bypass Fmt
- Category: Code quality
- Priority: MEDIUM
- Status: Confirmed (grep); leaks Potential
- Confidence: medium
- Files: app/src/main/java/app/simplewallet/ui/App.kt:158-174, :177-205; app/src/main/java/app/simplewallet/ui/EntrySheet.kt (32 calls); app/src/main/java/app/simplewallet/ui/Sheets.kt:166, :317-319, :351; app/src/main/java/app/simplewallet/ui/MoneyScreen.kt:402; app/src/main/java/app/simplewallet/ui/CashPockets.kt:68, :99, :127, :154; app/src/main/java/app/simplewallet/Reminders.kt:101
- Problem: Amounts are formatted in three ways:
  - `Fmt` (small/big/plain/inCur/short) handles hidden amounts and "show in" currency (175 calls).
  - `Money.format` directly (74 calls in app, 32 of them in EntrySheet) handles neither.
  - Some places check `vm.data.settings.hideAmounts` by hand, or call `maskAmounts(text)`, which uses regexes to find and mask money in already formatted strings. Its loop builds those regexes for every currency on every call, and ToastBar calls it on every recomposition (App.kt:385).

  Whether an amount is hidden therefore depends on which helper each call site happened to use. For example, the trip budget in MoneyScreen.kt:402 uses `Money.format` with no hide check, and the stock "Worth" line in Sheets.kt:351 does the same.
- Why it matters: Privacy settings get applied unevenly, and every new screen has to remember the right helper. Masking with regexes is fragile: if a number format isn't covered, the amount stays visible.
- Evidence: `grep -rn 'Money\.format(' app | wc -l` gives 74, `grep -o 'fmt\.small('` gives 103, and App.kt:158 is `fun maskAmounts(text: String, hide: Boolean)` with nested loops over `Currency.ALL`.
- Fix: Make `Fmt` the only formatter the UI uses (add `fmt.money(c, cur)` for the explicit-currency cases) and allow `Money.format` only inside Fmt. A grep test in GermanTextTest style can enforce that. Build the formatted pieces of toast messages through Fmt as well, so the regex masking can go.
- Benefit: Hidden means hidden on every screen, and the code is simpler.
- Complexity: M

### CQ-10: WalletViewModel does too much (persistence, HTTP, stocks, backups, MediaStore, goal messages, translations)
- Category: Architecture
- Priority: MEDIUM
- Status: Confirmed (code)
- Confidence: high
- Files: app/src/main/java/app/simplewallet/WalletViewModel.kt:85-106, :152-170, :226-248, :270-292, :330-341, :358-374, :420-466
- Problem: The 466-line ViewModel does all of these at once:
  - loads the wallet file with three fallbacks
  - writes atomically
  - fetches currency rates over HttpURLConnection, with parsing inline that isn't in core and isn't tested
  - pulls stock prices, returning an `Any` that is `"offline"`, `"none"` or `Pair<*,*>`, then cast unchecked with `@Suppress("UNCHECKED_CAST")` (VM:228-243)
  - manages safety-copy rotation
  - writes backups to MediaStore
  - imports
  - builds goal toast text by calling `app.simplewallet.ui.tr`/`goalName`/`withCategoryLanguage`. That makes the ViewModel depend on the UI package: 20 fully qualified `app.simplewallet.ui.` references in top-level app files.
- Why it matters: None of this can be unit-tested, because it needs an Application and Compose state. The `Any`-typed result, in particular, is easy to break.
- Evidence: VM:239-240 `@Suppress("UNCHECKED_CAST") val hit = r.first as app.simplewallet.core.StockHit`. VM:152 `private fun fetchRates(...)` with inline JSON parsing.
- Fix: Extract `WalletStore` (load, save, safety copies, file paths), `RatesClient` (move parsing into core next to StockQuotes so it can be tested) and `BackupExporter`. Make pullPrice return `sealed class PriceResult { Offline; NotFound; Ok(hit, quote, rates) }`. Return goal events (CQ-5) and translate them in the UI layer.
- Benefit: Testable pieces, no unchecked casts, and the layering is cleaner.
- Complexity: M

### CQ-11: wallet.json is read in 5 places with different fallbacks and raw JSON keys
- Category: Inconsistencies
- Priority: MEDIUM
- Status: Confirmed (grep)
- Confidence: high
- Files: app/src/main/java/app/simplewallet/WalletViewModel.kt:31-32, :85-106; app/src/main/java/app/simplewallet/StockPrices.kt:84, :109; app/src/main/java/app/simplewallet/Reminders.kt:68, :172-174, :189-191
- Problem: The literal `"wallet.json"` appears 7 times in 3 files. Each reader behaves differently:
  - The VM falls back to `.bak` and keeps unreadable copies.
  - `PaymentReminders` tries the file and then `.bak`.
  - `StockPrices.fetchInBackground` and `wantedFromFile` read only the main file, with no `.bak`.
  - `ReminderReceiver` skips WalletJson entirely and reads `JSONObject(...).optJSONObject("settings")?.optString("language")` and `optBoolean("remindOn", true)` by raw key name.
- Why it matters: If the main file is mid-write or broken, stock prices and reminders reach different conclusions. Renaming a JSON key in Json.kt silently breaks the receiver because the raw-key copies aren't tied to it.
- Evidence: See the quoted lines. Reminders.kt:190 is `org.json.JSONObject(f.readText()).optJSONObject("settings")?.optBoolean("remindOn", true)`.
- Fix: Add a single `WalletFiles.readBest(ctx): WalletData?` (main, then .bak, using WalletJson) in the app module and call it from all 5 places. Keep the file names in one `object WalletFiles`.
- Benefit: One recovery policy, and no duplicate JSON schema knowledge.
- Complexity: S

### CQ-12: The same "walk recurring occurrences with a guard" loop is copied 7 times with different magic caps
- Category: Code quality
- Priority: LOW
- Status: Confirmed (grep)
- Confidence: high
- Files: core/src/main/kotlin/app/simplewallet/core/Ledger.kt:261-266, :354-359; core/src/main/kotlin/app/simplewallet/core/Ops.kt:198-220, :248-250, :258-260; core/src/main/kotlin/app/simplewallet/core/Calendar.kt:50-55
- Problem: Every place that walks through a recurring item's occurrences writes its own `var next = r.nextDate; var guard = 0; while (!next.isAfter(x) && guard < N) { …; next = Recur.after(r, next); guard++ }`. The caps differ: 400, 1000, 2000 and 10_000.
- Why it matters: The limits are inconsistent, so a weekly payment with an old `nextDate` is counted up to 400 times in one view and 1000 in another. Each copy is a separate place for off-by-one bugs, such as `isAfter` versus `isBefore`.
- Evidence: `grep -rn 'guard' core/src/main` gives 15 lines in 3 files.
- Fix: Add `fun Recur.occurrences(r, from = r.nextDate, until: LocalDate): Sequence<LocalDate>` with one named cap, `MAX_OCCURRENCES`, and use it in all 7 places.
- Benefit: One tested implementation, and shorter Ledger and Ops.
- Complexity: S

### CQ-13: Naming is terse and inconsistent: abbreviated JSON keys, numbered migration flags, single-letter variables
- Category: Code quality
- Priority: LOW
- Status: Confirmed (script)
- Confidence: high
- Files: core/src/main/kotlin/app/simplewallet/core/Json.kt:63-79, :189-230; core/src/main/kotlin/app/simplewallet/core/Model.kt:451
- Problem: 60 of the 208 JSON keys differ from their property names, such as `limitRec`→`limitCountsRecurring`, `goalAmts`→`goalAmountsColored`, `onS`/`onR`, `exch`, `src` and `hide`. One key is a renamed flag, `"plusRemembers2"` for `plusRemembers`, which got a new key so that it resets. Others are only migration markers (`moneyIn`, `moneyIn2`, `cats3`). `WalletData.inSorted` is an undo map for "received entries that got a category", which the name doesn't say. There are 588 `val`/`var` names of 1–2 letters (`d`, `l`, `f`, `p`, `e`, `s`, `r`, plus `d0`, `d1`, `d2`), and `P` is a global palette.
- Why it matters: Readers have to keep a mental map from key to field. `inSorted` and `cats3` tell nothing to anyone but the author.
- Evidence: /tmp/cq_json key-diff list. `grep -rnoE '\b(val|var) [a-z]{1,2}[0-9]? ='` gives 588.
- Fix: Keep the JSON keys (they're a storage format) but put them in one documented `object Keys`. Rename `inSorted` to `receivedCategoryUndo`. Replace the numbered flags with a schema version (DEBT-3). Use descriptive names for anything that lives longer than one line (`ledger`, `form`, `palette`).
- Benefit: Easier onboarding and review.
- Complexity: S

### DEBT-1: The app module has no tests, including testable pure logic
- Category: Technical debt
- Priority: HIGH
- Status: Confirmed
- Confidence: high
- Files: app/ (no app/src/test); app/src/main/java/app/simplewallet/ui/Rows.kt:144-166; app/src/main/java/app/simplewallet/ui/App.kt:158-205; app/src/main/java/app/simplewallet/Updater.kt:166-177; app/src/main/java/app/simplewallet/WalletViewModel.kt:152-170, :358-374; app/src/main/java/app/simplewallet/ui/Tr.kt:75; core/src/test/kotlin/app/simplewallet/core/BackupTest.kt
- Problem: All 159 tests are in core. The app module, with 50+ files and about 12k lines, has no unit or UI tests, and CI runs only `:core:test`. These pure functions have no tests: `sysTitle`/`lentName`, `maskAmounts`, `Fmt`, `shortDate`/`dayOrd`, `withCategoryLanguage`, `Updater.newer` (version compare for self-update), the rates JSON parser in VM, goal-message parsing (`protectGoals`), `everyText`/`shortEvery`, and the WalletViewModel load fallbacks. Inside core, some critical areas have thin coverage: Backup (data safety) has 1 test, Calendar 2, Cash 3 and LookSettings 2. Test files named `ReviewTest`, `Review2Test`, `BugHuntTest` and `IdeasTest` are grouped by when they were written, not by feature, so you can't tell what's covered.
- Why it matters: The latest features (goals messages, money-in categories, recurring in Budget) are largely UI-side and can regress without anything failing. The self-updater's version compare is security-relevant and untested.
- Evidence: `find . -type d -name test` only finds `core/src/test`. The @Test counts per file are listed above.
- Fix: Move pure helpers that don't need Compose (sysTitle, maskAmounts, Fmt logic, Updater.newer, rates parsing, withCategoryLanguage) into core or a plain-Kotlin `app/src/test` with JUnit. These need no Android. Then add about 15 focused tests. Rename the Review/BugHunt/Ideas test files by feature.
- Benefit: Regression safety where the bugs actually show up.
- Complexity: M

### DEBT-2: GermanTextTest can pass vacuously and misses non-literal and duplicate cases
- Category: Technical debt
- Priority: LOW
- Status: Confirmed (code)
- Confidence: high
- Files: core/src/test/kotlin/app/simplewallet/core/GermanTextTest.kt:9, :16, :20-23; README.md:15
- Problem: The test the README describes lives in `core/src/test`, not in the app module. It reaches the app sources through the relative path `../app/...`, and `if (!ui.isDirectory) return` makes it **pass silently** if the working directory changes, for example when the module is moved or run from the root with a different Gradle config. Its regex only catches `tr("literal"` and `trAs("id", "literal"`. There are 19 `tr(` calls with non-literal first arguments, such as `tr(a.label)`, `tr(it)`, `tr(k)`/`tr(v)` (Help.kt:128 FAQ) and `tr(v.name.lowercase()...)`, and those aren't checked. It also doesn't catch duplicate keys (CQ-2) or dead keys (CQ-3).
- Why it matters: The README treats this test as the guard, but it has gaps.
- Evidence: Line 16: `if (!ui.isDirectory) return // core built on its own, without the app sources`.
- Fix: Use `fail(...)` or `Assume.assumeTrue` (so the skip is reported) instead of `return`. Add duplicate-key and dead-key checks. For dynamic keys, add a test that walks the known label lists (FAQ, ACCENTS, SetupScreen kinds, enum names) and asserts each one has a DE entry.
- Benefit: The translation guard actually works.
- Complexity: S

### DEBT-3: Json persistence: hand-written, positional constructors, migrations keyed on boolean flags, and VERSION never bumped
- Category: Technical debt
- Priority: MEDIUM
- Status: Confirmed (code + passing round-trip test)
- Confidence: high
- Files: core/src/main/kotlin/app/simplewallet/core/Json.kt:9, :13, :93, :172-175, :186-230, :250-256
- Problem: Json.kt maps 87 Settings fields, 18 Goal fields, 19 Account fields and so on by hand. A reflection round-trip test I added (flip every Boolean and enum in Settings, then write and read) **passes**, so today nothing is missed. The structure is still fragile:
  - `Goal(...)` is built with 18 **positional** arguments (line 173-174). A field added to the middle of the data class silently shifts every value after it, and any neighbouring arguments of the same type still compile.
  - `VERSION = 1` is written but never read or bumped. Data migrations are triggered instead by marker booleans stored inside *settings* (`moneyIn`, `moneyIn2`, `cats3`; `plusRemembers2` is a renamed key that resets the setting).
  - Default values are duplicated between `Settings()` and Json literal defaults in 32 places. Only `tourSeen` differs, on purpose.
- Why it matters: This file holds the user's only data. Adding a field to the middle of Goal or Account is the most likely way to corrupt data silently, and nothing guards against it except whoever remembers to check.
- Evidence: CqRoundTripTest passed (copy at /tmp/cq-repo/core/src/test/kotlin/app/simplewallet/core/CqRoundTripTest.kt). Json.kt:173-174 positional `Goal(g.getString("id"), g.getString("name"), …, g.optBoolean("autoKeep"))`. Json.kt:253-256 flag-based migrations.
- Fix: (1) Use named arguments in every Json constructor call. (2) Add the reflection round-trip test (Settings, Goal, Account, Recurring, Tx with non-default values) to the repo permanently. (3) Introduce `schemaVersion` with ordered migrations, `if (v < 2) MoneyIn.migrate; if (v < 3) simplify; if (v < 4) Cats.migrate`, and keep reading the old flags once for compatibility. (4) Read defaults from `def.` everywhere.
- Benefit: Safe schema changes for the user's only copy of their money data.
- Complexity: M

### DEBT-4: Three hand-rolled HTTP clients with different timeouts and parsing locations
- Category: Technical debt
- Priority: LOW
- Status: Confirmed (grep)
- Confidence: high
- Files: app/src/main/java/app/simplewallet/WalletViewModel.kt:152-170; app/src/main/java/app/simplewallet/StockPrices.kt:25-40; app/src/main/java/app/simplewallet/Updater.kt:104-160
- Problem: Each of the three calls `URL.openConnection() as HttpURLConnection` separately, with timeouts of 8 s, 8 s and 10/15/30 s, different User-Agents, and their own retry-over-hosts loop with an empty `catch (_: Exception) {}`. Stock JSON parsing lives in core (tested), but rates parsing sits inline in the ViewModel (untested).
- Why it matters: Duplicated network code, inconsistent behaviour on failure, and no tests for rates.
- Fix: Add one small `Http.getText(urls: List<String>, timeoutMs): String?` helper in the app module, and move the frankfurter response parsing into core (e.g. `Rates.parse(json)`) with tests.
- Benefit: Less code, and rates handling gets tests.
- Complexity: S

### DEBT-5: Settings has grown to 87 fields, most of them "look" toggles, which spreads conditionals across the UI
- Category: Technical debt
- Priority: LOW
- Status: Suggestion (subjective)
- Confidence: medium
- Files: core/src/main/kotlin/app/simplewallet/core/Model.kt:255-390; app/src/main/java/app/simplewallet/ui/LookPreview.kt; app/src/main/java/app/simplewallet/ui/SettingsScreen.kt
- Problem: `Settings` has 87 properties. Among them are 13 style enums (ComingStyle, RecurringTotalStyle, MoneySummaryStyle, MoneyListStyle, PaidStyle, FxStyle, InColor, OutColor, WarnColor ×2, HomeShows, Rounding ×2) and many on/off flags (colorAcctIcons, colorCatIcons, goalAmountsColored, recentAccount, plusFollowsShown, plusMoreOpen, calcTravel/calcHome/calcList…). Each choice doubles the rendering paths in the screens that use it, and none of these paths are tested (DEBT-1). The user asked for these, but they don't fit well with "simple".
- Why it matters: Each new screen must handle every combination. Bugs land in rarely used combinations.
- Fix: Group the look settings into a `Look` data class so they're in one place. When building new features, prefer one well-chosen default to a new switch. Consider removing options nobody uses (the user decides).
- Benefit: Less branching, and a smaller Settings model.
- Complexity: M

## Positives (checked, no action needed)
- `typealias Cents = Long` is used consistently (155 `Cents` against 67 `Long`, the latter mostly for ids and timestamps). Foreign currencies are also stored in hundredths, with `cents=false` affecting display only. The only Double money values are rates, share counts and fee %.
- `!!` appears only 9 times, all behind a null check. There's 1 TODO/FIXME in total (inside a test string). No unused Android resources or icons.
- Json.kt currently serialises every model field (my script and the reflection test both confirm this). Readers skip broken records and count them instead of failing the whole file.
- Kotlin idioms are modern (`entries` rather than `values()` in all but one place, Reminders.kt:173).

## Not checked / limits
- The app module can't be compiled here (no Android SDK), so I couldn't confirm the dead-code, unused-key and hide-amount findings with a compiler or lint. They come from grep and scripts. Lint or detekt would give exact unused-symbol lists.
- I didn't measure runtime performance, including the recomposition cost of the 600-line composables and the cost of `maskAmounts`.
- The UI wasn't run on a device. I didn't audit whether every Money.format bypass actually shows on screen while amounts are hidden (CQ-9 marks the leaks as Potential).
- The CqRoundTripTest only flipped Booleans and enums in Settings. Strings, numbers and other model classes were checked by script for field coverage, not by a value round-trip.
