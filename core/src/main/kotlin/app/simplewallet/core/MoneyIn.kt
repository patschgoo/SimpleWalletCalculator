package app.simplewallet.core

/**
 * Categories for received money. Not all of it is income: a tax refund, a gift or something sold is
 * "other money in". Salary and Benefits count as income; refunds of spending use a spending category.
 */
object MoneyIn {
    /** The Received kinds on +, in the default order. */
    const val OTHER = "other"
    const val REFUND = "refund"
    const val INCOME = "income"
    val ORDER = listOf(OTHER, REFUND, INCOME)

    /** The built-in salary category keeps the old "income" id, so older entries and backups still point to it. */
    const val SALARY = "income"
    const val OTHER_IN = "in_other"

    val categories = listOf(
        Category(SALARY, "Salary", 0xFF16A34A, "cash", 0, isIncome = true, asIncome = true),
        Category("in_ben", "Benefits", 0xFF0D9488, "user", 0, isIncome = true, asIncome = true),
        Category("in_tax", "Tax back", 0xFF0284C7, "receipt", 0, isIncome = true),
        Category("in_gift", "Gift", 0xFFDB2777, "gift", 0, isIncome = true),
        Category("in_sold", "Sold", 0xFFEA580C, "bag", 0, isIncome = true),
        Category("in_int", "Interest & dividends", 0xFF7C3AED, "trend", 0, isIncome = true),
        Category("in_cb", "Cashback & bonus", 0xFFA16207, "sparkle", 0, isIncome = true),
        Category(OTHER_IN, "Other money in", 0xFF64748B, "grid", 0, isIncome = true)
    )

    /** New spending categories that came with this (for bills). */
    val newSpending = listOf(
        Category("ins", "Insurance", 0xFF2563EB, "shield", 0),
        Category("tel", "Phone & internet", 0xFF65A30D, "phone", 0)
    )

    /** Fixed order, every kind once; unknown or missing kinds fall back to the default. */
    fun order(list: List<String>): List<String> {
        val clean = list.filter { it in ORDER }.distinct()
        return if (clean.size == ORDER.size) clean else ORDER
    }

    fun incomeCats(d: WalletData) = d.categories.filter { it.isIncome && it.asIncome }
    fun otherCats(d: WalletData) = d.categories.filter { it.isIncome && !it.asIncome }

    /** A money-in category id that exists, else the fallback for its group. */
    fun valid(d: WalletData, id: String?): String? = id?.takeIf { c -> d.categories.any { it.id == c && it.isIncome } }

    /** True when received money in this category counts as income (also old entries without a category). */
    fun countsAsIncome(d: WalletData, categoryId: String?): Boolean {
        val c = d.categories.firstOrNull { it.id == (categoryId ?: SALARY) } ?: return true
        return !c.isIncome || c.asIncome
    }

    /** The category for received money from its name: learned, then built-in words. */
    fun guess(d: WalletData, text: String): Recognition.Guess? =
        Recognition.guessIn(text, d.learned, d.categories.filter { it.isIncome }.map { it.id }.toSet())

    /**
     * Adds the money-in categories to data from before they existed, renames the old "Income" to "Salary"
     * and sorts older received money and recurring money in by name once. What changed goes to [WalletData.inSorted].
     */
    fun migrate(d: WalletData): WalletData {
        val have = d.categories.map { it.id }.toSet()
        val spending = d.categories.filter { !it.isIncome }
        val oldIncome = d.categories.filter { it.isIncome }
        val addSpend = newSpending.filter { it.id !in have }
        val ins = oldIncome.map { c -> if (c.id == SALARY) categories.first() else c }
        val addIn = categories.filter { it.id !in have }
        // Spending first ("Other" stays last there), then money in.
        val otherAt = spending.indexOfFirst { it.id == "other" }.let { if (it < 0) spending.size else it }
        val cats = spending.take(otherAt) + addSpend + spending.drop(otherAt) + (ins + addIn).sortedBy { c -> categories.indexOfFirst { it.id == c.id }.let { if (it < 0) categories.size else it } }
        var out = d.copy(categories = cats)
        val sorted = LinkedHashMap<String, String>()
        val recCat = HashMap<String, String>()
        out = out.copy(recurring = out.recurring.map { r ->
            if (!r.income || r.categoryId != null) r
            else {
                val c = guess(out, r.name)?.categoryId ?: SALARY
                recCat[r.id] = c
                sorted[r.id] = ""
                r.copy(categoryId = c)
            }
        })
        out = out.copy(txs = out.txs.map { t ->
            val plain = t.kind == TxKind.IN && (t.categoryId == null || t.categoryId == SALARY)
            if (!plain) t
            else {
                val c = recCat[t.sourceId] ?: out.recurring.firstOrNull { it.id == t.sourceId }?.categoryId
                    ?: guess(out, t.title)?.categoryId ?: OTHER_IN
                if (c == t.categoryId) t else { sorted[t.id.toString()] = t.categoryId ?: ""; t.copy(categoryId = c) }
            }
        })
        return out.copy(inSorted = sorted)
    }

    /** Puts back what [migrate] sorted. */
    fun undo(d: WalletData): WalletData {
        val m = d.inSorted
        if (m.isEmpty()) return d
        return d.copy(
            txs = d.txs.map { t -> m[t.id.toString()]?.let { t.copy(categoryId = it.ifEmpty { null }) } ?: t },
            recurring = d.recurring.map { r -> if (m.containsKey(r.id)) r.copy(categoryId = m[r.id]!!.ifEmpty { null }) else r },
            inSorted = emptyMap()
        )
    }

    /** How many received entries [migrate] sorted. */
    fun sortedCount(d: WalletData): Int = d.inSorted.keys.count { k -> k.toLongOrNull() != null }
}
