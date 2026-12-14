package app.simplewallet.core
import org.junit.Test
import java.io.File
import java.time.LocalDate
import java.time.YearMonth
class A12MonthStartBackupTest {
    @Test fun thisMonthBackupWithPaydayStart() {
        val sb = StringBuilder()
        for (ms in listOf(1, 25)) for (today in listOf(LocalDate.of(2026, 12, 14), LocalDate.of(2026, 12, 27))) {
            var d = WalletData(accounts = listOf(Account("k1", "Giro", openingCents = 300_000)), categories = Defaults.categories, settings = Settings(monthStart = ms, monthlyLimitCents = 100_000))
            var day = LocalDate.of(2026, 10, 1)
            while (!day.isAfter(today)) { d = Ops.addTx(d, Tx(0, TxKind.OUT, 1_000, "Rewe", "k1", day, categoryId = "groc")).first; day = day.plusDays(1) }
            val r = WalletJson.read(Backup.text(d, today, 1), today)
            val m = YearMonth.from(today)
            val l0 = Ledger(d, today); val l1 = Ledger(r, today)
            sb.appendLine("monthStart=$ms today=$today: budget month spent before=${l0.monthStats(m).spentCents} after 'This month' restore=${l1.monthStats(m).spentCents}; balance ${l0.balance("k1")} -> ${l1.balance("k1")}")
        }
        println(sb); File("/home/claude/repo/project-audit/evidence/A12/c3_this_month_vs_month_start.txt").writeText(sb.toString())
    }
}
