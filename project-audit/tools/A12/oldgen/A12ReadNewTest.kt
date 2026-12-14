package app.simplewallet.core
import org.json.JSONObject
import org.junit.Test
import java.io.File
/** Run inside an OLD tree: an older app version reading a backup written by 16f780a. */
class A12ReadNewTest {
    @Test fun readNew() {
        val ver = File("../VERSION_A12").readText().trim()
        val dir = File("/home/claude/repo/project-audit/evidence/A12/fixtures")
        val text = File(dir, "16f780a.json").readText()
        val newM = JSONObject(File(dir, "16f780a.metrics.json").readText())
        val sb = StringBuilder("old reader $ver on a 16f780a backup:\n")
        val r = try { WalletJson.readReport(text, A12GenBase.TODAY) } catch (e: Exception) { sb.appendLine("  THROWS $e"); null }
        if (r != null) {
            val m = A12Metrics.of(r.data, A12GenBase.TODAY)
            sb.appendLine("  skipped=${r.skipped} (app opens the recovery screen when > 0), txs ${r.data.txs.size} of ${newM.getInt("txCount")}")
            sb.appendLine("  total old-reader=${m.getLong("total")} vs new=${newM.getLong("total")}")
            for (k in newM.getJSONObject("accounts").keySet()) {
                val a = newM.getJSONObject("accounts").getJSONObject(k); val b = m.getJSONObject("accounts").optJSONObject(k)
                if (b == null || a.getLong("balance") != b.getLong("balance") || a.getLong("goalIn") != b.getLong("goalIn")) sb.appendLine("  account $k: balance new=${a.getLong("balance")} old=${b?.getLong("balance")} goalIn new=${a.getLong("goalIn")} old=${b?.getLong("goalIn")}")
            }
            val re = WalletJson.write(r.data)
            sb.appendLine("  re-saved by old version keeps: share=${re.contains("\"share\"")} sid=${re.contains("\"sid\"")} favs=${re.contains("\"favs\"")} refundOf=${re.contains("refundOf")} tags=${re.contains("\"tags\"")} trade=${re.contains("\"trade\"")} bills=${re.contains("\"bills\"")}")
        }
        File("/home/claude/repo/project-audit/evidence/A12/c2_old_reads_new_$ver.txt").writeText(sb.toString())
    }
}
