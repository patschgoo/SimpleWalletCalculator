package app.simplewallet

import android.content.Context
import app.simplewallet.core.LoyaltyCard

/** Which loyalty cards are shown at the till (25 Dec pick 118): the last one, and how often each. Only on this phone. */
object CardUse {
    private fun prefs(ctx: Context) = ctx.getSharedPreferences("cardUse", Context.MODE_PRIVATE)

    fun shown(ctx: Context, id: String) {
        val p = prefs(ctx)
        p.edit().putString("last", id).putInt("n:$id", p.getInt("n:$id", 0) + 1).apply()
    }

    fun last(ctx: Context, cards: List<LoyaltyCard>): LoyaltyCard? = prefs(ctx).getString("last", null).let { id -> cards.firstOrNull { it.id == id } } ?: cards.firstOrNull()

    /** The [n] cards used most, in the order of the list, so a tile stays where it is. */
    fun top(ctx: Context, cards: List<LoyaltyCard>, n: Int): List<LoyaltyCard> {
        if (cards.size <= n) return cards
        val p = prefs(ctx)
        val best = cards.sortedByDescending { p.getInt("n:${it.id}", 0) }.take(n).toSet()
        return cards.filter { it in best }
    }
}
