# A07 — Security & Reliability + Performance (round 4)

Agent A07 (pack cards A07 + A06), prefix `SEC`. Baseline `16f780a`. Findings JSON: `agents/A07_SECURITY_PERF.json` (12 findings, validated with `python3 -m json.tool`).

## Verification rungs reached

| Area | Rung | How |
|---|---|---|
| Partner merge, packet crypto, pairing text, pictures (core `Partner.kt`) | 3 | `tools/A07/A07PartnerSecTest.kt`, `A07FuzzTest.kt` run in `/tmp/audit-run/A07` |
| Locked backup format (core `BackupLock.kt`) | 3 | `A07ParseTest.backupLockEdges` |
| Bank notification parser, CSV export, bank CSV fuzz | 3 | `A07ParseTest`, `A07FuzzTest` |
| Core performance with big synthetic wallets | 3 (desktop JVM, not a phone) | `A07PerfTest` |
| PartnerSync (Nearby, Keystore, shared folder), DocVault, Receipts, BackupLockStore, BankNotifListener, Updater, manifest, widgets, QuickAdd, MainActivity | 5 (source only) | App cannot be built here |

Full core suite in my copy including my 16 probes: 351 tests, 0 failures (`evidence/A07/full-suite.txt`; baseline 335). Nothing was seen running on a phone.

## Findings (HIGH first)

| ID | Sev | Type | Conf | One line |
|---|---|---|---|---|
| SEC-001 | HIGH | DEFECT | HIGH | Unsharing an account → next sync moves all its entries into a new duplicate shared account; partner can delete/alter them |
| SEC-002 | HIGH | DEFECT | HIGH | Backups embed receipt photos without limit; every restore path refuses files > 20 MB → backup unrestorable after ~30-75 receipts |
| SEC-003 | MEDIUM | RISK | MEDIUM | Partner folder and auto-backup folder share one persisted grant; removing one cuts off the other |
| SEC-004 | MEDIUM | RISK | HIGH | Re-pairing after Remove / key loss duplicates the shared account on the joining phone, total counts it twice |
| SEC-005 | MEDIUM | RISK | HIGH | Exported MainActivity still acts on payPlanned / bills / quickAdd extras from any app (round 3 PERF-3 open, more actions now) |
| SEC-008 | MEDIUM | DEFECT | HIGH | Bank notification filter drops "Tankstelle", "Tanja" etc. (word-start `\btan`); gms notes with € become suggestions |
| SEC-006 | LOW | DEFECT | HIGH | One packet with a future clock freezes the shared budget; times/versions unchecked |
| SEC-007 | LOW | RISK | MEDIUM | QR with raw key not FLAG_SECURE; 4 pictures = 20 bits (collision in ~1 s); Nearby accepts by self-declared name |
| SEC-009 | LOW | DEFECT | HIGH | CSV formula neutralising skips account/category names |
| SEC-010 | LOW | RISK | HIGH | Locked backup: iter ≤ 0 header crashes Unlock; no rounds cap; 6-char passwords |
| SEC-011 | LOW | DESIGN_ISSUE | HIGH | Partner packet/merge on main thread, every onStop; first merge quadratic (2.9 s JVM at 18k shared) |
| SEC-012 | LOW | DESIGN_ISSUE | HIGH | Each of up to 18 widget providers re-parses wallet.json and redraws all |

Details, evidence, fixes and verification are in the JSON. Key points below.

## 1. Partner sharing (PR #96)

**What holds.** AES-256-GCM with a random 96-bit nonce per packet and a fixed AAD; tamper and wrong-key packets do not open (`tamperAndWrongKey`). The sender/recipient ids are inside the sealed text, so a reflected packet (`from == me`) is ignored and a packet for another phone is refused. Replaying an older packet (e.g. an old file put back in the shared folder) changes nothing (`replayOfOldPacketIsHarmless`: changed=0), because each item and tombstone carries a version and older ones are skipped. Packets from a removed partner can't open (new key on next pairing). A third phone advertising the same service id can't read or forge packets. Packets with malformed fields (5,000 mutations of an authentic packet) never threw (`packetShapeFuzz`). The key is stored AES-GCM-wrapped by a non-auth Keystore key in prefs `partner` and is not in `wallet.json` or backups. Nearby frames are capped at 20 MiB; folder reads use `runCatching` (also catches OOM).

**What breaks.**
- **SEC-001 (HIGH).** `apply()` treats any `<my id>:<n>` sid as "my entry n" and any unknown account sid as "a new shared account". After the owner switches an account to "Only on this phone", the partner's next packet still lists the account and all its entries, so the owner's phone creates `a3/Konto 1` and moves every entry of Konto 1 there (k1 balance −4920 → 0 in the test). With a shared folder this happens on the next app resume, without any tap. A partner deleting its copy deletes the owner's private entry; a crafted `gone` key reaches entries that were never shared. D-22 names exactly this class as a defect.
- **SEC-004.** Remove keeps the copied account and entries (pick 4A, intended). Pairing again issues new share ids, so the joiner gets a second copy: Anna's total −3420 → −6840 in the test. The same path is reached when the key can't be read (`PartnerKeys.get` returns null on any error and the page shows the fresh-pairing screen, whose buttons call `Partner.remove`).
- **SEC-006.** The shared budget is replaced only when `time > budgetAt`; one packet from a phone with a clock in the future freezes it.
- **SEC-007.** The 4 pictures guard against scanning the wrong phone by accident, not against a deliberate swap (20 bits; found in 0.6-1.0 s). The QR (raw key) has no FLAG_SECURE unless App lock + "Hide content in recent apps" are on. Nearby accepts the connection by endpoint name (the partner id, broadcast in clear) and ignores the authentication digits; the effect is a sync denial, not a data breach, because packets are sealed.
- Merge trust (key holder only): `ro`, `ver`, `amt`, account names/kinds/opening balances come from the packet unchecked. Local edits still win over a far-future `ver` (Lamport +1), but `Long.MAX_VALUE` would overflow that +1. Category ids unknown to the receiver fall back to "other" and, if the partner then edits the entry, the owner's category is overwritten (LWW). I count this as part of D-22's design (A12/A03 may want to look at the category fallback).

## 2. Locked backups, documents, receipts

- **BackupLock**: PBKDF2-HMAC-SHA256 600k, 16-byte salts per wrap, random 256-bit file key, AES-GCM with fresh IVs, recovery key 79 bits. Sound. Issues are robustness/policy only (SEC-010). Keystore loss: `backupText` throws, so no unlocked file is ever written by mistake; saves/auto backup report failure (good). The header and file key live only in prefs (not in Android backup), so a restored phone has no lock until it is set again: expected.
- **SEC-002**: the backup writer embeds receipts, the reader caps at 20,000,000 bytes. Measured with the real lock: 15 MB plain → 20 MB locked. Threshold in receipts depends on photo size (estimated 200-350 KB per 1600-px JPEG; not measured on a phone).
- **Documents (DocVault)**: Keystore key with user auth (10 s window, strong biometric or device credential, unlocked-device required), not invalidated by new fingerprints (intended); files in `noBackupFilesDir`; FLAG_SECURE while the form or viewer is shown; viewer closes on stop, on lock and after 60 s; camera temp file deleted after reading and at cold start; gallery originals trigger a warning. No finding. Residual: a plaintext camera file can survive in `cache/doccam` until the next cold start if the app crashes between capture and read.
- **Receipts**: `filesDir/receipts`, not in Android Auto Backup (rules include only `wallet.json`), restored names checked by `Tags.safeFile`. FileProvider is not exported and only grants cache paths (`exports/`, `updates/`, `doccam/`, `rcam/`).

## 3. Exported components and intents

All 18 widget receivers, `ReminderReceiver`, `UpdateReceiver`, `BackupSharedReceiver` are `exported=false`, so other apps cannot send `CALC_KEY` or update broadcasts. Every PendingIntent is `FLAG_IMMUTABLE` except the PackageInstaller status intent (explicit, must be mutable). `BankNotifListener` and `QuickTile` are exported only behind system bind permissions. The remaining hole is the exported `MainActivity` (SEC-005, round 3 PERF-3 still open, more actions added since).

## 4. Bank notifications (PR #93)

`sbn.packageName` is set by the system, so other apps cannot pose as a bank. Stored: key, app, amount, name, date in `filesDir/bank-notifs.json` (not in backups), newest 50, cleared when switched off. Nothing is booked without Add. SEC-008: the TAN/login filter matches at word start and drops fuel and person-to-person payments; `com.google.android.gms` is broad.

## 5. Updater (PR #67)

HTTPS only (redirects too), size checked against the release asset, `setAppPackageName(own package)`; Android itself refuses an APK signed with another key, so a swapped download cannot replace the app. The trust chain therefore equals the release signing key and who can publish `latest`: round 3 PERF-9 still applies unchanged (`app/build.gradle.kts` still falls back to `debug-shared.keystore`). `UPDATE_PACKAGES_WITHOUT_USER_ACTION` removes the user's last look at an update (D-24, intended).

## 6. App lock and hide amounts on new surfaces

Money widgets show "Unlock to see" when locked and dots with Hide amounts; calculator and Quick log show no amounts (D-18). Notifications (budget, reminders, bills) use `VISIBILITY_PRIVATE` with an amount-free public version when locked. Still open from round 3 PERF-12: the main strip widget keeps the title "Over budget in <month>" while locked (`Widget.shown`, title chosen from `over` regardless of `lock`). The partner QR screen is the only new sensitive screen without FLAG_SECURE (SEC-007).

## 7. Performance (measured, `evidence/A07/A07PerfTest.txt`)

Desktop JVM 21 on the audit host; expect a phone to be several times slower.

| Operation | 3 y × 6/day (6,582 entries, 687 KiB) | 10 y × 10/day (36,530, 3.8 MB) |
|---|---|---|
| WalletJson.read (each widget / receiver) | 38 ms | 236 ms |
| WalletJson.write | 33 ms | 152 ms |
| Ledger + HomeWidget.info | 3 ms | 2 ms |
| Ledger + 12 monthStats | 8 ms | 7 ms |
| Ledger.refundable (refund picker) | 3 ms | 3 ms |
| Favs.recent | 1.5 ms | 3 ms |
| Partner.packet (every onStop with folder) | 84 ms | 441 ms |
| Partner.apply, first sync | 108 ms | 2,904 ms (quadratic) |
| Backup.text | 34 ms | 142 ms |

Ledger work (refunds, favourites, month stats) is cheap. The cost is in parsing and in partner sync (SEC-011, SEC-012).

## 8. Things checked and not filed

Partner nonce reuse (none), AAD (constant, fine because ids are inside the sealed text), downgrade (`v` must be 1), bank CSV parser (20,000 fuzz inputs, no exception), pairing text fuzz (no exception), CSV title/note/tags neutralised, FileProvider scope, DocVault key parameters, widget receivers not exported, Quick log / calculator while locked (D-18).

## Could not verify

Anything that needs a phone: Nearby behaviour on Android 12-15, Keystore failure modes, SAF grant behaviour of Nextcloud/Drive providers (SEC-003 assumes the same tree URI for the same folder), real receipt JPEG sizes (SEC-002 threshold), real timings on a phone.

## Owner questions

1. When you switch an account back to "Only on this phone", should the partner's copy disappear on their phone, or stay as a frozen copy? (shapes the SEC-001 fix)
2. Do you pick the same cloud folder for weekly backups and for the partner file? (SEC-003)
3. How many receipt photos do you expect per month? (SEC-002 urgency)
4. Do you pay fuel or receive PayPal from people whose names start with "Tan…"? (SEC-008 urgency)

## Flags for other agents

- A12 (DATA): SEC-002 (backup size vs restore cap) and SEC-004 (re-pair duplicates) are backup/round-trip and partner-lifecycle issues; please include them in C3. Also the category fallback to "other" overwriting the owner's category when the partner edits an entry.
- A03 (LOGIC): SEC-001 changes balances (totals check); SEC-004 doubles the total; partner budget freeze (SEC-006).
- A01 (ARC/C6): round 3 PERF-12 widget title still says "Over budget" while locked.
