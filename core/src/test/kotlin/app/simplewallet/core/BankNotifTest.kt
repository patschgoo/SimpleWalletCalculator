package app.simplewallet.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class BankNotifTest {
    private val day = LocalDate.of(2026, 12, 14)

    @Test fun readsCommonNotes() {
        val a = BankNotif.parse("com.starfinanz.smob.android.sfinanzstatus", "Kontoumsatz", "-23,40 € bei LIDL SAGT DANKE", day)!!
        assertEquals(-2340L, a.cents); assertEquals("LIDL SAGT DANKE", a.name)
        val b = BankNotif.parse("com.google.android.apps.walletnfcrel", "Shell", "€52.10 with Visa ••1234", day)!!
        assertEquals(-5210L, b.cents); assertEquals("Shell", b.name)
        val c = BankNotif.parse("de.number26.android", "Geld erhalten", "Du hast 1.800,00 € von Firma GmbH erhalten", day)!!
        assertEquals(180000L, c.cents)
        assertEquals("Firma GmbH", c.name)
    }

    @Test fun ignoresOtherAppsAndTans() {
        assertNull(BankNotif.parse("com.whatsapp", "Tom", "Pizza 23,40 €", day))
        assertNull(BankNotif.parse("de.ingdiba.bankingapp", "Anmeldung", "Neue Anmeldung bestätigen", day))
        assertNull(BankNotif.parse("de.ingdiba.bankingapp", "Konto", "Karte 1234 am 12.12.2026", day))
    }

    @Test fun storesAndSkipsTyped() {
        val p = BankNotif.parse("de.dkb.portalapp", "Zahlung", "Zahlung an Rewe: 12,30 €", day)!!
        val list = BankNotif.add(BankNotif.add(emptyList(), p), p)
        assertEquals(1, list.size)
        assertEquals(list, BankNotif.read(BankNotif.write(list)))
        val d = Ops.addTx(WalletData.fresh(day), Tx(0, TxKind.OUT, 1230, "Rewe", "k1", day)).first
        assertTrue(BankNotif.alreadyIn(d, p))
        assertEquals(TxKind.OUT, BankNotif.toTx(d, p, "k1").kind)
    }
}
