package app.simplewallet.core

/**
 * Which categories show on + (Settings › Categories). Each one has a Spent and a Received switch; one-way
 * categories have only the switch that makes sense (Tax back only Received, Taxes paid only Spent).
 * Switching one off only hides it from +: old entries keep it, and Budget and Chart still show it.
 */
object Cats {
    /** Can be used for spending: every category except money-in ones. */
    fun canSpend(c: Category) = !c.isIncome

    /** Can be used for received money: money-in ones and spending ones that aren't spend-only. */
    fun canReceive(c: Category) = c.isIncome || !c.spendOnly

    /** Spending categories shown on + ([keep]: the one picked now, shown even when off). */
    fun spent(d: WalletData, keep: String? = null): List<Category> =
        d.categories.filter { canSpend(it) && (it.onSpent || it.id == keep) }

    /** Spending categories switched off (for "More…"). */
    fun spentOff(d: WalletData, keep: String? = null): List<Category> =
        d.categories.filter { canSpend(it) && !it.onSpent && it.id != keep }

    /** Categories shown for received money: money-in first, then spending ones (money back), Other last. */
    fun received(d: WalletData, keep: String? = null): List<Category> {
        val on = d.categories.filter { canReceive(it) && (it.onReceived || it.id == keep) }
        return on.filter { it.isIncome } + on.filter { !it.isIncome && it.id != "other" } + on.filter { it.id == "other" }
    }

    /** Received categories switched off (for "More…"). */
    fun receivedOff(d: WalletData, keep: String? = null): List<Category> {
        val off = d.categories.filter { canReceive(it) && !it.onReceived && it.id != keep }
        return off.filter { it.isIncome } + off.filter { !it.isIncome }
    }

    /**
     * Ids a guess from the name may pick: the switched-on ones, plus any you taught it yourself
     * (picking an off one through "More…" is remembered).
     */
    /**
     * Your most used switched-on spending categories, for one-tap chips when nothing matched (19 Dec pick 7A).
     * Counted over the last 90 days of spending; filled up with Groceries, Eating out and Shopping. Other is left out.
     */
    fun usual(d: WalletData, today: java.time.LocalDate, n: Int = 3): List<Category> {
        val on = spent(d).filter { it.id != "other" }
        val since = today.minusDays(90)
        val counts = d.txs.filter { it.kind == TxKind.OUT && !it.date.isBefore(since) }.groupingBy { it.categoryId }.eachCount()
        val used = on.filter { (counts[it.id] ?: 0) > 0 }.sortedByDescending { counts[it.id] ?: 0 }
        val fill = listOf("groc", "eat", "shop").mapNotNull { id -> on.firstOrNull { it.id == id } }
        return (used + fill + on).distinctBy { it.id }.take(n)
    }

    fun guessIds(d: WalletData, received: Boolean): Set<String> {
        val ok = d.categories.filter { if (received) canReceive(it) else canSpend(it) }
        val taught = d.learned.values.toSet()
        return ok.filter { (if (received) it.onReceived else it.onSpent) || it.id in taught }.map { it.id }.toSet()
    }

    /** Switches a category on or off for Spent ([received] false) or Received. Other always stays on for Spent. */
    fun setOn(d: WalletData, id: String, received: Boolean, on: Boolean): WalletData =
        d.copy(categories = d.categories.map { c ->
            when {
                c.id != id -> c
                received -> if (canReceive(c)) c.copy(onReceived = on) else c
                c.id == "other" -> c
                else -> if (canSpend(c)) c.copy(onSpent = on) else c
            }
        })

    /**
     * The full category list (10 Dec): adds every built-in category that's missing, next to its neighbours,
     * and gives the built-in ones their switches (your picks on, the rest off). Your own categories, names,
     * colours and limits stay.
     */
    fun migrate(d: WalletData): WalletData {
        val defaults = Defaults.categories
        val byId = defaults.associateBy { it.id }
        val list = d.categories.map { c ->
            val b = byId[c.id] ?: return@map c
            if (c.isIncome != b.isIncome) c else c.copy(spendOnly = b.spendOnly, onSpent = b.onSpent, onReceived = b.onReceived)
        }.toMutableList()
        for ((i, b) in defaults.withIndex()) {
            if (list.any { it.id == b.id }) continue
            // After the nearest built-in before it that you have; else before Other (spending) or at the end (money in).
            val prev = defaults.take(i).asReversed().firstOrNull { p -> p.isIncome == b.isIncome && list.any { it.id == p.id } }
            val at = when {
                prev != null -> list.indexOfFirst { it.id == prev.id } + 1
                !b.isIncome -> list.indexOfFirst { it.id == "other" || it.isIncome }.let { if (it < 0) list.size else it }
                else -> list.indexOfFirst { it.isIncome }.let { if (it < 0) list.size else it }
            }
            list.add(at, b)
        }
        return d.copy(categories = list)
    }
}
