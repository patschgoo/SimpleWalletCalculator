package app.simplewallet.core

import java.time.LocalDate
import kotlin.math.max
import kotlin.math.min

/**
 * Raising "Keep at least" counts as saving (28 Dec picks 1A, 2B, 3B, 4A, 5B). Free money never includes what is set
 * aside, so the raise is booked as set aside (or moved) and [Settings.keepCents] stays at the amount before: raising
 * it too would take the same euros off twice.
 */
object KeepSaving {
    /** Set aside in the accounts you spend from (plain and in goals): already out of [Ledger.spendable]. */
    fun aside(l: Ledger): Cents = l.mine.filter { it.kind != AccountKind.CARD && !it.locked && it.savings != SavingsMode.WHOLE }.sumOf { l.savingsOf(it.id) }

    /** "Keep at least" as shown and typed: what is kept plus what is set aside (pick 5B). */
    fun shown(l: Ledger): Cents = l.data.settings.keepCents + aside(l)

    /** What to keep of the free money, so that [typed] stays in all. */
    fun keepFor(l: Ledger, typed: Cents): Cents = max(0, typed - aside(l))

    /** How much more [typed] is than now; 0 when it isn't, or when "Keep at least" isn't what you use. */
    fun raise(l: Ledger, typed: Cents): Cents =
        if (l.data.settings.limitMode != LimitMode.KEEP || l.data.settings.travelMode) 0 else max(0, typed - shown(l))

    /** Accounts the saved money can be in: everyday ones with free money. First the one that fits [wanted] best. */
    fun sources(l: Ledger, wanted: Cents): List<Account> = l.mine
        .filter { !it.archived && !it.locked && it.savings == SavingsMode.PART && it.kind != AccountKind.CARD && it.kind != AccountKind.DEPOT && l.curOf(it) == null && Goals.canGive(l, it.id) > 0 }
        .sortedWith(compareByDescending<Account> { Goals.canGive(l, it.id) >= wanted }.thenByDescending { it.id == l.data.settings.defaultAccountId }.thenByDescending { Goals.canGive(l, it.id) })

    /** Accounts it can have been moved to: savings and locked ones (pick 2B). */
    fun targets(l: Ledger): List<Account> = l.mine
        .filter { !it.archived && it.locked && it.kind != AccountKind.CARD && !it.coinsOnly && l.curOf(it) == null }

    /** Goals it can count for; the one for every month first (pick 3B). A savings account goal follows its account by itself. */
    fun goals(l: Ledger): List<Goal> = l.data.goals
        .filter { !it.done && Goals.holdsMoney(it) && Goals.room(l, it) > 0 }.sortedByDescending { it.monthly }

    /** How much of [amount] is booked as saved, and how much of that goes into the goal. */
    data class Plan(val saved: Cents, val toGoal: Cents)

    fun plan(l: Ledger, amount: Cents, fromId: String?, goalId: String?): Plan {
        val saved = if (fromId == null) 0 else max(0, min(amount, Goals.canGive(l, fromId)))
        val g = l.data.goals.firstOrNull { it.id == goalId && Goals.holdsMoney(it) }
        return Plan(saved, if (g == null) 0 else min(saved, Goals.room(l, g)))
    }

    /** You typed [typed], more than before, and saved the difference. What can't be booked as saved is only kept. */
    fun saveRaise(d: WalletData, typed: Cents, fromId: String?, toId: String?, goalId: String?, date: LocalDate): WalletData {
        val l = Ledger(d, date)
        val more = raise(l, typed)
        val saved = plan(l, more, fromId, goalId).saved
        return keep(book(d, saved, fromId, toId, goalId, date), d.settings.keepCents + more - saved)
    }

    /** The most of what you keep that can be marked as saved already. */
    fun maxAlready(l: Ledger, fromId: String?): Cents = if (fromId == null) 0 else min(l.data.settings.keepCents, Goals.canGive(l, fromId))

    /** [amount] of what you keep was saved earlier (pick 4A): it is set aside now and leaves the kept part. */
    fun saveAlready(d: WalletData, amount: Cents, fromId: String?, toId: String?, goalId: String?, date: LocalDate): WalletData {
        val saved = max(0, min(amount, maxAlready(Ledger(d, date), fromId)))
        return keep(book(d, saved, fromId, toId, goalId, date), d.settings.keepCents - saved)
    }

    private fun keep(d: WalletData, cents: Cents) = d.copy(settings = d.settings.copy(limitMode = LimitMode.KEEP, keepCents = max(0, cents)))

    /** Moves [amount] to [toId] (null: it stays in [fromId]), then the goal takes what it needs and the rest is set aside. */
    private fun book(d: WalletData, amount: Cents, fromId: String?, toId: String?, goalId: String?, date: LocalDate): WalletData {
        if (amount <= 0 || fromId == null) return d
        var out = d
        val moved = toId != null && toId != fromId
        val at = if (moved) toId!! else fromId
        if (moved) {
            out = Ops.addTx(out, Tx(0, TxKind.MOVE, amount, "", fromId, date, toAccountId = at)).first
            out = Cash.follow(out, fromId, amount, Cash.Pocket.SPEND, null)
            out = Cash.follow(out, at, amount, null, Cash.Pocket.SAVED)
        }
        val goal = if (goalId == null) 0 else Goals.capPutIn(out, goalId, amount, at, date)
        if (goal > 0) out = Goals.putIn(out, goalId!!, goal, at, date)
        // Money in a savings account is set aside as a whole.
        if (!moved && amount > goal) {
            out = Ops.putAside(out, at, amount - goal, date)
            out = Cash.follow(out, at, amount - goal, Cash.Pocket.SPEND, Cash.Pocket.SAVED)
        }
        return out
    }

    /**
     * What [txs] took out of your free money to save it: set aside, put into goals, or moved to a savings or locked
     * account, minus the reverse. Never below 0. A purchase from a goal doesn't lower it.
     */
    fun savedFrom(l: Ledger, txs: List<Tx>): Cents {
        fun open(id: String?) = l.account(id).let { it != null && !it.locked && !it.notMine && it.savings != SavingsMode.WHOLE }
        var sum = 0L
        val own = txs.filter { !Partner.isPartners(l.data, it) }
        for (t in own) when (t.kind) {
            TxKind.SAVE -> if (open(t.accountId)) sum += t.amountCents
            TxKind.MOVE -> { val from = open(t.accountId); val to = open(t.toAccountId); if (from && !to) sum += t.amountCents else if (to && !from) sum -= t.amountCents }
            else -> {}
        }
        for ((id, ts) in own.filter { it.kind == TxKind.GOAL && open(it.accountId) }.groupBy { it.sourceId }) {
            val net = ts.filter { it.title != Goals.INTERNAL }.sumOf { it.amountCents }
            val inner = ts.filter { it.title == Goals.INTERNAL }.sumOf { it.amountCents }
            // An Every month goal hands over to the plain set-aside part (a SAVE or MOVE beside it); a buy goal was spent.
            sum += if (l.data.goals.firstOrNull { it.id == id }?.monthly != false) net + inner else if (net > 0) max(0, net + inner) else net
        }
        return max(0, sum)
    }
}
