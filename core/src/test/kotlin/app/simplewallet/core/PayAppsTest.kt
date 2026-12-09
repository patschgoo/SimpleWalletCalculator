package app.simplewallet.core

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class PayAppsTest {
    private val gw = "com.google.android.apps.walletnfcrel"
    private val pp = "com.paypal.android.p2pmobile"
    private val cv = "com.imaginecurve.curve.prd"

    @Test fun startsEmptyAndAddsAtTheEnd() {
        assertEquals(emptyList<String>(), Settings().payApps)
        val l = PayApps.add(PayApps.add(emptyList(), gw), pp)
        assertEquals(listOf(gw, pp), l)
        assertEquals(listOf(gw, pp), PayApps.add(l, gw))
        assertEquals(listOf(pp), PayApps.remove(l, gw))
    }

    @Test fun moveKeepsEveryApp() {
        assertEquals(listOf(pp, cv, gw), PayApps.move(listOf(gw, pp, cv), 0, 2))
        assertEquals(listOf(cv, gw, pp), PayApps.move(listOf(gw, pp, cv), 2, 0))
        assertEquals(listOf(gw, pp), PayApps.move(listOf(gw, pp), 0, 5))
    }

    @Test fun knownWalletsFirst() {
        val found = listOf(cv to "Curve", "x.bank" to "Bank", gw to "Google Wallet", pp to "PayPal")
        assertEquals(listOf(gw, pp, "x.bank", cv), PayApps.sortFound(found, listOf(gw, pp)).map { it.first })
    }

    @Test fun savedAndRead() {
        val today = LocalDate.of(2026, 12, 9)
        var d = WalletData.fresh(today)
        d = d.copy(settings = d.settings.copy(payApps = listOf(pp, gw)))
        assertEquals(listOf(pp, gw), WalletJson.read(WalletJson.write(d), today).settings.payApps)
        assertEquals(emptyList<String>(), WalletJson.read(WalletJson.write(WalletData.fresh(today)), today).settings.payApps)
    }
}
