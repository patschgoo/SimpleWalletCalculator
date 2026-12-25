package app.simplewallet.core

import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

/** The 35 repairs of round 5 (25 Dec pick 1). */
class Repairs5Test {
    private val today = LocalDate.of(2026, 12, 22)
    private val dec = YearMonth.of(2026, 12)
    private fun day(m: Int, d: Int, y: Int = 2026) = LocalDate.of(y, m, d)
    private val base = Ops.finishSetup(WalletData.fresh(today),
        listOf(Ops.SetupAccount("Giro", AccountKind.BANK, SavingsMode.PART, 500_000), Ops.SetupAccount("Tagesgeld", AccountKind.BANK, SavingsMode.WHOLE, 100_000)), LimitMode.SPEND, 100_000)
    private val giro = base.accounts[0].id
    private val save = base.accounts[1].id
    private fun rec(id: String, name: String, cents: Long, next: LocalDate, income: Boolean = false) =
        Recurring(id, name, cents, 1, RepeatUnit.MONTH, next, giro, 0xFF000000, income = income)
    private fun WalletData.out(c: Long, title: String, d: LocalDate, cat: String? = "food") = Ops.addTx(this, Tx(0, TxKind.OUT, c, title, giro, d, cat)).first
    private fun WalletData.inn(c: Long, title: String, d: LocalDate, cat: String? = MoneyIn.SALARY, src: String? = null) = Ops.addTx(this, Tx(0, TxKind.IN, c, title, giro, d, cat, sourceId = src)).first

    // R1: the tick keeps bills aside from the first day.
    @Test fun paceKeepsBillsAside() {
        val d = Ops.processRecurring(base.copy(recurring = listOf(rec("rent", "Rent", 60_000, day(12, 1)))), day(12, 1))
        val p = Ledger(d, day(12, 1)).pace(day(12, 1))
        assertFalse(p.ahead)
        assertTrue(p.markFraction > 0.6f)
    }

    // R6: a planned bill without a category is not lost from the sum.
    @Test fun otherBillsLowerWhatIsLeft() {
        val d = base.copy(planned = listOf(Planned("p1", "Tax", 30_000, day(12, 10), giro))).inn(200_000, "Lohn", day(12, 1))
        val st = Ledger(Ops.payPlanned(d, "p1", day(12, 10)), today).monthStats(dec)
        assertEquals(30_000, st.otherBillsCents)
        assertEquals(170_000, st.differenceCents)
    }

    // R10: changing or deleting a payback opens the rest again.
    @Test fun debtFollowsItsPayback() {
        var d = Ops.lend(base, "Tom", 10_000, giro, day(12, 1))
        val o = d.owed.single().id
        d = Ops.settleOwed(d, o, day(12, 5))
        assertTrue(d.owed.single().done)
        val t = d.txs.last { it.kind == TxKind.REPAY }
        val less = Ops.updateTx(d, t.copy(amountCents = 4_000))
        assertFalse(less.owed.single().done)
        assertFalse(Ops.deleteTx(d, t.id).owed.single().done)
    }

    // R11: the past doesn't move when the subscription goes.
    @Test fun sharedPaymentKeepsItsParts() {
        val r = rec("sp", "Spotify", 1_800, day(12, 3)).copy(shares = listOf(Share("Anna", 600), Share("Ben", 600)))
        val d = Ops.processRecurring(base.copy(recurring = listOf(r)), today)
        assertEquals(600, Ledger(d, today).monthStats(dec).recurringCents)
        assertEquals(600, Ledger(Ops.deleteRecurring(d, "sp"), today).monthStats(dec).recurringCents)
        val again = WalletJson.read(WalletJson.write(d), today)
        assertEquals(d.txs, again.txs)
        assertEquals(d.owed, again.owed)
        assertEquals(d.txs.single().id, d.owed.first().txId)
    }

    // R13: payday up to the 31st, and a new payday leaves old months alone.
    @Test fun paydayOnThe31st() {
        val d = base.copy(recurring = listOf(rec("job", "Lohn", 200_000, day(12, 31), true)), settings = base.settings.copy(monthStartPay = true))
        val p = BudgetPeriod(d)
        assertEquals(day(12, 31), p.start(YearMonth.of(2027, 1)))
        assertEquals(day(11, 30), p.start(dec))
        assertEquals(dec, p.monthOf(day(12, 30)))
        assertEquals(YearMonth.of(2027, 1), p.monthOf(day(12, 31)))
    }

    @Test fun oldMonthsKeepTheOldPayday() {
        val old = rec("old", "Lohn", 200_000, day(11, 25)).copy(income = true, startDate = day(1, 25), endDate = day(10, 25), categoryId = MoneyIn.SALARY)
        val new = rec("new", "Lohn neu", 250_000, day(1, 1, 2027)).copy(income = true, startDate = day(12, 1), follows = "old", categoryId = MoneyIn.SALARY)
        val p = BudgetPeriod(base.copy(recurring = listOf(old, new), settings = base.settings.copy(monthStartPay = true)))
        assertEquals(day(12, 1), p.start(dec))
        assertEquals(day(8, 25), p.start(YearMonth.of(2026, 9)))
        // Every day belongs to exactly one month.
        var x = day(6, 1)
        while (x.isBefore(day(2, 1, 2027))) { val m = p.monthOf(x); assertFalse("$x", x.isBefore(p.start(m))); assertFalse("$x", x.isAfter(p.end(m))); x = x.plusDays(1) }
    }

    // R14: a running month is compared up to the same day.
    @Test fun reviewComparesTheSameDays() {
        val d = base.out(10_000, "Rewe", day(11, 5)).out(50_000, "Rewe", day(11, 28)).out(12_000, "Rewe", day(12, 5))
        val l = Ledger(d, day(12, 10))
        assertEquals(10_000, Review.byTheDay(l, dec, YearMonth.of(2026, 11)).spentCents)
        assertEquals(60_000, Review.byTheDay(Ledger(d, day(1, 5, 2027)), dec, YearMonth.of(2026, 11)).spentCents)
        assertTrue(Review.month(l, dec).soFar)
    }

    // R8: bank lines confirm what is already known.
    private fun line(c: Long, name: String, d: LocalDate) = BankCsv.Line(d, c, name, "")

    @Test fun importConfirmsTheSalaryAndTheRent() {
        val d = base.copy(recurring = listOf(rec("job", "Lohn ACME", 265_000, day(12, 20), true).copy(ask = true), rec("rent", "Rent", 95_000, day(12, 24))),
            planned = listOf(Planned("p1", "Tyres", 40_000, day(12, 21), giro)))
        val items = BankCsv.plan(d, listOf(line(265_000, "ACME GmbH", day(12, 20)), line(-95_000, "Hausverwaltung", day(12, 22)), line(-40_000, "ATU", day(12, 22)), line(-2_000, "Rewe", day(12, 22)), line(-30_000, "Tagesgeld", day(12, 21))), giro)
        assertEquals(listOf(BankMatch.How.RECURRING, BankMatch.How.MOVE, BankMatch.How.RECURRING, BankMatch.How.PLANNED, null), items.map { it.match?.how })
        val (o, n) = BankCsv.apply(d, items, giro, today = today)
        assertEquals(5, n)
        assertEquals(5, o.txs.size)
        assertTrue(AskFirst.waiting(o, today).isEmpty())
        assertEquals(day(1, 24, 2027), o.recurring.first { it.id == "rent" }.nextDate)
        assertEquals(5, Ops.processRecurring(o, day(12, 31)).txs.size)
        assertTrue(o.planned.single().done)
        assertEquals(130_000, Ledger(o, today).balance(save))
        // The same file again changes nothing.
        assertTrue(BankCsv.plan(o, items.map { it.line }, giro).none { it.skip == BankCsv.Skip.NONE })
    }

    @Test fun aSplitReceiptIsNotNew() {
        val a = base.out(6_000, "Rewe", today)
        val g = a.txs.last().id
        val d = a.copy(txs = a.txs.map { it.copy(group = g) }).let { Ops.addTx(it, Tx(0, TxKind.OUT, 4_000, "Rewe", giro, today, "home", group = g)).first }
        val i = BankCsv.plan(d, listOf(line(-10_000, "REWE", today)), giro).single()
        assertEquals(BankCsv.Skip.SPLIT, i.skip)
        assertEquals(listOf(6_000L, 4_000L), i.match!!.parts)
        assertTrue(BankNotif.alreadyIn(d, BankNotif.Pending("k", "Bank", -10_000, "Rewe", today)))
    }

    // R23
    @Test fun twoEqualCoffeesAreTwo() {
        val a = BankNotif.Pending("a", "Bank", -320, "Cafe", today)
        val b = BankNotif.Pending("b", "Bank", -320, "Cafe", today)
        assertEquals(2, BankNotif.waiting(base, listOf(a, b)).size)
        val d = BankNotif.add(base, a, giro, today)
        val rest = BankNotif.waiting(d, BankNotif.afterAdd(listOf(a, b), a))
        assertEquals(listOf("b"), rest.map { it.key })
        // Typed by hand first: only one of two is still open.
        assertEquals(1, BankNotif.waiting(base.out(320, "Kaffee", today), listOf(a, b)).size)
    }

    @Test fun noRateNoBooking() {
        val p = BankNotif.Pending("a", "Bank", -2_000, "Diner", today, "USD")
        assertTrue(BankNotif.needsRate(base, p))
        assertEquals(base, BankNotif.add(base, p, giro, today))
        val d = Ops.setRate(base, "USD", 1.25, "2026-12-22T10:00")
        assertEquals(1_600, BankNotif.add(d, p, giro, today).txs.single().amountCents)
    }

    @Test fun bankTextsAreReadRight() {
        fun p(t: String) = BankNotif.parse("k", "Bank", t, today, "Bank")
        assertEquals(-2_300L, p("Zahlung 23,00 € an Rewe. Kontostand 1.234,00 €")?.cents)
        assertEquals(-2_300L, p("Kontostand 1.234,00 €. Zahlung 23,00 € an Rewe")?.cents)
        assertNull(p("Deine Zahlung über 20,00 € wurde abgelehnt"))
        assertNull(p("Card payment of 20,00 € was declined"))
        assertNull(p("Tom requested 15,00 € from you"))
    }

    @Test fun thousandsAndCancelledLines() {
        val r = BankCsv.parse("Date,Description,Amount,Currency,State\n2026-12-01,Rent,\"-1,500\",EUR,COMPLETED\n2026-12-02,Shop,-20.00,EUR,REVERTED\n2026-12-03,Shop,abc,EUR,COMPLETED\n2026-12-04,Diner,-10.00,USD,COMPLETED")
        assertEquals(listOf(-150_000L, -1_000L), r.lines.map { it.cents })
        assertEquals(1, r.unread); assertEquals(1, r.cancelled)
        assertEquals("USD", r.lines.last().cur)
        assertEquals(BankCsv.Skip.NO_RATE, BankCsv.plan(base, r.lines, giro).last().skip)
        val nl = BankCsv.parse("\"Datum\",\"Naam / Omschrijving\",\"Rekening\",\"Af Bij\",\"Bedrag (EUR)\"\n\"20261201\",\"Albert Heijn\",\"NL1\",\"Af\",\"12,50\"\n\"20261202\",\"Werk\",\"NL1\",\"Bij\",\"100,00\"")
        assertEquals(listOf(-1_250L, 10_000L), nl.lines.map { it.cents })
    }

    // R24: refunds in the calendar lower what was spent; exact coin prices.
    @Test fun refundLowersTheDay() {
        val d = base.out(5_000, "Zalando", today, "clothes").inn(2_000, "Zalando", today, "clothes")
        val s = MoneyCalendar(Ledger(d, today)).let { c -> c.sum(c.items(today, today)) }
        assertEquals(3_000, s.spent); assertEquals(0, s.received)
    }

    @Test fun finePrices() {
        assertEquals(12.49, Money.parseFine("0,1249")!!, 1e-9)
        assertEquals("0,1249", Money.fineInput(12.49))
        val s = Stock("c", "Coin", 10_000.0, 12, priceFine = 12.49, coin = true)
        assertEquals(124_900, s.valueCents)
        assertEquals(130_000, s.copy(priceCents = 13).valueCents)
    }

    // R35: money you plan to move into savings later this month isn't free any more.
    @Test fun plannedMoveIntoSavingsIsHeldBack() {
        val d = Ops.addTx(base, Tx(0, TxKind.MOVE, 20_000, "Move", giro, day(12, 28), toAccountId = save)).first
        assertEquals(Ledger(base, today).stillDueThisMonth() + 20_000, Ledger(d, today).stillDueThisMonth())
    }
}
