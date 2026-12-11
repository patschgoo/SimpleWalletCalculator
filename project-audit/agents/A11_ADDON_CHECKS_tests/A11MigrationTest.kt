package app.simplewallet.core

import org.json.JSONObject
import org.junit.Test
import java.io.File
import java.time.LocalDate

/** A11 check 3: wallet.json written by older versions, loaded by today's core. */
class A11MigrationTest {
    val today: LocalDate = LocalDate.parse("2026-11-20")

    fun summary(w: WalletData): String {
        val l = Ledger(w, today)
        val sb = StringBuilder()
        for (a in w.accounts) sb.append("acct ${a.id} balance=${l.balance(a.id)} saved=${l.savedPart(a.id)} savings=${l.savingsOf(a.id)} locked=${a.locked} savings_mode=${a.savings} goalIn=${l.goalIn(a.id)} free=${l.free(a.id)}\n")
        sb.append("total ${l.total}\nspendable ${l.spendable}\nsavingsTotal ${l.savingsTotal}\nopenOwed ${l.openOwedCents}\nopenPlanned ${l.openPlannedCents}\n")
        sb.append("txs ${w.txs.size}\nhidden ${w.hidden.sorted()}\nlearned ${w.learned}\nrecurring ${w.recurring.size}\nplanned ${w.planned.size}\nowed ${w.owed.size}\n")
        for (g in w.goals) sb.append("goal ${g.id} ${g.name} progress=${Goals.progress(l, g)} pot=${g.potCents} held=${Goals.held(l, g)} monthly=${g.monthly} acct=${g.accountId} done=${g.done}\n")
        for (r in w.recurring) sb.append("rec ${r.id} ${r.name} ask=${r.ask} income=${r.income} next=${r.nextDate}\n")
        return sb.toString()
    }

    @Test fun migrate() {
        val report = StringBuilder()
        for (v in listOf("1","1b","2","3","4","5")) {
            val f = File("/tmp/A11-mig/v$v.json"); if (!f.exists()) continue
            val text = f.readText()
            val rep = WalletJson.readReport(text, today)
            val w1 = rep.data
            report.append("===== v$v skipped=${rep.skipped}\n").append(summary(w1))
            // Idempotent: second load of what today's core writes
            val t1 = WalletJson.write(w1)
            val w2 = WalletJson.read(t1, today)
            val t2 = WalletJson.write(w2)
            report.append("idempotent_text=${t1 == t2} data_equal=${w1 == w2}\n")
            if (w1 != w2) {
                if (w1.accounts != w2.accounts) report.append("  accounts differ\n")
                if (w1.txs != w2.txs) report.append("  txs differ: ${w1.txs.size} vs ${w2.txs.size}\n")
                if (w1.settings != w2.settings) report.append("  settings differ\n")
                if (w1.goals != w2.goals) report.append("  goals differ\n")
                if (w1.categories != w2.categories) report.append("  categories differ\n")
                if (w1.recurring != w2.recurring) report.append("  recurring differ\n")
                if (w1.inSorted != w2.inSorted) report.append("  inSorted differ ${w1.inSorted} vs ${w2.inSorted}\n")
            }
            // Settings kept: every old settings key whose value changed after load+write
            val oldS = JSONObject(text).getJSONObject("settings")
            val newS = JSONObject(t1).getJSONObject("settings")
            for (k in oldS.keys()) {
                val ov = oldS.opt(k).toString(); val nv = newS.opt(k)?.toString()
                if (ov != nv) report.append("  setting $k: old=$ov new=$nv\n")
            }
            // Accounts: old JSON fields vs new
            val oa = JSONObject(text).getJSONArray("accounts"); val na = JSONObject(t1).getJSONArray("accounts")
            for (i in 0 until oa.length()) { val o = oa.getJSONObject(i); val n = (0 until na.length()).map { na.getJSONObject(it) }.first { it.getString("id") == o.getString("id") }
                for (k in o.keys()) if (o.opt(k).toString() != n.opt(k)?.toString()) report.append("  account ${o.getString("id")} $k: old=${o.opt(k)} new=${n.opt(k)}\n") }
            // Categories: counted
            val oc = JSONObject(text).getJSONArray("categories").length()
            report.append("  categories old=$oc new=${w1.categories.size} learned=${w1.learned}\n")
        }
        File("/tmp/A11-out/migration.txt").writeText(report.toString())
    }
}
