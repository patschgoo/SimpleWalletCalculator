package app.simplewallet.core

import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File
import java.util.concurrent.atomic.AtomicReference

/**
 * A06 (round 3): a line-by-line JVM replica of WalletViewModel.save()/writeAtomically (app/.../WalletViewModel.kt:472-496).
 * Dispatchers.Main.immediate (saveFailed) is left out; viewModelScope is a SupervisorJob scope cancelled like onCleared().
 */
@OptIn(ExperimentalCoroutinesApi::class)
class A10SaveRaceTest {
    class Saver(val dir: File, val writeDelayMs: Long) {
        val file = File(dir, "wallet.json"); val backup = File(dir, "wallet.json.bak")
        val scope = CoroutineScope(SupervisorJob())   // stands in for viewModelScope
        private val saveLock = Mutex()
        private val io = Dispatchers.IO.limitedParallelism(1)
        private val pending = AtomicReference<String?>(null)
        fun save(d: String) {
            if (pending.getAndSet(d) != null) return
            scope.launch(io) {
                withContext(NonCancellable) {
                    saveLock.withLock {
                        val latest = pending.getAndSet(null)
                        if (latest != null) { Thread.sleep(writeDelayMs); writeAtomically(latest) }
                    }
                }
            }
        }
        private fun writeAtomically(text: String) {
            val tmp = File(file.parentFile, "wallet.json.tmp")
            java.io.FileOutputStream(tmp).use { out -> out.write(text.toByteArray()); out.fd.sync() }
            if (file.exists() && file.length() > 0) file.copyTo(backup, overwrite = true)
            if (!tmp.renameTo(file)) { file.writeText(text); tmp.delete() }
        }
    }

    private fun dir() = kotlin.io.path.createTempDirectory("a10save").toFile()

    @Test fun quickChangesAreCoalescedAndNewestWins() {
        val s = Saver(dir(), 30)
        (1..20).forEach { s.save("v$it") }
        Thread.sleep(400)
        assertEquals("v20", s.file.readText())
    }

    /** A change made while an earlier write is still running, then the screen is closed for good (onCleared). */
    @Test fun changeQueuedBehindARunningWriteIsLostWhenTheScopeIsCancelled() {
        val s = Saver(dir(), 80)
        s.save("v1")                 // starts writing (80 ms)
        Thread.sleep(20)
        s.save("v2")                 // e.g. the next tap; queued behind v1 on the single IO lane
        s.scope.cancel()             // Activity finished -> viewModelScope cancelled
        Thread.sleep(400)
        println("A10SAVE-"+kotlinx.coroutines.CoroutineScope::class.java.`package`.implementationVersion+" | on disk after cancel: " + s.file.readText() + " (v2 expected if nothing were lost)")
        assertEquals("v1", s.file.readText())   // documents the loss
    }

    /** Same, with nothing running: launch dispatched but the scope is cancelled before the IO lane picks it up. */
    @Test fun changeLaunchedJustBeforeCancelIsUsuallyStillWritten() {
        var lost = 0
        repeat(200) {
            val s = Saver(dir(), 0)
            s.save("v1"); s.scope.cancel()
            Thread.sleep(5)
            if (!s.file.exists()) lost++
        }
        println("A10SAVE-"+kotlinx.coroutines.CoroutineScope::class.java.`package`.implementationVersion+" | save() immediately followed by scope.cancel(): $lost of 200 never written")
    }
}

/** A10: which kotlinx-coroutines the test runs on (D5). */
class A10CoroutinesVersionTest {
    @Test fun version() {
        val v = kotlinx.coroutines.Job::class.java.protectionDomain.codeSource.location.path
        println("A10|D5 coroutines jar: $v")
    }
}
