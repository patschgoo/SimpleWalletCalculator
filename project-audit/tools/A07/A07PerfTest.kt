package app.simplewallet.core

import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth
import kotlin.random.Random

/** A07 perf probes: real core code on a big synthetic wallet. Times are JVM on the audit host, not a phone. */
class A07PerfTest {
    private val today = LocalDate.of(2026, 12, 14)

    private fun big(years: Int, perDay: Int, shared: Boolean): WalletData {
        val r = Random(7)
        var d = WalletData.fresh(today).copy(settings = WalletData.fresh(today).settings.copy(setupDone = true, monthlyLimitCents = 150000))
        if (shared) { d = Partner.start(d, "Paul"); d = Partner.setAccount(d, "k1", true) }
        val cats = d.categories.filter { !it.isIncome }.map { it.id }
        val shops = (1..400).map { "Shop $it" }
        val txs = ArrayList<Tx>()
        var id = 1L
        var day = today.minusYears(years.toLong())
        while (!day.isAfter(today)) {
            repeat(perDay) {
                val k = if (r.nextInt(30) == 0) TxKind.IN else TxKind.OUT
                txs += Tx(id++, k, 100L + r.nextInt(20000), shops[r.nextInt(shops.size)], if (r.nextBoolean()) "k1" else "cash", day,
                    if (k == TxKind.OUT) cats[r.nextInt(cats.size)] else null, memo = if (r.nextInt(5) == 0) "note $id" else "",
                    refundOf = if (k == TxKind.IN && r.nextInt(3) == 0) id - 5 else null)
            }
            day = day.plusDays(1)
        }
        return d.copy(txs = txs, nextId = id)
    }

    private inline fun <T> time(label: String, reps: Int = 5, f: () -> T): T {
        var res: T = f() // warm-up
        val t = LongArray(reps)
        for (i in 0 until reps) { val s = System.nanoTime(); res = f(); t[i] = (System.nanoTime() - s) / 1_000 }
        t.sort()
        println(String.format("%-46s median %8.1f ms   (min %.1f, max %.1f)", label, t[reps / 2] / 1000.0, t[0] / 1000.0, t[reps - 1] / 1000.0))
        return res
    }

    @Test fun measure() {
        for ((years, perDay) in listOf(3 to 6, 10 to 10)) {
            val d = big(years, perDay, shared = true)
            println("=== ${years}y x $perDay/day: ${d.txs.size} entries")
            val text = time("WalletJson.write") { WalletJson.write(d) }
            println("    wallet.json size: ${text.length / 1024} KiB")
            time("WalletJson.read (what each widget/receiver does)") { WalletJson.read(text, today) }
            time("Ledger + HomeWidget.info (widget strip)") { HomeWidget.info(Ledger(d, today), today) }
            time("Ledger + monthStats 12 months") { val l = Ledger(d, today); (0L until 12L).forEach { l.monthStats(YearMonth.from(today).minusMonths(it)) } }
            time("Ledger + balance of every account") { val l = Ledger(d, today); d.accounts.forEach { l.balance(it.id) } }
            time("Ledger.refundable() (refund picker)") { Ledger(d, today).refundable() }
            time("Favs.recent (chips on +)") { Favs.recent(d, today) }
            time("WidgetData.quickCats") { WidgetData.quickCats(Ledger(d, today), today) }
            val (d1, pkt) = time("Partner.packet (on every onStop with folder)") { Partner.packet(d, 2_000_000_000_000L, today) }
            println("    packet size: ${pkt.length / 1024} KiB")
            time("Partner.refresh only (no changes)") { Partner.refresh(d1, 2_000_000_000_001L) }
            // The partner takes the whole packet in for the first time (each item = Ops.addTx on a growing list).
            val anna = Partner.join(WalletData.fresh(today), Partner.Pairing(d.share!!.me, Partner.newKey(), "Paul"), "Anna")
            time("Partner.apply first sync (partner side)", reps = 1) { Partner.apply(anna, pkt, 2_000_000_000_002L) }
            time("Backup.text") { Backup.text(d, today) }
        }
    }
}
