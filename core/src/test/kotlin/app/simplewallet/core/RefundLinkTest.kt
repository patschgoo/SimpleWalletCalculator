package app.simplewallet.core

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/** 14 Dec picks: refunds linked to a purchase, and recurring counted in the limit by default. */
class RefundLinkTest {
    private val day = LocalDate.of(2026, 12, 14)

    @Test fun refundLinksToPurchase() {
        var d = WalletData.fresh(day)
        val (d1, buy) = Ops.addTx(d, Tx(0, TxKind.OUT, 5_990, "Zalando", "k1", day.minusDays(2), categoryId = "shop"))
        d = Ops.addTx(d1, Tx(0, TxKind.IN, 2_000, "Zalando", "k1", day, categoryId = "shop", refundOf = buy.id)).first
        val l = Ledger(d, day)
        assertEquals(2_000L, l.refundedFor(buy.id))
        assertTrue(l.refundable().any { it.id == buy.id })
        // Fully back: no longer offered.
        d = Ops.addTx(d, Tx(0, TxKind.IN, 3_990, "Zalando", "k1", day, categoryId = "shop", refundOf = buy.id)).first
        assertFalse(Ledger(d, day).refundable().any { it.id == buy.id })
        // Survives saving and loading.
        val back = WalletJson.read(WalletJson.write(d), day)
        assertEquals(5_990L, Ledger(back, day).refundedFor(buy.id))
        // Deleting the purchase keeps the refunds, unlinked.
        val gone = Ops.deleteTx(d, buy.id)
        assertTrue(gone.txs.filter { it.kind == TxKind.IN }.all { it.refundOf == null })
        assertEquals(2, gone.txs.count { it.kind == TxKind.IN })
    }

    @Test fun recurringCountsByDefault() {
        assertTrue(Settings().limitCountsRecurring)
        val d = WalletData.fresh(day)
        val o = JSONObject(WalletJson.write(d))
        // An older file that had the switch off: turned on once, and Budget asks about the limit.
        val s = o.getJSONObject("settings"); s.remove("limitRec2"); s.remove("limitRecAsk"); s.put("limitRec", false)
        val old = WalletJson.read(o.toString(), day).settings
        assertTrue(old.limitCountsRecurring)
        assertTrue(old.limitRecAsk)
        // Saved again, the user's choice stays.
        val again = WalletJson.read(WalletJson.write(WalletData.fresh(day).copy(settings = old.copy(limitCountsRecurring = false, limitRecAsk = false))), day).settings
        assertFalse(again.limitCountsRecurring)
        assertFalse(again.limitRecAsk)
        assertNull(WalletJson.read(WalletJson.write(d), day).txs.firstOrNull()?.refundOf)
    }
}
