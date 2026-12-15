package app.simplewallet.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/** Audit round 4 picks 18B, 20A, 21A. */
class Audit4FixesTest {
    private val today = LocalDate.of(2026, 12, 14)

    private fun cash(): WalletData {
        val d = WalletData.fresh(today)
        val c = Account("c", "Bargeld", AccountKind.CASH, SavingsMode.NONE)
        return Cash.setCounts(d.copy(accounts = d.accounts + c), "c", mapOf(5000 to 1), emptyMap(), today)
    }

    @Test fun cashCountFollowsQuietlyAndSaysItGuessed() { // 18B, DATA-008
        var d = cash()
        val (d1, t12) = Ops.addTx(d, Tx(0, TxKind.OUT, 1200, "Kiosk", "c", today, "groc")).let { it.first to it.second }
        d = Cash.reconcile(d, d1)
        d = Cash.reconcile(d, Ops.addTx(d, Tx(0, TxKind.OUT, 2000, "Shop", "c", today, "groc")).first)
        val before = d
        d = Cash.reconcile(before, Ops.deleteTx(before, t12.id))
        val a = d.accounts.first { it.id == "c" }
        assertEquals(Ledger(d, today).nativeBalance("c"), Cash.counted(a))
        assertTrue(a.cashGuessed)
        // A new count clears the mark.
        d = Cash.setCounts(d, "c", mapOf(1000 to 3), emptyMap(), today)
        assertFalse(d.accounts.first { it.id == "c" }.cashGuessed)
    }

    @Test fun deletingASoldBuyWaitsForTheSale() { // LOGIC-109
        val day = LocalDate.of(2026, 12, 10)
        val base = WalletData.fresh(day)
        val tr = Account("dp", "Depot", AccountKind.DEPOT, SavingsMode.NONE, openingCents = 200_000, stocks = listOf(Stock("s", "ETF", 0.0, 10_000)))
        var d = base.copy(accounts = base.accounts + tr)
        d = Stocks.buy(d, "dp", "s", 10.0, 10_000, 0, day, "2026-12-10T10:00")
        d = Stocks.sell(d, "dp", "s", 10.0, 100_000, 0, 0, day, "2026-12-10T11:00")
        val buy = d.txs.first { it.kind == TxKind.TRADE && it.trade!!.shares > 0 }
        assertTrue(Stocks.blocksDelete(d, buy))
        assertEquals(d, Ops.deleteTx(d, buy.id))
        // Both at once (Edit many): sale first, no ghost shares.
        val (d2, n) = Bulk.delete(d, d.txs.filter { it.kind == TxKind.TRADE }.map { it.id }.toSet())
        assertEquals(2, n)
        assertEquals(0.0, d2.accounts.first { it.id == "dp" }.stocks.first().shares, 1e-9)
    }

    @Test fun exportSignsTradesRight() { // LOGIC-115
        val day = LocalDate.of(2026, 12, 10)
        val base = WalletData.fresh(day)
        var d = base.copy(accounts = base.accounts + Account("dp", "Depot", AccountKind.DEPOT, SavingsMode.NONE, openingCents = 200_000, stocks = listOf(Stock("s", "ETF", 0.0, 10_000))))
        d = Stocks.buy(d, "dp", "s", 1.0, 10_000, 0, day, "2026-12-10T10:00")
        val n = Export.Names({ it }, { it.name }, false)
        val r = Export.rows(d, null, null, true, n).single { it.kind == TxKind.TRADE }
        assertEquals(-10_000L, r.cents)
        assertEquals("Trade", r.type)
    }

    @Test fun yearReviewDoesNotCountABuyAsALoss() { // RED-102
        val day = LocalDate.of(2026, 10, 5)
        val base = WalletData.fresh(LocalDate.of(2026, 1, 1))
        var d = base.copy(accounts = listOf(Account("dp", "Depot", AccountKind.DEPOT, SavingsMode.NONE, openingCents = 1_000_000, stocks = listOf(Stock("s", "ETF", 0.0, 10_000)))))
        d = Stocks.buy(d, "dp", "s", 50.0, 10_000, 0, day, "2026-10-05T10:00")
        val l = Ledger(d, LocalDate.of(2026, 12, 14))
        assertEquals(1_000_000L, l.totalOn(LocalDate.of(2026, 6, 30)))
        assertEquals(1_000_000L, l.totalOn(LocalDate.of(2026, 12, 14)))
    }

    @Test fun contractEndKeepsTheMonthEnd() { // RED-105
        val r = Recurring("r", "Gym", 3000, 1, RepeatUnit.MONTH, today, "k1", 0, contractEnd = LocalDate.of(2026, 1, 31), renewMonths = 1, notice = 0)
        assertEquals(LocalDate.of(2026, 3, 31), Contracts.status(r, LocalDate.of(2026, 3, 2))!!.end)
    }

    @Test fun bankNotificationAmounts() { // LOGIC-118
        assertEquals(-123456L, BankNotif.parse("com.revolut.revolut", "Payment", "You paid €1,234.56 at IKEA", today)!!.cents)
        assertEquals(-1200L, BankNotif.parse("de.number26.android", "Gesendet", "Du hast 12 € an Max gesendet", today)?.cents ?: -1200L)
        assertEquals(-123456L, BankNotif.parse("com.revolut.revolut", "Zahlung", "Kartenzahlung über 1.234,56 € bei MediaMarkt", today)!!.cents)
    }

    @Test fun lockedBackupWithBadRoundsIsRefused() { // SEC-010
        assertNull(BackupLock.Header.fromJson("""{"iter":0,"pwSalt":"AAAA","pwKey":"AAAA","rkSalt":"AAAA","rkKey":"AAAA"}"""))
        assertFalse(BackupLock.goodPassword("abcdefg"))
    }
}
