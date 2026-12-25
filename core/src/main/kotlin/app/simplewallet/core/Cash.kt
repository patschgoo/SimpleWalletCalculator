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
        var out = Ops.updateAccount(d, a.copy(cashSpend = sp, cashSaved = sv, cashCountedOn = date, cashGuessed = false))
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
        return pickFrom(from, amount)
    }

    /** Pieces from [from] that add up to exactly [amount] (fewest big bills first); null when it can't be done. */
    private fun pickFrom(from: Map<Int, Int>, amount: Cents): Map<Int, Int>? {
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

    // ---------- bills on every cash entry (12 Dec picks: 1-6 A, 7 C) ----------

    /** Which cash accounts an entry touches and which way: +1 money comes in, -1 it goes out. */
    fun sides(d: WalletData, t: Tx): List<Pair<Account, Int>> {
        fun cash(id: String?) = d.accounts.firstOrNull { it.id == id && it.kind == AccountKind.CASH }
        return when (t.kind) {
            TxKind.OUT, TxKind.LEND, TxKind.BILL -> listOfNotNull(cash(t.accountId)?.let { it to -1 })
            TxKind.IN, TxKind.REPAY -> listOfNotNull(cash(t.accountId)?.let { it to 1 })
            TxKind.MOVE -> listOfNotNull(cash(t.accountId)?.let { it to -1 }, cash(t.toAccountId)?.let { it to 1 })
            else -> emptyList()
        }
    }

    /** The cash account an entry's bills are picked for: where money comes in, else where it goes out. */
    fun sideOf(d: WalletData, t: Tx): Pair<Account, Int>? = sides(d, t).let { s -> s.firstOrNull { it.second > 0 } ?: s.firstOrNull() }

    /** What the entry is worth in [a]'s own currency (its bills are in that currency). */
    fun nativeAmount(d: WalletData, t: Tx, a: Account): Cents {
        val cur = a.currency?.takeIf { it != d.settings.currency } ?: return kotlin.math.abs(t.amountCents)
        return kotlin.math.abs(listOfNotNull(t.fx, t.toFx).firstOrNull { it.code == cur }?.cents ?: t.amountCents)
    }

    /**
     * The entry's bills go into (or out of) the counted cash: [sign] +1 when it is booked, -1 when it goes away
     * (deleted, or replaced by an edit). Bills land in and leave the To spend pocket. Counts never go below 0.
     */
    fun applyBills(d: WalletData, t: Tx, sign: Int): WalletData {
        val b = t.bills ?: return d
        if (b.paid.isEmpty() && b.change.isEmpty()) return d
        var out = d
        for ((a0, dir) in sides(d, t)) {
            val a = out.accounts.first { it.id == a0.id }
            val m = pocketOf(a, Pocket.SPEND).toMutableMap()
            b.paid.forEach { (v, k) -> m[v] = max(0, (m[v] ?: 0) + k * dir * sign) }
            b.change.forEach { (v, k) -> m[v] = max(0, (m[v] ?: 0) - k * dir * sign) }
            out = Ops.updateAccount(out, withPocket(a, Pocket.SPEND, m))
        }
        return out
    }

    /**
     * The bills the app expects for [amount] going [dir] (+1 in, -1 out) in cash [a]: money in comes in the fewest
     * pieces; money out is paid exactly from To spend when it can be, else with the smallest set of pieces that
     * covers it and the change back in the fewest coins. Null when To spend can't pay it.
     */
    fun guess(a: Account, amount: Cents, dir: Int): CashBills? {
        if (amount <= 0) return CashBills()
        if (dir > 0) return pick(a, null, amount)?.let { CashBills(paid = it) }
        val have = pocketOf(a, Pocket.SPEND)
        pick(a, have, amount)?.let { return CashBills(paid = it) }
        if (total(have) < amount) return null
        // Cover it with as little extra as possible (the till gives the rest back), fewest pieces for that sum.
        val paid = cover(have, amount) ?: return null
        val over = total(paid) - amount
        val change = pick(a, null, over) ?: return null
        return CashBills(paid = clean(paid), change = change)
    }

    /** The pieces from [have] whose sum is the smallest one at or above [amount]. */
    private fun cover(have: Map<Int, Int>, amount: Cents): Map<Int, Int>? {
        val vals = have.filter { it.value > 0 }.keys
        if (vals.isEmpty()) return null
        val limit = amount + vals.max()
        val units = vals.sumOf { v -> min(have[v]!!.toLong(), amount / v + 1) }
        if (limit > 2_000_000 || limit * units > 60_000_000) return greedyCover(have, amount)
        val reach = BooleanArray((limit + 1).toInt()); reach[0] = true
        for (v in vals) repeat(min(have[v]!!.toLong(), amount / v + 1).toInt()) {
            for (x in limit.toInt() downTo v) if (!reach[x] && reach[x - v]) reach[x] = true
        }
        val best = (amount..limit).firstOrNull { reach[it.toInt()] } ?: return greedyCover(have, amount)
        return pickFrom(have, best) ?: greedyCover(have, amount)
    }

    private fun greedyCover(have: Map<Int, Int>, amount: Cents): Map<Int, Int>? {
        val left = have.toMutableMap()
        val paid = HashMap<Int, Int>()
        var rest = amount
        while (rest > 0) {
            val avail = left.filter { it.value > 0 }.keys
            val v = avail.filter { it >= rest }.minOrNull() ?: avail.maxOrNull() ?: return null
            paid[v] = (paid[v] ?: 0) + 1; left[v] = left[v]!! - 1; rest -= v
        }
        for (v in paid.keys.sorted()) while ((paid[v] ?: 0) > 0 && total(paid) - v >= amount) paid[v] = paid[v]!! - 1
        return clean(paid)
    }

    /** The app's guess for an entry that was booked without anyone there (recurring, Coming up), to check on Home. */
    fun guessFor(d: WalletData, t: Tx): CashBills? {
        val (a, dir) = sideOf(d, t) ?: return null
        if (!a.cashCounted) return null
        val amount = nativeAmount(d, t, a)
        val b = (lastSame(d, a, t.title, amount, dir, t.id)?.bills ?: guess(a, amount, dir))?.copy(mark = BillsMark.GUESS)
            ?: return CashBills(mark = BillsMark.NONE)
        return if (d.settings.guessMode == GuessMode.TRUST) b.copy(mark = BillsMark.OK) else b
    }

    /**
     * The latest checked entry like this one (same name, same cash, same way, same amount) whose bills fit again:
     * the app reuses how you paid last time (pick 5A), e.g. always 20 € + 5 € for the haircut.
     */
    fun lastSame(d: WalletData, a: Account, title: String, amount: Cents, dir: Int, exceptId: Long = -1): Tx? {
        val name = title.trim().lowercase()
        if (name.isEmpty() || amount <= 0) return null
        val have = pocketOf(a, Pocket.SPEND)
        return d.txs.asSequence()
            .filter { it.id != exceptId && it.bills?.mark == BillsMark.OK && it.bills.paid.isNotEmpty() && it.title.trim().lowercase() == name }
            .sortedWith(compareByDescending<Tx> { it.date }.thenByDescending { it.id })
            .firstOrNull { t ->
                val b = t.bills!!
                val side = sides(d, t).firstOrNull { it.first.id == a.id }
                side != null && side.second == dir && nativeAmount(d, t, a) == amount &&
                    total(b.paid) - total(b.change) == amount && (dir > 0 || b.paid.all { (v, k) -> (have[v] ?: 0) >= k })
            }
    }

    /** Entries in [after] whose bills the app has just guessed (new, or guessed again): to confirm in the pop-up (pick 1A). */
    fun newGuesses(before: WalletData, after: WalletData): List<Tx> {
        val was = before.txs.associateBy { it.id }
        return after.txs.filter { t -> t.bills?.mark == BillsMark.GUESS && was[t.id]?.bills?.mark != BillsMark.GUESS }.sortedBy { it.id }
    }

    /** Bills that moved in one cash account without anyone picking them: [spend] and [saved] are signed counts per piece. */
    data class Shift(val accountId: String, val spend: Map<Int, Int>, val saved: Map<Int, Int>)

    /** How the counted pockets changed from [before] to [after] (goal Keep, goals filling by themselves: pick 6A). */
    fun shifts(before: WalletData, after: WalletData): List<Shift> = after.accounts.mapNotNull { a ->
        if (a.kind != AccountKind.CASH || !a.cashCounted) return@mapNotNull null
        val b = before.accounts.firstOrNull { it.id == a.id && it.cashCounted } ?: return@mapNotNull null
        fun diff(x: Map<Int, Int>, y: Map<Int, Int>) = (x.keys + y.keys).associateWith { (y[it] ?: 0) - (x[it] ?: 0) }.filterValues { it != 0 }
        val sp = diff(pocketOf(b, Pocket.SPEND), pocketOf(a, Pocket.SPEND)); val sv = if (a.savings == SavingsMode.PART) diff(pocketOf(b, Pocket.SAVED), pocketOf(a, Pocket.SAVED)) else emptyMap()
        if (sp.isEmpty() && sv.isEmpty()) null else Shift(a.id, sp, sv)
    }

    /** True when [b] is exactly the bills of [same] (the label "Same as last time"). */
    fun sameBills(b: CashBills?, same: Tx?): Boolean =
        b != null && same?.bills != null && clean(b.paid) == clean(same.bills.paid) && clean(b.change) == clean(same.bills.change)

    /**
     * After any change (audit 4 pick 18B): when a counted cash's count drifted away from its balance because of the
     * change (a deleted entry whose change was spent since, a savings part moved to the bank, a partner's entry,
     * Edit many), the To spend pocket is fixed quietly with the app's best guess, and the cash is marked
     * "I guessed the bills" until the next count. Drift that was there before the change is left alone.
     */
    fun reconcile(before: WalletData, after: WalletData): WalletData {
        if (before === after) return after
        val lb = Ledger(before)
        val la = Ledger(after)
        var out = after
        for (a in after.accounts) {
            if (a.kind != AccountKind.CASH || !a.cashCounted) continue
            val b = before.accounts.firstOrNull { it.id == a.id }
            // Only a change of the balance is followed: picking or checking bills keeps the balance and is left alone.
            if (b != null && lb.nativeBalance(b.id) == la.nativeBalance(a.id)) continue
            val driftBefore = if (b != null && b.cashCounted) lb.nativeBalance(b.id) - counted(b) else 0
            val delta = la.nativeBalance(a.id) - counted(a) - driftBefore
            if (delta == 0L) continue
            val cur = out.accounts.first { it.id == a.id }
            val m = pocketOf(cur, Pocket.SPEND).toMutableMap()
            if (delta > 0) {
                val g = guess(cur, delta, 1) ?: continue
                g.paid.forEach { (v, k) -> m[v] = (m[v] ?: 0) + k }
            } else {
                val g = guess(cur, -delta, -1) ?: continue
                g.paid.forEach { (v, k) -> m[v] = max(0, (m[v] ?: 0) - k) }
                g.change.forEach { (v, k) -> m[v] = (m[v] ?: 0) + k }
            }
            out = Ops.updateAccount(out, withPocket(cur, Pocket.SPEND, clean(m)).copy(cashGuessed = true))
        }
        return out
    }

    /** Entries in this cash that still need their bills: none picked yet, or guessed and not checked. */
    fun unsure(d: WalletData, accountId: String? = null): List<Tx> = d.txs.filter { t ->
        t.bills?.missing == true && sides(d, t).any { accountId == null || it.first.id == accountId }
    }.sortedByDescending { it.id }

    /**
     * Goal money moving [amount] between pockets (or out) with the bills the person picked, even when they add up
     * to more: the extra comes back the other way (a 50 € bill out of Set aside for 30 € brings a 20 € back from
     * To spend; paid with too much, the change lands in [changeTo]). Falls back to [follow] when nothing was picked.
     */
    fun followPicked(d: WalletData, accountId: String, amount: Cents, from: Pocket?, to: Pocket?, pieces: Map<Int, Int>?, changeTo: Pocket? = from): WalletData {
        val ps = pieces?.let { clean(it) }?.takeIf { it.isNotEmpty() } ?: return follow(d, accountId, amount, from, to)
        val sum = total(ps)
        if (sum == amount) return follow(d, accountId, amount, from, to, ps)
        var a = d.accounts.firstOrNull { it.id == accountId && it.kind == AccountKind.CASH } ?: return d
        if (sum < amount || from == null) return follow(d, accountId, amount, from, to)
        val src = pocketOf(a, from)
        if (ps.any { (v, k) -> (src[v] ?: 0) < k }) return follow(d, accountId, amount, from, to)
        a = withPocket(a, from, src.toMutableMap().also { m -> ps.forEach { (v, k) -> m[v] = (m[v] ?: 0) - k } })
        if (to != null) a = withPocket(a, to, pocketOf(a, to).toMutableMap().also { m -> ps.forEach { (v, k) -> m[v] = (m[v] ?: 0) + k } })
        val over = sum - amount
        val back = if (to != null) pick(a, pocketOf(a, to), over) else pick(a, null, over)
        if (back != null) {
            if (to != null) a = withPocket(a, to, pocketOf(a, to).toMutableMap().also { m -> back.forEach { (v, k) -> m[v] = (m[v] ?: 0) - k } })
            val dest = if (to != null) from else changeTo
            if (dest != null) a = withPocket(a, dest, pocketOf(a, dest).toMutableMap().also { m -> back.forEach { (v, k) -> m[v] = (m[v] ?: 0) + k } })
        }
        return Ops.updateAccount(d, a)
    }

    /** How long after a count Home asks "Count your cash?" (pick 9A), and how long Later hides it. */
    const val NUDGE_DAYS = 14L
    const val SNOOZE_DAYS = 7L

    /**
     * The cash account Home should ask about: it holds money, wasn't counted for [NUDGE_DAYS] (or never), and Later
     * wasn't tapped in the last week. Null = nothing to ask.
     */
    fun nudge(d: WalletData, l: Ledger, today: LocalDate): Account? = d.accounts.firstOrNull { a ->
        a.kind == AccountKind.CASH && !a.archived && !a.fromPartner && !(a.neverCount && !a.cashCounted) && l.nativeBalance(a.id) > 0 &&
            (a.cashCountedOn == null || !a.cashCountedOn.plusDays(NUDGE_DAYS).isAfter(today)) &&
            (a.cashNudgeAfter == null || !today.isBefore(a.cashNudgeAfter))
    }

    /** Later on the nudge: ask again in a week. */
    fun snooze(d: WalletData, accountId: String, today: LocalDate): WalletData =
        d.accounts.firstOrNull { it.id == accountId }?.let { Ops.updateAccount(d, it.copy(cashNudgeAfter = today.plusDays(SNOOZE_DAYS))) } ?: d

    /**
     * An ATM fee when money moves into cash (pick 8A): [cents] (main currency) come off [fromId] as spending in
     * Fees & bank, beside the move itself.
     */
    fun atmFee(d: WalletData, fromId: String, cents: Cents, date: LocalDate, title: String): WalletData {
        if (cents <= 0) return d
        val cat = if (d.categories.any { it.id == "fees" && !it.isIncome }) "fees" else "other"
        return Ops.addTx(d, Tx(0, TxKind.OUT, cents, title, fromId, date, categoryId = cat)).first
    }

    /**
     * A move that costs something (25 Dec pick 24A): [fee] is in the currency the move was typed in. On top: the
     * whole amount arrives and the fee is paid beside it. [off]: the fee is taken off, so less arrives.
     */
    fun moveWithFee(d: WalletData, move: Tx, fee: Cents, off: Boolean, title: String): WalletData {
        // A rate that turns the fee into the main currency; the move's own one only when the typed amount was in it.
        val out = move.fx?.takeIf { Ledger(d).let { l -> l.curOf(l.account(move.toAccountId)) } != it.code || Ledger(d).let { l -> l.curOf(l.account(move.accountId)) } == it.code }
        val main = if (out == null) fee else Math.round(fee / out.rate)
        val sent = if (!off) move else move.copy(amountCents = move.amountCents - main, fx = when { out != null -> out.copy(cents = out.cents - fee); else -> move.fx?.let { it.copy(rate = it.cents.toDouble() / (move.amountCents - main)) } })
        if (fee <= 0 || main <= 0 || sent.amountCents <= 0) return Ops.addTx(d, move).first
        val cat = if (d.categories.any { it.id == "fees" && !it.isIncome }) "fees" else "other"
        val (d1, _) = Ops.addTx(d, sent)
        return Ops.addTx(d1, Tx(0, TxKind.OUT, main, title, move.accountId, move.date, categoryId = cat, fx = out?.let { Fx(it.code, fee, it.rate) })).first
    }

    // ---------- see and fix bills (19 Dec picks 1A, 2B, 4A, 6A) ----------

    /** The pieces of one pocket ([saved] = Set aside), as stored. */
    fun pocket(a: Account, saved: Boolean): Map<Int, Int> = pocketOf(a, if (saved) Pocket.SAVED else Pocket.SPEND)

    /** What you probably got for breaking [gave]: the fewest pieces smaller than the biggest one you gave. */
    fun swapGuess(a: Account, gave: Map<Int, Int>): Map<Int, Int> {
        val g = clean(gave)
        val sum = total(g)
        if (sum <= 0) return emptyMap()
        val top = g.keys.max()
        val cc = currencyOf(a)
        var left = sum
        val out = HashMap<Int, Int>()
        for (v in (cc.bills + cc.coins).filter { it < top }.sortedDescending()) { val k = (left / v).toInt(); if (k > 0) { out[v] = k; left -= v.toLong() * k } }
        return if (left == 0L) out else emptyMap()
    }

    /**
     * Breaking a bill: [gave] leaves the pocket and [got] comes in. Only when both add up to the same and the pieces
     * given are really there; the cash balance doesn't change and no entry is made.
     */
    fun swap(d: WalletData, accountId: String, saved: Boolean, gave: Map<Int, Int>, got: Map<Int, Int>): WalletData {
        val a = d.accounts.firstOrNull { it.id == accountId && it.kind == AccountKind.CASH } ?: return d
        val g = clean(gave); val n = clean(got)
        if (g.isEmpty() || total(g) != total(n)) return d
        val p = if (saved) Pocket.SAVED else Pocket.SPEND
        val m = pocketOf(a, p).toMutableMap()
        if (g.any { (v, k) -> (m[v] ?: 0) < k }) return d
        g.forEach { (v, k) -> m[v] = (m[v] ?: 0) - k }
        n.forEach { (v, k) -> m[v] = (m[v] ?: 0) + k }
        return Ops.updateAccount(d, withPocket(a, p, m))
    }

    /** One entry that moved bills in a cash account: which pieces came in (+) and went out (−). */
    data class BillMove(val tx: Tx, val dir: Int, val change: Map<Int, Int>)

    /** The latest entries that moved bills in [accountId], newest first (6A "Bills lately"). */
    fun recentMoves(d: WalletData, accountId: String, n: Int = 4): List<BillMove> = d.txs.asSequence()
        .filter { t -> t.bills?.let { it.paid.isNotEmpty() || it.change.isNotEmpty() } == true }
        .mapNotNull { t ->
            val dir = sides(d, t).firstOrNull { it.first.id == accountId }?.second ?: return@mapNotNull null
            val b = t.bills!!
            val m = HashMap<Int, Int>()
            b.paid.forEach { (v, k) -> m[v] = (m[v] ?: 0) + k * dir }
            b.change.forEach { (v, k) -> m[v] = (m[v] ?: 0) - k * dir }
            BillMove(t, dir, m.filterValues { it != 0 })
        }
        .sortedWith(compareByDescending<BillMove> { it.tx.date }.thenByDescending { it.tx.id })
        .take(n).toList()
}
