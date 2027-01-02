package app.simplewallet.core

import java.time.LocalDate
import kotlin.math.max
import kotlin.math.min

/** What the app put away by itself when a month ended: shown once on Home, with Undo. [to]: a goal's id or [MonthRest.SAVE]. */
data class RestDone(val month: String, val cents: Cents, val to: String, val txIds: List<Long>)

/** What is left when a month ends goes into a goal you pick, or always by itself (25 Dec picks 75 A and 75 B). */
object MonthRest {
    /** "Just savings": set aside in the everyday account, not for a goal. */
    const val SAVE = "save"

    /**
     * The account it comes from: with a limit the default one; with "Keep at least" the free money can be in any
     * everyday account, so the one that fits best (2 Jan pick 1A).
     */
    private fun from(d: WalletData, wanted: Cents, today: LocalDate): String? =
        if (d.settings.limitMode == LimitMode.SPEND) d.settings.defaultAccountId
        else if (d.settings.travelMode) null else KeepSaving.sources(Ledger(d, today), wanted).firstOrNull()?.id

    /** How much of [w]'s leftover can go to [to] now. */
    fun room(d: WalletData, w: Ops.WrapUp, to: String, today: LocalDate): Cents {
        if (w.leftover <= 0) return 0
        val from = from(d, w.leftover, today) ?: return 0
        // "Keep at least": never more than is still above what you keep.
        val most = if (d.settings.limitMode == LimitMode.SPEND) w.leftover else Ledger(d, today).let { l -> min(w.leftover, min(Goals.canGive(l, from), l.monthStats(l.curMonth).leftCents)) }
        if (most <= 0) return 0
        if (to == SAVE) return if (d.settings.limitMode == LimitMode.SPEND) min(w.canPutAside, max(0, Ops.asideRoom(d, from).first)) else most
        if (goals(d, from).none { it.id == to }) return 0
        return max(0, min(most, Goals.maxPutIn(d, to, from, today)))
    }

    /** The goals it can go to: open, saved up for (not "every month" or a bill's), in your own currency. */
    fun goals(d: WalletData, from: String = d.settings.defaultAccountId): List<Goal> {
        val l = Ledger(d)
        return d.goals.filter { g -> !g.done && !g.monthly && g.billId == null && g.accountId != from && Goals.currencyOf(l, g) == null && Goals.room(l, g) > 0 }
    }

    /** The choices of the month-end card, in the order of your goals, "Just savings" last. */
    fun targets(d: WalletData, w: Ops.WrapUp, today: LocalDate): List<String> = (goals(d, from(d, w.leftover, today) ?: "").map { it.id } + SAVE).filter { room(d, w, it, today) > 0 }

    /** Puts the leftover, or [amount] of it, into [to] and closes the month. Dated today, like [Ops.applyWrapUp]. */
    fun apply(d: WalletData, w: Ops.WrapUp, to: String, today: LocalDate, amount: Cents? = null): WalletData {
        val c = room(d, w, to, today).let { if (amount == null) it else min(it, amount) }
        val from = from(d, w.leftover, today)
        val out = if (c <= 0 || from == null) d else if (to == SAVE) Cash.follow(Ops.putAside(d, from, c, today), from, c, Cash.Pocket.SPEND, Cash.Pocket.SAVED) else Goals.putIn(d, to, c, from, today)
        return Ops.dismissWrapUp(out, today)
    }

    /** "Always by itself": does it when a new month starts. The card asks as usual when nothing can go there. */
    fun auto(d: WalletData, today: LocalDate): WalletData {
        val to = d.settings.restTo ?: return d
        val w = Ops.pendingWrapUp(d, today) ?: return d
        val c = room(d, w, to, today)
        if (c <= 0) return d
        val had = d.txs.map { it.id }.toSet()
        val out = apply(d, w, to, today)
        return out.copy(restDone = RestDone(w.month.toString(), c, to, out.txs.map { it.id }.filter { it !in had }))
    }

    /** Whether the money is still where the app put it. */
    fun canUndo(d: WalletData, today: LocalDate): Boolean {
        val r = d.restDone ?: return false
        val txs = d.txs.filter { it.id in r.txIds }
        return txs.isNotEmpty() && txs.size == r.txIds.size && txs.all { t ->
            when (t.kind) {
                TxKind.GOAL -> Goals.canUndo(d, t, today)
                TxKind.SAVE -> Ledger(d, today).let { min(it.nativeSavedPart(t.accountId), it.nativeBalance(t.accountId)) } >= t.amountCents
                else -> true
            }
        }
    }

    fun undo(d: WalletData, today: LocalDate): WalletData {
        val r = d.restDone ?: return d
        val out = if (canUndo(d, today)) r.txIds.fold(d) { x, id -> Ops.deleteTx(x, id) } else d
        return out.copy(restDone = null)
    }
}
