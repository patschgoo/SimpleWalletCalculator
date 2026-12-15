package app.simplewallet.core

/**
 * Categories for received money. Not all of it is income: a tax refund, a gift or something sold is
 * "other money in". Income and Benefits count as income. Received money can also have a spending category:
 * then it is money back and lowers that spending (except Family & friends, which is money in).
 */
object MoneyIn {
    /** The built-in income category keeps the old "income" id, so older entries and backups still point to it. */
    const val SALARY = "income"
    /** Removed in the simpler list; still read in old data. */
    const val OTHER_IN = "in_other"
    const val FAMILY = "family"

    /** Money-in categories: Income and Benefits count as income, the rest is other money in. */
    val categories = listOf(
        Category(SALARY, "Income", 0xFF16A34A, "cash", 0, isIncome = true, asIncome = true),
        Category("in_side", "Side job", 0xFF15803D, "briefcase", 0, isIncome = true, asIncome = true),
        Category("in_bonus", "Bonus & extra pay", 0xFFCA8A04, "star", 0, isIncome = true, asIncome = true),
        Category("in_tax", "Tax back", 0xFF0284C7, "receipt", 0, isIncome = true),
        Category("in_int", "Interest & dividends", 0xFF7C3AED, "trend", 0, isIncome = true),
        Category("in_invest", "Investments sold", 0xFF4338CA, "bank", 0, isIncome = true),
        Category("in_sold", "Sold", 0xFFEA580C, "bag", 0, isIncome = true),
        Category("in_gift", "Gift", 0xFFDB2777, "gift", 0, isIncome = true),
        Category("in_ben", "Benefits", 0xFF0D9488, "user", 0, isIncome = true, asIncome = true),
        Category("in_reward", "Cashback & rewards", 0xFF9333EA, "percent", 0, isIncome = true),
        Category("in_dep", "Deposit back", 0xFF0F766E, "undo", 0, isIncome = true),
        Category("in_rent", "Rent received", 0xFFA16207, "key", 0, isIncome = true, asIncome = true),
        Category("in_work", "Work expenses back", 0xFF475569, "briefcase", 0, isIncome = true, onReceived = false),
        Category("in_pocket", "Pocket money", 0xFFF472B6, "smile", 0, isIncome = true, onReceived = false),
        Category("in_win", "Winnings", 0xFFF59E0B, "trophy", 0, isIncome = true, onReceived = false)
    )

    /** New spending categories that came with this (for bills). */
    val newSpending = listOf(
        Category("ins", "Insurance", 0xFF2563EB, "shield", 0),
        Category("tel", "Phone & internet", 0xFF65A30D, "phone", 0)
    )

    /** Spending categories whose received money is money in (a gift from family), not money back. */
    val IN_SPENDING = setOf(FAMILY)

    fun incomeCats(d: WalletData) = d.categories.filter { it.isIncome && it.asIncome }
    fun otherCats(d: WalletData) = d.categories.filter { it.isIncome && !it.asIncome }

    /** What you can pick for received money: money-in categories, then the spending ones money comes back for. */
    fun receivedCats(d: WalletData, keep: String? = null): List<Category> = Cats.received(d, keep)

    /**
     * Where received money goes that nothing recognised (bank import, bank notifications): "Other money in", never
     * income, so it doesn't fill payday goals (audit 4 pick 9A, LOGIC-102). Made once when it isn't there.
     */
    fun otherIn(d: WalletData): Pair<WalletData, String> {
        d.categories.firstOrNull { it.id == OTHER_IN && it.isIncome }?.let { return d to it.id }
        val c = Category(OTHER_IN, "Other money in", 0xFF64748B, "grid", 0, isIncome = true)
        return d.copy(categories = d.categories + c) to c.id
    }

    /** A money-in category id that exists. */
    fun valid(d: WalletData, id: String?): String? = id?.takeIf { c -> d.categories.any { it.id == c && it.isIncome } }

    /** A category received money can have (money-in or spending), else null. */
    fun validReceived(d: WalletData, id: String?): String? = id?.takeIf { c -> d.categories.any { it.id == c } }

    /** Received money in this category lowers spending (money back): a spending category, except Family & friends. */
    fun isBack(d: WalletData, categoryId: String?): Boolean =
        categoryId != null && categoryId !in IN_SPENDING && d.categories.any { it.id == categoryId && !it.isIncome }

    /** The category money in is counted under (money in only, not money back): unknown ones count as Income. */
    fun inKey(d: WalletData, categoryId: String?): String =
        categoryId?.takeIf { c -> d.categories.any { it.id == c && (it.isIncome || it.id in IN_SPENDING) } } ?: SALARY

    /** True when received money in this category counts as income (also old entries without a category). */
    fun countsAsIncome(d: WalletData, categoryId: String?): Boolean {
        val c = d.categories.firstOrNull { it.id == inKey(d, categoryId) } ?: return true
        return c.isIncome && c.asIncome
    }

    /** The money-in category for received money from its name: learned, then built-in words. */
    fun guess(d: WalletData, text: String): Recognition.Guess? =
        Recognition.guessIn(text, d.learned, Cats.guessIds(d, received = true).filter { c -> d.categories.any { it.id == c && it.isIncome } }.toSet())

    /**
     * Any category for received money from its name: a money-in one first ("Kirchensteuer" -> Tax back),
     * else the spending one it is money back for ("Pizza Lena" -> Eating out, "Mama" -> Family & friends).
     */
    fun guessReceived(d: WalletData, text: String): Recognition.Guess? {
        val inG = guess(d, text)
        // Refund words ("Rückerstattung", "Retoure", "Storno"…): money back, never income. A learned pick or
        // other money in that isn't income ("Steuererstattung" -> Tax back) still wins.
        val refundWords = Recognition.refundWords(text)
        val strong = refundWords.any { it != Recognition.WEAK_REFUND }
        if (refundWords.isNotEmpty() && (inG == null || (strong && !inG.learned && countsAsIncome(d, inG.categoryId)))) refundGuess(d, text, orOther = strong)?.let { return it }
        inG?.let { return it }
        val spend = Cats.guessIds(d, received = true).filter { c -> d.categories.any { it.id == c && !it.isIncome } }.toSet()
        return Recognition.guess(text, d.learned, spend, Recognition.peopleOf(d))
    }

    /**
     * Received money named as a refund ("Rückerstattung Zalando"): the spending category it lowers, guessed from
     * the rest of the name among the categories switched on for Spent, else Other. A person's name ("Geld zurück
     * Hans") stays Family & friends (money in). Null when there is no spending category at all, or with
     * [orOther] false when nothing in the name matched.
     */
    fun refundGuess(d: WalletData, text: String, orOther: Boolean = true): Recognition.Guess? {
        val spend = Cats.guessIds(d, received = false).filter { c -> d.categories.any { it.id == c && !it.isIncome } }.toSet()
        val g = Recognition.guess(text, d.learned, spend, Recognition.peopleOf(d))
        if (g != null && g.categoryId in IN_SPENDING) return g
        if (g != null) return g.copy(refund = true)
        if (!orOther) return null
        val other = d.categories.firstOrNull { it.id == "other" && !it.isIncome } ?: d.categories.firstOrNull { !it.isIncome && it.id !in IN_SPENDING } ?: return null
        return Recognition.Guess(other.id, "", false, refund = true)
    }

    /**
     * The simpler list (10 Dec): "Cashback & bonus" and "Other money in" go (into Shopping and Other), and
     * "Salary" is called "Income" again. Changed entries are added to [WalletData.inSorted] for Undo.
     */
    fun simplify(d: WalletData): WalletData {
        val move = mapOf("in_cb" to "shop", OTHER_IN to "other").filterValues { v -> d.categories.any { it.id == v } }
        val sorted = LinkedHashMap(d.inSorted)
        val txs = d.txs.map { t ->
            val to = move[t.categoryId] ?: return@map t
            sorted.putIfAbsent(t.id.toString(), t.categoryId ?: "")
            t.copy(categoryId = to)
        }
        val recurring = d.recurring.map { r ->
            if (r.categoryId in move) { sorted.putIfAbsent(r.id, r.categoryId ?: ""); r.copy(categoryId = SALARY) } else r
        }
        val cats = d.categories.filter { it.id !in move }.map { c ->
            if (c.id == SALARY && c.name in setOf("Salary", "Gehalt")) c.copy(name = if (c.name == "Gehalt") "Einkommen" else "Income") else c
        }
        return d.copy(categories = cats, txs = txs, recurring = recurring, inSorted = sorted,
            learned = d.learned.mapValues { (_, v) -> move[v] ?: v },
            owed = d.owed.map { o -> move[o.refundCat]?.let { o.copy(refundCat = it) } ?: o })
    }

    /**
     * Adds the money-in categories to data from before they existed and sorts older received money and
     * recurring money in by name once (unclear ones go to Other). What changed goes to [WalletData.inSorted].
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
                    ?: guessReceived(out, t.title)?.categoryId ?: "other"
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
