package app.simplewallet.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/** Splitting an entry later, moves with a fee, money in from another currency (25 Dec picks 24, 25, 27). */
class LaterSplitFeeTest {
    private val day = LocalDate.of(2026, 12, 20)
    private val base = WalletData(accounts = listOf(Account("g", "Konto 1", AccountKind.BANK, openingCents = 100_000), Account("p", "PayPal", AccountKind.BANK),
        Account("w", "Wise", AccountKind.BANK, currency = "USD")), categories = Defaults.categories, settings = Settings(rates = mapOf("USD" to 1.25)))

    @Test fun splitLaterKeepsTheWhole() {
        val (d0, t) = Ops.addTx(base, Tx(0, TxKind.OUT, 10_000, "Rewe", "g", day, categoryId = "groc", photo = "a.jpg"))
        val d = Tags.splitTx(d0, t.id, listOf("other" to 4_000L))
        assertEquals(2, d.txs.size)
        assertEquals(10_000, d.txs.sumOf { it.amountCents })
        assertEquals(listOf(6_000L, 4_000L), Tags.groupOf(d, d.txs.first()).map { it.amountCents })
        assertEquals("a.jpg", d.txs.first().photo); assertEquals(null, d.txs.last().photo)
        assertEquals(Ledger(d0, day).balance("g"), Ledger(d, day).balance("g"))
        // A part isn't split again, and parts that eat up everything change nothing.
        assertEquals(d, Tags.splitTx(d, t.id, listOf("other" to 100L)))
        assertEquals(d0, Tags.splitTx(d0, t.id, listOf("other" to 10_000L)))
    }

    @Test fun splitOfADebtPaymentKeepsTheDebt() {
        val owe = base.copy(planned = listOf(Planned("p9", "Laptop", 20_000, day, "g", totalCents = 30_000)), nextId = 20)
        val (d0, t) = Ops.addTx(owe, Tx(0, TxKind.OUT, 10_000, "Laptop", "g", day, categoryId = "other", sourceId = "p9"))
        assertEquals(20_000, Tags.splitTx(d0, t.id, listOf("groc" to 4_000L)).planned.single().amountCents)
    }

    @Test fun feeOnTopAndTakenOff() {
        val move = Tx(0, TxKind.MOVE, 20_000, "", "g", day, toAccountId = "p")
        val top = Ledger(Cash.moveWithFee(base, move, 199, false, "Fee"), day)
        assertEquals(100_000 - 20_199, top.balance("g")); assertEquals(20_000, top.balance("p"))
        val off = Ledger(Cash.moveWithFee(base, move, 199, true, "Fee"), day)
        assertEquals(80_000, off.balance("g")); assertEquals(19_801, off.balance("p"))
        assertEquals("fees", off.data.txs.last().categoryId)
    }

    @Test fun feeInTheAccountsCurrency() {
        // 100 $ leave Wise, 2 $ of them are the fee: 98 $ = 78,40 € arrive.
        val d = Cash.moveWithFee(base, Tx(0, TxKind.MOVE, 8_000, "", "w", day, toAccountId = "p", fx = Fx("USD", 10_000, 1.25)), 200, true, "Fee")
        assertEquals(-10_000, Ledger(d, day).nativeBalance("w")); assertEquals(7_840, Ledger(d, day).balance("p"))
        // 100 € sent, 120 $ arrived, 4 € fee on top.
        val e = Cash.moveWithFee(base, Tx(0, TxKind.MOVE, 10_000, "", "g", day, toAccountId = "w", fx = Fx("USD", 12_000, 1.2)), 400, false, "Fee")
        assertEquals(100_000 - 10_400, Ledger(e, day).balance("g")); assertEquals(12_000, Ledger(e, day).nativeBalance("w"))
        val f = Cash.moveWithFee(base, Tx(0, TxKind.MOVE, 10_000, "", "g", day, toAccountId = "w", fx = Fx("USD", 12_000, 1.2)), 400, true, "Fee")
        assertEquals(90_000, Ledger(f, day).balance("g")); assertEquals(12_000, Ledger(f, day).nativeBalance("w"))
    }

    @Test fun payInFrancsAndASharedDollarBill() {
        val job = Recurring("r1", "Job", 125_000, 1, RepeatUnit.MONTH, day, "p", 0, "", day, income = true, currency = "USD")
        val tv = Recurring("r2", "TV", 1_250, 1, RepeatUnit.MONTH, day, "p", 0, "", day, currency = "USD", shares = listOf(Share("Max", 300)))
        val d = Ops.processRecurring(base.copy(recurring = listOf(job, tv), nextId = 9), day)
        assertEquals(100_000L, d.txs.single { it.kind == TxKind.IN }.amountCents)
        assertEquals(1_000L, d.txs.single { it.kind == TxKind.BILL }.amountCents)
        assertEquals(700L, d.txs.single { it.kind == TxKind.BILL }.myCents)
        assertEquals(300L, d.owed.single().amountCents)
        assertTrue(d.owed.single().lent)
    }
}
