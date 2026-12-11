# Round 2 report: QA & runtime testing (QA)

Reviewer 9. Scope: what can actually be run. That covers the build environment, the released APK, the full core test suite, a two-year scenario simulator with invariants after every step, JSON fuzzing, recognition dictionary tests, and re-runs of round-1 claims.

Repo HEAD `08828b6`. All new tests live only in my copy, `/tmp/qa-repo/core/src/test/kotlin/app/simplewallet/core/`:
- `QaScenarioTest.kt`
- `QaJsonFuzzTest.kt`
- `QaRecognitionTest.kt`
- `QaVerifyTest.kt`

Their output is in `/tmp/qa-repo/core/build/test-results/test/TEST-app.simplewallet.core.Qa*.xml`, on lines starting with `QA|`.

## 0. Environment: can the app be built or run here?

I spent about 10 minutes on this and kept to one check per host. I did not probe other hosts after the proxy said not to.

| What I tried | Result |
|---|---|
| `curl https://maven.google.com/web/index.html` | 200 (only the web index page) |
| `curl https://maven.google.com/com/android/tools/build/gradle/8.7.3/gradle-8.7.3.pom` | **301 to `dl.google.com/dl/android/maven2/...`**. maven.google.com serves no artifacts itself. |
| `curl https://dl.google.com/dl/android/maven2/master-index.xml` and `.../android/repository/repository2-1.xml` (SDK) | **403 from the proxy** ("this session's network settings don't allow this host") |
| repo1.maven.org, plugins.gradle.org | 200, but neither hosts AGP 8.7.3 or the Android SDK platform |
| maven.aliyun.com (Google mirror), repo.huaweicloud.com, mirrors.cloud.tencent.com, jitpack.io, google.bintray.com, repository.mulesoft.org, packages.jetbrains.team | all 403 from the proxy |
| `gh api repos/patschgoo/SimpleWalletCalculator/releases/tags/latest` | OK. Release "SimpleWallet 1.0.283", `target_commitish` = `08828b60…` (= HEAD), one asset `SimpleWallet-1.0.283.apk` |
| `gh api -H "Accept: application/octet-stream" …/releases/assets/860870748` | **Downloaded** (3,639,471 bytes, sha256 `76927ccd…036a9d`) to `/tmp/qa-apk-dl/` |

**Conclusion.** The Android Gradle Plugin and the SDK are only available through dl.google.com, which is blocked. So `:app` can't be compiled, and there is no emulator. The release APK, however, can be inspected statically. I used androguard 4, installed from PyPI, with the script in `/tmp/qa-scripts/apk.py`.

**What the released APK contains:**
- Identity: `app.simplewallet`, versionName 1.0.283, versionCode 283, minSdk 26, targetSdk/compileSdk 35, AGP 8.7.3 (from `app-metadata.properties`).
- Contents: 550 zip entries, 454 of them `res/`. One `classes.dex` (4,108,904 bytes, R8-minified; obfuscated service names like `META-INF/services/B3.u`), `resources.arsc` 665 KB, and a baseline profile (`assets/dexopt/baseline.prof`).
- Native code: only `libandroidx.graphics.path.so`, for 4 ABIs.
- Signing: APK Signature Scheme **v2 only** (v1 and v3 absent, which is fine for minSdk 26). The certificate is **`CN=SimpleWallet`**, self-signed, notBefore 2026-12-08, sha256 `c07ff853…12f1`. That is **not** the repo's `app/debug-shared.keystore`, whose certificate is `CN=Android Debug`, sha256 `38:EC:F5:DF…`. So the live release was signed with the private secret key, not the fallback (see the verification notes).
- Manifest permissions: INTERNET, ACCESS_NETWORK_STATE, REQUEST_INSTALL_PACKAGES, POST_NOTIFICATIONS, RECEIVE_BOOT_COMPLETED, USE_BIOMETRIC, USE_FINGERPRINT, plus the androidx dynamic-receiver permission.
- Manifest components:
  - `MainActivity` is exported (launcher). `ReminderReceiver` and `BackupSharedReceiver` are not exported. The FileProvider is not exported and grants URI permissions.
  - `allowBackup=true`, with `fullBackupContent` and `dataExtractionRules`.
  - `<queries>` for Google Wallet, GMS, PayPal, Samsung Pay and Curve, plus NFC HCE intents and all launcher apps.
- Bundled through `play-services-code-scanner:16.1.0`:
  - ML Kit (`MlKitInitProvider`, `MlKitComponentDiscoveryService`);
  - Google `datatransport` (`transport-backend-cct` 2.3.3, `JobInfoSchedulerService`, `AlarmManagerSchedulerBroadcastReceiver`);
  - firebase-encoders.

  This is the usual ML Kit logging stack. I could not check at runtime whether it sends anything. It is noted under "Not checked".
- URL strings in the dex:
  - `api.frankfurter.app/latest`, plus a fallback `api.frankfurter.dev/v1/latest`;
  - `query1` and `query2.finance.yahoo.com`;
  - `api.github.com/repos/patschgoo/SimpleWalletCalculator/releases/tags/latest`.

## 1. Core suite

| Run | Tests | Failures | Test time (sum of suites) | Gradle wall time |
|---|---|---|---|---|
| Unmodified copy, `:core:test` | **159** (40 result files, 24 classes plus nested) | **0** | 1.0 s | 53.8 s (warm Gradle cache; compilation dominates) |
| With my 19 QA tests added | 178 | 0 | 37.1 s (QA 36.6 s, mostly 3 × 2-year scenarios with a JSON round trip after every step) | 52.4 s |

One thing I learned on the way: my first full run had 2 failures in the project's own `RecognitionTest`. The cause was my reflection test, which mutated the shared `Defaults.categories` objects. I fixed it in my test by copying the categories first, and the suite is green again. It does show that `Defaults.spending` and `MoneyIn.categories` are shared singleton instances inside every `WalletData`. That is harmless while everything is immutable, which it is in production code.

## 2. Scenario simulator: two years of daily use (`QaScenarioTest`)

**Who.** A German user, starting 1 Jan 2025 and running to 31 Dec 2026:
- Accounts: Girokonto (PART, 1.200 €), Tagesgeld (WHOLE, 3.000 €), Bargeld (cash with two pockets, 120 €), Visa (card, pay day 15, 1,75 % foreign fee, paid from Giro).
- Recurring: Gehalt 1.800 € on the 1st; Miete 750 € on the 1st; Netflix 13,99 €, Spotify 10,99 € and Handy 15 € (about 40 €/month).
- Each day:
  - groceries (REWE, Lidl, Aldi, Edeka) twice a week, a quarter of them on Visa;
  - bakery, Döner and Kiosk with cash three times a week, with an ATM move whenever cash is below 30 €;
  - Amazon, Zalando, dm or Apotheke on Visa twice a month;
  - "Kino mit Tom" and Aral fuel.
- Cash is counted at each month's end (`Cash.saveCount`, `asEntry=true`), with a few euros missing each time.
- Categories come from `Recognition.guess` with the same ids the + sheet uses.

**Goals:**
- A savings-account goal "Notgroschen" (Tagesgeld, 5.000 €, payday 200 € from Giro on Gehalt, auto-finish).
- A buy goal "Fahrrad" (900 €, payday 100 €). It is bought with `Goals.spend` when full, then replaced by "Laptop" (1.200 €, payday 150 €).

**Events:**
- Lending: 300 € to Lisa on 10 Mar 2025; paybacks of 100 € and 100 € (partial), then the rest.
- Trip in USD, 31 Jul to 15 Aug 2025: rate 1,08, trip currency USD, travel mode with a trip budget of 1.500 $, daily Visa spending in USD with card fee (the same maths as `EntrySheet.kt:161-167`).
- Main currency switched EUR → CHF on 2 Jan 2026 and back to EUR on 2 Apr 2026.
- Category "hobby" deleted on 1 Jun 2026.
- Month wrap-up accepted every month (`pendingWrapUp`, then `applyWrapUp`).
- Every day starts with what `refreshDay` does: `processRecurring`, `processCards`, `Goals.automatic`.
- Every user change is followed by `Goals.automatic`, as in `vm.update`.

**Runs:** seed 2025 in SPEND mode; seed 7 in KEEP mode (keep 2.500 €); seed 99 in SPEND mode with "count recurring in limit" on. About 827 steps per run, 853–874 entries, final file about 98 KB.

**Invariants checked after every step**, with the number of violations in 3 × ~827 steps:

| # | Invariant | Violations |
|---|---|---|
| I1 | Each account's balance (native currency) equals an independent re-sum of its entries, opening amount and stocks | **0** |
| I2 | `total` equals the sum of `shown()` over non-card accounts (cards counted once, inside their payer) | **0** |
| I3 | No bank or cash account is negative (no step overdraws on purpose); no card is positive | **0** (this scenario keeps enough money in Giro; LOG-1 shows how payday can break it) |
| I4 | Month stats: `spentCents ≥ 0` and every category ≥ 0 | 0 |
| I4b | Sum of category bars equals `spentCents` | **356 / 424 / 436 steps**. This is LOG-12 again: "Cash received" from a count was booked as money back in "Other" when "Other" had less spending that month (2025-01: `refunds=[Cash received:other:1004] out other=711`, so `spent=61798`, `cats=62091`). Not new. |
| I5 | `WalletJson.read(write(d)) == d`, `skipped = 0`, and every Ledger number (balances, saved parts, shown, spendable, keepRoom, 3 months of stats and categories, goal progress and room, owed, trip) identical after the round trip | **0** |
| I6 | The Undo snapshot (data before the change) is not changed by the change, and re-reading its saved text gives the same Ledger numbers | **0** |
| I7 | Goal held ≥ 0, progress ≤ target, and holding goals never hold more than their target | 0 |
| I8 | Money conservation (one currency): total + goal money = openings + IN + REPAY + ADJ − OUT − BILL − LEND | **0** |
| I9 | Saved part stays between 0 and the balance | 0 |
| I10/I11 | Wrap-up closes the month; owed amounts never negative; Lisa's loan done exactly after the last payback | 0 |
| I13 | A main-currency switch (and the switch back) keeps every account's native balance exactly | **0** (e.g. `{Girokonto=258937, Tagesgeld=500000, Bargeld=4542, Visa=-4300}` before and after) |
| I14 | Deleting "hobby" doesn't change any closed month's spending | 0 |

**What the scenario did show:**
- **LOG-3 in a realistic flow.** After the CHF switch, `sources` was `[]` for both Fahrrad and Laptop. Laptop's payday filling silently did nothing on 1 Feb, 1 Mar and 1 Apr 2026: there are no "payday" messages between `2026-01-01` and `2026-05-01` in the log. After switching back, these paydays were **never caught up**, because `paySince` had advanced past them. Already covered by LOG-3, RT-13 and LOG-13.
- **Trip.** `tripSpentNative` (120.256 $) is higher than the USD actually typed (83.364 $), because home EUR spending during the trip dates is converted into the trip budget. This works as designed ("all spending since travel mode on"). It isn't a finding, but it matters if the user keeps logging home bills while away.
- Months spent under CHF show about 6 % more when viewed after switching back (2026-01: 52.595 → 55.953). That is expected: the amounts are in the main currency.
- After two years of data, a write plus read is fast in the JVM. All 828 steps, each with a full round trip and two fingerprints, took about 11 s.

## 3. JSON robustness (`QaJsonFuzzTest`)

The base is a rich sample wallet (12,9 KB) with:
- unicode, quotes, backslashes and newlines in names; RTL and CJK text; emoji;
- a USD account and an Fx entry with fee; a depot with a stock; counted cash; a card with pay day;
- a lend with partial payback; expected money; a planned payment;
- recurring items that are shared, foreign-currency, paused or income-with-savings-split;
- three goal kinds with payday; a loyalty card; learned words and hidden items.

| Test | Result |
|---|---|
| Round trip of the sample | equal, `skipped=0`, stable (write → read → write gives the same text), same fingerprint |
| **Every field survives write → read** (reflection: each field of Account, Card, Stock, Category, Tx, Fx, Recurring, Planned, Owed, Goal, LoyaltyCard and Settings set to a non-default value, then round-tripped) | All survive, except `Settings.savingsGoalCents` (migrated into a goal by design, Json.kt:257) and `defaultAccountId` (validated against existing accounts, by design). Not tested: `Account.stocks`, `Tx.fx/toFx`, `Recurring.shares` as whole objects (covered by the sample round trip). |
| 300 random valid wallets (5–60 random entries each: all kinds, ±5.000 € signed SAVE/ADJ, random unicode titles, dates 1990–2050, random Fx in USD/CHF/JPY) | **300/300 equal and identical Ledger fingerprints** |
| Truncation at 405 positions | **405/405 rejected with `JSONException`** (the load falls back to `.bak`, then Setup; see SEC-4). No partial read. |
| 3.000 random single-character flips | 1.233 rejected (`JSONException`), 249 read with `skipped>0`, 869 no change, 593 other silent change, 56 money changed silently. No non-`Exception` throwable and no Ledger crash. |
| Remove each of 347 key paths | 68 reported as skipped; **23 changed money silently with `skipped=0`** (see QA-3) |
| Replace each key with str / num / 1e30 / −5 / Long.MAX / null / bool / [] / {} / unicode / "" | No crash. Silent money changes on `opening`, `txs/*/acct`, whole arrays, `goals/*/acct`, `goals/*/monthly`, `accounts/*/locked` and `savings` (QA-3). With non-strings in enum settings, **the whole file is rejected in tests**, while Android's org.json coerces them (QA-4). |

## 4. Recognition (`QaRecognitionTest`)

I ran 106 realistic German and English "what for" inputs for spending and 20 for money received, against the default categories and default Spent/Received switches (`Cats.guessIds`). Results: **16/106 spending inputs wrong or missing**, and **2/20 received**. Most of these misses fall into a few systematic gaps (QA-1, QA-2).

## Findings

### QA-1: Received money named as a refund ("Rückerstattung", "Retoure", "Storno", "Refund") is booked as Income, and fills payday goals
- Category: Bugs
- Priority: HIGH
- Status: Confirmed bug
- Confidence: high
- Files:
  - core/src/main/kotlin/app/simplewallet/core/Recognition.kt:62-87 (`REFUND_WORDS`, `isRefund`, never called by the app)
  - core/src/main/kotlin/app/simplewallet/core/MoneyIn.kt:77-81
  - app/src/main/java/app/simplewallet/ui/MoneyInUi.kt:26-31
  - core/src/main/kotlin/app/simplewallet/core/Model.kt:484-505 (eat/travel/shop/health `onReceived = false`)
  - core/src/main/kotlin/app/simplewallet/core/Goals.kt:285-287
  - app/src/main/java/app/simplewallet/ui/GoalsUi.kt:279
- Problem:
  - On + › Received, the category comes from `MoneyIn.guessReceived(d, text)`. If that returns nothing, the code falls back to `MoneyIn.SALARY` ("Income"): `f.setInCat(d, g?.categoryId ?: MoneyIn.SALARY)`.
  - `guessReceived` only considers spending categories whose **Received** switch is on. By default that is off for Shopping, Eating out, Travel, Health and most others.
  - The core has a refund detector, `Recognition.isRefund` with `REFUND_WORDS`, but the only callers are the tests (`grep` finds no app use).
  - So every typical refund gets no guess and is booked as Income.
  - Income then counts in Budget › Money in, and `Goals.isPayday` treats it as payday for every goal set to "Any income". "Any income" is the default pill, and the only choice when there is no recurring income (GoalsUi.kt:279).
- Why it matters:
  - Refunds and returns (Amazon, Zalando, health insurer) are common.
  - Each one inflates "Income", doesn't lower spending, and **moves the full payday amount into the goal**. In the test, a 29,99 € refund moved 200 € out of Giro.
  - Together with LOG-1, this can overdraw the account.
- Evidence: `QaVerifyTest.refundBookedAsIncome`:
  ```
  REFUND 'Amazon Rückerstattung' guessReceived=null isRefundWord=true -> UI books income
  REFUND 'Rücksendung Zalando' / 'Erstattung Krankenkasse' / 'Storno Hotel' / 'Refund Steam': same
  REFUND booked cat=income income=2999 spent=0 goalHeld=20000 giro=282999 msgs=[payday|1|20000]
  ```
- Fix:
  - In `MoneyIn.guessReceived` (or the UI fallback), when `Recognition.isRefund(text)` is true, guess the spending category from the rest of the text over **all** spending categories (ignoring the Received switch, as `More…` would). If that finds nothing, use "other" (money back), never Income.
  - In the UI, never fall back silently to Income for text that has refund words.
  - Optionally, make payday filling require an income category actually picked or guessed (not the fallback), or only recurring income.
- Benefit: Correct income and spending figures, and no surprise goal transfers.
- Complexity: S
- Dependencies: none
- Related: INT-2, INT-6, RT-6, LOG-1, LOG-12, PROD-2

### QA-2: Recognition never picks "Insurance" or "Phone & internet"; phone and internet bills go to Home; several common German words are missing
- Category: Logic problems
- Priority: MEDIUM
- Status: Confirmed bug
- Confidence: high
- Files:
  - core/src/main/kotlin/app/simplewallet/core/Recognition.kt:12-40 (no `"ins"` or `"tel"` key; `"home"` holds `internet vodafone telekom o2 1und1`)
  - core/src/main/kotlin/app/simplewallet/core/Model.kt:506-507 (both categories on for Spent by default)
  - core/src/main/kotlin/app/simplewallet/core/Recognition.kt:126-133 (exact matches are tried in text order, not by specificity)
- Problem:
  - Both built-in categories `ins` and `tel` are switched on, but the dictionary has **no words** for either.
  - "Telekom", "Vodafone" and "O2" are guessed as Home.
  - Missing words (no guess even with every category on): Versicherung, Haftpflicht, Allianz, HUK, Handyvertrag, Bahnticket, MVG, Primark, Brötchen, Glühwein, Trinkgeld, Weihnachtsmarkt. Kfz-Steuer and Kontoführung are only found when their switched-off categories are on.
  - Multi-word text is decided by the first word that matches: "Amazon Prime" → Shopping, because "amazon" is tried before "prime".
- Why it matters:
  - Insurance and phone bills are among the biggest recurring items.
  - The auto-category is the core of "simple" logging. Systematic misses mean manual corrections, which are learned only per exact text.
- Evidence: `QaRecognitionTest.spentGuesses` gives `bad=16 of 106`, e.g. `'Haftpflicht' -> - | allOn=null`, `'Versicherung' -> -`, `'HUK Coburg' -> -`, `'Allianz' -> -`, `'Handyvertrag' -> -`, `'Telekom' -> home`, `'Amazon Prime' -> shop`, `'Bahnticket' -> -`, `'MVG' -> -`, `'Primark' -> -`, `'Brötchen' -> -`.
- Fix:
  - Add `"ins"` (versicherung haftpflicht hausrat kfzversicherung krankenversicherung zusatzversicherung allianz huk ergo axa devk debeka signal iduna generali cosmos …) and `"tel"` (telekom vodafone o2 1und1 congstar aldi talk handy handyvertrag mobilfunk internet dsl glasfaser …), placed before `home`. Remove telecom words from `home`.
  - Match the joined pair ("amazonprime", "primevideo") before single words. The pair list already exists, so add "amazonprime".
  - Add the listed missing words.
  - Add a table-driven dictionary test, like `QaRecognitionTest`, to the repo.
- Benefit: Fewer manual corrections; category budgets that mean something.
- Complexity: S
- Dependencies: none
- Related: PROD-15, XC (area "Recognition dictionary quality" not covered)

### QA-3: Loading or restoring reads missing or mistyped sections and money fields as empty or 0 without counting them as skipped
- Category: Bugs
- Priority: LOW
- Status: Confirmed bug
- Confidence: high
- Files:
  - core/src/main/kotlin/app/simplewallet/core/Json.kt:118-132 (`optLong("opening")`; `.ifEmpty { Defaults.accounts }`)
  - core/src/main/kotlin/app/simplewallet/core/Json.kt:141 and siblings (`optJSONArray("txs")` and others: a missing array means an empty list)
  - core/src/main/kotlin/app/simplewallet/core/Json.kt:186 (`optJSONObject("settings") ?: JSONObject()`)
  - core/src/main/kotlin/app/simplewallet/core/Json.kt:91-94 (`looksLikeBackup`)
  - app/src/main/java/app/simplewallet/WalletViewModel.kt:97-99
- Problem: The partly-read protection (copy the file, then toast "%1$s entries couldn't be read") only fires when `Report.skipped > 0`. Many kinds of damage never increment `skipped`:
  - A missing or non-array `txs`, `owed`, `planned` or `goals` gives an empty list.
  - `accounts: []` or a missing `accounts` silently gives the 5 default accounts "Konto 1…". Every entry then points to an unknown account.
  - `opening: "abc"` gives 0.
  - A missing or non-object `settings` resets all settings, including currency and limit.
  - A missing `goals/*/acct` turns a savings-account goal into a buy goal.
  - `looksLikeBackup` accepts any JSON with `version` and an `accounts` array.
- Why it matters: The first save after such a load overwrites `wallet.json`, and `.bak` holds only the last good copy (PERF-2). A restore of a wrong file silently gives an empty wallet. The safety copy taken before a restore mitigates this, so the priority is low.
- Evidence: `QaJsonFuzzTest.brokenFiles`. Removing keys gives 23 paths with a silent money change and `skipped=0`, including `-/txs`, `-/accounts`, `-/accounts/0/opening`, `-/goals/1/acct`, `-/owed`, `-/planned`. Setting `str` gives the same, plus `/txs/0/acct`.
- Fix: Count a missing or wrong-typed top-level array or object as `skipped += 1` (or fail the read). Use `getLong` for `opening` and `openingSaved`, so a bad value skips the account. Make `looksLikeBackup` also require `txs` and `settings` and a numeric `nextId`.
- Benefit: Damage is reported and the original file is kept, rather than silently shrinking the wallet.
- Complexity: S
- Dependencies: none
- Related: SEC-4, SEC-9, DEBT-3, ARCH-4, CQ-11

### QA-4: Core tests run against a different org.json than the phone, so persistence tests can pass or fail for reasons the device doesn't share
- Category: Technical debt
- Priority: LOW
- Status: Potential risk
- Confidence: medium
- Files: core/build.gradle.kts:14-16, core/src/main/kotlin/app/simplewallet/core/Json.kt:115 (`str()` = `getString`)
- Problem: The JVM tests use `org.json:json:20240303`. In that library, `getString` on a non-string throws `JSONException`, and number parsing has its own rules. Android's built-in `org.json` coerces (`JSON.toString(value)`). Every `str()` call in `WalletJson.readReport` (enum names, ids, dates, currency) behaves differently in tests and on the phone. The device behaviour comes from Android's source, not from a run here: the app can't be run.
- Why it matters: Robustness and migration tests (including SEC-9 and my fuzzing) describe JVM behaviour. In the test, a number in `settings/language` rejects the whole file (24 such paths). On the phone the same file is probably read. A test can be green on the JVM and still crash or mis-read on the phone, or the other way round.
- Evidence: `QaJsonFuzzTest.brokenFiles`: `FUZZ set=num rejected:JSONException: 24 [/settings/outColor, /settings/language, /settings/limitMode, /settings/ratesDate, …]`.
- Fix: Use Android's implementation in tests: `testImplementation("com.vaadin.external.google:android-json:0.0.20131108.vaadin1")`, which is Android's org.json on Maven Central. Or run the persistence tests under Robolectric. Make `str()` explicit about types (`opt(k) as? String`) so both libraries agree.
- Benefit: Persistence tests prove what happens on the device.
- Complexity: S
- Dependencies: none
- Related: DEBT-1, DEBT-3, SEC-9

### QA-5: Nothing ever launches the app before it is published to the self-updater
- Category: Missing features
- Priority: LOW
- Status: Missing functionality
- Confidence: high
- Files: .github/workflows/build.yml:33-36 (`./gradlew --no-daemon :core:test :app:assembleRelease`), .github/workflows/build.yml:48-52 (publish "latest")
- Problem: CI compiles the app and runs the core tests only. It has no app unit tests (DEBT-1), no Robolectric `WalletViewModel` load and save test, and no emulator smoke test (start `MainActivity`, open the 4 tabs, add an entry, kill and restart, check that `wallet.json` still loads). Cloud sessions can't build `:app` either (section 0), so the first time a build ever runs is on the user's phone, through the self-updater.
- Why it matters:
  - R8 and minify problems surface only there: reflection, an org.json difference, Compose crashes on start, or a migration that throws on the real file. Examples are SEC-3 (a save crash) and SEC-4 (a silent drop into Setup).
  - The self-updater pushes every main build. One crash-on-start release locks the user out until the next build.
- Evidence: the workflow has a single build step; the repo has no `androidTest` or `app/src/test`.
- Fix: Add a CI job with `reactivecircus/android-emulator-runner`, running one instrumented test on the **release** variant: launch, load a stored fixture `wallet.json` (a 2-year file like the one `QaScenarioTest` produces), check that no Setup screen appears, add one entry, then restart. Publish "latest" only if it passes. Optionally add `:app:lintRelease`.
- Benefit: A broken release is caught before it reaches the only user's phone.
- Complexity: M
- Dependencies: none
- Related: DEBT-1, ARCH-9, SEC-5, SEC-3, SEC-4, RT-10

## Verification of round-1 claims

All seven were re-run with my own independent tests (`QaVerifyTest`), not by copying the round-1 tests.

| Id | Verdict | My output |
|---|---|---|
| LOG-1 | **Reproduced** | Giro 3.000 € with 2.500 € put aside; Put in 4.000 € gives `giro balance=-100000 saved=0 held=400000`. Extra check on the payday path: two salaries arriving in Tagesgeld with `payFrom=Giro` and 6.000 € per payday give `giro=-600000 held=900000 msgs=[payday|1|900000]`. The overdraft is reported to the user as a normal "went into a goal" message. |
| LOG-3 | **Reproduced** | `monthly target=10000 held=10000 reached=true buy target=100000 pay=1000 sources=[] accts=[Giro:EUR, Tagesgeld:EUR]`; `putIn after switch changed data=false`. In the 2-year scenario: 3 paydays silently lost, never caught up after switching back. |
| LOG-6 | **Reproduced** | Gym paused on 8 Dec for 1 month; on 3 Jan: `next=2027-01-20 pausedNext=2026-12-20 recurringOut=[] stillDue=3000 calendar=[Gym@2027-01-20]` |
| LOG-11 | **Reproduced** | `spent 25000->15000 otherIn 10000->0` after deleting Family & friends |
| PROD-1 | **Reproduced** | Put in 300 € gives `giro=270000 total=770000 held=30000`. Then Set balance to the bank's 3.000 € gives `total+held=830000 (real money 800000)`. Also confirmed in the scenario: without Set balance, money is conserved (I8 = 0 violations). |
| PROD-2 | **Reproduced** | `addOwed("Hans")`, then settle, gives `kind=IN cat=income countsAsIncome=true monthIncome=5000` |
| SEC-8 | **Reproduced** | `parse("200000000000000000")=1553255926290448384`. Also `parse("99999999999999999,99")=-8446744073709551617`: an overflow can even produce a **negative** amount. |

I also independently reproduced INT-1, RT-2 and XC-1 (backups and safety copies without history lose goal money) before I saw them in the round-2 reports. I'm not re-reporting it. Output: before `total=745000 held=55000`; scope 1 `held=15000`; scope 2 `held=0`; export without history (no month) `held=0`.

One piece of runtime evidence for SEC-5, ARCH-8 and RT-10: the live release 1.0.283 is signed with `CN=SimpleWallet` (sha256 `c07ff853…`), not with the committed `debug-shared.keystore` (`CN=Android Debug`, sha256 `38:EC:F5…`). The fallback was not used for this build. The risk those findings describe, a silent fallback on a future build, still stands.

## Disagreements

None. My runs support the cross-check's view that LOG-1 is a payday problem more than a manual Put in problem. Manual flows conserved money in all 3 × ~827 scenario steps, but payday filling overdrew Giro to −6.000 € with a success message.

## Not checked / limits

- **No runtime of the Android app.** AGP and the SDK are unreachable (dl.google.com 403; maven.google.com only redirects there). So nothing in `app/` was executed: Compose UI, `EntrySheet.save()`, `WalletViewModel` (Undo, `refreshDay`, save threading), Reminders, AppLock, Updater, StockPrices and rate fetching. My Undo invariant (I6) covers only the core snapshot semantics `vm.update` relies on, not the toast lifecycle.
- The APK was inspected statically only: manifest, signature, sizes, dex strings. I did not decompile the app code. I could not tell whether the bundled ML Kit and datatransport stack sends usage logs to Google.
- The scenario drives core functions the way the UI calls them, but reimplements the + sheet's maths for foreign amounts (from `EntrySheet.kt:161-167`) rather than running it.
- JSON fuzz results describe the JVM org.json, which differs from Android's (QA-4). Huge-number behaviour (`1e30`, `Long.MAX`) in particular may differ on the device.
- Not tested: Calendar and Charts beyond the scenario's indirect use, StockQuotes parsing, cash-pocket moves, KEEP mode beyond one run, shared recurring payments, and multi-year performance on a real phone.
