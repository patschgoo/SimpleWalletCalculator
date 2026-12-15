package app.simplewallet.core

/**
 * The chips above the amount on + (14 Dec pick 14C): starred favourites first, then the names of recent spending.
 * A tap fills the name, category and account; a favourite with a fixed price fills the amount too.
 */
object Favs {
    fun clean(name: String): String = name.trim().replace(Regex("\\s+"), " ").take(60)

    fun find(d: WalletData, name: String): Favourite? = clean(name).takeIf { it.isNotEmpty() }?.let { n -> d.favs.firstOrNull { it.name.equals(n, true) } }

    /** Favourites whose category or account was deleted fall back to none (the sheet keeps its own then). */
    fun all(d: WalletData): List<Favourite> = d.favs.map { v ->
        v.copy(
            categoryId = v.categoryId?.takeIf { id -> d.categories.any { it.id == id && !it.isIncome } },
            accountId = v.accountId?.takeIf { id -> d.accounts.any { it.id == id && !it.archived } }
        )
    }

    /** Stars [name] (or updates it); the newest goes first. A blank name changes nothing. */
    fun star(d: WalletData, name: String, categoryId: String?, accountId: String?, amountCents: Cents?): WalletData {
        val n = clean(name)
        if (n.isEmpty()) return d
        val v = Favourite(n, categoryId, accountId, amountCents?.takeIf { it > 0 })
        return d.copy(favs = listOf(v) + d.favs.filterNot { it.name.equals(n, true) })
    }

    fun unstar(d: WalletData, name: String): WalletData = d.copy(favs = d.favs.filterNot { it.name.equals(clean(name), true) })

    /**
     * Names of recent spending typed by hand (not recurring or planned payments), newest first, one per name,
     * leaving out favourites. Each comes with the category and account it was last saved with, but no amount.
     */
    fun recent(d: WalletData, today: java.time.LocalDate, max: Int = 6): List<Favourite> {
        val starred = d.favs.map { it.name.lowercase() }.toSet()
        return d.txs.asSequence()
            .filter { it.kind == TxKind.OUT && it.sourceId == null && !it.date.isAfter(today) && it.title.isNotBlank() && !Partner.isPartners(d, it) }
            .sortedWith(compareByDescending<Tx> { it.date }.thenByDescending { it.id })
            .map { Favourite(clean(it.title), it.categoryId, it.accountId) }
            .filter { it.name.isNotEmpty() && it.name.lowercase() !in starred }
            .distinctBy { it.name.lowercase() }
            .take(max).toList()
            .let { all(d.copy(favs = it)) }
    }
}
