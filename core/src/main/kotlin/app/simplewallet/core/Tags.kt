package app.simplewallet.core

/** Tags across categories (pick 6A), split payments (pick 15A) and receipt file names (pick 2A). */
object Tags {
    /** Every tag in use, the most recently used first. */
    fun all(d: WalletData): List<String> =
        d.txs.filter { it.tags.isNotEmpty() }.sortedWith(compareByDescending<Tx> { it.date }.thenByDescending { it.id })
            .flatMap { it.tags }.distinctBy { it.lowercase() }

    /** Entries with this tag (any case). */
    fun entries(d: WalletData, tag: String): List<Tx> = d.txs.filter { t -> t.tags.any { it.equals(tag, true) } }

    /** What a tag adds up to: spending (and bills) minus money back, in the main currency. */
    fun total(d: WalletData, tag: String): Cents = entries(d, tag).sumOf { t ->
        when (t.kind) {
            TxKind.OUT, TxKind.BILL -> t.myCents
            TxKind.IN -> if (MoneyIn.isBack(d, t.categoryId)) -t.amountCents else 0L
            else -> 0L
        }
    }

    fun clean(tag: String): String = tag.trim().replace(Regex("\\s+"), " ").take(40)

    /** Renames a tag everywhere (a blank name removes it). */
    fun rename(d: WalletData, from: String, to: String): WalletData {
        val n = clean(to)
        return d.copy(txs = d.txs.map { t ->
            if (t.tags.none { it.equals(from, true) }) t
            else t.copy(tags = t.tags.flatMap { if (it.equals(from, true)) listOfNotNull(n.takeIf { x -> x.isNotEmpty() }) else listOf(it) }.distinctBy { it.lowercase() })
        })
    }

    /** A receipt file name the app made itself: no paths. */
    fun safeFile(name: String): Boolean = Regex("[A-Za-z0-9_-]{1,64}\\.jpg").matches(name)

    /**
     * Books one payment split over categories: [tx] is the whole payment (its category is the first part's),
     * [parts] the other categories with their amounts. The first part keeps what is left, the bills and the photo.
     * All parts share [Tx.group]. Returns the data unchanged when the parts don't fit.
     */
    fun addSplit(d: WalletData, tx: Tx, parts: List<Pair<String, Cents>>): WalletData {
        val rest = tx.amountCents - parts.sumOf { it.second }
        if (tx.kind != TxKind.OUT || parts.isEmpty() || parts.any { it.second <= 0 } || rest <= 0) return Ops.addTx(d, tx).first
        val (d1, first) = Ops.addTx(d, tx.copy(amountCents = rest, fx = null))
        var out = d1.copy(txs = d1.txs.map { if (it.id == first.id) it.copy(group = first.id) else it })
        parts.forEach { (cat, cents) ->
            out = Ops.addTx(out, tx.copy(amountCents = cents, categoryId = cat, fx = null, bills = null, photo = null, care = null, group = first.id)).first
        }
        return out
    }

    /**
     * Splits an entry that is already booked (25 Dec pick 25A): it keeps what is left, its bills and photo; the other
     * parts are new entries of the same payment. Unchanged when the parts don't fit or it is a part already.
     */
    fun splitTx(d: WalletData, id: Long, parts: List<Pair<String, Cents>>): WalletData {
        val t = d.txs.firstOrNull { it.id == id } ?: return d
        val rest = t.amountCents - parts.sumOf { it.second }
        if (t.kind != TxKind.OUT || t.group != null || t.fx != null || t.ro || parts.isEmpty() || parts.any { it.second <= 0 } || rest <= 0) return d
        // Straight on the list: the payment as a whole stays the same, so debts and cash don't move.
        var out = d.copy(txs = d.txs.map { if (it.id == id) it.copy(amountCents = rest, group = id) else it })
        parts.forEach { (cat, cents) ->
            out = Ops.addTx(out, t.copy(amountCents = cents, categoryId = cat, bills = null, photo = null, care = null, group = id, sid = null)).first
        }
        return out
    }

    /** The other parts of a split payment. */
    fun groupOf(d: WalletData, t: Tx): List<Tx> = t.group?.let { g -> d.txs.filter { it.group == g } } ?: listOf(t)
}
