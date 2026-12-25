package app.simplewallet.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

/** Understand your numbers (25 Dec picks 47 to 57). */
class NumbersTest {
    private val day = LocalDate.of(2026, 12, 20)
    private val dec = YearMonth.of(2026, 12)
    private fun lim(d: WalletData, id: String, c: Cents) = d.copy(categories = d.categories.map { if (it.id == id) it.copy(limitCents = c) else it })
    private val base = WalletData(accounts = listOf(
        Account("g", "Konto 1", AccountKind.BANK, openingCents = 533_215, openingSavedCents = 191_500),
        Account("s", "Sparkonto", AccountKind.BANK, SavingsMode.WHOLE, openingCents = 1_000_000),
        Account("t", "Tagesgeld", AccountKind.BANK, SavingsMode.NONE, openingCents = 50_000, locked = true),
        Account("x", "Karte", AccountKind.CARD, payFromId = "g", openingCents = -40_000),
        Account("p", "Depot", AccountKind.DEPOT, openingCents = 10_000, locked = false, stocks = listOf(Stock("a", "Fund", 10.0, 89_124)))
    ), categories = Defaults.categories, settings = Settings(monthlyLimitCents = 200_000), nextId = 50)
    private fun l(d: WalletData, on: LocalDate = day) = Ledger(d, on)
    private fun out(id: Long, c: Cents, cat: String, on: LocalDate) = Tx(id, TxKind.OUT, c, "x$id", "g", on, categoryId = cat)

    @Test fun netWorthPartsAddUp() {
        val w = l(base)
        assertEquals(w.total, Worth.free(w) + Worth.saved(w) + Worth.stocks(w))
        assertEquals(891_240L, Worth.stocks(w))
        assertEquals(533_215L - 191_500 - 40_000 + 10_000, Worth.free(w))
        assertEquals(1_000_000L + 50_000 + 191_500, Worth.saved(w))
        val shut = l(base.copy(accounts = base.accounts.map { if (it.id == "p") it.copy(locked = true) else it }))
        assertEquals(901_240L, Worth.stocks(shut)); assertEquals(Worth.saved(w), Worth.saved(shut))
        assertEquals(w.total, Sums.of(w, Sums.Of.TOTAL).sumOf { it.cents })
        assertEquals(Worth.free(w), Sums.of(w, Sums.Of.FREE).sumOf { it.cents })
        assertEquals(Worth.saved(w), Sums.of(w, Sums.Of.SAVED).sumOf { it.cents })
    }

    @Test fun everyNumberIsTheSumOfItsLines() {
        val rent = Recurring("r", "Rent", 65_000, 1, RepeatUnit.MONTH, LocalDate.of(2026, 12, 28), "g", 0xFF000000, categoryId = "home")
        var d = base.copy(txs = listOf(out(1, 7500, "groc", day), Tx(2, TxKind.IN, 500, "", "g", day, categoryId = "groc")), recurring = listOf(rent))
        for (s in listOf(d.settings, d.settings.copy(limitCountsRecurring = false), d.settings.copy(limitMode = LimitMode.KEEP, keepCents = 10_000), d.settings.copy(limitMode = LimitMode.KEEP, keepCents = 900_000), d.settings.copy(travelMode = true))) {
            val w = l(d.copy(settings = s))
            assertEquals(w.monthStats(dec).leftCents, Sums.of(w, Sums.Of.LEFT).sumOf { it.cents })
            assertEquals(w.freeAfterBills(), Sums.of(w, Sums.Of.FREE_BILLS).sumOf { it.cents })
            assertEquals(w.monthStats(dec).spentCents, Sums.of(w, Sums.Of.SPENT).sumOf { it.cents })
        }
    }

    @Test fun billsCountInTheirCategory() {
        val ins = Recurring("r", "Car insurance", 9000, 1, RepeatUnit.MONTH, LocalDate.of(2027, 1, 10), "g", 0xFF000000, categoryId = "car")
        val d = lim(base, "car", 15_000).copy(recurring = listOf(ins), txs = listOf(out(1, 3750, "car", day), Tx(2, TxKind.BILL, 9000, "Car insurance", "g", LocalDate.of(2026, 12, 10), sourceId = "r")))
        fun car(x: WalletData) = l(x).monthStats(dec).byCategory.first { it.category.id == "car" }
        car(d).let { assertEquals(12_750L, it.countedCents); assertEquals(2250L, it.leftCents); assertEquals(3750L, it.spentCents) }
        assertEquals(3750L, car(d.copy(settings = d.settings.copy(limitCountsRecurring = false))).countedCents)
        // The bill alone doesn't set off the warning.
        val warn = d.copy(settings = d.settings.copy(budgetWarnOn = true, budgetWarnCats = true))
        assertTrue(BudgetAlerts.due(l(warn), day, emptySet()).alerts.isEmpty())
    }

    @Test fun oldMonthsKeepTheirLimit() {
        val nov = YearMonth.of(2026, 11)
        val d = lim(base, "eat", 20_000).copy(txs = listOf(out(1, 150_000, "eat", LocalDate.of(2026, 11, 5))))
        fun change(x: WalletData, on: LocalDate = day, f: (WalletData) -> WalletData) = Limits.keep(x, f(x), on)
        val e = change(d) { lim(it.copy(settings = it.settings.copy(monthlyLimitCents = 140_000)), "eat", 10_000) }
        assertEquals(200_000L, l(e).monthStats(nov).limitCents); assertEquals(140_000L, l(e).monthStats(dec).limitCents)
        assertEquals(20_000L, l(e).monthStats(nov).byCategory.first { it.category.id == "eat" }.limitCents)
        // A second change in the same month adds nothing; one in January keeps December's.
        val f = change(e) { it.copy(settings = it.settings.copy(monthlyLimitCents = 160_000)) }
        assertEquals(1, f.oldLimits.size)
        val g = change(f, LocalDate.of(2027, 1, 3)) { it.copy(settings = it.settings.copy(monthlyLimitCents = 180_000)) }
        assertEquals(listOf(200_000L, 160_000L, 180_000L), listOf(nov, dec, YearMonth.of(2027, 1)).map { l(g, LocalDate.of(2027, 1, 3)).monthStats(it).limitCents })
        assertEquals(g.oldLimits, WalletJson.read(WalletJson.write(g), day).oldLimits)
        // Nothing logged before this month: nothing to keep.
        assertTrue(change(base) { it.copy(settings = it.settings.copy(monthlyLimitCents = 1)) }.oldLimits.isEmpty())
    }

    @Test fun whatIsLeftGoesAlong() {
        val jan = LocalDate.of(2027, 1, 5)
        val d = Limits.keepLeft(lim(base, "shop", 6000), "shop", true, dec).copy(txs = listOf(out(1, 1000, "shop", LocalDate.of(2026, 11, 5)), out(2, 2000, "shop", day)))
        fun cat(x: WalletData, on: LocalDate) = l(x, on).let { w -> w.monthStats(w.curMonth).byCategory.first { it.category.id == "shop" } }
        assertEquals(6000L, cat(d, day).limitCents)
        cat(d, jan).let { assertEquals(10_000L, it.limitCents); assertEquals(4000L, it.carriedCents) }
        assertEquals(16_000L, cat(d, jan.plusMonths(1)).limitCents)
        // Too much spent is not taken along as a minus.
        assertEquals(6000L, cat(d.copy(txs = d.txs + out(3, 9000, "shop", day)), jan).limitCents)
        assertEquals("2026-12", WalletJson.read(WalletJson.write(d), day).categories.first { it.id == "shop" }.keepSince)
    }

    @Test fun aCategoryOverTheYear() {
        val txs = (1..12).map { m -> out(m.toLong(), if (m == 12) 5000 else 28_000L + m * 1000, "groc", LocalDate.of(2026, m, 1)) }
        val y = CatYear.of(l(base.copy(txs = txs)), "groc")
        assertEquals(12, y.months.size); assertEquals(5000L, y.months.last().second)
        assertEquals(34_000L, y.averageCents); assertEquals(34_000L, y.limitCents)
        assertEquals(true, y.trend!!.up); assertEquals(30_000L, y.trend!!.fromCents); assertEquals(38_000L, y.trend!!.toCents)
        assertNull(CatYear.of(l(base), "groc").averageCents)
    }

    @Test fun aCategoryListsWhatItsNumberIsMadeOf() {
        val d = base.copy(txs = listOf(out(1, 3000, "eat", day), Tx(2, TxKind.IN, 660, "", "g", day, categoryId = "eat"), out(3, 500, "gone", day), out(4, 700, "eat", day.minusMonths(1)),
            Tx(5, TxKind.TRADE, 0, "Fund", "p", day, trade = Trade("a", 1.0, 100, feeCents = 100))))
        val w = l(d)
        assertEquals(listOf(2L, 1L), w.costEntries(dec, "eat").map { it.id }); assertEquals(listOf(3L), w.costEntries(dec, "other").map { it.id }); assertEquals(listOf(5L), w.costEntries(dec, "fees").map { it.id })
        w.monthStats(dec).byCategory.forEach { c -> assertEquals(c.spentCents, w.costEntries(dec, c.category.id).sumOf { if (it.kind == TxKind.IN) -it.amountCents else it.myCents }) }
    }

    @Test fun signsAndDaySums() {
        val d = Ops.borrow(base, "Lena", "Pay back Lena", 4000, "g", day)
        val w = l(Ops.payPlanned(d, d.planned[0].id, day))
        assertEquals(setOf(Flow.OWN), w.data.txs.map { Flow.of(w, it) }.toSet())
        assertEquals(0L to 0L, Flow.sums(w, w.data.txs))
        assertEquals(2340L to 265_000L, Flow.sums(w, listOf(out(1, 3000, "eat", day), Tx(2, TxKind.IN, 660, "", "g", day, categoryId = "eat"), Tx(3, TxKind.IN, 265_000, "", "g", day, categoryId = MoneyIn.SALARY), Tx(4, TxKind.LEND, 5000, "", "g", day), Tx(5, TxKind.MOVE, 5000, "", "g", day, toAccountId = "s"))))
    }

    @Test fun monthsMayStartOnThe31st() {
        val p = BudgetPeriod(base.copy(settings = base.settings.copy(monthStart = 31)))
        assertEquals(LocalDate.of(2026, 11, 30), p.start(dec)); assertEquals(LocalDate.of(2026, 12, 30), p.end(dec))
        assertEquals(LocalDate.of(2027, 2, 28), p.start(YearMonth.of(2027, 3)))
    }
}
