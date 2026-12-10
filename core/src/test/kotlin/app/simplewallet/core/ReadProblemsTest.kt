package app.simplewallet.core

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/** Damage that used to be read silently as empty or 0 now counts as a read problem (so the wallet isn't overwritten). */
class ReadProblemsTest {
    private val day = LocalDate.of(2026, 12, 10)
    private fun good(): String {
        val f = WalletData.fresh(day)
        val d = Ops.addTx(f.copy(settings = f.settings.copy(setupDone = true), accounts = f.accounts.map { it.copy(openingCents = 10_000) }),
            Tx(0, TxKind.OUT, 500, "Kaffee", "k1", day)).first
        return WalletJson.write(d)
    }

    @Test fun goodFileHasNoProblems() {
        assertEquals(0, WalletJson.readReport(good(), day).skipped)
    }

    @Test fun missingSectionsCount() {
        for (key in listOf("txs", "accounts", "settings")) {
            val o = JSONObject(good()); o.remove(key)
            assertTrue("missing $key", WalletJson.readReport(o.toString(), day).skipped > 0)
        }
        // Wrong type counts too.
        val o = JSONObject(good()); o.put("txs", "oops")
        assertTrue(WalletJson.readReport(o.toString(), day).skipped > 0)
    }

    @Test fun unreadableOpeningCounts() {
        val o = JSONObject(good()); o.getJSONArray("accounts").getJSONObject(0).put("opening", "abc")
        val r = WalletJson.readReport(o.toString(), day)
        assertTrue(r.skipped > 0)
        val o2 = JSONObject(good()); o2.getJSONArray("accounts").getJSONObject(0).remove("opening")
        assertTrue(WalletJson.readReport(o2.toString(), day).skipped > 0)
    }
}
