package app.simplewallet.core
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Test
import java.io.File
import java.time.LocalDate
/** A12 audit C2: a file or packet from a NEWER version (unknown fields, unknown enum values) read by 16f780a. */
class A12ForwardTest {
    @Test fun forward() {
        val today = A12GenBase.TODAY
        val sb = StringBuilder()
        val base = File("/home/claude/repo/project-audit/evidence/A12/fixtures/16f780a.json").readText()
        val o = JSONObject(base)
        o.put("futureTop", JSONObject().put("x", 1)).put("version", 2)
        o.getJSONObject("settings").put("futureSetting", true).put("inColor", "PURPLE").put("theme", "SEPIA")
        o.getJSONArray("accounts").getJSONObject(0).put("futureField", "x")
        o.getJSONArray("accounts").put(JSONObject().put("id", "loan1").put("name", "Kredit").put("kind", "LOAN").put("savings", "NONE").put("opening", -500000))
        o.getJSONArray("txs").getJSONObject(0).put("futureField", JSONArray().put(1))
        o.getJSONArray("txs").put(JSONObject().put("id", 99999).put("kind", "INTEREST").put("amt", 123).put("title", "Zinsen").put("acct", "k1").put("date", "2026-12-01"))
        o.getJSONObject("share").put("futureShare", 1)
        val r = WalletJson.readReport(o.toString(), today)
        sb.appendLine("newer wallet file: no crash, skipped=${r.skipped} (unknown TxKind -> skipped -> recovery screen), unknown AccountKind LOAN read as ${r.data.accounts.first { it.id == "loan1" }.kind}/${r.data.accounts.first { it.id == "loan1" }.savings}, inColor PURPLE -> ${r.data.settings.inColor}, share kept=${r.data.share != null}")
        // Newer partner packet: v=2 refused; v=1 with an unknown kind and extra fields
        var a = Partner.start(WalletData(accounts = listOf(Account("j", "J", openingCents = 1000)), categories = Defaults.categories), "A")
        a = Partner.setAccount(a, "j", true)
        val sid = a.accounts[0].shareId!!
        var b = Partner.join(WalletData(accounts = listOf(Account("x", "X")), categories = Defaults.categories), Partner.Pairing(a.share!!.me, ByteArray(32), "A"), "B")
        val p = JSONObject(Partner.packet(a, 1000, today).second)
        val v2 = Partner.apply(b, JSONObject(p.toString()).put("v", 2).toString(), 2000)
        p.getJSONArray("items").put(JSONObject().put("sid", "${a.share!!.me}:77").put("ver", 5).put("k", "INTEREST").put("amt", 5).put("acct", sid).put("date", "2026-12-01").put("title", "Zinsen"))
        p.put("futureBlock", JSONObject())
        val v1 = Partner.apply(b, p.toString(), 2000)
        sb.appendLine("newer packet v=2: error='${v2.error}'; v=1 with unknown kind: error=${v1.error} changed=${v1.changed}, unknown item silently skipped=${v1.data.txs.none { it.title == "Zinsen" }} (no message to the user)")
        println(sb); File("/home/claude/repo/project-audit/evidence/A12/c2_forward_compat.txt").writeText(sb.toString())
    }
}
