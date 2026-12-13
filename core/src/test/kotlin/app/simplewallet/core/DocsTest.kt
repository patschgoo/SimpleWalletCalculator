package app.simplewallet.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class DocsTest {
    private val today = LocalDate.of(2026, 12, 13)

    @Test fun documentsAreOffByDefaultAndTheSwitchIsSaved() {
        assertFalse(Settings().documents)
        val d = WalletData.fresh(today)
        assertFalse(WalletJson.read(WalletJson.write(d), today).settings.documents)
        val on = d.copy(settings = d.settings.copy(documents = true))
        assertTrue(WalletJson.read(WalletJson.write(on), today).settings.documents)
    }

    @Test fun expiryIsMonthAndYear() {
        assertEquals("03/2031", Docs.expiry("3/31"))
        assertEquals("03/2031", Docs.expiry(" 03.2031 "))
        assertEquals("11/2029", Docs.expiry("11-2029"))
        assertEquals("", Docs.expiry("  "))
        assertNull(Docs.expiry("13/2031"))
        assertNull(Docs.expiry("2031"))
        assertNull(Docs.expiry("03/31/2031"))
    }
}
