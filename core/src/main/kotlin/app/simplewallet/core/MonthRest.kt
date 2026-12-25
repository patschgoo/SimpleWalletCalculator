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

    /** How much of [w]'s leftover can go to [to] now. */
    fun room(d: WalletData, w: Ops.WrapUp, to: String, today: LocalDate): Cents {
        if (d.settings.limitMode != LimitMode.SPEND || w.leftover <= 0) return 0
        if (to == SAVE) return min(w.canPutAside, max(0, Ops.asideRoom(d, d.settings.defaultAccountId).first))
        if (goals(d).none { it.id == to }) return 0
        return max(0, min(w.leftover, Goals.maxPutIn(d, to, d.settings.defaultAccountId, today)))
    }

    /** The goals it can go to: open, saved up for (not "every month" or a bill's), in your own currency. */
    fun goals(d: WalletData): List<Goal> {
        val l = Ledger(d)
        return d.goals.filter { g -> !g.done && !g.monthly && g.billId == null && g.accountId != d.settings.defaultAccountId && Goals.currencyOf(l, g) == null && Goals.room(l, g) > 0 }
    }

    /** The choices of the month-end card, in the order of your goals, "Just savings" last. */
    fun targets(d: WalletData, w: Ops.WrapUp, today: LocalDate): List<String> = (goals(d).map { it.id } + SAVE).filter { room(d, w, it, today) > 0 }

    /** Puts the leftover into [to] and closes the month. Dated today, like [Ops.applyWrapUp]. */
    fun apply(d: WalletData, w: Ops.WrapUp, to: String, today: LocalDate): WalletData {
        val c = room(d, w, to, today)
        val out = if (c <= 0) d else if (to == SAVE) Ops.putAside(d, d.settings.defaultAccountId, c, today) else Goals.putIn(d, to, c, d.settings.defaultAccountId, today)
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
