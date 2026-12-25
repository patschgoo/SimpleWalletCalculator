package app.simplewallet.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/** 25 Dec picks 119 A (documents), 120 A (receipts) and 122 A (starting in the middle of a month). */
class CareTest {
    private val today = LocalDate.of(2026, 12, 23)
    private fun setup(spent: Long, monthly: List<Ops.SetupMonthly> = emptyList()) = Ops.finishSetup(
        WalletData.fresh(today), listOf(Ops.SetupAccount("Konto", AccountKind.BANK, SavingsMode.PART, 533_200)), LimitMode.SPEND, 200_000, monthly, today, spent)

    @Test fun `already spent lowers the month and never the balance`() {
        val d = setup(145_000)
        val l = Ledger(d, today)
        assertEquals(533_200, l.total)
        assertEquals(55_000, HomeWidget.info(l, today).leftCents)
        val t = d.txs.single()
        assertEquals(LocalDate.of(2026, 12, 1), t.date)
        // Changed or deleted later, also after saving: the balance stays right.
        val back = WalletJson.read(WalletJson.write(Ops.updateTx(d, t.copy(amountCents = 100_000))), today)
        assertEquals(533_200, Ledger(back, today).total)
        assertEquals(100_000, HomeWidget.info(Ledger(back, today), today).leftCents)
        assertEquals(533_200, Ledger(Ops.deleteTx(d, t.id), today).total)
        assertTrue(setup(0).txs.isEmpty())
    }

    @Test fun `only bills whose day has come are filled in`() {
        fun m(n: String, day: Int, income: Boolean = false) = Ops.SetupMonthly(n, 100, day, income)
        val list = listOf(m("Rent", 1), m("Phone", 23), m("Gym", 24), m("Salary", 1, true), m("Last", 31))
        assertEquals(listOf("Rent", "Phone"), Ops.setupPassed(list, today).map { it.name })
        assertTrue(Ops.setupPassed(list, LocalDate.of(2026, 2, 28)).any { it.name == "Last" })
    }

    @Test fun `expiry with a day or only a month`() {
        assertEquals("16/12/2026", Docs.expiry("16.12.2026"))
        assertEquals("16/12/2026", Docs.expiry("12/16/2026", monthFirst = true))
        assertNull(Docs.expiry("31.02.2026"))
        assertEquals("03/2031", Docs.expiry("3/31"))
        assertEquals(LocalDate.of(2027, 2, 28), Docs.lastDay("02/2027"))
        assertTrue(Docs.over("16/12/2026", today)); assertFalse(Docs.soon("16/12/2026", today))
        assertTrue(Docs.soon("23/03/2027", today)); assertFalse(Docs.soon("24/03/2027", today))
        assertFalse(Docs.over("12/2026", today)); assertNull(Docs.lastDay(""))
    }

    @Test fun `a receipt reminds in time and only while it helps`() {
        val bought = Tx(5, TxKind.OUT, 14_900, "Headphones", "a1", today, photo = "r1.jpg", care = Care(Care.returnBy(today), Care.warrantyBy(today), today.plusDays(40)))
        val d = WalletData.fresh(today).copy(txs = listOf(bought))
        fun on(x: LocalDate, w: WalletData = d) = Care.due(w, x).map { it.what }
        assertTrue(on(today).isEmpty())
        assertEquals(listOf(Care.What.RETURN), on(today.plusDays(11)))
        assertTrue(on(today.plusDays(15)).isEmpty())
        assertEquals(listOf(Care.What.DAY), on(today.plusDays(42)))
        assertEquals(listOf(Care.What.WARRANTY), on(LocalDate.of(2028, 11, 23)))
        val refunded = d.copy(txs = d.txs + Tx(6, TxKind.IN, 14_900, "Headphones", "a1", today, refundOf = 5))
        assertTrue(on(today.plusDays(11), refunded).isEmpty())
        assertEquals(bought.care, WalletJson.read(WalletJson.write(d), today).txs.first().care)
    }
}
