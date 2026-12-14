package app.simplewallet.core

/**
 * Settings › Screens: whether the views you can switch on a screen (Budget List/Chart/Calendar, Day/Month/Year, …)
 * remember how you left them, or start from the defaults chosen here.
 *
 * [remember] is the one main switch. [pins] are single views that always remember, even with Start fresh.
 * [defaults] holds only the views whose default you changed; the rest use [Views.builtIn].
 */
data class ViewPrefs(
    val remember: Boolean = false,
    val pins: Set<String> = emptySet(),
    val defaults: Map<String, Int> = emptyMap(),
)

object Views {
    /** Which tab the app opens on: 0 Home, 1 Budget, 2 Money (3 Settings only when remembered). */
    const val TAB = "tab"
    /** Budget tab view, the same numbers the screen uses: 0 List, 2 Chart, 1 Calendar. */
    const val BUDGET = "budget"
    /** Calendar: 0 Day, 1 Month, 2 Year. */
    const val CAL = "cal"
    /** Recurring total: 0 per month, 1 per year. */
    const val REC_TOTAL = "recTotal"
    /** Recurring sorted by: 0 next payment, 1 price. */
    const val REC_SORT = "recSort"
    /** Settings sections: 0 all closed, 1 all open. */
    const val SETTINGS = "settings"
    /** Cash counting: 0 bills, 1 coins. */
    const val CASH = "cash"
    /** Money tab part: 0 Accounts, 1 Goals, 2 Coming up. */
    const val MONEY = "money"

    /** In the order Settings lists them. */
    val ALL = listOf(TAB, BUDGET, CAL, MONEY, REC_TOTAL, REC_SORT, SETTINGS, CASH)

    val builtIn = mapOf(TAB to 0, BUDGET to 0, CAL to 1, REC_TOTAL to 0, REC_SORT to 0, SETTINGS to 0, CASH to 0, MONEY to 0)

    /** Values a default can take. */
    fun defaultChoices(id: String): List<Int> = when (id) {
        TAB, MONEY -> listOf(0, 1, 2)
        // Day, Week (3, added 14 Dec), Month, Year
        CAL -> listOf(0, 3, 1, 2)
        BUDGET -> listOf(0, 2, 1)
        else -> listOf(0, 1)
    }

    /** Values a remembered view can come back with (the app can be left on Settings, but it is no default). */
    private fun validLast(id: String, v: Int): Boolean = if (id == TAB) v in 0..3 else v in defaultChoices(id)

    fun remembers(p: ViewPrefs, id: String): Boolean = p.remember || id in p.pins

    fun default(p: ViewPrefs, id: String): Int = p.defaults[id]?.takeIf { it in defaultChoices(id) } ?: builtIn.getValue(id)

    /** What a view starts with: how you left it ([last]) if it remembers, else its default. */
    fun start(p: ViewPrefs, id: String, last: Int?): Int =
        if (remembers(p, id) && last != null && validLast(id, last)) last else default(p, id)

    fun withDefault(p: ViewPrefs, id: String, v: Int): ViewPrefs =
        if (v !in defaultChoices(id)) p else p.copy(defaults = if (v == builtIn[id]) p.defaults - id else p.defaults + (id to v))

    fun togglePin(p: ViewPrefs, id: String): ViewPrefs = p.copy(pins = if (id in p.pins) p.pins - id else p.pins + id)

    /**
     * Settings › Look › "Remember where I was": one switch for every view. On, all views come back how you left
     * them; off, all start fresh from their defaults (single "remember this" pins are dropped, the defaults stay).
     */
    fun rememberAll(p: ViewPrefs, on: Boolean): ViewPrefs = p.copy(remember = on, pins = emptySet())
}
