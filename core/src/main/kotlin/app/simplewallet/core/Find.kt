package app.simplewallet.core

import kotlin.math.abs

/** Search in the entries (25 Dec pick 83 A): names as they are shown, notes, tags, accounts, and amounts. */
object Find {
    /**
     * The amounts [q] stands for, in cents: "49,90" is just that, "49,9" 49,90 to 49,99 and "49" every 49 and
     * something. Null when it isn't an amount.
     */
    fun amounts(q: String): LongRange? {
        val t = q.trim().trimStart('−', '-', '+').removeSuffix(Money.currency.symbol).trim()
        if (t.isEmpty() || t.any { !it.isDigit() && it !in ".,' \u00A0" }) return null
        val cents = Money.parse(t) ?: return null
        // How many digits were typed behind the decimal mark: "1.000" has none, it is a thousand.
        val typed = t.takeLastWhile { it.isDigit() }.length.takeIf { it < t.length && it <= 2 && t[t.length - it - 1] in ".," } ?: 0
        return when (typed) { 0 -> cents..cents + 99; 1 -> cents..cents + 9; else -> cents..cents }
    }

    /** Does [t] match [q]? [names]: everything shown for it. Every word has to be in there, or the amount fits. */
    fun matches(t: Tx, q: String, names: List<String>): Boolean {
        if (q.isBlank()) return true
        amounts(q)?.let { r -> if (listOfNotNull(t.amountCents, t.myCents, t.fx?.cents, t.toFx?.cents).any { abs(it) in r }) return true }
        val text = names.joinToString("\n").lowercase()
        return q.trim().lowercase().split(Regex("\\s+")).all { it in text }
    }
}

/** The parts of Home, in your order, without the ones switched off (25 Dec pick 81 A). */
object HomeParts {
    const val TOTAL = "total"; const val LEFT = "left"; const val ACCOUNTS = "accounts"; const val RECENT = "recent"
    const val COMING = "coming"; const val MONTH = "month"; const val RECURRING = "recurring"
    val ALL = listOf(TOTAL, LEFT, ACCOUNTS, RECENT, COMING, MONTH, RECURRING)

    fun order(s: Settings): List<String> = s.homeOrder.filter { it in ALL }.distinct().let { o ->
        // A part added by a later version goes where it stands in the built-in order.
        ALL.fold(o) { l, id -> if (id in l) l else l.toMutableList().apply { add(minOf(ALL.indexOf(id), size), id) } }
    }

    /** "This month" had only room on [wide] screens before, so it is off on phones until you switch it on. */
    fun off(s: Settings, wide: Boolean): Set<String> = (s.homeOff ?: if (wide) emptySet() else setOf(MONTH)) +
        // Chosen before parts could be arranged ("Home shows").
        listOfNotNull(TOTAL.takeIf { s.homeShows == HomeShows.ACCOUNTS }, ACCOUNTS.takeIf { s.homeShows == HomeShows.TOTAL })

    fun shown(s: Settings, wide: Boolean): List<String> = off(s, wide).let { o -> order(s).filter { it !in o } }

    fun switch(s: Settings, id: String, wide: Boolean): Settings =
        s.copy(homeShows = HomeShows.BOTH, homeOff = off(s, wide).let { if (id in it) it - id else it + id })

    fun move(s: Settings, from: Int, to: Int): Settings = s.copy(homeOrder = order(s).toMutableList().apply { add(to.coerceIn(0, size - 1), removeAt(from)) })
}
