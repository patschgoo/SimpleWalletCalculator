package app.simplewallet.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class NewPhoneTest {
    private val today = LocalDate.of(2026, 12, 25)

    @Test fun `another phone lists what the old one had`() {
        val old = NewPhone.check(Settings(), "a", setOf(NewPhone.DOCS, NewPhone.LOCK, NewPhone.BACKUPS))
        assertTrue(old.toMove.isEmpty())
        val file = WalletJson.write(WalletData.fresh(today).copy(settings = old))
        val back = WalletJson.read(file, today).settings
        assertEquals(old.phoneHad, back.phoneHad)
        val new = NewPhone.check(back, "b", emptySet())
        assertEquals(setOf(NewPhone.DOCS, NewPhone.LOCK, NewPhone.BACKUPS), new.toMove)
        assertEquals(listOf(NewPhone.DOCS, NewPhone.LOCK), NewPhone.todo(new))
        // A PIN was set: that line goes, the rest stays.
        assertEquals(setOf(NewPhone.DOCS, NewPhone.BACKUPS), NewPhone.check(new, "b", setOf(NewPhone.LOCK)).toMove)
    }

    @Test fun `the same phone and older files list nothing`() {
        val s = NewPhone.check(Settings(phone = "a", phoneHad = setOf(NewPhone.DOCS)), "a", emptySet())
        assertTrue(s.toMove.isEmpty())
        assertTrue(NewPhone.check(Settings(lockWas = true), "b", emptySet()).toMove.isEmpty())
    }

    @Test fun `what is left is kept when moving on once more`() {
        val s = NewPhone.check(Settings(phone = "a", phoneHad = setOf(NewPhone.LOCK), toMove = setOf(NewPhone.DOCS)), "b", emptySet())
        assertEquals(listOf(NewPhone.DOCS, NewPhone.LOCK), NewPhone.todo(s))
    }

    @Test fun `the Excel file has the original amount and your part`() {
        var d = WalletData.fresh(today)
        d = Ops.addTx(d, Tx(0, TxKind.OUT, 4416, "Diner NYC", "k1", today, "eat", fx = Fx("USD", 4800, 1.087))).first
        d = Ops.addTx(d, Tx(0, TxKind.OUT, 2340, "Lidl", "k1", today, "groc")).first
        val n = Export.Names({ it }, { it.name }, false)
        val rows = Export.rows(d, null, null, false, n)
        val csv = String(Export.csv(rows, "EUR", n), Charsets.UTF_8).lines()
        assertTrue(csv[0], csv[0].contains("Amount,Currency,Original amount,Your part,"))
        assertTrue(csv[1], csv[1].contains("-44.16,EUR,-48.00 USD,-44.16,"))
        assertTrue(csv[2], csv[2].contains("-23.40,EUR,,-23.40,"))
        assertEquals(-4800L to "USD", rows[0].original)
    }
}
