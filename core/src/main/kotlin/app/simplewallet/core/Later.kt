package app.simplewallet.core

import java.time.LocalDate

/**
 * Everything for a later day goes through one form, + (25 Dec picks 7A, 8A). Either it books itself on its day (then it
 * is an ordinary entry with that date), or the app asks first: then it waits here as a [Planned] payment, move or loan,
 * or as [Owed] money that is expected, with everything typed kept in its draft.
 */
object Later {
    /** Puts [t] (as typed on +, its id doesn't matter) on the list to ask about; [name] is what it's called there, [day] null = no date. */
    fun ask(d: WalletData, t: Tx, name: String, day: LocalDate?, split: List<Pair<String, Cents>> = emptyList(), today: LocalDate, hold: Boolean? = null): WalletData {
        val (id, d1) = with(Ops) { d.takeId() }
        return if (t.kind == TxKind.IN) d1.copy(owed = d1.owed + owed("o$id", t, name, day, today))
        else d1.copy(planned = d1.planned + planned("p$id", t, name, day, split).copy(hold = hold))
    }

    private fun planned(id: String, t: Tx, name: String, day: LocalDate?, split: List<Pair<String, Cents>>) =
        Planned(id, name.trim(), t.amountCents, day, t.accountId, categoryId = t.categoryId.takeIf { t.kind == TxKind.OUT }, draft = t.copy(id = 0, sourceId = null, bills = null), split = split.filter { it.second > 0 })

    private fun owed(id: String, t: Tx, name: String, day: LocalDate?, today: LocalDate) =
        Owed(id, name.trim(), t.amountCents, t.accountId, lent = false, note = "", since = today, expected = day, refundCat = t.categoryId, refundOf = t.refundOf, draft = t.copy(id = 0, sourceId = null, bills = null))

    /** Saves the changed form over an open item of the same kind; switched to another kind it moves to the right list. */
    fun change(d: WalletData, id: String, t: Tx, name: String, day: LocalDate?, split: List<Pair<String, Cents>>, today: LocalDate, hold: Boolean? = null): WalletData {
        val p = d.planned.firstOrNull { it.id == id }
        val o = d.owed.firstOrNull { it.id == id }
        return when {
            p != null && t.kind != TxKind.IN -> planned(id, t, name, day, split).let { n ->
                // What was already paid of it stays paid: the field holds what is still open.
                d.copy(planned = d.planned.map { if (it.id == id) n.copy(hold = hold, since = p.since.takeIf { day == null }, asked = p.asked.takeIf { day == null }, totalCents = if (p.totalCents > 0) t.amountCents + (p.totalCents - p.amountCents) else 0) else it })
            }
            o != null && t.kind == TxKind.IN -> d.copy(owed = d.owed.map { if (it.id == id) owed(id, t, name, day, today).let { n -> n.copy(note = o.note, since = o.since, txId = o.txId, amountCents = n.amountCents + Ledger(d, today).owedPaid(o)) } else it })
            else -> ask(remove(d, id), t, name, day, split, today, hold)
        }
    }

    /** Saves the changed form and books it as done on [on] (tapped "Paid" or "Received", or the day was moved to today). */
    fun done(d: WalletData, id: String, t: Tx, name: String, split: List<Pair<String, Cents>>, today: LocalDate, on: LocalDate): WalletData {
        val day = d.planned.firstOrNull { it.id == id }?.date ?: d.owed.firstOrNull { it.id == id }?.expected
        val n = change(d, id, t, name, day, split, today, d.planned.firstOrNull { it.id == id }?.hold)
        val now = if (n.planned.any { it.id == id } || n.owed.any { it.id == id }) id else if (t.kind == TxKind.IN) n.owed.last().id else n.planned.last().id
        return if (t.kind == TxKind.IN) Ops.settleOwed(n, now, on) else Ops.payPlanned(n, now, on, keepRate = true)
    }

    fun remove(d: WalletData, id: String): WalletData = if (d.planned.any { it.id == id }) Ops.deletePlanned(d, id) else Ops.deleteOwed(d, id)

    /** The open item as an entry to fill the form with (id 0); null when it's done or gone. A day that is missing is [today]. */
    fun entryOf(d: WalletData, id: String, today: LocalDate): Tx? {
        d.planned.firstOrNull { it.id == id && !it.done }?.let { p ->
            return (p.draft ?: Tx(0, TxKind.OUT, 0, p.name, p.accountId, today))
                .copy(amountCents = p.amountCents, accountId = p.accountId, date = p.date ?: today, categoryId = p.categoryId, title = p.draft?.title ?: p.name)
        }
        return d.owed.firstOrNull { it.id == id && !it.done && !it.lent }?.let { o ->
            (o.draft ?: Tx(0, TxKind.IN, 0, o.name, o.accountId, today))
                .copy(amountCents = Ledger(d, today).owedLeft(o), accountId = o.accountId, date = o.expected ?: today, title = o.draft?.title ?: o.name, refundOf = o.refundOf,
                    categoryId = o.refundCat ?: MoneyIn.guessReceived(d, o.name)?.categoryId ?: MoneyIn.SALARY)
        }
    }

    /**
     * Books a planned item with a draft: spending (split if it was), a move or a loan. The foreign amount stays and
     * follows today's rate, unless [amount] says what it really was. Returns the data with its entries, all linked to [p].
     */
    internal fun book(d: WalletData, p: Planned, date: LocalDate, amount: Cents?, keepRate: Boolean = false): WalletData {
        val t0 = p.draft ?: return d
        val l = Ledger(d, date)
        val changed = amount != null && amount != p.amountCents
        val fx = t0.fx?.let { f ->
            if (changed) f.copy(cents = Math.round(f.cents.toDouble() * amount!! / p.amountCents.coerceAtLeast(1)), rate = f.rate)
            else if (keepRate) f
            else l.rate(f.code)?.let { r -> f.copy(rate = r) } ?: f
        }
        val cents = when {
            changed -> amount!!
            fx != null && t0.fx.rate != fx.rate -> Math.round(fx.cents / fx.rate) + fx.feeCents
            else -> p.amountCents
        }
        val t = t0.copy(id = 0, amountCents = cents, accountId = p.accountId, date = date, sourceId = p.id, fx = fx, toFx = null)
        return when (t.kind) {
            TxKind.LEND -> {
                val who = t.title.removePrefix("Lent to ").ifBlank { p.name }
                Ops.lend(d, who, cents, t.accountId, date, fx).let { x ->
                    x.copy(txs = x.txs.mapIndexed { i, y -> if (i == x.txs.lastIndex) y.copy(memo = t.memo, tags = t.tags, photo = t.photo, care = t.care) else y })
                }
            }
            TxKind.MOVE -> Ops.addTx(d, t).first
            else -> {
                val cat = p.categoryId?.takeIf { c -> d.categories.any { it.id == c && !it.isIncome } }
                val out = t.copy(kind = if (cat != null) TxKind.OUT else TxKind.BILL, title = p.name, categoryId = cat)
                val parts = p.split.filter { (c, _) -> d.categories.any { it.id == c } }
                if (parts.isNotEmpty() && cat != null) Tags.addSplit(d, out, parts) else Ops.addTx(d, out).first
            }
        }
    }
}
