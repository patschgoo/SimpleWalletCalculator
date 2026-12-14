package app.simplewallet.core

import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.time.LocalDate
import java.util.concurrent.atomic.AtomicReference

/** A06 (round 3) checks that back individual findings. */
@OptIn(ExperimentalCoroutinesApi::class)
class A06ChecksTest {
    /** Reminders.kt:93 tag "overdue:<id>", :136 open = tag.hashCode(), :147 pay = tag.hashCode() + 1, same component, no action/data. */
    @Test fun overdueTagsOfConsecutivePlannedIdsCollide() {
        val open13 = "overdue:p13".hashCode()
        val pay12 = "overdue:p12".hashCode() + 1
        println("A06CHK | open(p13)=$open13 pay(p12)=$pay12 equal=${open13 == pay12}")
        assertEquals(open13, pay12)
        // Ids come from one counter (Ops.addPlanned: "p$id"), so two planned payments added one after the other are p<n>, p<n+1>.
        var d = WalletData.fresh(LocalDate.of(2026, 12, 1))
        d = Ops.addPlanned(d, "Geschenk Papa", 5_000, d.accounts[0].id, LocalDate.of(2026, 12, 3))
        d = Ops.addPlanned(d, "Reparatur", 12_000, d.accounts[0].id, LocalDate.of(2026, 12, 5))
        val ids = d.planned.map { it.id }
        println("A06CHK | planned ids: $ids")
        assertEquals(("overdue:" + ids[1]).hashCode(), ("overdue:" + ids[0]).hashCode() + 1)
        val late = Reminders.overdue(Ledger(d, LocalDate.of(2026, 12, 10)), LocalDate.of(2026, 12, 10))
        println("A06CHK | overdue order: ${late.map { it.id }}")
    }

    /** The fix for the queued-save loss: CoroutineStart.ATOMIC (or a process-wide scope) gets the write done. */
    @Test fun atomicStartKeepsTheQueuedSave() {
        val dir = kotlin.io.path.createTempDirectory("a06fix").toFile()
        val file = File(dir, "wallet.json")
        val scope = CoroutineScope(SupervisorJob())
        val lock = Mutex(); val io = Dispatchers.IO.limitedParallelism(1); val pending = AtomicReference<String?>(null)
        fun save(v: String) {
            if (pending.getAndSet(v) != null) return
            scope.launch(io, start = CoroutineStart.ATOMIC) {
                withContext(NonCancellable) { lock.withLock { pending.getAndSet(null)?.let { Thread.sleep(80); file.writeText(it) } } }
            }
        }
        save("v1"); Thread.sleep(20); save("v2"); scope.cancel(); Thread.sleep(400)
        println("A06CHK | with ATOMIC start, on disk: ${file.readText()}")
        assertEquals("v2", file.readText())
    }

    /** A file from a newer app version (unknown entry kind) is reported as partly read -> recovery screen, not silent loss. */
    @Test fun newerKindIsCountedAsSkipped() {
        val d = Ops.addTx(WalletData.fresh(LocalDate.of(2026, 12, 1)).copy(settings = Settings(setupDone = true)), Tx(0, TxKind.OUT, 100, "x", "k1", LocalDate.of(2026, 12, 1))).first
        val json = WalletJson.write(d).replace("\"kind\":\"OUT\"", "\"kind\":\"FUTURE\"")
        val r = WalletJson.readReport(json, LocalDate.of(2026, 12, 1))
        println("A06CHK | unknown kind -> skipped=${r.skipped}")
        assertTrue(r.skipped > 0)
        // A truncated file throws (load() then falls back to .bak / recovery).
        assertThrows(Exception::class.java) { WalletJson.readReport(json.take(json.length / 2), LocalDate.of(2026, 12, 1)) }
    }

    /** Round trip is stable (migrations on load change nothing once done): write(read(write(d))) == write(d). */
    @Test fun loadMigrationsAreIdempotent() {
        val d = A06PerfBench().wallet(2)
        val once = WalletJson.write(WalletJson.read(WalletJson.write(d), LocalDate.of(2026, 12, 10)))
        val twice = WalletJson.write(WalletJson.read(once, LocalDate.of(2026, 12, 10)))
        assertEquals(once, twice)
    }

    @Test fun smallWalletTimings() {
        val b = A06PerfBench()
        val d = b.wallet(1).let { w -> w.copy(txs = w.txs.filter { it.date.isAfter(LocalDate.of(2026, 1, 1)) }) }
        val json = WalletJson.write(d)
        fun t(label: String, f: () -> Any?) { repeat(5) { f() }; val s = System.nanoTime(); repeat(20) { f() }; println("A06CHK | [${d.txs.size} txs, ${json.length} chars] $label: %.2f ms".format((System.nanoTime() - s) / 20e6)) }
        t("WalletJson.write") { WalletJson.write(d) }
        t("WalletJson.readReport") { WalletJson.readReport(json, LocalDate.of(2026, 12, 10)) }
    }
}
