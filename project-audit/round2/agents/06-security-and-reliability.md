# Security & Reliability review (SEC)

Repo HEAD 08828b6. I read the code; I did not run anything on a device. Two throwaway tests are in my copy: `/tmp/sec-repo/core/src/test/kotlin/app/simplewallet/core/SecAuditTest.kt` and `SecAudit2Test.kt`.
I checked the published release APK `SimpleWallet-1.0.283.apk` from the GitHub "latest" release. Its v2 signing block holds the certificate `CN=SimpleWallet` (SHA-256 C0:7F:F8:53:…:12:F1, created 8 Dec 2026), not the committed debug key. So the private signing secret **is** in use today.

---

### SEC-1: Notification "Mark paid" can mark the WRONG planned payment, or do nothing (PendingIntent request-code clash)
- Category: Bugs
- Priority: HIGH
- Status: Likely (code reading plus hash arithmetic; not seen on a device)
- Confidence: high
- Files: app/src/main/java/app/simplewallet/Reminders.kt:93-94, :136-137, :147-148
- Problem: Each notification makes its "open" PendingIntent with `requestCode = tag.hashCode()` and its "Mark paid" PendingIntent with `requestCode = tag.hashCode() + 1`. Both point at `MainActivity` with no action and no data, so `Intent.filterEquals` treats them as equal (extras and flags don't count). Both use `FLAG_UPDATE_CURRENT`. Overdue tags are `"overdue:${id}"`. For two planned payments with consecutive ids (`p12`, `p13`, which is normal because one counter hands out all ids) the hashes differ by exactly 1: `"overdue:p12".hashCode() = 1636491447` and `"overdue:p13".hashCode() = 1636491448`. So the "Mark paid" intent of p12 and the "open" intent of p13 are the **same PendingIntent**, and whichever was created last wins:
  - p12 posted, then p13: p13's open intent replaces the extras with none. p12's "Mark paid" now only opens the app.
  - p13 posted, then p12 (for example p12's weekly re-reminder on a later day): tapping the **body of p13's notification** books **p12** as paid ("Marked paid: p12-name").
- Why it matters: Tapping a notification silently changes balances for a different payment. Two overdue planned payments created one after the other is an ordinary case.
- Evidence: `val code = tag.hashCode()` / `PendingIntent.getActivity(ctx, code, Intent(ctx, MainActivity::class.java)...` / `PendingIntent.getActivity(ctx, code + 1, Intent(ctx, MainActivity::class.java).putExtra(EXTRA_PAY_PLANNED, plannedId)...`; tag at :93 is `"overdue:${it.id}"`. Hash computed with Java's String.hashCode rule (31·h + c).
- Fix: Make each PendingIntent unique by intent identity, not just request code. Use `setAction("pay")` vs `setAction("open")` and `setData(Uri.parse("simplewallet://pay/$plannedId"))`, or one stable notification id per item with request codes in separate ranges (e.g. `id*4 + k`). Add a unit test over the tag-to-request-code mapping.
- Benefit: Notification actions always act on the payment shown.
- Complexity: S

### SEC-2: Any installed app can mark planned payments paid (exported MainActivity trusts the `payPlanned` extra)
- Category: Security
- Priority: MEDIUM
- Status: Likely
- Confidence: high
- Files: app/src/main/AndroidManifest.xml:37-46, app/src/main/java/app/simplewallet/MainActivity.kt:40, :92-106
- Problem: `MainActivity` has to be exported (it is the launcher). `handle(intent)` takes `payPlanned` from **any** intent that starts it and calls `Ops.payPlanned`. Planned ids are small, guessable counters (`p12`). With the app lock off (the default), or with "Mark paid without unlocking" on, the payment is booked at once. With the lock on, it is queued in `pendingPay` and booked as soon as the user next unlocks. Also, `removeExtra` only changes the in-memory intent. After process death, or a relaunch from Recents, Android hands back the original base intent with the extra still in it. If the user had undone that "Marked paid", it gets booked again (the `!done` guard only stops a double booking while the payment is still marked done).
- Why it matters: Another app can change the ledger (integrity), and a booking can come back after Undo.
- Evidence: `val id = i?.getStringExtra(PaymentReminders.EXTRA_PAY_PLANNED) ?: return` … `payNow(id)`. Repro: `adb shell am start -n app.simplewallet/.MainActivity --es payPlanned p12`.
- Fix: Send "Mark paid" through a **non-exported** BroadcastReceiver, or a non-exported trampoline activity. A PendingIntent runs with the app's identity, so it can reach non-exported components. Or add a random per-install token to the extra and check it. Ignore the extra when `savedInstanceState != null` or `FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY` is set.
- Benefit: Only the app's own notifications can book payments.
- Complexity: S

### SEC-3: A failed save (disk full, I/O error) crashes the app and the change is lost, with no message
- Category: Bugs
- Priority: MEDIUM
- Status: Likely
- Confidence: high
- Files: app/src/main/java/app/simplewallet/WalletViewModel.kt:329-343
- Problem: `set()` updates `data` in memory, then writes inside `viewModelScope.launch(io) { withContext(NonCancellable) { … } }` with no try/catch. If `FileOutputStream`, `sync()` or `copyTo` throws (for example `IOException: No space left on device`), nothing catches it. On Android, an uncaught exception in a `viewModelScope` coroutine crashes the process. Everything since the last good save is gone, and the next edit crashes again. A `wallet.json.tmp` can be left half-written (harmless). A smaller gap: the write runs after `update()` returns, so swiping the app away within milliseconds of a change can also lose it.
- Why it matters: This is a money ledger. A crash loop with silent loss of edits is the worst kind of failure to diagnose for a one-person app.
- Evidence: `FileOutputStream(tmp).use { out -> out.write(text.toByteArray()); out.fd.sync() }` with no surrounding try. Compare `makeSafetyCopy`, which wraps its write in `try { … } catch (_: Exception) {}`.
- Fix: Wrap the write in try/catch. On failure keep `data`, set a `saveFailed` state that shows a banner like "Couldn't save – phone storage full?", and retry on the next change or on resume. Optionally check `filesDir.usableSpace` first.
- Benefit: No crash loop; the user learns about the problem while the data is still in memory.
- Complexity: S

### SEC-4: Unreadable or partly-read wallet copies are kept but can't be reached; a failed load drops silently into first-run Setup
- Category: Logic problems
- Priority: MEDIUM
- Status: Likely
- Confidence: high
- Files: app/src/main/java/app/simplewallet/WalletViewModel.kt:84-106, :77
- Problem: (a) If `readReport` throws on both `wallet.json` and `.bak`, `load()` returns `WalletData.fresh(now)` (`setupDone=false`) and shows **no message**. The user sees the welcome/setup screen as if the app were new. The realistic trigger is not a cut-off file (saves are atomic) but a bug in a migration such as `MoneyIn.migrate`, `Cats.migrate` or `Goals.migrateMonthly`. Those run *outside* the per-entry try in `readReport`, so the same exception hits the `.bak` too. (b) The toast "entries couldn't be read · the original file is kept" points to `wallet.partly-read-*.json`, and the failure path keeps `wallet.unreadable-*.json`. Both sit in private `filesDir`, and nothing in the UI lists, exports or restores them (grep finds them only at :99 and :103). The skipped entries are gone with the next save.
- Why it matters: After an update with a migration bug, the user may think their data was wiped and set the app up again. Safety copies exist, but only under Settings › Backup, which they can't reach without finishing setup.
- Evidence: `catch (e: Exception) { file.copyTo(…"wallet.unreadable-…"); try { WalletJson.read(backup.readText(), now) } catch (_: Exception) { WalletData.fresh(now) } }`, with no toast in this branch.
- Fix: When the load fails, set a flag. The Setup screen should then show "Your wallet couldn't be opened – restore the latest safety copy?" with a one-tap restore of the newest `safety/` copy, or of the `.unreadable` file once a later version can read it. List the `wallet.unreadable-*` and `partly-read-*` files in "Restore an earlier copy", and allow exporting them. Run each migration inside its own try, so a failed migration still leaves the data unmigrated but readable.
- Benefit: A reader or migration bug no longer looks like data loss to the user.
- Complexity: M

### SEC-5: CI silently signs with the public debug key when the secret is missing; updater gives no pre-check
- Category: Security
- Priority: MEDIUM
- Status: Likely (the current release is correctly signed with the private key, checked on the downloaded APK)
- Confidence: high
- Files: app/build.gradle.kts:24-41, .github/workflows/build.yml:24-31, :48-56, app/debug-shared.keystore, .gitignore (`!app/debug-shared.keystore`), app/src/main/java/app/simplewallet/Updater.kt:84-101
- Problem: If `SIGNING_KEYSTORE_B64` is ever empty (secret deleted or renamed, repo forked or moved, workflow copied), the build falls back to `debug-shared.keystore` without saying so. The keystore is committed to a **public** repo with password `android`. On `main` that APK is published as release "latest". The in-app updater then offers it. Android rejects it ("App not installed", conflicting signature), and the usual way out is uninstall + reinstall, which **deletes wallet.json**. (A phone ever running a debug-signed build can also be "updated" by anyone with an APK signed with this public key.)
- Why it matters: A config slip turns into a data-loss trap, and nothing fails loudly.
- Evidence: `} else { storeFile = file("debug-shared.keystore"); storePassword = "android" …`; workflow `if [ -n "$KEYSTORE_B64" ]; then … fi` has no else.
- Fix: (1) In CI, `if [ -z "$KEYSTORE_B64" ] && [ "$GITHUB_REF" = refs/heads/main ]; then echo "::error::no signing key"; exit 1; fi`. Keep the debug-key fallback only for local and PR builds. (2) In `Updater.install`, call `PackageManager.getPackageArchiveInfo(file, GET_SIGNING_CERTIFICATES)` and compare with the installed app's signers. On mismatch, show "This update is signed differently – don't uninstall; make a backup first" and don't launch the installer. (3) Keep an offline copy of the release .jks; a GitHub secret can't be read back.
- Benefit: The public key can never reach users, and a bad release can't lead someone into uninstalling.
- Complexity: S

### SEC-6: Updater checks the download only by file size; cancel then re-download can write to the same file
- Category: Security
- Priority: LOW
- Status: Likely
- Confidence: medium
- Files: app/src/main/java/app/simplewallet/Updater.kt:60-80, :121-162
- Problem: The only check on what is installed is `out.length() == a.size`, where the size comes from the same GitHub API answer. There is no SHA-256 and no signer pre-check (see SEC-5). Android's same-signature rule is the real protection, and it is sound while the key stays private. The trust chain is therefore GitHub account + CI (see SEC-7). Also: `cancel()` calls `job.cancel()`, but the blocking `input.read` doesn't notice. `download()` then resets `stop = false`, so the old loop keeps writing to `SimpleWallet-<v>.apk` while the new download truncates and writes the same path. The result may be corrupt; the installer rejects it, and the user sees a confusing failure.
- Why it matters: Defence in depth for a component that installs code, plus an occasional failed update.
- Evidence: `if (a.size > 0 && out.length() != a.size) { out.delete(); null } else out`; `stop = false` in `download()` while the earlier IO thread is still in its read loop.
- Fix: Give each download its own token or file name (`…-${System.nanoTime()}.part`), and have the loop check its own cancelled flag. Publish a `.sha256` asset in CI (`sha256sum *.apk > …`) and check it before `install`. Add the signer check from SEC-5.
- Benefit: Clear errors and a second integrity check.
- Complexity: S

### SEC-7: CI supply chain: production signing key is used on every branch push, actions not pinned, write token on all events
- Category: Security
- Priority: LOW
- Status: Likely
- Confidence: medium
- Files: .github/workflows/build.yml:3-10, :16-22, :24-35, :41
- Problem: The workflow runs on `claude/**` pushes and same-repo PRs, decodes the **production** keystore every time, and uploads the signed APK as an artifact. The repo is public, so any signed-in GitHub user can download artifacts. Each one is a valid upgrade (higher versionCode) for the user's installed app. Third-party actions are pinned to moving tags (`@v4`) while signing secrets are in the job environment. `permissions: contents: write` applies to every event, though only the main publish step needs it.
- Why it matters: Anyone who compromises an action, or anyone with push access, gets a correctly signed APK of work-in-progress code. Fork PRs get no secrets, so outsiders can't trigger this.
- Evidence: `branches: ["main", "claude/**"]`, `pull_request:`, `uses: gradle/actions/setup-gradle@v4`, `permissions: contents: write`.
- Fix: Decode the keystore only `if: github.ref == 'refs/heads/main'`; branches sign with the debug key, which can't replace the installed app. Pin actions to commit SHAs. Set `permissions: contents: read` at the top and `contents: write` only on a separate publish job.
- Benefit: The signing key is only used for what gets released.
- Complexity: S

### SEC-8: `Money.parse` overflows silently on long typed numbers
- Category: Bugs
- Priority: LOW
- Status: Confirmed (test)
- Confidence: high
- Files: core/src/main/kotlin/app/simplewallet/core/Money.kt:160-180; callers with free text fields: app/src/main/java/app/simplewallet/ui/SetupScreen.kt:78, MoneyScreen.kt:411-412, GoalsUi.kt:273, RecurringScreen.kt:389, EntrySheet.kt:704
- Problem: `euros * 100 + c` is plain Long arithmetic. The keypad limits input to 7 digits, but text fields (Setup balances, trip budget, "to savings", goal pay) don't limit length.
- Why it matters: A slip of the finger on a pasted number gives a random huge positive or negative balance instead of an error.
- Evidence: `SecAuditTest.parseOverflowsSilently`: `Money.parse("200000000000000000") = 1553255926290448384` (expected null).
- Fix: `if (parts[0].length > 13) return null`, or use `Math.multiplyExact`/`addExact` in a try and return null on overflow. Cap the text field length too.
- Benefit: Input that makes no sense is refused.
- Complexity: S

### SEC-9: Restore accepts nonsense amounts and backups from a newer format
- Category: Logic problems
- Priority: LOW
- Status: Confirmed (test)
- Confidence: high
- Files: core/src/main/kotlin/app/simplewallet/core/Json.kt:91-94, :141-155, :169-171, :176-179
- Problem: `looksLikeBackup` needs only `version` and `accounts` and ignores the version number. A backup written by a newer app (`version: 2`, new fields) restores silently, and everything it doesn't know is dropped. Next to it, a regular entry with a negative or extreme `amt` is accepted (`getLong` with no bounds), and so are planned and owed amounts.
- Why it matters: Restoring a backup made on another phone running a newer build loses data quietly. A hand-edited or damaged backup can poison totals.
- Evidence: `SecAuditTest.importIgnoresVersion` fails (`version:99` is accepted). `importAcceptsNegativeAndHugeAmounts`: an `OUT` with `amt:-9223372036854775807` loads (`skipped=0`, `total=9223372036854775807`).
- Fix: In `looksLikeBackup`/`importText`, if `version > VERSION` show "This backup is from a newer SimpleWallet – update first". In `readReport`, `require(amt in 0..MAX_CENTS)` for OUT/IN/BILL/MOVE/LEND/REPAY, planned and owed (ADJ may be negative; give it a bound too), and count failures as skipped.
- Benefit: No silent partial restores.
- Complexity: S

### SEC-10: Live prices and rates are used with no sanity check; extreme values wrap the depot value
- Category: Security
- Priority: LOW
- Status: Confirmed (test)
- Confidence: medium
- Files: core/src/main/kotlin/app/simplewallet/core/StockQuotes.kt:54-68, core/src/main/kotlin/app/simplewallet/core/Model.kt:62, core/src/main/kotlin/app/simplewallet/core/Ledger.kt:103, app/src/main/java/app/simplewallet/WalletViewModel.kt:153-169
- Problem: Yahoo's API is unofficial. Any finite price above 0 overwrites every linked stock, typed prices included, and the same goes for any rate above 0 from frankfurter. `Stock.valueCents = Math.round(shares * priceCents)` saturates at Long.MAX, and `sumOf` over two such stocks wraps to a negative number. A more realistic failure is a wrong-currency or wrong-listing quote (e.g. a price ×100), which goes straight into net worth.
- Why it matters: Totals shown to the user depend on a third-party service with no guard rails.
- Evidence: `SecAuditTest.absurdQuoteOverflowsTotal`: two stocks × 10 shares at 1e18 give `priceCents=9223372036854775807`, `stocksValue=-2`.
- Fix: Refuse a quote that moves more than ×5 or ÷5 from the stored price (and say so in the toast), and cap `priceCents` (e.g. ≤ 10^11). Do the same for rates against the stored rate. Use saturating addition in `stocksValue`.
- Benefit: One bad answer can't wreck net worth.
- Complexity: S

### SEC-11: Lock-screen notifications and the recent-apps preview are protected only while the app lock is on
- Category: Security
- Priority: LOW
- Status: Likely
- Confidence: high
- Files: app/src/main/java/app/simplewallet/Reminders.kt:104, :126-130, :144-145; app/src/main/java/app/simplewallet/MainActivity.kt:59-62; app/src/main/java/app/simplewallet/AppLock.kt (prefs `secure`, `notifyAmounts`)
- Problem: `lockOn()` returns false whenever the app lock is off (the default). Then no `setPublicVersion` is set, and the default visibility shows "Tomorrow: Rent 1.200 €" in full on the lock screen if the system shows all content (the Android default). Likewise `FLAG_SECURE` is applied only when `lock.on && hideRecents`, so balances show in the recents thumbnail and in screenshots taken by other apps or tools.
- Why it matters: Amounts on a locked phone's screen are the most common leak in a money app, and most users never turn the app lock on.
- Evidence: `private fun lockOn(ctx) = … getBoolean("on", false) && … && !getBoolean("notifyAmounts", false)`; `if (vm.lock.on && vm.lock.hideRecents) window.addFlags(FLAG_SECURE)`.
- Fix: Always set `VISIBILITY_PRIVATE` plus a public version without the amount, unless the user turns "Amounts on lock screen" on (move that switch out from under App lock). Make "Hide in recent apps" independent of the PIN, or at least apply it when "Hide amounts" is on. Subjective: the settings count stays the same, only their dependency changes.
- Benefit: Privacy by default without needing a PIN.
- Complexity: S

### SEC-12: Auto Backup on Android 9-11 uploads wallet.json with no client-side-encryption requirement
- Category: Security
- Priority: LOW
- Status: Likely
- Confidence: medium
- Files: app/src/main/res/xml/backup_rules.xml:1-4, app/src/main/res/xml/data_extraction_rules.xml:1-9, app/src/main/AndroidManifest.xml:29-31
- Problem: On Android 12+, `data_extraction_rules.xml` correctly sets `disableIfNoEncryptionCapabilities="true"`. The `fullBackupContent` rules used on API 26-30 (minSdk is 26) have no `requireFlags="clientSideEncryption"`, so on those phones the whole ledger can go to Google Drive without end-to-end encryption (for example when no screen lock is set). The scope is fine: only `wallet.json`, no lock prefs, no safety copies.
- Why it matters: Behaviour differs from what Android 12+ users get; it only matters on old devices.
- Evidence: `<include domain="file" path="wallet.json" />` without `requireFlags`.
- Fix: `<include domain="file" path="wallet.json" requireFlags="clientSideEncryption" />`; add `deviceToDeviceTransfer` as a separate include if wanted.
- Benefit: The same privacy on every supported Android version.
- Complexity: S

### SEC-13: Backup files are plain JSON with full history, pile up in public Downloads, and are shared to chats unencrypted
- Category: Product improvements
- Priority: LOW
- Status: Suggestion (subjective)
- Confidence: medium
- Files: app/src/main/java/app/simplewallet/WalletViewModel.kt:403-444, app/src/main/java/app/simplewallet/ui/SettingsScreen.kt:535-555
- Problem: "Back up" adds a new `simplewallet-backup-<stamp>.json` to Downloads every time and never removes old ones. By default (`backupHistory=true`) each one holds every entry, the loyalty card numbers and learned words. "Send a backup" pushes the same plain file to Drive, mail or messengers. The app lock protects nothing here.
- Why it matters: The ledger ends up on shared storage and in chat histories. Files apps, "All files access" apps and cloud sync clients can all read it.
- Evidence: `put(MediaColumns.RELATIVE_PATH, DIRECTORY_DOWNLOADS)` with a new name each time; `Backup.text(data, today)`.
- Fix: Offer an optional backup password (AES-GCM, key from PBKDF2; the file stays `.json`-like with a header, and Restore asks for the password). At least keep only the newest N backups the app made in Downloads (MediaStore query on own entries).
- Benefit: A backup that is safe to share; less clutter.
- Complexity: M

### SEC-14: App lock details: 4-digit PIN, weak-class biometrics, lockout can be shortened by changing the clock, 10-minute grace after any picker
- Category: Security
- Priority: LOW
- Status: Likely
- Confidence: medium
- Files: app/src/main/java/app/simplewallet/AppLock.kt:45-47, :71-87, :102-108, :115-116; app/src/main/java/app/simplewallet/MainActivity.kt:64, :76
- Problem: The design is sound overall: salted PBKDF2 with 20k iterations, a constant-time compare, back-off that survives a restart, and nothing drawn while locked (App.kt:261). Small gaps: (a) the PIN is 4 digits, so 10^4 offline guesses are trivial for anyone who can read the `lock` prefs (root or a debug build); (b) `BIOMETRIC_WEAK` accepts Class-2 face unlock (2D camera on many phones); (c) the remaining wait after a restart comes from wall-clock `waitWall`, so moving the clock forward and restarting skips it; (d) any file picker, share sheet or installer grants `max(afterSec, 600)` s grace, so leaving through the share sheet keeps the app unlocked for 10 minutes.
- Why it matters: Each gap is small; together they make the lock a casual-snooping guard, which is probably what's intended.
- Evidence: `PBEKeySpec(pin.toCharArray(), salt, 20_000, 256)`; `.setAllowedAuthenticators(BIOMETRIC_WEAK)`; `graceSec = if (ownScreen) maxOf(afterSec, 600) else afterSec`.
- Fix: Allow 6 digits as an option. Use `BIOMETRIC_STRONG`, falling back to WEAK only if the user agrees. Cap the picker grace at 2 min, or end it when the app gets focus back. Optionally protect the hash with an Android Keystore HMAC key so the prefs alone can't be brute-forced.
- Benefit: A stronger lock at almost no UX cost.
- Complexity: S

### SEC-15: Heavy file and JSON work on the main thread (risk of ANRs on a long-used wallet)
- Category: Performance
- Priority: LOW
- Status: Likely
- Confidence: medium
- Files: app/src/main/java/app/simplewallet/WalletViewModel.kt:43, :84-106, :260 & :279, :331, :403-411, :417-444, :447-465; app/src/main/java/app/simplewallet/ui/SettingsScreen.kt:705-716
- Problem: The main thread does all of the following: loading and parsing the whole wallet (and copying files) in the VM constructor; `WalletJson.write` on every change; `Backup.text`, with a full `Ledger` for history-less copies, in `makeSafetyCopy` from `refreshDay()` on every `onResume` when a copy is due; `exportFile`, `saveToDownloads` and `saveTo`; reading up to 20 MB from the picker; and parsing plus `processRecurring` during restore.
- Why it matters: Fine at today's size. After years of entries, or with a big backup, the app could hit an ANR right during a restore, which is the worst moment for one.
- Evidence: `var data: WalletData by mutableStateOf(load())`; `val text = app.simplewallet.core.Backup.text(…)` before `launch(io)`; `rememberBackupPicker` reads inside the activity-result callback (main).
- Fix: Move the serialization in `makeSafetyCopy` into the `io` launch. Run export, restore read and parse on `Dispatchers.IO` with a small progress state. Load asynchronously behind the splash.
- Benefit: Smooth on large data.
- Complexity: M

---

## Checked and OK (not findings)
- FileProvider is not exported; `file_paths.xml` exposes only `cache/exports/` and `cache/updates/`; share uses a one-off read grant. `BackupSharedReceiver` is not exported (its mutable PendingIntent is explicit).
- Cloud/device-transfer backup includes only `wallet.json` (PIN prefs, safety copies and drafts excluded); Android 12+ cloud backup requires E2E encryption.
- The save path is atomic (tmp + fsync + rename, with `.bak` of the previous version) on a single-thread dispatcher; the reminder and stock receivers only *read* wallet.json.
- `readReport` skips bad entries one by one and clamps dates, `every`, fee and rates; my test with orphan account, category and goal references, and with recurring from 1900, did not crash (`SecAudit2Test`; the 1000-step guard limits backfill to 1000 bookings per open).
- All network calls run on `Dispatchers.IO` or a background thread with 8-30 s timeouts; the updater follows only https redirects and only https asset URLs.
- Restore and safety-copy restore both ask first and take a "before-restore" safety copy; Delete all data makes one too.
- Division-by-zero spots checked (`pace`, `perMonth`, recurring monthly with `every` ≥ 1, rate ≤ 0 guarded).

## Not checked / limits
- Nothing was run on a device or emulator. The app module can't be built here, so SEC-1/2/3/11/14 come from code reading (SEC-1 hash adjacency computed by hand with Java's String.hashCode rule).
- I couldn't see the repo's Actions secrets settings (proxy blocks that API); signing status was inferred from the published APK's certificate only.
- I did not audit `PayCards` barcode scanning (Play Services scanner) or every `!!` in the UI files beyond the obvious ones (those looked guarded).
- No dependency CVE scan (no network access to Maven here).
