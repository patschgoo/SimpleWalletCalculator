package app.simplewallet.core

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Test
import java.io.File
import java.time.LocalDate

/** A12 audit C2: wallets written by OLD versions' writers, loaded by today's code. */
class A12MigrationTest {
    private val today = LocalDate.of(2026, 12, 14)
    private val dir = File("/home/claude/repo/project-audit/evidence/A12/fixtures")
    private val out = StringBuilder()
    private fun log(s: String) { out.appendLine(s); println(s) }

    private fun diff(path: String, a: Any?, b: Any?, sink: MutableList<String>) {
        when {
            a is JSONObject && b is JSONObject -> (a.keySet() + b.keySet()).sorted().forEach { k -> diff("$path.$k", a.opt(k), b.opt(k), sink) }
            a is Number && b is Number -> if (a.toLong() != b.toLong()) sink += "$path: old=$a new=$b"
            else -> if (a?.toString() != b?.toString()) sink += "$path: old=$a new=$b"
        }
    }

    @Test fun oldFixturesLoad() {
        for (ver in listOf("9f591de", "d5fe368", "b43b73c", "30732c0")) {
            val text = File(dir, "$ver.json").readText()
            val oldM = JSONObject(File(dir, "$ver.metrics.json").readText())
            val r = WalletJson.readReport(text, today)
            log("=== $ver: skipped=${r.skipped} txs=${r.data.txs.size} (old ${oldM.getInt("txCount")}) goals=${r.data.goals.size} favs=${r.data.favs.size}")
            val newM = A12Metrics.of(r.data, today)
            val diffs = mutableListOf<String>(); diff("", oldM, newM, diffs)
            log(if (diffs.isEmpty()) "  derived values: IDENTICAL" else "  derived value DIFFS:\n    " + diffs.joinToString("\n    "))
            // Idempotent: load -> save -> load -> save
            val w1 = WalletJson.write(r.data)
            val r2 = WalletJson.readReport(w1, today)
            val w2 = WalletJson.write(r2.data)
            log("  load->save->load: equalData=${r.data == r2.data} sameText=${w1 == w2} skipped2=${r2.skipped}")
            if (r.data != r2.data) {
                listOf("accounts", "categories", "txs", "recurring", "planned", "owed", "goals", "settings", "hidden", "inSorted", "nextId").forEach { f ->
                    val x = WalletData::class.java.getDeclaredField(f).apply { isAccessible = true }
                    if (x.get(r.data) != x.get(r2.data)) log("    field differs after 2nd load: $f")
                }
            }
            // Fields that were renamed/migrated
            val so = JSONObject(text).getJSONObject("settings")
            val s = r.data.settings
            log("  settings old: inColor=${so.optString("inColor")} goalAmts=${so.opt("goalAmts")} goalAmts2=${so.opt("goalAmts2")} limitRec=${so.opt("limitRec")} limitRec2=${so.opt("limitRec2")} monthStart=${so.opt("monthStart")}")
            log("  settings new: inColor=${s.inColor} goalAmounts=${s.goalAmounts} goalAmtColor=${java.lang.Long.toHexString(s.goalAmtColor)} limitCountsRecurring=${s.limitCountsRecurring} limitRecAsk=${s.limitRecAsk} monthStart=${s.monthStart} look=${s.lookStyle}")
            // Every tx field from the old file still present
            val oldTx = JSONObject(text).getJSONArray("txs")
            var lostFields = 0
            for (i in 0 until oldTx.length()) {
                val ot = oldTx.getJSONObject(i)
                val nt = JSONObject(w1).getJSONArray("txs").let { arr -> (0 until arr.length()).map { arr.getJSONObject(it) }.firstOrNull { it.getLong("id") == ot.getLong("id") } }
                if (nt == null) { log("  tx ${ot.getLong("id")} LOST"); lostFields++; continue }
                for (k in ot.keySet()) if (!nt.has(k)) { log("  tx ${ot.getLong("id")} lost field $k=${ot.get(k)}"); lostFields++ }
            }
            log("  tx fields lost on re-save: $lostFields")
            val oldTop = JSONObject(text).keySet(); val newTop = JSONObject(w1).keySet()
            log("  top-level keys dropped on re-save: ${oldTop - newTop}; added: ${newTop - oldTop}")
            val oldS = so.keySet(); val newS = JSONObject(w1).getJSONObject("settings").keySet()
            log("  settings keys dropped on re-save: ${(oldS - newS).sorted()}")
        }
        File("/home/claude/repo/project-audit/evidence/A12/c2_old_fixtures.txt").writeText(out.toString())
    }
}
