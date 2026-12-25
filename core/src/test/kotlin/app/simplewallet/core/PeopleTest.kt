package app.simplewallet.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/** Money between people and what the partner still expects (25 Dec picks 41 to 46). */
class PeopleTest {
    private val day = LocalDate.of(2026, 12, 25)
    private val base = WalletData(accounts = listOf(Account("g", "Konto 1", AccountKind.BANK, openingCents = 200_000)), categories = Defaults.categories, nextId = 50)
    private fun l(d: WalletData, on: LocalDate = day) = Ledger(d, on)
    private fun spent(d: WalletData) = l(d).monthStats(java.time.YearMonth.from(day)).spentCents
    private val dinner = Tx(0, TxKind.OUT, 9000, "Pizzeria", "g", day, categoryId = "eat")

    @Test fun payingForEveryoneCountsOnlyYourPart() {
        assertEquals(3000L, People.equal(9000, 2)); assertEquals(3333L, People.equal(10000, 2))
        val d = People.pay(base, dinner, listOf(Share("Anna", 3000), Share("Tom", 3000)))
        assertEquals(1, d.txs.size); assertEquals(191_000L, l(d).balance("g")); assertEquals(3000L, spent(d))
        assertEquals(listOf("Anna" to 3000L, "Tom" to 3000L), d.owed.map { it.name to it.amountCents })
        WalletJson.read(WalletJson.write(d), day).let { assertEquals(d.txs, it.txs); assertEquals(d.owed, it.owed) }
        // Tom's part changes, Anna is off, Max is new.
        val e = People.setShares(d, d.txs[0].id, listOf(Share("Tom", 2000), Share("Max", 1000)))
        assertEquals(listOf("Tom" to 2000L, "Max" to 1000L), e.owed.map { it.name to it.amountCents }); assertEquals(6000L, spent(e))
        // More than the payment: nothing changes.
        assertEquals(e, People.setShares(e, e.txs[0].id, listOf(Share("Tom", 9001))))
        val back = Ops.settleOwed(e, e.owed[0].id, day)
        assertEquals(6000L, spent(back)); assertEquals(193_000L, l(back).balance("g"))
        // Deleted: what nobody paid back yet goes with it.
        assertEquals(listOf("Tom"), Ops.deleteTx(back, back.txs[0].id).owed.map { it.name })
    }

    private fun max3() = listOf(10, 11, 12).fold(base) { d, m -> People.pay(d, Tx(0, TxKind.OUT, 1800, "Spotify", "g", LocalDate.of(2026, m, 3), categoryId = "subs"), listOf(Share("Max", 600))) }

    @Test fun oneAmountPaysBackEverything() {
        val pay = Tx(0, TxKind.IN, 1800, "Max", "g", day, categoryId = MoneyIn.SALARY)
        val d = People.paidBack(max3(), "max", pay)
        assertTrue(d.owed.all { it.done }); assertTrue(d.txs.none { it.kind == TxKind.IN }); assertNull(People.of(l(d), "Max"))
        val less = People.paidBack(max3(), "Max", pay.copy(amountCents = 1000))
        assertEquals(800L, People.of(l(less), "Max")!!.net); assertEquals(listOf(true, false, false), less.owed.map { it.done })
        val more = People.paidBack(max3(), "Max", pay.copy(amountCents = 2000))
        assertEquals(200L, more.txs.single { it.kind == TxKind.IN }.amountCents)
        assertEquals(l(max3()).balance("g") + 2000, l(more).balance("g"))
    }

    @Test fun onePersonBothWays() {
        val d0 = Ops.lend(base, "Lena", 2500, "g", day.minusDays(9))
        val d = Ops.borrow(d0, "Lena", "Pay back Lena", 4000, "g", day.minusDays(3))
        val lena = People.all(l(d)).single()
        assertEquals(-1500L, lena.net); assertEquals(2, lena.count)
        val done = People.settle(d, "Lena", day)
        assertTrue(People.all(l(done)).isEmpty()); assertEquals(l(d).balance("g") - 1500, l(done).balance("g")); assertEquals(0L, spent(done))
    }

    @Test fun lettingItGo() {
        val d = Ops.lend(base, "Tom", 5000, "g", day.minusDays(40))
        val id = d.owed[0].id
        val gift = People.letGo(d, id, People.LetGo.GIFT, day)
        assertEquals(l(d).balance("g"), l(gift).balance("g")); assertEquals(5000L, spent(gift)); assertTrue(gift.owed[0].done)
        assertEquals("gifts", gift.txs.last().categoryId)
        for (t in gift.txs.drop(1)) Ops.deleteTx(gift, t.id).let { u -> assertEquals(1, u.txs.size); assertEquals(5000L, l(u).owedLeft(u.owed[0])) }
        val not = People.letGo(d, id, People.LetGo.NOT, day)
        assertEquals(0L, spent(not)); assertTrue(not.owed[0].done); assertEquals(1, not.txs.size)
        // The lending goes: so does everything made for it.
        assertTrue(Ops.deleteTx(gift, gift.txs[0].id).txs.isEmpty())
    }

    @Test fun lateOnlyWithADay() {
        val d = Ops.lend(Ops.lend(base, "Tom", 5000, "g", LocalDate.of(2026, 12, 2), back = LocalDate.of(2026, 12, 20)), "Ida", 900, "g", LocalDate.of(2026, 11, 2))
        assertEquals(listOf("Tom"), People.lateToShow(l(d), day).map { it.name })
        assertTrue(People.late(l(d, LocalDate.of(2026, 12, 20)), LocalDate.of(2026, 12, 20)).isEmpty())
        val seen = People.lateSeen(d, d.owed[0].id)
        assertTrue(People.lateToShow(l(seen), day).isEmpty()); assertEquals(seen.owed, WalletJson.read(WalletJson.write(seen), day).owed)
    }

    @Test fun partnerSeesWhatIsAhead() {
        var a = Partner.start(base.copy(recurring = listOf(Recurring("r", "Rent", 95_000, 1, RepeatUnit.MONTH, LocalDate.of(2027, 1, 1), "g", 0))), "Pat")
        a = Partner.setAccount(a, "g", true)
        val b0 = Partner.join(WalletData(accounts = listOf(Account("x", "Mine")), categories = Defaults.categories, nextId = 9), Partner.parsePair(Partner.pairText(a.share!!, Partner.newKey()))!!, "Anna")
        val b = Partner.apply(b0, Partner.packet(a, 1000, day).second, 2000).data
        val seen = Partner.ahead(b, day)
        assertEquals(listOf(LocalDate.of(2027, 1, 1), LocalDate.of(2027, 2, 1)), seen.map { it.first.date })
        assertEquals("Konto 1", seen[0].second.name)
        assertEquals(b.share, WalletJson.read(WalletJson.write(b), day).share)
        assertEquals(1, Partner.ahead(b, LocalDate.of(2027, 1, 2)).size)
        // Counted once its month is on, never booked here.
        assertEquals(95_000L, Ledger(b, LocalDate.of(2027, 1, 1)).stillDueThisMonth())
        assertTrue(b.txs.isEmpty())
    }
}
