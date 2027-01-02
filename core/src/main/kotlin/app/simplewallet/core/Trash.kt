package app.simplewallet.core

import java.time.LocalDate

/**
 * Something deleted, kept to bring it back (25 Dec pick 109 B). It counts nowhere. [txs] are the entries that went,
 * [planned], [owed] and [recurring] the items that went or changed with them, as they were before; [refunds] the
 * refunds that pointed at a deleted purchase.
 */
data class Trashed(
    val on: LocalDate,
    val txs: List<Tx> = emptyList(),
    val planned: List<Planned> = emptyList(),
    val owed: List<Owed> = emptyList(),
    val recurring: List<Recurring> = emptyList(),
    val refunds: List<Long> = emptyList(),
    /** The one part of a split receipt that stayed and became an ordinary entry: it is part of it again. */
    val parts: List<Long> = emptyList()
)

/** Settings › Backup & about › Recently deleted. */
object Trash {
    const val DAYS = 30L
    private const val MAX = 200

    /** Notes what a delete took away: [before] is the wallet before it, [after] the one after it. */
    fun keep(before: WalletData, after: WalletData, today: LocalDate): WalletData {
        val left = after.txs.map { it.id }.toSet()
        val txs = before.txs.filter { it.id !in left }
        // Sends, swaps and splits of coins and shares only have the Undo right after: their counts can't be put back later.
        if (txs.any { it.kind == TxKind.TRADE && !Stocks.canEdit(it) }) return after
        val planned = before.planned.filter { p -> after.planned.firstOrNull { it.id == p.id } != p }
        val owed = before.owed.filter { o -> after.owed.firstOrNull { it.id == o.id } != o }
        val rec = before.recurring.filter { r -> after.recurring.none { it.id == r.id } }
        if (txs.isEmpty() && planned.isEmpty() && owed.isEmpty() && rec.isEmpty()) return after
        val refunds = before.txs.filter { it.refundOf != null && it.refundOf !in left && it.id in left }.map { it.id }
        val groups = txs.mapNotNull { it.group }.toSet()
        val parts = if (groups.isEmpty()) emptyList() else before.txs.filter { it.group in groups && it.id in left && after.txs.any { t -> t.id == it.id && t.group == null } }.map { it.id }
        return prune(after.copy(trash = listOf(Trashed(today, txs, planned, owed, rec, refunds, parts)) + after.trash), today)
    }

    /** After [DAYS] days it's gone for good. */
    fun prune(d: WalletData, today: LocalDate): WalletData {
        val t = d.trash.filter { it.on.plusDays(DAYS).isAfter(today) }.take(MAX)
        return if (t.size == d.trash.size) d else d.copy(trash = t)
    }

    /** Why it can't come back (its account is gone, or shares were sold since), or null when it can. */
    fun blocked(d: WalletData, x: Trashed): Boolean {
        val ids = d.accounts.map { it.id }.toSet()
        fun gone(a: String?) = a != null && a !in ids
        return x.txs.any { gone(it.accountId) || gone(it.toAccountId) || (it.kind == TxKind.TRADE && Stocks.redo(d, it) == null) } ||
            x.recurring.any { gone(it.accountId) || gone(it.moveTo) || gone(it.saveTo) || gone(it.depotId) } || x.planned.any { gone(it.accountId) } || x.owed.any { gone(it.accountId) } ||
            // Set aside for a goal that is gone.
            x.txs.any { t -> t.kind == TxKind.GOAL && d.goals.none { it.id == t.sourceId } }
    }

    fun restore(d: WalletData, x: Trashed): WalletData {
        if (x !in d.trash || blocked(d, x)) return d
        var out = d.copy(trash = d.trash - x)
        out = out.copy(
            recurring = out.recurring + x.recurring.filter { r -> out.recurring.none { it.id == r.id } },
            planned = out.planned + x.planned.filter { p -> out.planned.none { it.id == p.id } },
            owed = out.owed + x.owed.filter { o -> out.owed.none { it.id == o.id } }
        )
        val back = x.txs.filter { t -> out.txs.none { it.id == t.id } }.sortedBy { it.id }
        for (t0 in back) {
            // Its category was deleted meanwhile: it goes where the others of that category went.
            val t = if (t0.categoryId == null || d.categories.any { it.id == t0.categoryId }) t0 else t0.copy(categoryId = if (t0.kind == TxKind.IN) MoneyIn.SALARY else "other")
            val before = Stocks.redo(out, t) ?: out
            var now = Cash.applyBills(before.copy(txs = (before.txs + t).sortedBy { it.id }), t, 1)
            if (t.kind == TxKind.SAVE && t.sourceId?.startsWith("in:") == true && t.amountCents > 0)
                now = Cash.follow(now, t.accountId, t.amountCents, Cash.Pocket.SPEND, Cash.Pocket.SAVED)
            out = Ops.followDebt(before, now, t)
        }
        // Paid in one go: paid again.
        out = out.copy(
            planned = out.planned.map { p -> x.planned.firstOrNull { it.id == p.id && it.done && it.totalCents == 0L }?.let { p.copy(done = true) } ?: p },
            owed = out.owed.map { o -> x.owed.firstOrNull { it.id == o.id && it.txId != null && o.txId == null }?.let { o.copy(txId = it.txId, note = it.note) } ?: o },
            txs = out.txs.map { t -> if (t.id in x.refunds && t.refundOf == null) x.txs.firstOrNull { it.kind == TxKind.OUT || it.kind == TxKind.BILL }?.let { t.copy(refundOf = it.id) } ?: t else if (t.id in x.parts && t.group == null) t.copy(group = x.txs.firstNotNullOfOrNull { it.group }) else t }
        )
        return out
    }
}

/**
 * What else belongs to an entry about to be deleted (25 Dec pick 110 A): the [parts] of the same receipt, what friends
 * still owe for it ([owes]) and money that came [back] for it.
 */
data class Linked(val parts: List<Tx>, val owes: List<Owed>, val back: List<Tx>) {
    val any: Boolean get() = parts.isNotEmpty() || owes.isNotEmpty() || back.isNotEmpty()

    companion object {
        fun of(d: WalletData, t: Tx): Linked = Linked(
            if (t.kind == TxKind.OUT) Tags.groupOf(d, t).filter { it.id != t.id } else emptyList(),
            d.owed.filter { it.txId == t.id && !it.done },
            if (t.kind == TxKind.OUT) d.txs.filter { it.refundOf == t.id && it.kind == TxKind.IN } else emptyList()
        )

        /** Deletes [id] with everything of [of], or ([all] false) only itself: what friends owe then stays on its own. */
        fun delete(d: WalletData, id: Long, all: Boolean): WalletData {
            val t = d.txs.firstOrNull { it.id == id } ?: return d
            val x = of(d, t)
            if (!all) {
                val loose = d.copy(owed = d.owed.map { o -> if (x.owes.any { it.id == o.id }) o.copy(txId = null, note = "") else o })
                val out = Ops.deleteTx(loose, id)
                // One part left of a split receipt: an ordinary entry again.
                val rest = x.parts.singleOrNull() ?: return out
                return out.copy(txs = out.txs.map { if (it.id == rest.id) it.copy(group = null) else it })
            }
            val gone = x.owes.filter { o -> d.txs.none { it.sourceId == o.id } }.map { it.id }.toSet()
            return (x.parts + x.back + t).fold(d) { w, e -> Ops.deleteTx(w, e.id) }.let { w -> w.copy(owed = w.owed.filter { it.id !in gone }, hidden = w.hidden - gone.map { "o:$it" }.toSet()) }
        }
    }
}
