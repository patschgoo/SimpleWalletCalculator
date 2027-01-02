package app.simplewallet.core

import java.time.LocalDate
import java.time.YearMonth
import kotlin.math.max
import kotlin.math.min

/** Every change to the wallet. Each function returns new data and never mutates the old. */
object Ops {
    /** How much of [to] one unit of [from] buys, from the saved rates (main currency = 1). Null when one has no rate. */
    fun rateBetween(d: WalletData, from: String, to: String): Double? {
        fun r(c: String) = if (c == d.settings.currency) 1.0 else d.settings.rates[c]?.takeIf { it > 0 && it.isFinite() }
        val rf = r(from) ?: return null
        val rt = r(to) ?: return null
        return rt / rf
    }

    /** Currency calculator: [cents] of [from] in [to]. Null when a rate is missing. */
    fun convertBetween(d: WalletData, cents: Long, from: String, to: String): Long? =
        rateBetween(d, from, to)?.let { Math.round(cents * it) }


    internal fun WalletData.takeId(): Pair<Long, WalletData> = nextId to copy(nextId = nextId + 1)

    fun addTx(d: WalletData, t: Tx): Pair<WalletData, Tx> {
        val (id, d2) = d.takeId()
        val tx = withFx(d, t.copy(id = id))
        // Cash: the entry's bills go into or out of the counted pockets.
        return Cash.applyBills(d2.copy(txs = d2.txs + tx), tx, 1) to tx
    }

    /**
     * Note, tags and receipt typed on + with [t] stay whatever it was booked as (25 Dec pick 108 A): money lent, borrowed,
     * paid back or a deposit gets its entry elsewhere, so they are put on the first entry of [after] that is new.
     */
    fun withExtras(before: WalletData, after: WalletData, t: Tx): WalletData {
        if (t.memo.isBlank() && t.tags.isEmpty() && t.photo == null) return after
        val fresh = after.txs.filter { it.id >= before.nextId }
        if (fresh.any { it.memo == t.memo && it.tags == t.tags && it.photo == t.photo }) return after
        // Planned or expected from now on: kept with the item.
        if (fresh.isEmpty()) return after
        val on = fresh.firstOrNull { it.kind != TxKind.SAVE && it.memo.isBlank() && it.photo == null } ?: return after
        return after.copy(txs = after.txs.map { if (it.id == on.id) it.copy(memo = t.memo, tags = t.tags, photo = t.photo, care = t.care) else it })
    }

    fun updateTx(d: WalletData, t: Tx): WalletData {
        val tx = withFx(d, t)
        // Cash: the old bills come back, the new ones go (so editing an entry keeps the count right).
        val old = d.txs.firstOrNull { it.id == tx.id }
        val d1 = if (old != null) Cash.applyBills(d, old, -1) else d
        val out = Cash.applyBills(d1.copy(txs = d1.txs.map { if (it.id == tx.id) tx else it }), tx, 1)
        return if (old != null && (old.amountCents != tx.amountCents || old.sourceId != tx.sourceId)) followDebt(d, out, old) else out
    }

    /**
     * What is still open on a debt follows its entries (25 Dec repair): [t] of [before] was changed or deleted in
     * [after]. Money lent opens again when less came back, and closes when all did. Money borrowed (and any planned
     * payment paid in parts) keeps the whole amount it started with, so the rest is always that minus what was paid.
     */
    internal fun followDebt(before: WalletData, after: WalletData, t: Tx): WalletData {
        val src = t.sourceId ?: return after
        fun isPay(x: Tx) = x.sourceId == src && (x.kind == TxKind.BILL || x.kind == TxKind.OUT || (x.kind == TxKind.MOVE && src.startsWith("p")))
        before.planned.firstOrNull { it.id == src }?.let { p ->
            if (after.planned.none { it.id == src }) return after
            val loan = { d: WalletData -> d.txs.firstOrNull { it.kind == TxKind.REPAY && it.sourceId == src }?.amountCents }
            val paidBefore = before.txs.filter(::isPay)
            val paid = after.txs.filter(::isPay).sumOf { it.amountCents }
            val parts = p.totalCents > 0 || loan(before) != null || (!p.done && paidBefore.isNotEmpty())
            // Paid in one go: it only opens again when its payment goes.
            if (!parts) return if (p.done && paid == 0L) after.copy(planned = after.planned.map { if (it.id == src) it.copy(done = false) else it }) else after
            val total = loan(after)?.takeIf { it != loan(before) } ?: p.totalCents.takeIf { it > 0 } ?: loan(before) ?: (p.amountCents + paidBefore.sumOf { it.amountCents })
            val left = total - paid
            return after.copy(planned = after.planned.map { if (it.id != src) it else if (left <= 0) it.copy(done = true, totalCents = total) else it.copy(done = false, amountCents = left, totalCents = if (paid > 0) total else 0) })
        }
        if (before.owed.any { it.id == src } && (t.kind == TxKind.REPAY || t.kind == TxKind.IN)) return after.copy(owed = after.owed.map { o ->
            if (o.id != src) return@map o
            val back = { d: WalletData -> d.txs.filter { it.sourceId == src && (it.kind == TxKind.REPAY || it.kind == TxKind.IN) }.sumOf { it.amountCents } }
            o.copy(done = back(after) >= o.amountCents)
        })
        return after
    }

    /** Sets the bills of a cash entry (picked later, or a guess checked on Home); its counts follow. */
    fun setBills(d: WalletData, txId: Long, bills: CashBills?): WalletData {
        val t = d.txs.firstOrNull { it.id == txId } ?: return d
        return updateTx(d, t.copy(bills = bills))
    }

    /** Cash entries [before] didn't have yet that got no bills: the app guesses them, to check on Home (pick 5A). */
    fun guessNew(before: WalletData, after: WalletData): WalletData {
        var out = after
        for (t in after.txs) if (t.id >= before.nextId && t.bills == null) Cash.guessFor(out, t)?.let { b -> out = setBills(out, t.id, b) }
        return out
    }

    /** Entries that go away give their bills back (and a received savings part kept in the same cash moves back). */
    private fun undoBills(d: WalletData, gone: List<Tx>): WalletData {
        var out = d
        for (t in gone) {
            out = Cash.applyBills(out, t, -1)
            if (t.kind == TxKind.SAVE && t.sourceId?.startsWith("in:") == true && t.amountCents > 0)
                out = Cash.follow(out, t.accountId, t.amountCents, Cash.Pocket.SAVED, Cash.Pocket.SPEND)
        }
        return out
    }

    /**
     * An entry touching an account kept in another currency gets that currency's amount at the saved rate,
     * unless it already has one (typed in another currency), so the account's own balance stays exact.
     */
    fun withFx(d: WalletData, t: Tx): Tx {
        val l = Ledger(d)
        val from = l.curOf(l.account(t.accountId))
        val to = if (t.kind == TxKind.MOVE) l.curOf(l.account(t.toAccountId)) else null
        if (from == null && to == null) return t.copy(toFx = null)
        fun fxFor(code: String) = l.rate(code)?.let { r -> Fx(code, Math.round(t.amountCents * r), r) }
        val fx = t.fx ?: fxFor(from ?: to!!)
        // A move between two accounts kept in two different other currencies: the second side keeps its own amount
        // too (at the rate it had), so neither balance drifts when rates change later.
        val other = listOfNotNull(from, to).distinct().firstOrNull { it != fx?.code }
        val toFx = other?.let { o -> t.toFx?.takeIf { it.code == o }?.let { Fx(o, Math.round(t.amountCents * it.rate), it.rate) } ?: fxFor(o) }
        return t.copy(fx = fx, toFx = toFx)
    }

    /** An entry of [native] cents in [accountId]'s own currency: the main amount is converted, the exact one kept. */
    fun nativeTx(d: WalletData, kind: TxKind, native: Cents, title: String, accountId: String, date: LocalDate): Tx {
        val l = Ledger(d)
        val code = l.curOf(l.account(accountId)) ?: return Tx(0, kind, native, title, accountId, date)
        val r = l.rate(code) ?: 1.0
        return Tx(0, kind, Math.round(native / r), title, accountId, date, fx = Fx(code, native, r))
    }

    /** Deletes an entry and undoes what it caused (a lend removes its owed entry, a repayment reopens it). */
    fun deleteTx(d: WalletData, id: Long): WalletData {
        val t = d.txs.firstOrNull { it.id == id } ?: return d
        if (Stocks.blocksDelete(d, t)) return d
        // Coins (15 Dec): a send, swap or reward is two linked entries; both go together.
        val link = t.trade?.link ?: 0L
        val other = if (link != 0L) d.txs.firstOrNull { it.id == link } else null
        if (other != null) {
            if (Stocks.blocksDelete(d, other)) return d
            val unlinked = d.copy(txs = d.txs.map { if (it.id == id || it.id == link) it.copy(trade = it.trade?.copy(link = 0)) else it })
            return deleteTx(deleteTx(unlinked, id), link)
        }
        // Money let go (25 Dec pick 44A) is two entries, spent and off the list: they go together.
        if (People.isLetGo(t)) d.txs.firstOrNull { it.id != id && it.sourceId == t.sourceId && it.date == t.date && it.amountCents == t.amountCents && People.isLetGo(it) }?.let { o ->
            fun plain(x: Tx) = if (x.id == id || x.id == o.id) x.copy(title = x.title.removePrefix(People.GONE)) else x
            val apart = d.copy(txs = d.txs.map(::plain))
            return deleteTx(deleteTx(apart, id), o.id)
        }
        // Cash: the bills of everything that goes come back (pick 4A).
        val gone = d.txs.filter { it.id == id || it.sourceId == "in:$id" || (t.kind == TxKind.LEND && t.sourceId != null && it.sourceId == t.sourceId && it.kind == TxKind.REPAY) }
        // A trade's shares go back (a buy's come off, a sale's come back on).
        val d0 = undoBills(Stocks.undo(d, t), gone)
        // Money received takes its savings part (tagged "in:<id>") with it.
        var out = d0.copy(txs = d0.txs.filter { it.id != id && it.sourceId != "in:$id" }.map { if (it.refundOf == id) it.copy(refundOf = null) else it }, hidden = d0.hidden - "t:$id")
        // Paid for several people (pick 41A): what they owe for it goes too, unless something came back already.
        if (t.kind == TxKind.OUT && t.shares.isNotEmpty()) out = out.copy(owed = out.owed.filter { o -> o.txId != id || out.txs.any { it.sourceId == o.id } })
        val src = t.sourceId
        if (src != null) {
            when (t.kind) {
                // The lend goes, and so do its "owes you" entry and any repayment of it.
                TxKind.LEND -> out = out.copy(
                    owed = out.owed.filter { it.id != src }, hidden = out.hidden - "o:$src",
                    txs = out.txs.filter { !(it.sourceId == src && (it.kind == TxKind.REPAY || People.isLetGo(it))) }
                )
                // Deleting money you borrowed takes its "Pay back" with it (audit LOGIC-111).
                TxKind.REPAY -> out = if (t.title.startsWith("Borrowed from ") && out.planned.any { it.id == src }) out.copy(planned = out.planned.filter { it.id != src }, hidden = out.hidden - "p:$src")
                    else out.copy(owed = out.owed.map { if (it.id == src) it.copy(done = false) else it })
                TxKind.IN -> out = out.copy(owed = out.owed.map { if (it.id == src) it.copy(done = false) else it })
                // A part paid back (pick 17A) is owed again; a paid one opens again.
                TxKind.BILL, TxKind.OUT -> out = followDebt(d, out, t)
                else -> Unit
            }
        }
        return out
    }

    /** Remembers a correction so the same text gets the same category next time. */
    fun learn(d: WalletData, text: String, categoryId: String): WalletData {
        val key = Recognition.learnKey(text)
        if (key.isEmpty()) return d
        // Compared with what the built-in words would guess among the switched-on categories, so a pick
        // of a switched-off one ("More…") is remembered.
        val validIds = d.categories.filter { it.onSpent && !it.isIncome }.map { it.id }.toSet()
        val moneyIn = d.categories.any { it.id == categoryId && it.isIncome }
        val builtIn = if (moneyIn) Recognition.guessIn(text, emptyMap(), d.categories.filter { it.isIncome && it.onReceived }.map { it.id }.toSet())?.categoryId
            else Recognition.builtIn(text, validIds)?.categoryId
        val learned = if (builtIn == categoryId) d.learned - key else d.learned + (key to categoryId)
        return d.copy(learned = learned)
    }

    fun lend(d: WalletData, who: String, amount: Cents, accountId: String, date: LocalDate, fx: Fx? = null, bills: CashBills? = null, /** The day it should be back by (pick 45A). */ back: LocalDate? = null): WalletData {
        val (oid, d1) = d.takeId()
        val owedId = "o$oid"
        val name = who.trim()
        val (d2, _) = addTx(d1, Tx(0, TxKind.LEND, amount, "Lent to $name", accountId, date, sourceId = owedId, fx = fx, bills = bills))
        // Lent in another currency: exactly that much comes back.
        val given = d2.txs.firstOrNull { it.sourceId == owedId }?.fx?.copy(feeCents = 0)
        return d2.copy(owed = d2.owed + Owed(owedId, name, amount, accountId, lent = true, since = date, fx = given, expected = back))
    }

    /** How the entry of money lent is called: "Lent to Hans", but a deposit keeps its own name. */
    fun lendTitle(d: WalletData, owedId: String?, name: String): String =
        if (d.owed.any { it.id == owedId && it.deposit }) name.trim() else "Lent to ${name.trim()}"

    fun addOwed(d: WalletData, name: String, amount: Cents, accountId: String, note: String, date: LocalDate, expected: LocalDate? = null, refundCat: String? = null, refundOf: Long? = null): WalletData {
        val (id, d1) = d.takeId()
        return d1.copy(owed = d1.owed + Owed("o$id", name.trim(), amount, accountId, lent = false, note = note, since = date, expected = expected, refundCat = refundCat, refundOf = refundOf))
    }

    /**
     * Books money owed to you as received: a repayment (not income) for lent money, income otherwise.
     * With [amount] below what is left, it is a partial payback and the rest stays open.
     */
    fun settleOwed(d: WalletData, owedId: String, date: LocalDate, amount: Cents? = null, intoAccount: String? = null, bills: CashBills? = null): WalletData {
        val o0 = d.owed.firstOrNull { it.id == owedId } ?: return d
        // Paid back on + into another account than the one it was lent from: booked where the money arrived.
        val o = intoAccount?.takeIf { id -> d.accounts.any { it.id == id } }?.let { o0.copy(accountId = it) } ?: o0
        if (o.done) return d
        val left = Ledger(d, date).owedLeft(o)
        val pay = amount?.coerceIn(0, left) ?: left
        if (pay <= 0 && left > 0) return d
        val part = pay < left
        // Lent in another currency: the same amount comes back in it (its part of a part payback), into any account.
        val fx = o.fx?.takeIf { o.amountCents > 0 }?.let { f ->
            val before = d.txs.filter { it.sourceId == o.id && it.kind == TxKind.REPAY && it.fx?.code == f.code }.sumOf { it.fx!!.cents }
            f.copy(cents = if (part) Math.round(f.cents.toDouble() * pay / o.amountCents) else kotlin.math.max(0, f.cents - before))
        }?.takeIf { it.cents > 0 }
        val tx = if (o.lent) Tx(0, TxKind.REPAY, pay, if (part) "${o.name} paid back part" else "${o.name} paid back", o.accountId, date, sourceId = o.id, fx = fx)
        else Tx(0, TxKind.IN, pay, if (part) "${o.name} (part)" else o.name, o.accountId, date,
            // A refund goes back to its spending category (lowers what was spent), like one booked on +.
            // Expected money gets its category picked, else guessed from the name like received money on +
            // ("Hans" -> Family & friends, "Rückerstattung Zalando" -> money back), else Income.
            categoryId = o.refundCat?.takeIf { c -> d.categories.any { it.id == c } } ?: MoneyIn.guessReceived(d, o.name)?.categoryId ?: MoneyIn.SALARY, sourceId = o.id,
            // An expected refund stays linked to its purchase.
            refundOf = o.refundOf?.takeIf { id -> d.txs.any { it.id == id } },
            fx = o.draft?.fx?.takeIf { o.amountCents > 0 }?.let { x -> x.copy(cents = Math.round(x.cents.toDouble() * pay / o.amountCents)) }?.takeIf { it.cents > 0 },
            memo = o.draft?.memo ?: "", tags = o.draft?.tags ?: emptyList(), photo = o.draft?.photo, care = o.draft?.care, trade = o.draft?.trade?.takeIf { t -> Stocks.stock(d, o.accountId, t.stockId) != null })
        // Into cash: the bills picked on +, else the app's guess to check on Home.
        val d2 = if (pay <= 0) d else if (bills != null) addTx(d, tx.copy(bills = bills)).first else guessNew(d, addTx(d, tx).first)
        return if (part) d2 else d2.copy(owed = d2.owed.map { if (it.id == owedId) it.copy(done = true) else it })
    }

    /**
     * The open "owes you" item whose person is named in what you typed for money received on + (PROD-103):
     * "Lena", "Lena paid back" or "von lena" all find Lena. Whole words only; the oldest one when several match.
     */
    fun owedFor(d: WalletData, text: String, today: LocalDate): Owed? {
        val words = text.lowercase().split(Regex("[^\\p{L}\\p{N}]+")).filter { it.isNotEmpty() }
        if (words.isEmpty()) return null
        val l = Ledger(d, today)
        return l.openOwed.filter { o ->
            val name = o.name.lowercase().split(Regex("[^\\p{L}\\p{N}]+")).filter { it.isNotEmpty() }
            name.isNotEmpty() && name.joinToString(" ").length >= 2 && words.windowed(name.size).any { it == name } && l.owedLeft(o) > 0
        }.minByOrNull { it.since }
    }

    /**
     * Money received on + that pays back [owedId]: up to what is still owed closes (or partly pays) the item,
     * anything above it is booked as ordinary money received ([receive], with its savings part).
     */
    fun receivePayback(d: WalletData, owedId: String, t: Tx, saveCents: Cents = 0, saveTo: String? = null): WalletData {
        val o = d.owed.firstOrNull { it.id == owedId } ?: return receive(d, t, saveCents, saveTo)
        val left = Ledger(d, t.date).owedLeft(o)
        val back = min(left, t.amountCents)
        if (back <= 0) return receive(d, t, saveCents, saveTo)
        // The bills picked on + go with the payback; the rest (if any) is plain money received.
        val d1 = settleOwed(d, owedId, t.date, back, intoAccount = t.accountId, bills = t.bills)
        val rest = t.amountCents - back
        return if (rest > 0) receive(d1, t.copy(amountCents = rest, bills = null), min(saveCents, rest), saveTo) else d1
    }

    /** Undoes the last payment of an item (earlier part payments stay) and opens it again. */
    fun unsettleOwed(d: WalletData, owedId: String): WalletData {
        val last = d.txs.filter { it.sourceId == owedId && (it.kind == TxKind.REPAY || it.kind == TxKind.IN) }.maxWithOrNull(compareBy({ it.date }, { it.id }))
        val d0 = undoBills(d, listOfNotNull(last))
        return d0.copy(
            txs = d0.txs.filter { it.id != last?.id },
            owed = d0.owed.map { if (it.id == owedId) it.copy(done = false) else it }
        )
    }

    fun deleteOwed(d: WalletData, owedId: String): WalletData =
        d.copy(owed = d.owed.filter { it.id != owedId }, hidden = d.hidden - "o:$owedId")

    /**
     * Money you borrowed (14 Dec pick 8A): it comes into [accountId] (not income) and paying it back waits as a
     * planned payment named [payBackName] under Coming up › To pay; paying that is not spending either.
     */
    fun borrow(d: WalletData, name: String, payBackName: String, amount: Cents, accountId: String, date: LocalDate): WalletData {
        val (pid, d1) = d.takeId()
        val d2 = d1.copy(planned = d1.planned + Planned("p$pid", payBackName.trim(), amount, null, accountId))
        return addTx(d2, Tx(0, TxKind.REPAY, amount, "Borrowed from ${name.trim()}", accountId, date, sourceId = "p$pid")).first
    }

    /** Money you borrowed and still owe: the open "Pay back" item and who it is from (audit 4 pick 17A). */
    data class Borrowed(val planned: Planned, val from: String)

    fun borrowedOpen(d: WalletData): List<Borrowed> = d.planned.filter { !it.done }.mapNotNull { p ->
        d.txs.firstOrNull { it.kind == TxKind.REPAY && it.sourceId == p.id && it.title.startsWith("Borrowed from ") }
            ?.let { Borrowed(p, it.title.removePrefix("Borrowed from ").trim()) }
    }

    /** The open borrowing whose person's name is in [text] ("Anna", "Rückzahlung Anna"). */
    fun borrowedFor(d: WalletData, text: String): Borrowed? {
        val words = text.lowercase().split(Regex("[^\\p{L}\\p{N}]+")).filter { it.isNotEmpty() }
        if (words.isEmpty()) return null
        return borrowedOpen(d).firstOrNull { b ->
            val name = b.from.lowercase().split(Regex("[^\\p{L}\\p{N}]+")).filter { it.isNotEmpty() }
            name.isNotEmpty() && name.joinToString(" ").length >= 2 && words.windowed(name.size).any { it == name }
        }
    }

    /**
     * Paying back borrowed money from + (pick 17A): up to what is still owed is not spending; it pays (part of)
     * the "Pay back" item. Anything above it is booked as [rest] (ordinary spending).
     */
    fun payBack(d: WalletData, plannedId: String, amount: Cents, accountId: String, date: LocalDate, rest: Tx? = null): WalletData {
        val p = d.planned.firstOrNull { it.id == plannedId && !it.done } ?: return rest?.let { addTx(d, it).first } ?: d
        val part = min(amount, p.amountCents)
        if (part <= 0) return d
        val (d1, _) = addTx(d, Tx(0, TxKind.BILL, part, p.name, accountId, date, sourceId = p.id))
        val d2 = guessNew(d, d1)
        var out = d2.copy(planned = d2.planned.map {
            // The whole loan stays known, so a payback changed or deleted later always leaves the right rest.
            val total = it.totalCents.takeIf { t -> t > 0 } ?: d.txs.firstOrNull { t -> t.kind == TxKind.REPAY && t.sourceId == p.id }?.amountCents ?: it.amountCents
            if (it.id != p.id) it else if (part >= it.amountCents) it.copy(done = true, totalCents = total) else it.copy(amountCents = it.amountCents - part, totalCents = total)
        })
        if (amount > part && rest != null) out = addTx(out, rest.copy(amountCents = amount - part)).first
        return out
    }

    fun addPlanned(d: WalletData, name: String, amount: Cents, accountId: String, date: LocalDate?, categoryId: String? = null): WalletData {
        val (id, d1) = d.takeId()
        return d1.copy(planned = d1.planned + Planned("p$id", name.trim(), amount, date, accountId, categoryId = categoryId))
    }

    /** Pays a planned payment; [amount] and [accountId] when it was more or less, or came from somewhere else. */
    fun payPlanned(d: WalletData, plannedId: String, date: LocalDate, amount: Cents? = null, accountId: String? = null, /** The form shows the foreign amount and its rate: booked just like that. */ keepRate: Boolean = false): WalletData {
        val p0 = d.planned.firstOrNull { it.id == plannedId } ?: return d
        if (p0.done) return d
        val p = p0.copy(amountCents = amount?.takeIf { it > 0 } ?: p0.amountCents, accountId = accountId?.takeIf { a -> d.accounts.any { it.id == a } } ?: p0.accountId)
        // Typed on +: everything of it comes back (kind, note, tags, receipt, split, foreign amount).
        if (p0.draft != null) return guessNew(d, Later.book(d, p.copy(amountCents = p0.amountCents), date, amount?.takeIf { it > 0 }, keepRate)).let { x ->
            x.copy(planned = x.planned.map { if (it.id == plannedId) it.copy(done = true) else it })
        }
        // A planned purchase with a category is spending once paid; without one it is a bill.
        val cat = p.categoryId?.takeIf { c -> d.categories.any { it.id == c && !it.isIncome } }
        val (d1, _) = addTx(d, Tx(0, if (cat != null) TxKind.OUT else TxKind.BILL, p.amountCents, p.name, p.accountId, date, categoryId = cat, sourceId = p.id))
        // Paid in cash: the app guesses the bills, to check on Home.
        val d2 = guessNew(d, d1)
        return d2.copy(planned = d2.planned.map { if (it.id == plannedId) it.copy(done = true) else it })
    }

    fun unpayPlanned(d: WalletData, plannedId: String): WalletData {
        val gone = { t: Tx -> t.sourceId == plannedId && (t.kind == TxKind.BILL || t.kind == TxKind.OUT || t.kind == TxKind.MOVE) }
        val d0 = undoBills(d, d.txs.filter(gone))
        return d0.copy(
            txs = d0.txs.filter { !gone(it) },
            // Nothing of it is paid any more: the whole amount is open again.
            planned = d0.planned.map { if (it.id == plannedId) it.copy(done = false, amountCents = it.totalCents.takeIf { t -> t > 0 } ?: it.amountCents, totalCents = 0) else it }
        )
    }

    fun deletePlanned(d: WalletData, plannedId: String): WalletData =
        d.copy(planned = d.planned.filter { it.id != plannedId }, hidden = d.hidden - "p:$plannedId")

    /**
     * Sets an account to a real balance by adding a correction entry.
     * For a depot, [target] is the cash in the depot: stocks have their own prices.
     */
    fun setBalance(d: WalletData, accountId: String, target: Cents, date: LocalDate): WalletData {
        val diff = balanceGap(d, accountId, target) ?: return d
        if (diff == 0L) return d
        return addTx(d, nativeTx(d, TxKind.ADJ, diff, "Balance corrected", accountId, date)).first
    }

    /** Title of spending found when correcting a balance (the bank shows less). */
    const val UNLOGGED_OUT = "Unlogged spending"
    /** Title of money in found when correcting a balance (the bank shows more). */
    const val UNLOGGED_IN = "Unlogged money in"

    /**
     * The real balance [target] minus what the app has now, in the account's own currency (a depot: its cash).
     * Goal money is set aside inside the account, so it is already part of what the app has (never counted twice).
     * Negative: the bank shows less. Null for an unknown account.
     */
    fun balanceGap(d: WalletData, accountId: String, target: Cents): Cents? {
        val l = Ledger(d)
        val a = l.account(accountId) ?: return null
        // In the account's own currency, so an account kept in dollars is set to an exact dollar amount.
        val current = if (a.kind == AccountKind.DEPOT) l.nativeCash(accountId) else l.nativeBalance(accountId)
        return target - current
    }

    /** Whether Correct balance asks what the difference was (not for a depot, whose cash is only corrected). */
    fun asksAboutGap(d: WalletData, accountId: String): Boolean =
        d.accounts.any { it.id == accountId && it.kind != AccountKind.DEPOT }

    /** Whether Correct balance asks what you owe (a plain number, no sign) instead of a signed balance: credit cards. */
    fun asksOwed(d: WalletData, accountId: String): Boolean =
        d.accounts.any { it.id == accountId && it.kind == AccountKind.CARD }

    /** What is owed on a card, as its balance: always minus (typing 280 owed sets the card to −280). */
    fun owedToBalance(owedCents: Cents): Cents = -kotlin.math.abs(owedCents)

    /**
     * Correct balance with an answer to "What was the difference?". [asEntry] true: a lower balance becomes
     * spending in [categoryId] (else Other) and a higher one money in (else Income), dated [date], so the month's
     * budget sees it, like "Count my cash". False (or a depot): a plain correction, as [setBalance].
     */
    fun correctBalance(d: WalletData, accountId: String, target: Cents, date: LocalDate, asEntry: Boolean, categoryId: String? = null): WalletData {
        val diff = balanceGap(d, accountId, target) ?: return d
        if (diff == 0L) return d
        if (!asEntry || !asksAboutGap(d, accountId)) return setBalance(d, accountId, target, date)
        val spent = diff < 0
        val cat = categoryId?.takeIf { c -> d.categories.any { it.id == c && (if (spent) Cats.canSpend(it) && !it.isIncome else Cats.canReceive(it)) } }
            ?: if (spent) (d.categories.firstOrNull { it.id == "other" && !it.isIncome } ?: d.categories.firstOrNull { !it.isIncome })?.id else MoneyIn.SALARY
        val t = nativeTx(d, if (spent) TxKind.OUT else TxKind.IN, kotlin.math.abs(diff), if (spent) UNLOGGED_OUT else UNLOGGED_IN, accountId, date)
        return addTx(d, t.copy(categoryId = cat)).first
    }

    /** Puts money aside (positive) or takes it out of savings (negative) inside a PART account. */
    fun putAside(d: WalletData, accountId: String, amount: Cents, date: LocalDate): WalletData {
        if (amount == 0L) return d
        val title = if (amount > 0) "Put aside" else "Taken from savings"
        return addTx(d, nativeTx(d, TxKind.SAVE, amount, title, accountId, date)).first
    }

    /**
     * How much can be set aside (the free money) / released (the plain set-aside part, goals not included) right
     * now, in the account's own currency (like [putAside]).
     */
    fun asideRoom(d: WalletData, accountId: String): Pair<Cents, Cents> {
        val l = Ledger(d)
        val bal = l.nativeBalance(accountId)
        val saved = max(0, min(l.nativeSavedPart(accountId), bal))
        // Money a card paid from here owes is as good as gone, so it can't be set aside (RED-01).
        return max(0, bal - saved - l.nativeGoalIn(accountId) + l.nativeCardDebtOf(accountId)) to saved
    }

    /**
     * Books every recurring payment that is due up to [today] as a BILL entry on its date,
     * then moves its next date forward. Safe to call often. One with "Ask me first" ([Recurring.ask]) is not
     * booked: it waits until you confirm it ([AskFirst.confirm]); its next date stays where it is.
     */
    fun processRecurring(d: WalletData, today: LocalDate): WalletData {
        var out = d
        val recs = d.recurring.map { r ->
            // A payment in a currency without a rate can't be valued yet: it stays due until there is one (Home asks for it).
            if (r.ask || !Ledger(d, today).hasRate(r.currency)) return@map r
            val due = Life.dates(r).takeWhile { !it.isAfter(today) }.take(1000).toList()
            if (due.isEmpty()) return@map Life.settle(r)
            due.forEach { out = bookRecurring(out, r, it, today) }
            Life.booked(r, due.last())
        }
        return out.copy(recurring = recs)
    }

    /**
     * Books one payment of [r] on [date], the way it's booked on its day: money in with its savings part,
     * a payment (converted if billed in another currency) with the shares others owe you. Doesn't move [r] on.
     */
    internal fun bookRecurring(d: WalletData, r0: Recurring, date: LocalDate, today: LocalDate): WalletData {
        val r = Life.on(r0, date)
        // Money put aside for this bill (25 Dec pick 34A) is free again and pays for it.
        return if (r.income || r.isMove) book(d, r, date, today) else Goals.payBill(book(d, r, date, today), r.id, Ledger(d, today).mainAmount(r), date)
    }

    private fun book(d: WalletData, r: Recurring, date: LocalDate, today: LocalDate): WalletData =
        // A standing move between your own accounts (pick 35A): never spending.
        if (r.isMove) {
            if (d.accounts.none { it.id == r.moveTo } || r.moveTo == r.accountId) d
            else guessNew(d, addTx(d, Tx(0, TxKind.MOVE, Ledger(d, today).mainAmount(r), r.name, r.accountId, date, toAccountId = r.moveTo, sourceId = r.id,
                fx = r.currency?.takeIf { it != d.settings.currency }?.let { c -> Ledger(d, today).rate(c)?.let { Fx(c, r.amountCents, it) } })).first)
        } else
        // A savings plan: moves the money to the depot and buys the stock (pick 10B).
        if (!r.income && r.stockId != null && r.depotId != null) Stocks.bookPlan(d, r, date)
        else if (r.income) {
            // Income kept in another currency (e.g. after a main-currency switch) is converted like bills.
            val l = Ledger(d, today)
            val code = r.currency?.takeIf { it != d.settings.currency }
            val fx = code?.let { c -> l.rate(c)?.let { Fx(c, r.amountCents, it) } }
            // Into cash: the app guesses the bills, to check on Home (pick 5A).
            guessNew(d, bookReceived(d, Tx(0, TxKind.IN, l.mainAmount(r), r.name, r.accountId, date, categoryId = MoneyIn.valid(d, r.categoryId) ?: MoneyIn.SALARY, sourceId = r.id, fx = fx), r.saveCents, r.saveTo))
        } else {
            // Billed in another currency: converted at the rate saved when it is booked.
            val l = Ledger(d, today)
            val code = r.currency?.takeIf { it != d.settings.currency }
            val main = l.mainAmount(r)
            val fee = if (code != null) l.feeFor(r.accountId, main, code) else 0L
            val fx = code?.let { c -> l.rate(c)?.let { Fx(c, r.amountCents, it, fee) } }
            val booked = guessNew(d, addTx(d, Tx(0, TxKind.BILL, main + fee, r.name, r.accountId, date, categoryId = r.categoryId?.takeIf { c -> d.categories.any { it.id == c && !it.isIncome } }, sourceId = r.id, fx = fx, shares = r.shares.filter { it.amountCents > 0 && it.name.isNotBlank() })).first)
            val billId = booked.txs.lastOrNull { it.kind == TxKind.BILL && it.sourceId == r.id }?.id
            // Shared with others: each one's part is money they owe you, expected on the payment day.
            r.shares.fold(booked) { acc, sh -> addShareOwed(acc, r, sh, date, billId) }
        }

    /** One person's part of a shared payment, as money they owe you (paying back is not income). */
    private fun addShareOwed(d: WalletData, r: Recurring, sh: Share, date: LocalDate, txId: Long?): WalletData {
        if (sh.amountCents <= 0 || sh.name.isBlank()) return d
        val (id, d1) = d.takeId()
        return d1.copy(owed = d1.owed + Owed("o$id", sh.name.trim(), sh.amountCents, r.accountId, lent = true, note = r.name, since = date, expected = date, txId = txId))
    }

    fun addRecurring(d: WalletData, r: Recurring): WalletData {
        val (id, d1) = d.takeId()
        return d1.copy(recurring = d1.recurring + r.copy(id = "r$id"))
    }

    fun updateRecurring(d: WalletData, r: Recurring): WalletData = d.copy(recurring = d.recurring.map { if (it.id == r.id) r else it })

    /** Leaves out the next payment: the one after it becomes the next. */
    fun skipNext(d: WalletData, id: String): WalletData =
        d.copy(recurring = d.recurring.map { if (it.id == id) Life.settle(it.copy(nextDate = Recur.after(it, it.nextDate))) else it })

    /** Pauses from today for [months]: payments until then are not booked; it starts again on the first date after the pause. */
    fun pauseRecurring(d: WalletData, id: String, months: Int, today: LocalDate): WalletData = Life.pause(d, id, today, months, today)

    /** Ends a pause now: the next date is the first one from today on. */
    fun resumeRecurring(d: WalletData, id: String, today: LocalDate): WalletData = Life.resume(d, id, today)

    /** Deletes a recurring payment. Payments already booked stay in the history. */
    fun deleteRecurring(d: WalletData, id: String): WalletData = d.copy(recurring = d.recurring.filter { it.id != id })

    fun toggleHidden(d: WalletData, key: String): WalletData =
        d.copy(hidden = if (key in d.hidden) d.hidden - key else d.hidden + key)

    fun updateAccount(d: WalletData, a: Account): WalletData = d.copy(accounts = d.accounts.map { if (it.id == a.id) a else it })

    fun addAccount(d: WalletData, name: String, kind: AccountKind, savings: SavingsMode, currency: String? = null): WalletData {
        val (id, d1) = d.takeId()
        val payFrom = if (kind == AccountKind.CARD) payerFor(d1.accounts, d1.settings.defaultAccountId) else null
        val s = if (kind == AccountKind.CARD || kind == AccountKind.DEPOT) SavingsMode.NONE else savings
        return d1.copy(accounts = d1.accounts + Account("a$id", name.trim(), kind, s, payFromId = payFrom, currency = currency?.takeIf { it != d1.settings.currency }))
    }

    /** The account a new card is paid from: the default account if it can pay, else the first bank account. */
    private fun payerFor(accounts: List<Account>, preferred: String?): String? =
        accounts.firstOrNull { it.id == preferred && it.kind == AccountKind.BANK }?.id
            ?: accounts.firstOrNull { it.kind == AccountKind.BANK && it.savings == SavingsMode.PART }?.id
            ?: accounts.firstOrNull { it.kind == AccountKind.BANK }?.id
            ?: accounts.firstOrNull { it.kind != AccountKind.CARD }?.id

    // ---------- money in, cards, travel ----------

    /**
     * Books money received and sends [saveCents] of it to savings: into the saved part of the same account,
     * or moved to another account. Remembers the split for next time.
     */
    fun receive(d: WalletData, t: Tx, saveCents: Cents, saveTo: String?): WalletData {
        val save = saveCents.coerceIn(0, t.amountCents)
        val out = bookReceived(d, t, save, saveTo)
        // A split is remembered; income without one leaves the last split as it was.
        return if (save > 0 && saveTo != null) out.copy(settings = out.settings.copy(lastSaveCents = save, lastSaveTo = saveTo)) else out
    }

    /** Books money received plus its savings part (into the same account's saved part, or moved to [saveTo]). */
    /** Where part of money received in [acct] can be put aside: its own saved part, or a savings / locked account. */
    fun saveTargets(d: WalletData, acct: String): List<Account> = d.accounts.filter { a ->
        !a.archived && a.kind != AccountKind.CARD &&
            ((a.id == acct && a.savings == SavingsMode.PART && a.kind != AccountKind.DEPOT) || (a.id != acct && (a.savings == SavingsMode.WHOLE || a.locked)))
    }

    /** The savings target actually used: [wanted] when it is allowed here, else another account first, else the own saved part. */
    fun saveTargetFor(d: WalletData, acct: String, wanted: String?): String? {
        val t = saveTargets(d, acct)
        return wanted?.takeIf { id -> t.any { it.id == id } } ?: t.firstOrNull { it.id != acct }?.id ?: t.firstOrNull()?.id
    }

    /**
     * After money received ([inId]) was edited, its savings part follows: at most the new amount, same date and
     * account; removed when it's no longer income or would now move money into its own account.
     */
    fun followReceivedPart(d: WalletData, inId: Long, stillIncome: Boolean, amount: Cents, acct: String, date: LocalDate): WalletData {
        val link = "in:$inId"
        val part = d.txs.firstOrNull { it.sourceId == link } ?: return d
        val drop = !stillIncome || (part.kind == TxKind.MOVE && part.toAccountId == acct) ||
            (part.kind == TxKind.SAVE && d.accounts.firstOrNull { it.id == acct }?.let { it.savings != SavingsMode.PART || it.kind == AccountKind.DEPOT } != false)
        if (drop) return undoBills(d, listOf(part)).let { d0 -> d0.copy(txs = d0.txs.filter { it.id != part.id }) }
        return updateTx(d, part.copy(amountCents = minOf(part.amountCents, amount), accountId = acct, date = date, fx = null, toFx = null))
    }

    private fun bookReceived(d: WalletData, t: Tx, saveCents: Cents, saveTo: String?): WalletData {
        val (booked, inTx) = addTx(d, t.copy(kind = TxKind.IN))
        var out = booked
        val save = saveCents.coerceIn(0, t.amountCents)
        val link = "in:${inTx.id}"
        if (save > 0 && saveTo != null && out.accounts.any { it.id == saveTo }) {
            // Kept in the same cash: the bills of that part move into the Set aside pocket too.
            out = if (saveTo == t.accountId) Cash.follow(addTx(out, Tx(0, TxKind.SAVE, save, "Saved from ${t.title.ifBlank { "income" }}", t.accountId, t.date, sourceId = link)).first, t.accountId, save, Cash.Pocket.SPEND, Cash.Pocket.SAVED)
            else addTx(out, Tx(0, TxKind.MOVE, save, "Saved from ${t.title.ifBlank { "income" }}", t.accountId, t.date, toAccountId = saveTo, sourceId = link)).first
        }
        return out
    }

    /** Pays [amount] of a card off from its paying account. */
    fun payCard(d: WalletData, cardId: String, amount: Cents, date: LocalDate): WalletData {
        val card = d.accounts.firstOrNull { it.id == cardId && it.kind == AccountKind.CARD } ?: return d
        val from = card.payFromId?.takeIf { id -> d.accounts.any { it.id == id } } ?: return d
        if (amount <= 0) return d
        return addTx(d, Tx(0, TxKind.MOVE, amount, "${card.name} paid off", from, date, toAccountId = cardId)).first
    }

    /** Cards with a pay day are paid off in full once a month, on that day (or the month's last day). */
    fun processCards(d: WalletData, today: LocalDate): WalletData {
        var out = if (d.loans.isEmpty()) d else Loans.tick(d, today)
        val month = MonthKey.of(today)
        for (card in d.accounts.filter { it.kind == AccountKind.CARD && it.payDay > 0 }) {
            if (card.paidMonth == month) continue
            val thisDue = YearMonth.from(today).let { it.atDay(minOf(card.payDay, it.lengthOfMonth())) }
            // App not opened since before last month's pay day: pay that one now, dated on its day.
            val prev = YearMonth.from(today).minusMonths(1)
            val missed = card.paidMonth != null && card.paidMonth < MonthKey.of(prev.atDay(1))
            val due = when {
                !today.isBefore(thisDue) -> thisDue
                missed -> prev.atDay(minOf(card.payDay, prev.lengthOfMonth()))
                else -> continue
            }
            val paidKey = MonthKey.of(due)
            // A card kept in a currency without a rate can't be valued yet: try again later instead of skipping the month.
            val l0 = Ledger(out, today)
            val cc = l0.curOf(card)
            if (cc != null && l0.rate(cc) == null) continue
            val owed = CardBill.takenOn(out, card, due, today)
            // Marked paid only when nothing was owed or the payment was booked; otherwise it is tried again.
            if (owed > 0) { val paid = payCard(out, card.id, owed, due); if (paid === out) continue; out = paid }
            out = out.copy(accounts = out.accounts.map { if (it.id == card.id) it.copy(paidMonth = paidKey) else it })
        }
        return out
    }

    /** Sets a card's pay day. A day already past this month starts next month, so nothing is paid by surprise. */
    fun setPayDay(d: WalletData, cardId: String, day: Int, today: LocalDate): WalletData {
        val m = YearMonth.from(today)
        val passed = day > 0 && !today.isBefore(m.atDay(minOf(day, m.lengthOfMonth())))
        return d.copy(accounts = d.accounts.map {
            // Not passed yet: last month counts as done, so a missed pay day this month is still caught up later.
            if (it.id == cardId) it.copy(payDay = day, paidMonth = if (day == 0) null else if (passed) MonthKey.of(today) else MonthKey.of(m.minusMonths(1).atDay(1))) else it
        })
    }

    /**
     * Makes [code] the main currency. Accounts keep the money they really hold: an account in the old main
     * currency becomes an account kept in it (and one kept in [code] becomes a main one). Every amount stored in
     * the old main currency (entries, limits, planned and owed money, pots) is converted at the saved rate, and
     * entries keep their exact amount in the old currency, so no balance changes. Needs a rate for [code].
     */
    fun switchMainCurrency(d: WalletData, code: String): WalletData {
        val s = d.settings
        if (code == s.currency || !Currency.known(code)) return d
        val r = s.rates[code]?.takeIf { it > 0 && it.isFinite() } ?: return d
        val old = s.currency
        fun conv(c: Cents): Cents = Math.round(c * r)
        val accts = d.accounts.map { a ->
            when (a.currency) {
                null, old -> a.copy(currency = old)
                code -> a.copy(currency = null)
                else -> a
            }.let { b -> b.allowanceCents?.let { b.copy(allowanceCents = conv(it)) } ?: b }
        }
        val acctCur = accts.associate { it.id to it.currency }
        fun convTx(t: Tx): Tx {
            // Exact amounts known for this entry, by currency, and their rate against the new main currency.
            val exact = LinkedHashMap<String, Fx>()
            exact[old] = Fx(old, t.amountCents, 1.0 / r)
            t.fx?.let { exact[it.code] = Fx(it.code, it.cents, it.rate / r, conv(it.feeCents)) }
            t.toFx?.let { exact[it.code] = Fx(it.code, it.cents, it.rate / r) }
            val amount = t.fx?.takeIf { it.code == code }?.let { f -> (if (t.amountCents < 0) -1 else 1) * kotlin.math.abs(f.cents) + conv(f.feeCents) }
                ?: t.toFx?.takeIf { it.code == code }?.cents ?: conv(t.amountCents)
            val sides = listOfNotNull(acctCur[t.accountId], if (t.kind == TxKind.MOVE) acctCur[t.toAccountId] else null).distinct()
            // Keep what was typed (fx), then make sure every account side has its exact amount.
            val keep = mutableListOf<Fx>()
            t.fx?.takeIf { it.code != code }?.let { keep += exact.getValue(it.code) }
            sides.filter { c -> keep.none { it.code == c } }.forEach { c -> exact[c]?.let { keep += it } }
            if (keep.size > 2) keep.removeAt(0)
            return t.copy(amountCents = amount, fx = keep.getOrNull(0), toFx = keep.getOrNull(1), shares = t.shares.map { it.copy(amountCents = conv(it.amountCents)) })
        }
        fun convRec(rc: Recurring): Recurring {
            // What friends pay and what goes to goals or savings is kept in the main currency.
            val kept = rc.copy(saveCents = conv(rc.saveCents), shares = rc.shares.map { it.copy(amountCents = conv(it.amountCents)) }, takeGoals = rc.takeGoals.mapValues { conv(it.value) })
            return when (rc.currency) {
                null, old -> kept.copy(currency = old)
                code -> kept.copy(currency = null)
                else -> kept
            }
        }
        fun convPlan(p: Planned): Planned = p.copy(amountCents = conv(p.amountCents), totalCents = conv(p.totalCents), split = p.split.map { (c, a) -> c to conv(a) }, draft = p.draft?.let(::convTx))
        fun convOwed(o: Owed): Owed = o.let { it.copy(amountCents = conv(it.amountCents), draft = it.draft?.let(::convTx), fx = if (it.fx?.code == code) null else it.fx?.let { f -> f.copy(rate = f.rate / r) } ?: if (it.lent) Fx(old, it.amountCents, 1.0 / r) else null) }
        val txs = d.txs.map(::convTx)
        val trip = s.tripCurrency?.takeIf { it != code }
        val rates = Currency.rebase(s.rates, old, code)
        return d.copy(
            accounts = accts, txs = txs,
            categories = d.categories.map { it.copy(limitCents = conv(it.limitCents)) },
            oldLimits = d.oldLimits.map { o -> o.copy(monthlyCents = conv(o.monthlyCents), keepCents = conv(o.keepCents), cats = o.cats.mapValues { conv(it.value) }) },
            recurring = d.recurring.map(::convRec),
            planned = d.planned.map(::convPlan),
            owed = d.owed.map(::convOwed),
            trash = d.trash.map { x -> x.copy(txs = x.txs.map(::convTx), planned = x.planned.map(::convPlan), owed = x.owed.map(::convOwed), recurring = x.recurring.map(::convRec)) },
            // Favourite prices and the partner's shared-budget amounts follow too (audit LOGIC-120).
            loans = d.loans.map { it.copy(totalCents = conv(it.totalCents), openCents = conv(it.openCents)) },
            things = d.things.map { it.copy(valueCents = conv(it.valueCents)) },
            trips = d.trips.map { x -> x.copy(cents = conv(x.cents), parts = x.parts.map { (c, a) -> c to conv(a) }) },
            restDone = d.restDone?.let { it.copy(cents = conv(it.cents)) },
            favs = d.favs.map { f -> f.amountCents?.let { f.copy(amountCents = conv(it)) } ?: f },
            share = d.share?.let { st -> st.copy(budget = st.budget.map { it.copy(cents = conv(it.cents)) }, ahead = st.ahead.map { it.copy(cents = conv(it.cents)) }) },
            goals = d.goals.map { g -> if (g.accountId == null || Goals.holdsMoney(g)) g.copy(targetCents = conv(g.targetCents), potCents = conv(g.potCents), keptCents = conv(g.keptCents), payCents = conv(g.payCents), billPut = conv(g.billPut), partnerCents = conv(g.partnerCents)) else g },
            settings = s.copy(
                currency = code, rates = rates, ratesDate = if (rates.isEmpty()) null else s.ratesDate,
                currencies = s.currencies - code + old,
                lastForeign = s.lastForeign?.takeIf { it != code }, tripCurrency = trip,
                plusFixed = s.plusFixed?.takeIf { it != code }, lastPicked = s.lastPicked?.takeIf { it != code },
                showIn = s.showIn?.takeIf { it != code },
                monthlyLimitCents = conv(s.monthlyLimitCents), keepCents = conv(s.keepCents), savingsGoalCents = conv(s.savingsGoalCents),
                travelSavingsStart = conv(s.travelSavingsStart), lastSaveCents = conv(s.lastSaveCents),
                travelBudgetCents = if (s.tripCurrency == null) conv(s.travelBudgetCents) else s.travelBudgetCents
            )
        )
    }

    /**
     * The day [code]'s saved rate is from when it is older than Settings.rateOldMonths, else null.
     * A typed rate counts from when it was typed; a fetched one only while live data is off.
     */
    fun oldRateSince(d: WalletData, code: String, today: LocalDate): LocalDate? {
        val s = d.settings
        if (s.rateOldMonths <= 0 || code == s.currency || s.rates[code] == null) return null
        val at = s.ratesTyped[code] ?: (if (s.liveRates) null else s.ratesFetched) ?: return null
        val day = runCatching { java.time.LocalDateTime.parse(at).toLocalDate() }.getOrNull() ?: runCatching { LocalDate.parse(at.take(10)) }.getOrNull() ?: return null
        return day.takeIf { !it.plusMonths(s.rateOldMonths.toLong()).isAfter(today) }
    }

    /** A rate typed by hand ("1 main = [rate] of [code]"), noted as typed; [pin] keeps it from live rates. */
    fun setRate(d: WalletData, code: String, rate: Double, now: String, pin: Boolean? = null): WalletData {
        if (!(rate > 0) || !rate.isFinite()) return d
        val s = d.settings
        val pinned = when (pin) { true -> s.pinnedRates + code; false -> s.pinnedRates - code; null -> s.pinnedRates }
        return d.copy(settings = s.copy(rates = s.rates + (code to rate), ratesTyped = s.ratesTyped + (code to now), pinnedRates = pinned))
    }

    /** Fetched rates replace the saved ones, except rates you pinned; a replaced rate is no longer "typed by you". */
    fun applyFetched(d: WalletData, got: Map<String, Double>, day: String, now: String): WalletData {
        val s = d.settings
        val use = got.filterKeys { it !in s.pinnedRates && it != s.currency }
        return d.copy(settings = s.copy(rates = s.rates + use, ratesTyped = s.ratesTyped - use.keys, ratesDate = day, ratesFetched = now))
    }

    /** Other currencies in use (picked on +, accounts, recurring payments, trip) that have no rate yet. */
    fun missingRates(d: WalletData): List<String> {
        val s = d.settings
        return ((if (s.multiCurrency) s.currencies else emptySet()) + d.accounts.mapNotNull { it.currency } + d.recurring.filter { !Life.isOver(it) }.mapNotNull { it.currency } + listOfNotNull(s.tripCurrency))
            .filter { it != s.currency && s.rates[it]?.let { r -> r > 0 && r.isFinite() } != true }.distinct().sorted()
    }

    /** Turns travel mode on or off. Returns the new data and, when turning off, how much of your savings the trip used. */
    fun setTravel(d: WalletData, on: Boolean, today: LocalDate = LocalDate.now(), budget: Cents = d.settings.travelBudgetCents): Pair<WalletData, Cents> {
        val savings = Ledger(d).savingsTotal
        return if (on) d.copy(settings = d.settings.copy(travelMode = true, travelSavingsStart = savings, travelStartDate = today, travelBudgetCents = max(0, budget))) to 0L
        else d.copy(settings = d.settings.copy(travelMode = false)) to maxOf(0, d.settings.travelSavingsStart - savings)
    }

    /** Sets the budget for the current trip (0 = no trip budget). */
    fun setTripBudget(d: WalletData, cents: Cents): WalletData = d.copy(settings = d.settings.copy(travelBudgetCents = max(0, cents)))

    /** One account typed in during the first-start setup. */
    data class SetupAccount(val name: String, val kind: AccountKind, val savings: SavingsMode, val balanceCents: Cents)

    /**
     * Replaces the starting accounts with the ones the user named, with their balances as opening balances,
     * and stores the budget choice. Only used before anything was entered.
     */
    fun finishSetup(
        d: WalletData, accounts: List<SetupAccount>, mode: LimitMode, amountCents: Cents,
        monthly: List<SetupMonthly> = emptyList(), today: LocalDate? = null, spentCents: Cents = 0, spentName: String = "Already spent"
    ): WalletData {
        var out = d
        val made = ArrayList<Account>()
        // Index in [accounts] -> id of the account made from it (for [SetupMonthly.accountIndex]).
        val idOf = HashMap<Int, String>()
        for ((i, a) in accounts.withIndex()) {
            if (a.name.isBlank()) continue
            val (id, d1) = out.takeId()
            out = d1
            idOf[i] = "a$id"
            made += Account("a$id", a.name.trim(), a.kind, if (a.kind == AccountKind.DEPOT || a.kind == AccountKind.CARD) SavingsMode.NONE else a.savings, openingCents = a.balanceCents)
        }
        if (made.isEmpty()) return d
        val payer = payerFor(made, null)
        made.replaceAll { if (it.kind == AccountKind.CARD) it.copy(payFromId = payer) else it }
        val everyday = made.firstOrNull { it.kind == AccountKind.BANK && it.savings == SavingsMode.PART }
            ?: made.firstOrNull { it.kind != AccountKind.CARD && it.kind != AccountKind.DEPOT } ?: made.first()
        val s = out.settings.copy(
            setupDone = true, limitMode = mode, defaultAccountId = everyday.id,
            monthlyLimitCents = if (mode == LimitMode.SPEND) amountCents else out.settings.monthlyLimitCents,
            keepCents = if (mode == LimitMode.KEEP) amountCents else out.settings.keepCents
        )
        out = out.copy(accounts = made, settings = s)
        if (today != null) for (m in monthly) out = addSetupMonthly(out, m, idOf[m.accountIndex], everyday.id, today)
        if (today != null && spentCents > 0) {
            val (id, d1) = out.takeId()
            out = d1.copy(txs = d1.txs + Tx(id, TxKind.OUT, spentCents, spentName, everyday.id, today.withDayOfMonth(1), categoryId = "other", sourceId = BEFORE))
        }
        return out
    }

    /** [Tx.sourceId] of what was already spent this month when the app was set up: it counts in the month, never in a balance. */
    const val BEFORE = "before"

    /** The step-3 payments whose day has already come this month ([SetupMonthly.day] past the month's end = its last day). */
    fun setupPassed(monthly: List<SetupMonthly>, today: LocalDate): List<SetupMonthly> =
        monthly.filter { !it.income && it.amountCents > 0 && minOf(it.day, today.lengthOfMonth()) <= today.dayOfMonth }

    /**
     * Setup step 3 (optional): pay, rent and subscriptions as "every month on day [day]".
     * [accountIndex] points into the accounts given to [finishSetup] (-1 = the everyday account).
     */
    data class SetupMonthly(val name: String, val amountCents: Cents, val day: Int, val income: Boolean, val accountIndex: Int = -1)

    /**
     * One step-3 row as a monthly [Recurring], with the same defaults as a new one from the Recurring form
     * (colour, category guessed from the name, "Ask me first" on for money in, off for payments).
     * Balances were typed as they are now, so the first payment is the first one after [today].
     */
    private fun addSetupMonthly(d: WalletData, m: SetupMonthly, accountId: String?, everydayId: String, today: LocalDate): WalletData {
        val name = m.name.trim()
        if (name.isBlank() || m.amountCents <= 0) return d
        val day = m.day.coerceIn(1, 31)
        val acct = d.accounts.firstOrNull { it.id == accountId && it.kind != AccountKind.CARD && it.kind != AccountKind.DEPOT }?.id ?: everydayId
        // Start in the latest month that has this day (a 31st starts in a 31-day month), so later months keep it.
        var ym = YearMonth.from(today)
        while (ym.lengthOfMonth() < day) ym = ym.minusMonths(1)
        val start = ym.atDay(day)
        val cat = if (m.income) MoneyIn.guess(d, name)?.categoryId ?: MoneyIn.incomeCats(d).firstOrNull()?.id ?: MoneyIn.SALARY
            else Recognition.guess(name, d.learned, Cats.guessIds(d, received = false), Recognition.peopleOf(d))?.categoryId
        val r0 = Recurring(
            "", name, m.amountCents, 1, RepeatUnit.MONTH, start, acct,
            if (m.income) 0xFF16A34A else 0xFFE91E63, startDate = start, income = m.income, categoryId = cat, ask = m.income
        )
        return addRecurring(d, r0.copy(nextDate = Recur.after(r0, today)))
    }

    /** Moves an account up (-1) or down (+1) in the list; Home shows accounts in this order. */
    fun moveAccount(d: WalletData, id: String, delta: Int): WalletData {
        val i = d.accounts.indexOfFirst { it.id == id }
        // Archived accounts are skipped, so a step always passes one visible account.
        var j = i + delta
        while (j in d.accounts.indices && d.accounts[j].archived) j += delta
        if (i < 0 || j !in d.accounts.indices) return d
        val list = d.accounts.toMutableList()
        list.add(j, list.removeAt(i))
        return d.copy(accounts = list)
    }

    /** Only accounts without any entries can be removed, so history never breaks. */
    /** Only an empty account that nothing upcoming uses can be archived (its history stays). */
    fun canArchive(d: WalletData, id: String, today: LocalDate): Boolean =
        d.accounts.count { !it.archived } > 1 && Ledger(d, today).nativeBalance(id) == 0L && d.txs.none { it.date.isAfter(today) && (it.accountId == id || it.toAccountId == id) } &&
            d.recurring.none { (it.accountId == id || it.saveTo == id || it.moveTo == id || it.depotId == id) && !Life.isOver(it) } && d.owed.none { it.accountId == id && !it.done } &&
            d.planned.none { (it.accountId == id || it.draft?.toAccountId == id) && !it.done } && d.accounts.none { it.payFromId == id && !it.archived }

    /** Archives or brings back an account; the default account moves to another one when archived. */
    fun setArchived(d: WalletData, id: String, archived: Boolean): WalletData {
        val out = d.copy(accounts = d.accounts.map { if (it.id == id) it.copy(archived = archived) else it })
        if (!archived || out.settings.defaultAccountId != id) return out
        // A normal account takes over, never a credit card (or a locked one) while there is another.
        val open = out.accounts.filter { !it.archived && it.kind != AccountKind.DEPOT }
        val next = (open.firstOrNull { it.kind == AccountKind.BANK && !it.locked } ?: open.firstOrNull { it.kind == AccountKind.CASH && !it.locked } ?: open.firstOrNull { it.kind != AccountKind.CARD } ?: open.firstOrNull())?.id ?: return out
        return out.copy(settings = out.settings.copy(defaultAccountId = next))
    }

    fun canDeleteAccount(d: WalletData, id: String): Boolean =
        d.accounts.size > 1 && d.txs.none { it.accountId == id || it.toAccountId == id } &&
            d.recurring.none { (it.accountId == id || it.saveTo == id || it.moveTo == id || it.depotId == id) && !Life.isOver(it) } && d.owed.none { it.accountId == id && !it.done } &&
            d.planned.none { (it.accountId == id || it.draft?.toAccountId == id) && !it.done } && d.goals.none { it.accountId == id }

    fun deleteAccount(d: WalletData, id: String): WalletData {
        if (!canDeleteAccount(d, id)) return d
        val accounts = d.accounts.filter { it.id != id }.map {
            if (it.payFromId == id) it.copy(payFromId = payerFor(d.accounts.filter { a -> a.id != id }, d.settings.defaultAccountId.takeIf { x -> x != id })) else it
        }
        val s = if (d.settings.defaultAccountId == id) d.settings.copy(defaultAccountId = accounts.first().id) else d.settings
        // Ended recurring payments of this account go with it: there is nothing left to restart them on.
        return d.copy(accounts = accounts, settings = s, recurring = d.recurring.filter { it.accountId != id && it.saveTo != id && it.moveTo != id && it.depotId != id })
    }

    fun updateCategory(d: WalletData, c: Category): WalletData = d.copy(categories = d.categories.map { if (it.id == c.id) c else it })

    /** Adds a spending category, or with [moneyIn] a money-in one ([asIncome]: counts as income). */
    fun addCategory(d: WalletData, name: String, color: Long, icon: String, moneyIn: Boolean = false, asIncome: Boolean = false): Pair<WalletData, String> {
        val (id, d1) = d.takeId()
        val cid = "c$id"
        val list = d1.categories.toMutableList()
        if (moneyIn) {
            list.add(Category(cid, name, color, icon, isIncome = true, asIncome = asIncome))
            return d1.copy(categories = list) to cid
        }
        val incomeAt = list.indexOfFirst { it.isIncome }.let { if (it < 0) list.size else it }
        list.add(incomeAt, Category(cid, name, color, icon, onReceived = false))
        return d1.copy(categories = list) to cid
    }

    /** How many entries, payments and plans are in a category. */
    fun categoryUses(d: WalletData, id: String): Int =
        d.txs.count { it.categoryId == id } + d.recurring.count { it.categoryId == id } + d.planned.count { it.categoryId == id || it.split.any { x -> x.first == id } } + d.owed.count { it.refundCat == id }

    /**
     * Deletes a category. Everything in it moves to [into] (25 Dec pick 88 A), and so do the words it learned; when
     * both have a monthly limit they are added up. Without [into]: "Other", for money in "Income".
     */
    fun deleteCategory(d: WalletData, id: String, into: String? = null): WalletData {
        if (id == "other" || id == MoneyIn.SALARY) return d
        val c = d.categories.firstOrNull { it.id == id } ?: return d
        val to = into?.takeIf { x -> x != id && d.categories.any { it.id == x && it.isIncome == c.isIncome } } ?: if (c.isIncome) MoneyIn.SALARY else "other"
        fun swap(x: String?) = if (x == id) to else x
        fun tx(t: Tx) = if (t.categoryId == id) t.copy(categoryId = to) else t
        fun plan(p: Planned) = p.copy(categoryId = swap(p.categoryId), draft = p.draft?.let(::tx), split = p.split.map { (x, a) -> (if (x == id) to else x) to a })
        fun rec(r: Recurring) = r.copy(categoryId = swap(r.categoryId))
        fun owe(o: Owed) = o.copy(refundCat = swap(o.refundCat), draft = o.draft?.let(::tx))
        return d.copy(
            categories = d.categories.filter { it.id != id }.map { if (it.id == to && it.limitCents > 0 && c.limitCents > 0) it.copy(limitCents = it.limitCents + c.limitCents) else it },
            txs = d.txs.map(::tx),
            planned = d.planned.map(::plan),
            recurring = d.recurring.map(::rec),
            // Money still expected keeps its kind: a refund stays money back, never becomes income.
            owed = d.owed.map(::owe),
            learned = d.learned.mapValues { (_, v) -> if (v == id) to else v },
            favs = d.favs.map { it.copy(categoryId = swap(it.categoryId)) },
            trash = d.trash.map { x -> x.copy(txs = x.txs.map(::tx), planned = x.planned.map(::plan), owed = x.owed.map(::owe), recurring = x.recurring.map(::rec)) },
            settings = d.settings.copy(catsFixed = d.settings.catsFixed - id),
            // Earlier months and bank rules follow too, so an old month doesn't look overspent after joining two categories.
            oldLimits = d.oldLimits.map { o -> o.cats[id]?.let { x -> o.copy(cats = (o.cats - id).let { m -> m[to]?.let { y -> m + (to to y + x) } ?: m }) } ?: o },
            bankRules = d.bankRules.mapValues { (_, r) -> r.copy(categoryId = swap(r.categoryId)) }
        )
    }

    fun upsertStock(d: WalletData, accountId: String, s: Stock): WalletData {
        val a = d.accounts.firstOrNull { it.id == accountId } ?: return d
        val stocks = if (a.stocks.any { it.id == s.id }) a.stocks.map { if (it.id == s.id) s else it } else a.stocks + s
        return updateAccount(d, a.copy(stocks = stocks))
    }

    fun deleteStock(d: WalletData, accountId: String, stockId: String): WalletData {
        val a = d.accounts.firstOrNull { it.id == accountId } ?: return d
        return updateAccount(d, a.copy(stocks = a.stocks.filter { it.id != stockId }))
    }

    fun newStockId(d: WalletData): Pair<String, WalletData> { val (id, d1) = d.takeId(); return "s$id" to d1 }

    // ---------- month wrap-up ----------

    data class WrapUp(val month: YearMonth, val stats: Ledger.MonthStats, val leftover: Cents, val canPutAside: Cents)

    /** When a new month has started since the user last looked, the summary of the month before. */
    fun pendingWrapUp(d: WalletData, today: LocalDate): WrapUp? {
        // Budget months (audit 4 pick 12B): with a payday start the wrap-up comes on payday.
        val now = MonthKey.budget(d, today)
        val last = d.lastSeenMonth ?: return null
        if (last >= now) return null
        val prev = BudgetPeriod(d).monthOf(today).minusMonths(1)
        val l = Ledger(d, today)
        val stats = l.monthStats(prev)
        val leftover = max(0, stats.leftCents)
        // Putting aside only means something in an everyday account with a saved part.
        val acct = l.account(d.settings.defaultAccountId)
        val room = if (d.settings.limitMode == LimitMode.SPEND && acct != null && l.curOf(acct) == null && acct.savings == SavingsMode.PART && acct.kind != AccountKind.DEPOT) asideRoom(d, acct.id).first else 0
        return WrapUp(prev, stats, leftover, min(leftover, max(0, room)))
    }

    /**
     * Puts the leftover aside and closes the wrap-up. Dated today: back-dating it would change last month's
     * balances and could put aside money already spent since.
     */
    fun applyWrapUp(d: WalletData, w: WrapUp, today: LocalDate): WalletData {
        val room = asideRoom(d, d.settings.defaultAccountId).first
        val amount = min(w.canPutAside, max(0, room))
        val withSave = if (amount > 0) putAside(d, d.settings.defaultAccountId, amount, today) else d
        return dismissWrapUp(withSave, today)
    }

    fun dismissWrapUp(d: WalletData, today: LocalDate): WalletData = d.copy(lastSeenMonth = MonthKey.budget(d, today))
}
