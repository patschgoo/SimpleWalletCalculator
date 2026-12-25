package app.simplewallet.core

/** Changing or deleting several entries at once (14 Dec pick 16A). Each returns the new data and how many changed. */
object Bulk {
    /** Entries whose category can be changed: spending and payments (not trades, goals or moves). */
    fun canCategory(t: Tx): Boolean = (t.kind == TxKind.OUT || t.kind == TxKind.BILL) && t.trade == null && !t.ro

    /** The partner's read-only entries can't be changed or deleted here (audit 4 pick 4A). */
    fun locked(t: Tx): Boolean = t.ro

    /** Entries that can move to another account: not moves, set-asides, goals or trades. */
    fun canAccount(t: Tx): Boolean =
        !t.ro && t.kind in setOf(TxKind.OUT, TxKind.IN, TxKind.BILL, TxKind.LEND, TxKind.REPAY) && t.trade == null

    /**
     * [t] as an entry of [accountId]: an account kept in another currency gets the amount in it, at the saved rate.
     * Null when there is no rate for it yet.
     */
    fun forAccount(d: WalletData, t: Tx, accountId: String): Tx? {
        val l = Ledger(d)
        val moved = if (t.accountId == accountId) t else t.copy(accountId = accountId, bills = null)
        val code = l.curOf(l.account(accountId)) ?: return moved
        if (t.fx?.code == code) return moved
        val rate = l.rate(code) ?: return null
        return moved.copy(fx = Fx(code, l.fromMain(t.amountCents, code), rate))
    }

    fun setCategory(d: WalletData, ids: Set<Long>, categoryId: String): Pair<WalletData, Int> {
        if (d.categories.none { it.id == categoryId && !it.isIncome }) return d to 0
        var n = 0
        val out = d.copy(txs = d.txs.map { t -> if (t.id in ids && canCategory(t) && t.categoryId != categoryId) { n++; t.copy(categoryId = categoryId) } else t })
        return out to n
    }

    fun setAccount(d: WalletData, ids: Set<Long>, accountId: String): Pair<WalletData, Int> {
        val a = d.accounts.firstOrNull { it.id == accountId } ?: return d to 0
        if (a.kind == AccountKind.DEPOT) return d to 0
        var out = d
        var n = 0
        for (t in d.txs) if (t.id in ids && canAccount(t) && t.accountId != accountId) {
            out = Ops.updateTx(out, forAccount(d, t, accountId) ?: continue)
            // Like a single edit (audit ARC-002, LOGIC-110): a savings part and a lend's "owes you" follow.
            if (t.kind == TxKind.IN) out = Ops.followReceivedPart(out, t.id, true, t.amountCents, accountId, t.date)
            if (t.kind == TxKind.LEND && t.sourceId != null) out = out.copy(owed = out.owed.map { if (it.id == t.sourceId) it.copy(accountId = accountId) else it })
            n++
        }
        return out to n
    }

    fun delete(d: WalletData, ids: Set<Long>): Pair<WalletData, Int> {
        var out = d
        var n = 0
        // Sales first, so a buy whose shares were sold can go too (audit LOGIC-109).
        val order = ids.sortedBy { id -> out.txs.firstOrNull { it.id == id }?.trade?.shares ?: 0.0 }
        for (id in order) if (out.txs.any { it.id == id && !it.ro }) { val before = out; out = Ops.deleteTx(out, id); if (out !== before) n++ }
        return out to n
    }

    /** What the selection adds up to: money out and money in. */
    fun sums(d: WalletData, ids: Set<Long>): Pair<Cents, Cents> {
        val sel = d.txs.filter { it.id in ids }
        val out = sel.filter { it.kind == TxKind.OUT || it.kind == TxKind.BILL || it.kind == TxKind.LEND }.sumOf { it.amountCents }
        val inn = sel.filter { it.kind == TxKind.IN || it.kind == TxKind.REPAY }.sumOf { it.amountCents }
        return out to inn
    }
}
