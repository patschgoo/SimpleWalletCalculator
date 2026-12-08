package app.simplewallet.core

import org.json.JSONObject
import java.time.LocalDate

/** Euro bills and coins, counted per pocket. Values are in cents. */
object Cash {
    val BILLS = listOf(500, 1000, 2000, 5000, 10000, 20000, 50000)
    val COINS = listOf(200, 100, 50, 20, 10, 5, 2, 1)
    val ALL = BILLS + COINS

    fun total(counts: Map<Int, Int>): Cents = counts.entries.sumOf { (v, n) -> v.toLong() * n }

    fun clean(counts: Map<Int, Int>): Map<Int, Int> = counts.filter { (v, n) -> v in ALL && n > 0 }

    fun toJson(counts: Map<Int, Int>): JSONObject = JSONObject().also { o -> clean(counts).forEach { (v, n) -> o.put(v.toString(), n) } }

    fun fromJson(o: JSONObject?): Map<Int, Int> {
        if (o == null) return emptyMap()
        val out = HashMap<Int, Int>()
        for (k in o.keys()) { val v = k.toIntOrNull() ?: continue; val n = o.optInt(k); if (v in ALL && n in 1..100_000) out[v] = n }
        return out
    }

    /**
     * Stores a new count of both pockets. The account balance becomes the counted total (a correction entry)
     * and its saved part becomes the saved pocket (a put-aside entry), so balance and count always agree.
     */
    fun setCounts(d: WalletData, accountId: String, spend: Map<Int, Int>, saved: Map<Int, Int>, date: LocalDate): WalletData {
        val a = d.accounts.firstOrNull { it.id == accountId && it.kind == AccountKind.CASH } ?: return d
        val sp = clean(spend); val sv = clean(saved)
        var out = Ops.updateAccount(d, a.copy(cashSpend = sp, cashSaved = sv, savings = SavingsMode.PART))
        out = Ops.setBalance(out, accountId, total(sp) + total(sv), date)
        val diff = total(sv) - Ledger(out, date).savedPart(accountId)
        if (diff != 0L) out = Ops.addTx(out, Tx(0, TxKind.SAVE, diff, if (diff > 0) "Cash put aside" else "Cash taken from savings", accountId, date)).first
        return out
    }

    /** Moves picked bills and coins from one pocket to the other. Only what is there can move. */
    fun move(d: WalletData, accountId: String, pieces: Map<Int, Int>, toSaved: Boolean, date: LocalDate): WalletData {
        val a = d.accounts.firstOrNull { it.id == accountId && it.kind == AccountKind.CASH } ?: return d
        val from = if (toSaved) a.cashSpend else a.cashSaved
        val to = if (toSaved) a.cashSaved else a.cashSpend
        val moved = clean(pieces).mapValues { (v, n) -> minOf(n, from[v] ?: 0) }.filterValues { it > 0 }
        if (moved.isEmpty()) return d
        val newFrom = from.toMutableMap().also { m -> moved.forEach { (v, n) -> m[v] = (m[v] ?: 0) - n } }
        val newTo = to.toMutableMap().also { m -> moved.forEach { (v, n) -> m[v] = (m[v] ?: 0) + n } }
        return if (toSaved) setCounts(d, accountId, newFrom, newTo, date) else setCounts(d, accountId, newTo, newFrom, date)
    }
}
