package app.simplewallet.core

import java.time.LocalDate
import kotlin.math.max
import kotlin.math.min

/**
 * A purchase that needs more than the account has free (2 Jan pick 2B): part of it comes out of what is set aside
 * there. + says so and lets you choose which part it is, so the goal and the account fit together at once.
 */
object AsidePay {
    /** Money set aside in the account: a goal's id, or null for the part that isn't in a goal. */
    data class Part(val goalId: String?, val cents: Cents)

    /** [free]: what is free there before the purchase. [short]: how much comes from [parts]. [other]: an account that could pay it all. */
    data class Ask(val accountId: String, val free: Cents, val short: Cents, val parts: List<Part>, val other: String?)

    /** Null when the free money is enough, or nothing is set aside there. Cash with counted bills has its own question. */
    fun ask(l: Ledger, accountId: String, amount: Cents): Ask? {
        val a = l.account(accountId) ?: return null
        if (amount <= 0 || l.data.settings.travelMode || a.kind == AccountKind.CARD || a.kind == AccountKind.DEPOT || a.cashCounted || a.notMine || l.curOf(a) != null) return null
        val parts = parts(l, a)
        val free = max(0, l.nativeBalance(a.id) - parts.sumOf { it.cents })
        val short = min(amount - free, parts.sumOf { it.cents })
        if (short <= 0) return null
        val other = l.mine.filter { !it.archived && !it.locked && it.id != a.id && it.savings != SavingsMode.WHOLE && it.kind != AccountKind.CARD && it.kind != AccountKind.DEPOT && !it.coinsOnly && l.curOf(it) == null && Goals.canGive(l, it.id) >= amount }
            .sortedWith(compareByDescending<Account> { it.id == l.data.settings.defaultAccountId }.thenByDescending { it.kind == AccountKind.BANK }.thenByDescending { Goals.canGive(l, it.id) }).firstOrNull()
        return Ask(a.id, free, short, parts, other?.id)
    }

    /** The part that isn't in a goal first, it hurts least; then the goals, the fullest first. */
    private fun parts(l: Ledger, a: Account): List<Part> = listOf(Part(null, if (a.savings == SavingsMode.PART) max(0, min(l.nativeSavedPart(a.id), l.nativeBalance(a.id))) else 0))
        .plus(l.data.goals.filter { Goals.holdsMoney(it) }.map { Part(it.id, Goals.heldBy(l.data, it)[a.id] ?: 0) }.sortedByDescending { it.cents })
        .filter { it.cents > 0 }

    /** Frees [Ask.short] for the purchase, first from [first] (an entry of [Ask.parts]), and only if that isn't enough from the others. */
    fun release(d: WalletData, ask: Ask, first: Part, date: LocalDate): WalletData {
        var left = ask.short
        var out = d
        for (x in listOf(first) + (ask.parts - first)) {
            val c = min(left, x.cents)
            if (c <= 0) continue
            out = if (x.goalId == null) Ops.putAside(out, ask.accountId, -c, date) else Goals.takeOut(out, x.goalId, c, null, date, fromId = ask.accountId)
            left -= c
        }
        return out
    }
}
