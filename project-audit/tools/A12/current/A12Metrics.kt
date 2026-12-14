package app.simplewallet.core

import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.time.YearMonth

/** A12 audit: derived values that must survive a load with newer code. Uses only APIs present since 9f591de. */
object A12Metrics {
    fun of(d: WalletData, today: LocalDate): JSONObject {
        val l = Ledger(d, today)
        val o = JSONObject()
        o.put("total", l.total).put("totalOnToday", l.totalOn(today)).put("spendable", l.spendable).put("txCount", d.txs.size)
        o.put("accounts", JSONObject().also { m -> d.accounts.forEach { a ->
            m.put(a.id, JSONObject().put("balance", l.balance(a.id)).put("native", l.nativeBalance(a.id)).put("savedPart", l.savedPart(a.id))
                .put("goalIn", l.goalIn(a.id)).put("cashSpend", JSONObject(a.cashSpend.mapKeys { it.key.toString() })).put("cashSaved", JSONObject(a.cashSaved.mapKeys { it.key.toString() }))
                .put("stocks", l.stocksValue(a)).put("shown", l.shown(a.id)))
        } })
        o.put("goals", JSONObject().also { m -> d.goals.forEach { g -> m.put(g.id, JSONObject().put("held", Goals.held(l, g)).put("progress", Goals.progress(l, g))) } })
        o.put("owedLeft", d.owed.sumOf { l.owedLeft(it) })
        val ym = YearMonth.from(today)
        o.put("months", JSONObject().also { m -> listOf(ym, ym.minusMonths(1), ym.minusMonths(2)).forEach { y ->
            val s = l.monthStats(y)
            m.put(y.toString(), JSONObject().put("spent", s.spentCents).put("income", s.incomeCents).put("saved", s.savedCents).put("bills", s.billsCents).put("otherIn", s.otherInCents).put("n", s.txCount))
        } })
        return o
    }
}
