package app.simplewallet.core

import org.json.JSONObject
import java.time.LocalDate
import kotlin.math.max
import kotlin.math.min

/** Bills and coins of the main currency, counted per pocket. Values are in cents. */
object Cash {
    val BILLS get() = Money.currency.bills
    val COINS get() = Money.currency.coins
    /** The currency a cash account is counted in: its own, else the main one. */
    fun currencyOf(a: Account): CurrencyInfo = a.currency?.let { Currency.of(it) } ?: Money.currency
    /** Every piece of any currency: counts are kept even after switching currency. */
    val ALL: Set<Int> = Currency.ALL.flatMap { it.bills + it.coins }.toSet()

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
        // Only "Both" has two pockets; spending-only or savings-only cash keeps everything in its one pocket.
        val all = clean((spend.keys + saved.keys).associateWith { (spend[it] ?: 0) + (saved[it] ?: 0) })
        val sp = when (a.savings) { SavingsMode.PART -> clean(spend); SavingsMode.WHOLE -> emptyMap(); SavingsMode.NONE -> all }
        val sv = when (a.savings) { SavingsMode.PART -> clean(saved); SavingsMode.WHOLE -> all; SavingsMode.NONE -> emptyMap() }
        var out = Ops.updateAccount(d, a.copy(cashSpend = sp, cashSaved = sv, cashCountedOn = date))
        out = Ops.setBalance(out, accountId, total(sp) + total(sv), date)
        if (a.savings != SavingsMode.PART) return out
        // Goal money in this cash sits in the Set aside pocket too: only the rest is the plain saved part (pick 1B),
        // so a count never takes money out of a goal ([goalShort] asks first).
        val l = Ledger(out, date)
        val diff = max(0, total(sv) - l.nativeGoalIn(accountId)) - l.nativeSavedPart(accountId)
        if (diff != 0L) out = Ops.addTx(out, Ops.nativeTx(out, TxKind.SAVE, diff, if (diff > 0) "Cash put aside" else "Cash taken from savings", accountId, date)).first
        return out
    }

    /** Whether Count my cash starts from the last count (on) or from 0 (off). The saved counts stay either way. */
    fun setKeepCount(d: WalletData, accountId: String, keep: Boolean): WalletData {
        val a = d.accounts.firstOrNull { it.id == accountId && it.kind == AccountKind.CASH } ?: return d
        return if (a.cashKeepCount == keep) d else Ops.updateAccount(d, a.copy(cashKeepCount = keep))
    }

    /** The last count of both pockets together. */
    fun counted(a: Account): Cents = total(a.cashSpend) + total(a.cashSaved)

    /**
     * Saves an adjusted count. If it differs from the cash balance and [asEntry] is true, the difference becomes
     * a real entry first (less cash = "Cash spent" in Other, more = "Cash received"), so it shows in the budget;
     * otherwise it is a plain correction like [setCounts]. [categoryId]: what it was for (picked in the dialog).
     */
    fun saveCount(d: WalletData, accountId: String, spend: Map<Int, Int>, saved: Map<Int, Int>, asEntry: Boolean, date: LocalDate, categoryId: String? = null): WalletData {
        val a = d.accounts.firstOrNull { it.id == accountId && it.kind == AccountKind.CASH } ?: return d
        var out = d
        val diff = total(clean(spend)) + total(clean(saved)) - Ledger(d, date).nativeBalance(a.id)
        if (asEntry && diff != 0L) {
            val t = Ops.nativeTx(out, if (diff < 0) TxKind.OUT else TxKind.IN, kotlin.math.abs(diff), if (diff < 0) "Cash spent" else "Cash received", a.id, date)
            val cat = categoryId?.takeIf { c -> d.categories.any { it.id == c && (if (diff < 0) Cats.canSpend(it) else Cats.canReceive(it)) } }
            out = Ops.addTx(out, t.copy(categoryId = cat ?: if (diff < 0) "other" else MoneyIn.SALARY)).first
        }
        return setCounts(out, accountId, spend, saved, date)
    }

    /**
     * What this cash is for: spending only (NONE), savings only (WHOLE, locked) or both (PART, two pockets).
     * Counts move into the one pocket that is left; the balance stays the same.
     */
    fun setUse(d: WalletData, accountId: String, mode: SavingsMode, date: LocalDate): WalletData {
        val a = d.accounts.firstOrNull { it.id == accountId && it.kind == AccountKind.CASH } ?: return d
        if (a.savings == mode) return d
        var out = Ops.updateAccount(d, a.copy(savings = mode, locked = mode == SavingsMode.WHOLE))
        // Back to "both": nothing is set aside yet, so the saved part starts empty again.
        if (mode == SavingsMode.PART) {
            val saved = Ledger(out, date).nativeSavedPart(accountId)
            if (saved != 0L) out = Ops.addTx(out, Ops.nativeTx(out, TxKind.SAVE, -saved, "Cash taken from savings", accountId, date)).first
            return Ops.updateAccount(out, out.accounts.first { it.id == accountId }.copy(cashSpend = clean((a.cashSpend.keys + a.cashSaved.keys).associateWith { (a.cashSpend[it] ?: 0) + (a.cashSaved[it] ?: 0) }), cashSaved = emptyMap()))
        }
        // The last count moves into the one pocket that is left; the balance stays as it is.
        val all = clean((a.cashSpend.keys + a.cashSaved.keys).associateWith { (a.cashSpend[it] ?: 0) + (a.cashSaved[it] ?: 0) })
        val now = out.accounts.first { it.id == accountId }
        return Ops.updateAccount(out, if (mode == SavingsMode.WHOLE) now.copy(cashSpend = emptyMap(), cashSaved = all) else now.copy(cashSpend = all, cashSaved = emptyMap()))
    }

    /** Where bills are: the To spend pocket, the Set aside pocket, or outside this cash (a bank, a shop). */
    enum class Pocket { SPEND, SAVED }

    /**
     * Pieces from [from] that add up to exactly [amount], fewest big bills first; null when it can't be done.
     * [from] null = any bills and coins of the account's currency, as many as needed (money coming in).
     */
    fun pick(a: Account, from: Map<Int, Int>?, amount: Cents): Map<Int, Int>? {
        if (amount <= 0) return emptyMap()
        val cc = currencyOf(a)
        if (from == null) {
            var left = amount
            val out = HashMap<Int, Int>()
            for (v in (cc.bills + cc.coins).sortedDescending()) { val k = (left / v).toInt(); if (k > 0) { out[v] = k; left -= v.toLong() * k } }
            return if (left == 0L) out else null
        }
        val vals = from.filter { it.value > 0 }.keys.sortedDescending()
        val out = HashMap<Int, Int>()
        var steps = 0
        fun go(i: Int, left: Long): Boolean {
            if (left == 0L) return true
            if (i >= vals.size || ++steps > 20_000) return false
            val v = vals[i]
            for (k in minOf(from[v] ?: 0, (left / v).toInt()) downTo 0) {
                if (k > 0) out[v] = k else out.remove(v)
                if (go(i + 1, left - v.toLong() * k)) return true
            }
            out.remove(v)
            return false
        }
        return if (go(0, amount)) out.filterValues { it > 0 } else null
    }

    /** The counts of one pocket; a cash account with one pocket keeps everything in it. */
    private fun pocketOf(a: Account, p: Pocket): Map<Int, Int> = when (a.savings) {
        SavingsMode.PART -> if (p == Pocket.SAVED) a.cashSaved else a.cashSpend
        SavingsMode.WHOLE -> a.cashSaved
        SavingsMode.NONE -> a.cashSpend
    }

    private fun withPocket(a: Account, p: Pocket, m: Map<Int, Int>): Account = when (a.savings) {
        SavingsMode.PART -> if (p == Pocket.SAVED) a.copy(cashSaved = clean(m)) else a.copy(cashSpend = clean(m))
        SavingsMode.WHOLE -> a.copy(cashSaved = clean(m))
        SavingsMode.NONE -> a.copy(cashSpend = clean(m))
    }

    /**
     * Goal money moved [amount] in, out of or inside a cash account: its bill counts follow, so they keep matching
     * (pick 1B, "bills follow the goal"). [from]/[to] null = outside this cash. [pieces]: the bills the person picked;
     * none = the app picks them (fewest pieces). Counts only change once the cash was counted, and only when the
     * bills are really there; otherwise nothing changes and the next count sorts it out. No entries are made.
     */
    fun follow(d: WalletData, accountId: String, amount: Cents, from: Pocket?, to: Pocket?, pieces: Map<Int, Int>? = null): WalletData {
        var a = d.accounts.firstOrNull { it.id == accountId && it.kind == AccountKind.CASH } ?: return d
        if (amount <= 0 || !a.cashCounted || from == to) return d
        // One pocket only: moving between "pockets" changes nothing.
        if (a.savings != SavingsMode.PART && from != null && to != null) return d
        val src = from?.let { pocketOf(a, it) }
        val ps = pieces?.let { clean(it) }?.takeIf { total(it) == amount && (src == null || it.all { (v, k) -> (src[v] ?: 0) >= k }) }
            ?: pick(a, src, amount) ?: return d
        if (from != null) a = withPocket(a, from, pocketOf(a, from).toMutableMap().also { m -> ps.forEach { (v, k) -> m[v] = (m[v] ?: 0) - k } })
        if (to != null) a = withPocket(a, to, pocketOf(a, to).toMutableMap().also { m -> ps.forEach { (v, k) -> m[v] = (m[v] ?: 0) + k } })
        return Ops.updateAccount(d, a)
    }

    /**
     * Goal money that a count of the Set aside pocket ([saved]) leaves out: what goals hold in this cash (their
     * set-aside slices, and the saved part of a savings account goal kept here) minus what was counted there.
     * Above 0, the app asks which goal it came out of before saving the count. 0 when nothing is missing.
     */
    fun goalShort(d: WalletData, accountId: String, saved: Map<Int, Int>, date: LocalDate): Cents {
        val a = d.accounts.firstOrNull { it.id == accountId && it.kind == AccountKind.CASH && it.savings == SavingsMode.PART } ?: return 0
        val l = Ledger(d, date)
        val linked = d.goals.any { !it.done && Goals.isAccount(it) && it.accountId == a.id }
        val inGoals = l.nativeGoalIn(a.id) + if (linked) max(0, min(l.nativeSavedPart(a.id), l.nativeBalance(a.id))) else 0
        return max(0, inGoals - total(clean(saved)))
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
        // Counts change and the saved part follows; the balance stays as it is (cash spent since the last count is fine).
        var out = Ops.updateAccount(d, if (toSaved) a.copy(cashSpend = clean(newFrom), cashSaved = clean(newTo)) else a.copy(cashSpend = clean(newTo), cashSaved = clean(newFrom)))
        if (a.savings != SavingsMode.PART) return out
        val sum = total(moved)
        out = Ops.addTx(out, Ops.nativeTx(out, TxKind.SAVE, if (toSaved) sum else -sum, if (toSaved) "Cash put aside" else "Cash taken from savings", accountId, date)).first
        return out
    }
}
