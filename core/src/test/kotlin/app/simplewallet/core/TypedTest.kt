package app.simplewallet.core

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 25 Dec picks 9 to 18: what an entry typed on + probably is. */
class TypedTest {
    private val today = LocalDate.of(2026, 12, 25)
    private fun <T : Any> need(x: T?): T = x ?: throw AssertionError("nothing found")
    private fun base(): WalletData = WalletData.fresh(today).let { d -> d.copy(accounts = d.accounts.map { if (it.id == "k1") it.copy(openingCents = 500_000) else it }) }
    private fun out(d: WalletData, name: String, cents: Long, day: LocalDate, cat: String = "eat", kind: TxKind = TxKind.OUT) = Ops.addTx(d, Tx(0, kind, cents, name, "k1", day, cat)).first
    private fun rec(name: String, cents: Long, next: LocalDate, income: Boolean = false, ask: Boolean = false) =
        Recurring("", name, cents, 1, RepeatUnit.MONTH, next, "k1", 0xFF000000, income = income, ask = ask)
    private fun bal(d: WalletData, id: String = "k1") = Ledger(d, today).balance(id)

    @Test fun recurringTypedIsBookedOnce() {
        val d = Ops.addRecurring(base(), rec("Netflix", 1399, LocalDate.of(2026, 12, 28)))
        val r = need(Typed.recurring(d, "netflix", 1399, today, false, today))
        assertEquals(LocalDate.of(2027, 1, 28), Typed.nextOf(r))
        val b = Typed.payRecurring(d, r.id, Tx(0, TxKind.OUT, 1499, "Netflix", "k1", today, "subs", memo = "more"), today)
        assertEquals(1, b.txs.size)
        assertEquals(1499, b.txs[0].amountCents); assertEquals("more", b.txs[0].memo); assertEquals(TxKind.BILL, b.txs[0].kind)
        val later = Ops.processRecurring(b, LocalDate.of(2027, 1, 5))
        assertEquals(1, later.txs.size)
        assertEquals(500_000 - 1499, bal(b))
        // Already paid: the next one is a month away, so it isn't this one.
        assertNull(Typed.recurring(b, "Netflix", 1399, today, false, today))
    }

    @Test fun recurringNeedsNameDayAndAmount() {
        val d = Ops.addRecurring(base(), rec("Netflix", 1399, LocalDate.of(2026, 12, 28)))
        assertNull(Typed.recurring(d, "Lidl", 1399, today, false, today))
        assertNull(Typed.recurring(d, "Netflix", 5000, today, false, today))
        assertNull(Typed.recurring(d, "Netflix", 1399, today.minusDays(20), false, today))
        assertNull(Typed.recurring(d, "Netflix", 1399, today, true, today))
        assertNotNull(Typed.recurring(d, "Netflix", 0, today, false, today))
    }

    @Test fun payTypedStopsTheQuestion() {
        val d = Ops.addRecurring(base(), rec("Lohn", 250_000, LocalDate.of(2026, 12, 23), income = true, ask = true))
        assertEquals(1, AskFirst.toAsk(d, today).size)
        val r = need(Typed.recurring(d, "Lohn Dezember", 262_000, today, true, today))
        val b = Typed.payRecurring(d, r.id, Tx(0, TxKind.IN, 262_000, "Lohn", "k1", today, MoneyIn.SALARY), today)
        assertEquals(0, AskFirst.toAsk(b, today).size)
        assertEquals(762_000, bal(b))
    }

    @Test fun recurringInAnotherCurrencyTakesWhatTheBankTook() {
        val d0 = base().let { it.copy(settings = it.settings.copy(rates = mapOf("USD" to 1.1))) }
        val d = Ops.addRecurring(d0, rec("ChatGPT", 2200, today).copy(currency = "USD"))
        val r = need(Typed.recurring(d, "ChatGPT", 2050, today, false, today))
        val b = Typed.payRecurring(d, r.id, Tx(0, TxKind.OUT, 2050, "ChatGPT", "k1", today, "subs"), today)
        assertEquals(2050, b.txs.single().amountCents); assertEquals(2200, b.txs.single().fx!!.cents)
    }

    @Test fun plannedClosesWithTheRealPrice() {
        val d = Ops.addPlanned(base(), "Tyres", 30_000, "k1", null, "car")
        val p = need(Typed.planned(d, "Tyres", 32_000))
        assertNull(Typed.planned(d, "Tyres", 3_000))
        val b = Typed.payPlanned(d, p.id, Tx(0, TxKind.OUT, 32_000, "Tyres", "k1", today, "car", tags = listOf("winter")))
        assertTrue(b.planned.single().done)
        assertEquals(32_000, b.txs.single().amountCents); assertEquals(listOf("winter"), b.txs.single().tags); assertEquals(TxKind.OUT, b.txs.single().kind)
        assertEquals(500_000 - 32_000, bal(b))
    }

    @Test fun borrowedMoneyIsNotAPlan() {
        val d = Ops.borrow(base(), "Anna", "Pay back Anna", 10_000, "k1", today)
        assertNull(Typed.planned(d, "Pay back Anna", 10_000))
    }

    @Test fun goalPaysAndTheRestIsFree() {
        var d = Goals.add(base(), "Bike", 70_000, null, null, 0xFF000000)
        d = Goals.putIn(d, d.goals[0].id, 70_000, "k1", today)
        val free = Ledger(d, today).spendable
        val g = need(Typed.goal(d, "Bike", 64_000, today))
        assertNull(Typed.goal(d, "Bike lock", 1_500, today))
        val b = Goals.buy(d, g.id, Tx(0, TxKind.OUT, 64_000, "Bike", "k1", today, "hobby"))
        assertTrue(b.goals[0].done); assertEquals(0, Goals.held(Ledger(b, today), b.goals[0]))
        assertEquals(500_000 - 64_000, bal(b)); assertEquals(free + 6_000, Ledger(b, today).spendable)
        assertEquals(64_000, b.txs.single { it.kind == TxKind.OUT }.amountCents)
    }

    @Test fun refundFindsItsPurchase() {
        var d = out(base(), "Zalando", 7990, today.minusDays(13), "clothes")
        d = out(d, "Zalando", 2000, today.minusDays(3), "clothes")
        d = out(d, "Stadtwerke", 9000, today.minusDays(30), "home", TxKind.BILL)
        fun find(t: String, c: Long) = Typed.purchase(Ledger(d, today), t, c, today)
        assertEquals(7990L, find("Zalando refund", 3995)?.amountCents)
        assertEquals(2000L, find("Zalando Rückerstattung", 2000)?.amountCents)
        assertEquals(2000L, find("Zalando", 0)?.amountCents)
        assertEquals(9000L, find("Stadtwerke Gutschrift", 4000)?.amountCents)
        assertNull(find("Zalando refund", 9990)); assertNull(find("Lohn", 2000)); assertNull(find("", 2000))
        assertEquals(2000L, find("Refund", 2000)?.amountCents)
    }

    @Test fun depositIsNotSpendingAndComesBack() {
        assertTrue(Typed.isDeposit("Kaution Wohnung")); assertTrue(Typed.isDeposit("Flat deposit")); assertTrue(Typed.isDeposit("Dépôt de garantie"))
        assertFalse(Typed.isDeposit("Flaschen Pfand")); assertFalse(Typed.isDeposit("Bottle deposit")); assertFalse(Typed.isDeposit("Lidl"))
        val d = Typed.payDeposit(base(), Tx(0, TxKind.OUT, 150_000, "Kaution", "k1", today, "home"), "landlord", null)
        val m = MonthKey.budget(d, today).let { Ledger(d, today).curMonth }
        assertEquals(0, Ledger(d, today).monthStats(m).spentCents); assertEquals(350_000, bal(d))
        assertEquals("Kaution", d.txs.single().title)
        val again = WalletJson.read(WalletJson.write(d), today)
        assertTrue(again.owed.single().deposit); assertEquals("landlord", again.owed.single().note)
        val o = need(Typed.deposit(d, "Kaution zurück", 142_000, today))
        val back = Tx(0, TxKind.IN, 142_000, "Kaution zurück", "k1", today, "in_dep")
        val open = Typed.depositBack(d, o.id, back, false, "Kaution kept", "home")
        assertEquals(8_000, Ledger(open, today).owedLeft(open.owed.single())); assertEquals(492_000, bal(open))
        val kept = Typed.depositBack(d, o.id, back, true, "Kaution kept", "home")
        assertTrue(kept.owed.single().done); assertEquals(492_000, bal(kept))
        assertEquals(8_000, Ledger(kept, today).monthStats(m).spentCents); assertEquals(0, Ledger(kept, today).monthStats(m).incomeCents)
        assertNull(Typed.deposit(kept, "Kaution", 100, today)); assertNull(Typed.deposit(d, "Lohn", 100, today))
    }

    @Test fun ownMoneyIsRecognised() {
        val card = Account("c9", "Visa Gold", AccountKind.CARD, SavingsMode.NONE, 0)
        val d = base().let { it.copy(accounts = it.accounts + card) }
        fun own(t: String, from: String = "k1") = Typed.own(d, t, from, today)
        assertEquals(Typed.Own(Typed.OwnHow.CARD, "c9"), own("Kreditkarte")); assertEquals("c9", own("Visa")?.accountId)
        assertEquals(Typed.OwnHow.CASH, own("ATM")?.how); assertEquals(Typed.OwnHow.CASH, own("Geldautomat Sparkasse")?.how)
        assertNull(own("Lidl")); assertNull(own("Visa", "c9")); assertNull(own("Atmosphere"))
        assertEquals(Typed.OwnHow.SAVINGS, own(d.accounts.first { it.id == "k2" }.name)?.how)
    }

    @Test fun twiceAndSlippedComma() {
        var d = out(base(), "Lidl", 2340, today)
        assertNotNull(Typed.twice(d, TxKind.OUT, "lidl", 2340, today))
        assertNull(Typed.twice(d, TxKind.OUT, "lidl", 2341, today)); assertNull(Typed.twice(d, TxKind.OUT, "lidl", 2340, today.minusDays(1))); assertNull(Typed.twice(d, TxKind.IN, "lidl", 2340, today))
        d = Ops.processRecurring(Ops.addRecurring(d, rec("Netflix", 1399, today.minusDays(2))), today)
        assertNotNull(Typed.twice(d, TxKind.OUT, "Netflix", 1399, today))
        listOf(450L, 480L, 480L, 520L).forEachIndexed { i, c -> d = out(d, "Bakery", c, today.minusDays(i + 1L)) }
        assertNull(Typed.usually(d, TxKind.OUT, "Bakery", 48_000))
        d = out(d, "Bakery", 500, today.minusDays(9))
        assertEquals(480L, Typed.usually(d, TxKind.OUT, "bakery", 48_000)); assertNull(Typed.usually(d, TxKind.OUT, "Bakery", 1200)); assertEquals(480L, Typed.usually(d, TxKind.OUT, "Bakery", 5))
    }

    @Test fun subscriptionAsksButNeverShops() {
        val d = base()
        fun tx(n: String, c: String) = Tx(1, TxKind.OUT, 1399, n, "k1", today, c)
        assertTrue(Typed.asksRecurring(d, tx("Netflix", "subs"))); assertFalse(Typed.asksRecurring(d, tx("Lidl", "groc"))); assertTrue(Typed.asksRecurring(d, tx("My club", "subs")))
        assertFalse(Typed.asksRecurring(Typed.neverAsk(d, "netflix"), tx("Netflix", "subs")))
        val r = Typed.toRecurring(d, tx("Netflix", "subs").copy(date = LocalDate.of(2026, 1, 31)), RepeatUnit.MONTH, null, 0xFF000000, LocalDate.of(2026, 1, 31))
        assertEquals(LocalDate.of(2026, 2, 28), r.recurring.single().nextDate); assertEquals(LocalDate.of(2026, 3, 31), Typed.nextOf(r.recurring.single()))
        assertFalse(Typed.asksRecurring(r, tx("Netflix", "subs")))
        val kept = WalletJson.read(WalletJson.write(Typed.neverAsk(d, "Netflix")), today)
        assertEquals(setOf("netflix"), kept.settings.noRecAsk)
    }

    @Test fun threeMonthsInARowLookRecurring() {
        var d = base()
        listOf(10, 11, 12).forEach { m -> d = out(d, "McFit", 2990, LocalDate.of(2026, m, 3), "sport"); d = out(d, "Lidl", 2000L * m, LocalDate.of(2026, m, 5), "groc") }
        d = out(d, "Disney+", 899, LocalDate.of(2026, 11, 12), "subs"); d = out(d, "Disney+", 899, LocalDate.of(2026, 12, 12), "subs")
        assertEquals(listOf("McFit"), Typed.looksRecurring(d, today).map { it.name })
        assertEquals(3, Typed.looksRecurring(d, today).single().day)
        assertTrue(Typed.looksRecurring(Typed.neverAsk(d, "McFit"), today).isEmpty())
        val r = Typed.toRecurring(d, Typed.looksRecurring(d, today).single().last, RepeatUnit.MONTH, null, 0xFF000000, today)
        assertEquals(LocalDate.of(2027, 1, 3), r.recurring.single().nextDate); assertTrue(Typed.looksRecurring(r, today).isEmpty())
        // Twice in one month: just a shop you like.
        assertTrue(Typed.looksRecurring(out(d, "McFit", 2990, LocalDate.of(2026, 12, 20), "sport"), today).isEmpty())
    }
}
