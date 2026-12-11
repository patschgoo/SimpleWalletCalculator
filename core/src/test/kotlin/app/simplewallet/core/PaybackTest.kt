package app.simplewallet.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/** PROD-103: money received on + from someone who owes you closes (or partly pays) that item. */
class PaybackTest {
    private val day = LocalDate.of(2026, 12, 11)

    private fun setUp(): WalletData {
        val d = Ops.finishSetup(
            WalletData.fresh(day),
            listOf(Ops.SetupAccount("Giro", AccountKind.BANK, SavingsMode.PART, 300_000)),
            LimitMode.SPEND, 100_000
        )
        return Ops.lend(d, "Lena", 4_000, d.accounts[0].id, day.minusDays(3))
    }

    private fun received(d: WalletData, text: String, cents: Long) = Tx(0, TxKind.IN, cents, text, d.accounts[0].id, day, categoryId = MoneyIn.SALARY)

    @Test fun findsThePersonByWholeWord() {
        val d = setUp()
        assertEquals("Lena", Ops.owedFor(d, "lena paid back", day)?.name)
        assertEquals("Lena", Ops.owedFor(d, "Von Lena!", day)?.name)
        assertNull(Ops.owedFor(d, "Magdalena", day))
        assertNull(Ops.owedFor(d, "", day))
    }

    @Test fun fullPaybackClosesTheItem() {
        var d = setUp()
        val o = Ops.owedFor(d, "Lena", day)!!
        d = Ops.receivePayback(d, o.id, received(d, "Lena", 4_000))
        val l = Ledger(d, day)
        assertTrue(l.openOwed.isEmpty())
        assertEquals(300_000L, l.balance(d.accounts[0].id))
        assertTrue(d.txs.none { it.kind == TxKind.IN })
    }

    @Test fun partPaybackLeavesTheRestOpen() {
        var d = setUp()
        val o = Ops.owedFor(d, "Lena", day)!!
        d = Ops.receivePayback(d, o.id, received(d, "Lena", 1_500))
        val l = Ledger(d, day)
        assertEquals(2_500L, l.owedLeft(l.openOwed.single()))
    }

    @Test fun moreThanOwedBooksTheRestAsMoneyIn() {
        var d = setUp()
        val o = Ops.owedFor(d, "Lena", day)!!
        d = Ops.receivePayback(d, o.id, received(d, "Lena", 5_000))
        val l = Ledger(d, day)
        assertTrue(l.openOwed.isEmpty())
        assertEquals(1_000L, d.txs.single { it.kind == TxKind.IN }.amountCents)
        assertEquals(301_000L, l.balance(d.accounts[0].id))
    }
}
