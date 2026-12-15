package app.simplewallet.core

import org.junit.Assert.assertTrue
import org.junit.Test
import java.lang.reflect.Modifier
import java.time.LocalDate

/**
 * A03: every field of every stored model class gets a non-default value, then write -> read. Any field that comes
 * back different is listed (reflection, so new fields are covered without editing the test).
 */
class R3_A03JsonRoundTripTest {
    private val day = LocalDate.of(2026, 12, 10)

    private val ints = mapOf("remindDays" to 3, "budgetWarnAt" to 80, "rateOldMonths" to 3, "safetyEvery" to 30, "safetyKeep" to 3,
        "safetyScope" to 1, "backupRemind" to 7, "every" to 2, "payDay" to 15)
    private val strings = mapOf("currency" to null, "lastForeign" to "USD", "plusFixed" to "USD", "lastPicked" to "USD", "showIn" to "USD",
        "calcFrom" to "USD", "calcTo" to "GBP", "tripCurrency" to "USD", "dateStyle" to "mdy", "lastBackupAt" to "2026-12-01T10:00",
        "ratesDate" to "2026-12-01", "ratesFetched" to "2026-12-01T10:00", "lastSaveTo" to "a2", "defaultAccountId" to null,
        "paidMonth" to "2026-11", "keptMonth" to "2026-12", "protectedMonth" to "2026-12", "payFrom" to "a2", "payIncome" to "r9",
        "saveTo" to "a2", "accent" to "rose", "refundCat" to "groc", "categoryId" to "groc", "toAccountId" to "a2", "sourceId" to "x9",
        "payFromId" to "a2", "accountId" to null, "id" to null, "icon" to "bag", "format" to "QR_CODE", "number" to null)

    @Suppress("UNCHECKED_CAST")
    private fun <T : Any> mutate(o: T, skip: Set<String> = emptySet()): T {
        for (f in o.javaClass.declaredFields) {
            if (Modifier.isStatic(f.modifiers) || f.isSynthetic || f.name in skip) continue
            f.isAccessible = true
            val cur = f.get(o)
            val n = f.name
            val v: Any? = when {
                f.type == java.lang.Boolean.TYPE -> !(cur as Boolean)
                f.type == Integer.TYPE -> ints[n] ?: ((cur as Int) + 1)
                f.type == java.lang.Long.TYPE -> (cur as Long) + 12_345
                f.type == java.lang.Double.TYPE -> 1.5
                f.type == java.lang.Float.TYPE -> if (n == "accentHue") 200f else 0.25f
                f.type == String::class.java -> if (n in strings) strings[n] ?: cur else "x-$n"
                f.type == LocalDate::class.java -> LocalDate.of(2026, 11, 3)
                f.type.isEnum -> f.type.enumConstants.last { it != cur }
                n == "rates" -> mapOf("USD" to 1.1, "GBP" to 0.86)
                n == "ratesTyped" -> mapOf("USD" to "2026-12-01T10:00")
                n == "currencies" || n == "pinnedRates" || n == "quickCurrencies" -> setOf("USD", "GBP")
                n == "payApps" -> listOf("com.x.pay")
                n == "views" -> ViewPrefs(remember = true)
                n == "cashSpend" || n == "cashSaved" -> mapOf(1000 to 2)
                n == "stocks" -> listOf(Stock("s7", "MSFT", 2.0, 40_000, "MSFT", "NAS", "2026-12-01T08:00", true))
                n == "shares" -> listOf(Share("Lena", 1_000))
                n == "fx" -> Fx("USD", 1_100, 1.1, 5)
                n == "toFx" -> Fx("GBP", 860, 0.86)
                else -> { println("A03 untouched ${o.javaClass.simpleName}.$n (${f.type.simpleName})"); cur }
            }
            f.set(o, v)
        }
        return o
    }

    private fun diff(name: String, a: Any, b: Any): List<String> = a.javaClass.declaredFields.filter { !Modifier.isStatic(it.modifiers) && !it.isSynthetic }.mapNotNull { f ->
        f.isAccessible = true
        if (f.get(a) != f.get(b)) "$name.${f.name}: wrote ${f.get(a)} read ${f.get(b)}" else null
    }

    @Test fun everyFieldSurvivesWriteRead() {
        val base = Ops.finishSetup(WalletData.fresh(day), listOf(
            Ops.SetupAccount("Giro", AccountKind.BANK, SavingsMode.PART, 100_000),
            Ops.SetupAccount("USD", AccountKind.BANK, SavingsMode.PART, 100_000)), LimitMode.SPEND, 100_000)
        val acct = mutate(base.accounts[0].copy(), setOf("savings", "kind", "locked"))
        val tx = mutate(Tx(5, TxKind.OUT, 100, "t", "a1", day), setOf("kind"))
        val rec = mutate(Recurring("r9", "Rent", 100, 1, RepeatUnit.MONTH, day, "a1", 0), setOf("unit"))
        val pl = mutate(Planned("p8", "TV", 100, null, "a1"))
        val ow = mutate(Owed("o7", "Lena", 100, "a1", false, since = day))
        val goal = mutate(Goal("g6", "Laptop", 100))
        val cat = mutate(Category("c5", "Pets", 0xFF00FF00, "paw"))
        val card = mutate(LoyaltyCard("k4", "Lidl", "4006381333931"))
        val st = mutate(base.settings.copy(), setOf("lookStyle"))
        val d = base.copy(accounts = listOf(acct, base.accounts[1]), txs = listOf(tx), recurring = listOf(rec), planned = listOf(pl), owed = listOf(ow),
            goals = listOf(goal), categories = base.categories + cat, cards = listOf(card), settings = st)
        val r = WalletJson.read(WalletJson.write(d), day)
        val problems = diff("Account", acct, r.accounts[0]) + diff("Tx", tx, r.txs[0]) + diff("Recurring", rec, r.recurring[0]) +
            diff("Planned", pl, r.planned[0]) + diff("Owed", ow, r.owed[0]) + diff("Goal", goal, r.goals[0]) +
            diff("Category", cat, r.categories.first { it.id == "c5" }) + diff("LoyaltyCard", card, r.cards[0]) + diff("Settings", st, r.settings)
        problems.forEach { println("A03 ROUNDTRIP $it") }
        // By design: savingsGoalCents is migrated into an Every month goal on read; lastKind only keeps OUT/IN/MOVE/LEND;
        // lookStyle is re-derived from the look settings (Custom once they differ from a preset).
        val unexpected = problems.filter { p -> listOf("Settings.savingsGoalCents", "Settings.lastKind", "Settings.lookStyle").none { p.startsWith(it) } }
        assertTrue(unexpected.joinToString("\n"), unexpected.isEmpty())
    }
}
