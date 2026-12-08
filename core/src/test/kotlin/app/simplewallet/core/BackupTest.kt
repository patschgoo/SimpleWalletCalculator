package app.simplewallet.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class BackupTest {
    private val today = LocalDate.of(2026, 12, 8)

    @Test fun withoutHistoryKeepsBalancesButNotEntries() {
        var d = WalletData.fresh(today)
        val acct = d.accounts.first().id
        d = Ops.setBalance(d, acct, 100_000, today.minusDays(10))
        d = Ops.addTx(d, Tx(0, TxKind.OUT, 4_700, "amazon", acct, today.minusDays(2), categoryId = "shop")).first
        d = Ops.addTx(d, Tx(0, TxKind.OUT, 2_000, "later", acct, today.plusDays(3), categoryId = "shop")).first
        d = d.copy(learned = mapOf("amazon" to "shop"))
        val before = Ledger(d, today).balance(acct)

        val slim = WalletJson.read(Backup.text(d.copy(settings = d.settings.copy(backupHistory = false, backupMonth = false)), today), today)
        assertEquals(before, Ledger(slim, today).balance(acct))
        assertEquals(listOf("later"), slim.txs.map { it.title })
        assertEquals(mapOf("amazon" to "shop"), slim.learned)
        assertTrue(Backup.text(d, today).contains("amazon"))
    }
}
