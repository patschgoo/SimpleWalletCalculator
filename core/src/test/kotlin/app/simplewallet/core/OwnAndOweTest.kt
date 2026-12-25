package app.simplewallet.core

import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate

class OwnAndOweTest {
    private val day = LocalDate.of(2026, 12, 25)
    private fun base() = WalletData.fresh(day).let { d -> d.copy(accounts = d.accounts.map { if (it.id == "k1") it.copy(openingCents = 500_000) else it }) }
    private fun out(d: WalletData, c: Long, acct: String, on: LocalDate, no: Boolean = false) = Ops.addTx(d, Tx(0, TxKind.OUT, c, "x", acct, on, "groc", noBudget = no)).first

    @Test fun cardTakesOnlyTheStatement() {
        val c = Account("cc", "Visa", AccountKind.CARD, SavingsMode.NONE, payFromId = "k1", payDay = 5, statementDay = 20, paidMonth = "2026-12")
        var d = base().let { it.copy(accounts = it.accounts + c) }
        d = out(d, 42_000, "cc", LocalDate.of(2026, 12, 12)); d = out(d, 22_000, "cc", LocalDate.of(2026, 12, 22))
        val b = CardBill.of(d, c, day)!!
        assertEquals(LocalDate.of(2027, 1, 5), b.takeOn); assertEquals(42_000L, b.cents); assertEquals(LocalDate.of(2026, 12, 20), b.until)
        assertEquals(LocalDate.of(2027, 2, 5), b.nextOn); assertEquals(22_000L, b.nextCents)
        val jan = Ops.processCards(d, LocalDate.of(2027, 1, 5))
        assertEquals(-22_000L, Ledger(jan, LocalDate.of(2027, 1, 5)).balance("cc"))
        // Paid a part by hand since the statement: only the rest is taken.
        val part = Ops.payCard(d, "cc", 10_000, day)
        assertEquals(32_000L, CardBill.of(part, c, day)!!.cents)
        // No statement day: everything, as before.
        val all = Ops.processCards(CardBill.setStatement(d, "cc", 0), LocalDate.of(2027, 1, 5))
        assertEquals(0L, Ledger(all, LocalDate.of(2027, 1, 5)).balance("cc"))
    }

    @Test fun loanGoesDownAndEndsByItself() {
        val r = Recurring("", "Car loan", 25_000, 1, RepeatUnit.MONTH, LocalDate.of(2027, 1, 1), "k1", 0)
        var d = Loans.add(base(), "Car loan", 1_200_000, 824_000, 4.0, null, r, day)
        val x = d.loans[0]
        var s = Loans.state(Ledger(d, day), x)
        assertEquals(824_000L, s.left); assertEquals(2_747L, s.interest); assertEquals(22_253L, s.lowers)
        val end = s.doneOn!!
        assertEquals(end, d.recurring[0].endDate)
        assertEquals(500_000L - 824_000, Things.netWorth(Ledger(d, day)))
        val feb = LocalDate.of(2027, 1, 2)
        d = Ops.processCards(Ops.processRecurring(d, feb), feb)
        s = Loans.state(Ledger(d, feb), x)
        assertEquals(824_000L - 22_253, s.left); assertEquals(1, s.paid.size)
        // Extra money: all of it lowers the loan, the end comes sooner, the monthly limit doesn't see it.
        val e = Loans.extra(d, x.id, 100_000, "k1", feb, feb)
        assertEquals(s.left - 100_000, Loans.state(Ledger(e, feb), x).left)
        assertTrue(e.recurring[0].endDate!!.isBefore(end))
        assertEquals(25_000L, Ledger(e, feb).monthStats(java.time.YearMonth.of(2027, 1)).recurringCents)
        // Until the last one: it takes just the rest, then nothing more is booked.
        val late = LocalDate.of(2035, 1, 1)
        val done = Ops.processCards(Ops.processRecurring(d, late), late)
        assertEquals(0L, Loans.state(Ledger(done, late), x).left)
        assertTrue(Life.isOver(done.recurring[0]))
        assertTrue(done.txs.last { it.sourceId == done.recurring[0].id }.amountCents <= 25_000)
        assertEquals(done, Ops.processCards(Ops.processRecurring(done, late), late))
        // Corrected after it was done: the payment goes on.
        assertFalse(Life.isOver(Loans.correct(done, x.id, 50_000, late).recurring[0]))
        assertEquals(d, WalletJson.read(WalletJson.write(d), feb).copy(nextId = d.nextId))
    }

    @Test fun aLoanThatNeverEndsHasNoDate() {
        val r = Recurring("", "L", 1_000, 1, RepeatUnit.MONTH, LocalDate.of(2027, 1, 1), "k1", 0)
        val d = Loans.add(base(), "L", 0, 1_000_000, 5.0, null, r, day)
        assertNull(Loans.state(Ledger(d, day), d.loans[0]).doneOn); assertNull(d.recurring[0].endDate)
        assertEquals(1_000_000L, d.loans[0].totalCents)
    }

    @Test fun clubCashIsNotYours() {
        var d = base().let { it.copy(accounts = it.accounts + Account("club", "Club", openingCents = 84_600, notMine = true)) }
        d = out(d, 5_000, "club", day); d = out(d, 2_000, "k1", day)
        val l = Ledger(d, day)
        assertEquals(498_000L, l.total); assertEquals(498_000L, l.spendable); assertEquals(498_000L, l.totalOn(day))
        assertEquals(2_000L, l.monthStats(l.curMonth).spentCents); assertEquals(79_600L, l.balance("club"))
        assertEquals(l.total, Sums.of(l, Sums.Of.TOTAL).sumOf { it.cents })
        assertEquals(l.total, Worth.free(l) + Worth.saved(l) + Worth.stocks(l))
        assertEquals(2_000L, Flow.sums(l, d.txs).first)
        assertEquals(d, WalletJson.read(WalletJson.write(d), day).copy(nextId = d.nextId))
    }

    @Test fun workTripLeavesTheAccountNotTheLimit() {
        var d = out(base(), 24_000, "k1", day, no = true)
        var l = Ledger(d, day)
        assertEquals(0L, l.monthStats(l.curMonth).spentCents); assertEquals(476_000L, l.balance("k1"))
        d = Ops.addTx(d, Tx(0, TxKind.IN, 24_000, "back", "k1", day, "groc", refundOf = d.txs[0].id)).first
        l = Ledger(d, day)
        assertEquals(0L, l.monthStats(l.curMonth).byCategory.first { it.category.id == "groc" }.spentCents)
        assertEquals(d, WalletJson.read(WalletJson.write(d), day).copy(nextId = d.nextId))
    }

    @Test fun thingsAreOnlyInNetWorth() {
        val d = Things.add(Things.add(base(), "Car", 520_000, day.minusMonths(9), "car"), "Gold", 130_000, day, "coin")
        val l = Ledger(d, day)
        assertEquals(1_150_000L, Things.netWorth(l)); assertEquals(500_000L, l.total); assertEquals(500_000L, l.spendable)
        assertEquals(Things.netWorth(l), Sums.of(l, Sums.Of.NET).sumOf { it.cents })
        val e = Things.edit(d, d.things[0].id, "My car", 520_000, day, "car")
        assertEquals(day.minusMonths(9), e.things[0].valuedOn)
        assertEquals(day, Things.edit(d, d.things[0].id, "Car", 500_000, day, "car").things[0].valuedOn)
        assertEquals(d, WalletJson.read(WalletJson.write(d), day).copy(nextId = d.nextId))
    }

    @Test fun aBuyForAnEarlierDayKeepsTodaysPrice() {
        val d0 = base().let { d -> d.copy(accounts = d.accounts.map { if (it.id == "tr") it.copy(openingCents = 500_000, stocks = listOf(Stock("s", "Apple", 2.0, 21_000, costCents = 40_000))) else it }) }
        val d = Stocks.buy(d0, "tr", "s", 1.0, 18_000, 0, day.minusDays(7), "2026-12-25T10:00")
        assertEquals(21_000L, Stocks.stock(d, "tr", "s")!!.priceCents); assertEquals(day.minusDays(7), d.txs.single().date)
        assertEquals(18_000L, Stocks.stock(Stocks.buy(d0, "tr", "s", 1.0, 18_000, 0, day, "2026-12-25T10:00"), "tr", "s")!!.priceCents)
        assertEquals(21_000L, Stocks.stock(Stocks.sell(d0, "tr", "s", 1.0, 17_000, 0, 0, day.minusDays(1), "2026-12-25T10:00"), "tr", "s")!!.priceCents)
    }

    @Test fun priceLine() {
        fun at(d: LocalDate) = d.atStartOfDay(java.time.ZoneOffset.UTC).toEpochSecond()
        val json = """{"chart":{"result":[{"timestamp":[${at(day.minusDays(20))},${at(day.minusDays(10))},${at(day.minusDays(5))},${at(day)}],"indicators":{"quote":[{"close":[100.0,120.0,null,110.0]}]}}]}}"""
        val line = StockQuotes.parseHistory(json)
        assertEquals(3, line.size)
        assertNull(StockQuotes.spot(line, day.minusDays(30)))
        val s = StockQuotes.spot(line, day.minusDays(15))!!
        assertEquals(0.25f, s.first, 0.001f); assertEquals(110.0, s.second, 0.001)
        assertEquals(1f, StockQuotes.spot(line, day.plusDays(1))!!.first, 0f)
        assertTrue(StockQuotes.parseHistory("{}").isEmpty())
    }

    @Test fun sixPartsThenItEnds() {
        val d = Instalments.start(base(), Tx(0, TxKind.OUT, 60_001, "", "k1", day, "home"), "Washing machine", 6, 0, day)
        assertEquals(10_000L, d.txs.single().amountCents)
        val end = Ops.processRecurring(d, day.plusYears(1))
        assertEquals(6, end.txs.size); assertEquals(60_001L, end.txs.sumOf { it.amountCents }); assertTrue(Life.isOver(end.recurring[0]))
    }
}
