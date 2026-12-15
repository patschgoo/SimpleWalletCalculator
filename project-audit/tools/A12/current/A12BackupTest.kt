package app.simplewallet.core

import org.json.JSONObject
import org.junit.Test
import java.io.File
import java.time.LocalDate
import java.time.YearMonth

/** A12 audit C3: every backup mode -> restore -> compare derived values. Drives core Backup/WalletJson/BackupLock. */
class A12BackupTest {
    private val today = A12GenBase.TODAY
    private val out = StringBuilder()
    private fun log(s: String) { out.appendLine(s); println(s) }

    fun rich(): WalletData {
        var d = A12Extras.apply(A12GenBase.build())
        // Travel on, a receipt name, a hidden planned item, a card with debt (already), partner state with entries.
        d = d.copy(settings = d.settings.copy(travelMode = true, travelStartDate = today.minusDays(5), backupHistory = true))
        d = d.copy(txs = d.txs.map { if (it.title == "Zalando") it.copy(photo = "r1765000000000.jpg") else it }, hidden = d.hidden + "p:${d.planned.first().id}")
        d = Partner.setAccount(Partner.start(d, "Pat"), "k1", true)
        d = Partner.setCategory(d, "groc", true)
        d = Partner.packet(d, 1_765_000_000_000L, today).first
        // Cash goal Set aside with bills (cash follows goal money, D-13)
        return d
    }

    private fun m(d: WalletData) = A12Metrics.of(d, today)
    private fun diff(path: String, a: Any?, b: Any?, sink: MutableList<String>) {
        when {
            a is JSONObject && b is JSONObject -> (a.keySet() + b.keySet()).sorted().forEach { k -> diff("$path.$k", a.opt(k), b.opt(k), sink) }
            a is Number && b is Number -> if (a.toLong() != b.toLong()) sink += "$path: before=$a after=$b"
            else -> if (a?.toString() != b?.toString()) sink += "$path: before=$a after=$b"
        }
    }

    @Test fun roundTrips() {
        val d = rich()
        val before = m(d)
        val ym = YearMonth.from(today).toString()
        val modes = listOf(
            "Everything (scope 0 / backupHistory on)" to Backup.text(d, today, 0),
            "This month (scope 1 / history off + keep month)" to Backup.text(d.copy(settings = d.settings.copy(backupHistory = false, backupMonth = true)), today),
            "Balances (scope 2 / history off, month off)" to Backup.text(d.copy(settings = d.settings.copy(backupHistory = false, backupMonth = false)), today),
            "safety scope 1" to Backup.text(d, today, 1),
            "safety scope 2" to Backup.text(d, today, 2)
        )
        for ((name, text) in modes) {
            val r = WalletJson.readReport(text, today)
            val after = m(r.data)
            val diffs = mutableListOf<String>(); diff("", before, after, diffs)
            // Expected to differ in partial modes: txCount, past months' stats (history removed).
            val unexpected = diffs.filter { !it.startsWith(".txCount") && !(it.startsWith(".months.") && !it.startsWith(".months.$ym")) }
            log("=== $name: skipped=${r.skipped} txs ${d.txs.size}->${r.data.txs.size} share kept=${r.data.share != null} (stamps ${r.data.share?.stamps?.size})")
            log("  differences other than history: " + (if (unexpected.isEmpty()) "none" else "\n    " + unexpected.joinToString("\n    ")))
            val idem = WalletJson.write(WalletJson.read(WalletJson.write(r.data), today)) == WalletJson.write(r.data)
            log("  restored->save->load idempotent: $idem")
            val dangling = r.data.txs.filter { t -> t.refundOf != null && r.data.txs.none { it.id == t.refundOf } }
            if (dangling.isNotEmpty()) log("  refunds pointing to a purchase not in the backup: ${dangling.map { it.title }}")
            val txt = text
            log("  contains: share=${txt.contains("\"share\"")} photo-name=${txt.contains("r1765000000000.jpg")} documents-flag=${JSONObject(txt).getJSONObject("settings").has("documents")} abUri=${JSONObject(txt).getJSONObject("settings").has("abUri")}")
            // Deleting the cash goal after restore: does the cash count come back the same as without the backup?
            val buy = d.goals.first { it.name == "Urlaub" }.id
            val delFull = Goals.delete(d, buy, today); val delRest = Goals.delete(r.data, buy, today)
            fun cash(x: WalletData) = x.accounts.first { it.id == "cash" }.let { "${it.cashSpend}/${it.cashSaved} bal=${Ledger(x, today).nativeBalance("cash")}" }
            log("  delete goal 'Urlaub' afterwards: original ${cash(delFull)} | restored ${cash(delRest)} | total ${Ledger(delFull, today).total} vs ${Ledger(delRest, today).total}")
        }
        // Old backup (C2 fixture) restored through the same import path the app uses (processRecurring/processCards after read)
        for (ver in listOf("9f591de", "30732c0")) {
            val text = File("/home/claude/repo/project-audit/evidence/A12/fixtures/$ver.json").readText()
            val r = WalletJson.readReport(text, today)
            val d0 = Ops.processCards(Ops.processRecurring(r.data, today), today)
            log("=== restore old $ver backup via import path: skipped=${r.skipped}, new entries booked on import=${d0.txs.size - r.data.txs.size}, total ${Ledger(r.data, today).total} -> ${Ledger(d0, today).total}")
        }
        lockChecks()
        File("/home/claude/repo/project-audit/evidence/A12/c3_backup_roundtrip.txt").writeText(out.toString())
    }

    private fun lockChecks() {
        log("\n=== BackupLock (core) ===")
        val plain = Backup.text(rich(), today, 0)
        val s = BackupLock.create("geheim123", iterations = 1000)
        val locked = BackupLock.lock(plain, s.header, s.fileKey, "2026-12-14T10:00:00")
        log("  isLocked=${BackupLock.isLocked(locked)} looksLikeBackup(locked)=${WalletJson.looksLikeBackup(locked)}")
        log("  right password -> same text: ${BackupLock.open(locked, "geheim123") == plain}")
        log("  wrong password -> ${BackupLock.open(locked, "falsch")}")
        log("  recovery key -> same text: ${BackupLock.open(locked, s.recoveryKey.lowercase().replace("-", " ")) == plain}")
        val o = JSONObject(locked); val data = o.getString("data")
        val flipped = data.substring(0, 40) + (if (data[40] == 'A') 'B' else 'A') + data.substring(41)
        log("  tampered data -> ${BackupLock.open(o.put("data", flipped).toString(), "geheim123")}")
        log("  truncated file -> ${BackupLock.open(locked.take(locked.length / 2), "geheim123")}")
        log("  truncated data field -> ${BackupLock.open(JSONObject(locked).put("data", data.take(data.length / 2)).toString(), "geheim123")}")
        log("  'made' changed (not authenticated) -> opens=${BackupLock.open(JSONObject(locked).put("made", "2020-01-01T00:00:00").toString(), "geheim123") != null}")
        for (iter in listOf(0, -5)) {
            val bad = JSONObject(locked).also { it.getJSONObject("lock").put("iter", iter) }.toString()
            val res = runCatching { BackupLock.open(bad, "geheim123") }
            log("  header iter=$iter -> ${res.exceptionOrNull()?.let { "THROWS " + it.javaClass.simpleName + ": " + it.message } ?: "returns " + res.getOrNull()?.take(10)}")
        }
        // changePassword: old files open with the old password, new files with the new one; recovery key opens both
        val h2 = BackupLock.changePassword(s.header, s.fileKey, "neu456789")
        val locked2 = BackupLock.lock(plain, h2, s.fileKey, "2026-12-15T10:00:00")
        log("  after password change: old file/old pw=${BackupLock.open(locked, "geheim123") != null} new file/new pw=${BackupLock.open(locked2, "neu456789") != null} new file/old pw=${BackupLock.open(locked2, "geheim123") != null} recovery on new=${BackupLock.open(locked2, s.recoveryKey) != null}")
    }
}
