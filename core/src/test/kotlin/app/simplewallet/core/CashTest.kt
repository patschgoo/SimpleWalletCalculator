package app.simplewallet.core

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class CashTest {
    private val day = LocalDate.of(2026, 12, 8)

    @Test fun countsSetBalanceAndSavedPart() {
        var d = Ops.finishSetup(WalletData.fresh(day), listOf(
            Ops.SetupAccount("Konto", AccountKind.BANK, SavingsMode.PART, 100_000),
            Ops.SetupAccount("Cash", AccountKind.CASH, SavingsMode.PART, 7_000)
        ), LimitMode.SPEND, 50_000)
        val cash = d.accounts[1].id
        d = Cash.setCounts(d, cash, mapOf(2000 to 2, 500 to 1, 200 to 3), mapOf(5000 to 2), day)
        var l = Ledger(d, day)
        assertEquals(15_100L, l.balance(cash))
        assertEquals(10_000L, l.savingsOf(cash))
        assertEquals(5_100L, l.free(cash))
        // Moving one 20\u00A0€ bill to savings changes the saved part, not the balance.
        d = Cash.move(d, cash, mapOf(2000 to 1, 1000 to 3), true, day)
        l = Ledger(d, day)
        assertEquals(15_100L, l.balance(cash))
        assertEquals(12_000L, l.savingsOf(cash))
        assertEquals(mapOf(2000 to 1, 500 to 1, 200 to 3), d.accounts[1].cashSpend)
        val back = WalletJson.read(WalletJson.write(d), day).accounts[1]
        assertEquals(d.accounts[1].cashSaved, back.cashSaved)
        // Taking out again.
        d = Cash.move(d, cash, mapOf(5000 to 1), false, day)
        assertEquals(7_000L, Ledger(d, day).savingsOf(cash))
    }

    @Test fun adjustedCountCanBecomeSpending() {
        var d = Ops.finishSetup(WalletData.fresh(day), listOf(
            Ops.SetupAccount("Konto", AccountKind.BANK, SavingsMode.PART, 100_000),
            Ops.SetupAccount("Cash", AccountKind.CASH, SavingsMode.NONE, 0)
        ), LimitMode.SPEND, 50_000)
        val cash = d.accounts[1].id
        d = Cash.setCounts(d, cash, mapOf(2000 to 3, 1000 to 2, 500 to 1), emptyMap(), day)
        assertEquals(8_500L, Cash.counted(d.accounts[1]))
        // Bakery not added on +: one 10 € less, 2 € and 50 ct back. "Spent it" books 7,50 € as spending.
        val adj = mapOf(2000 to 3, 1000 to 1, 500 to 1, 200 to 1, 50 to 1)
        val spent = Cash.saveCount(d, cash, adj, emptyMap(), true, day)
        assertEquals(7_750L, Ledger(spent, day).balance(cash))
        val t = spent.txs.last { it.kind == TxKind.OUT }
        assertEquals(750L, t.amountCents); assertEquals("other", t.categoryId)
        assertEquals(0, spent.txs.count { it.kind == TxKind.ADJ && it.accountId == cash && it.date == day && it.amountCents == -750L })
        // "Counted wrong" keeps today's correction, no spending.
        val fixed = Cash.saveCount(d, cash, adj, emptyMap(), false, day)
        assertEquals(7_750L, Ledger(fixed, day).balance(cash))
        assertEquals(spent.txs.count { it.kind == TxKind.OUT } - 1, fixed.txs.count { it.kind == TxKind.OUT })
        // More cash than before = money received.
        val more = Cash.saveCount(d, cash, adj + (5000 to 1), emptyMap(), true, day)
        assertEquals(12_750L, Ledger(more, day).balance(cash))
        assertEquals("income", more.txs.last { it.kind == TxKind.IN }.categoryId)
    }

    @Test fun keepLastCountSwitch() {
        var d = Ops.finishSetup(WalletData.fresh(day), listOf(
            Ops.SetupAccount("Konto", AccountKind.BANK, SavingsMode.PART, 100_000),
            Ops.SetupAccount("Cash", AccountKind.CASH, SavingsMode.NONE, 0)
        ), LimitMode.SPEND, 50_000)
        val cash = d.accounts[1].id
        assertEquals(true, d.accounts[1].cashKeepCount)
        d = Cash.setCounts(d, cash, mapOf(2000 to 1), emptyMap(), day)
        d = Cash.setKeepCount(d, cash, false)
        assertEquals(false, d.accounts[1].cashKeepCount)
        // The counts stay; only where counting starts changes. Survives a save and load.
        assertEquals(mapOf(2000 to 1), d.accounts[1].cashSpend)
        assertEquals(false, WalletJson.read(WalletJson.write(d), day).accounts[1].cashKeepCount)
        // Only cash accounts have it.
        assertEquals(d, Cash.setKeepCount(d, d.accounts[0].id, false))
    }
}
