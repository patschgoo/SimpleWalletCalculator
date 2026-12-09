package app.simplewallet.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class CardsTest {
    private val today = LocalDate.of(2026, 12, 9)

    @Test fun payAndCardsIsOffByDefault() {
        assertFalse(Settings().payCards)
        assertFalse(WalletJson.read(WalletJson.write(WalletData.fresh(today)), today).settings.payCards)
    }

    @Test fun guessesEanOnlyWithAValidCheckDigit() {
        assertEquals(Cards.EAN_13, Cards.guessFormat("4006381333931"))
        assertEquals(Cards.CODE_128, Cards.guessFormat("4006381333932"))
        assertEquals(Cards.EAN_8, Cards.guessFormat("96385074"))
        assertEquals(Cards.CODE_128, Cards.guessFormat("PB-12345"))
    }

    @Test fun cardsSurviveSaveAndBackupAndDontCount() {
        var d = WalletData.fresh(today)
        val before = Ledger(d, today).total
        d = Cards.add(d, " Payback ", "3083550177240", Cards.QR, 0xFF1D4ED8)
        d = Cards.add(d, "Gym", "4006381333931", "nonsense", 0xFF15171A)
        d = d.copy(settings = d.settings.copy(payCards = true))
        assertEquals(before, Ledger(d, today).total)
        val back = WalletJson.read(WalletJson.write(d), today)
        assertEquals(d.cards, back.cards)
        assertEquals("Payback", back.cards[0].name)
        assertEquals(Cards.EAN_13, back.cards[1].format)
        assertTrue(back.settings.payCards)
        assertTrue(back.nextId > back.cards.maxOf { it.id.drop(1).toLong() })
        val slim = WalletJson.read(Backup.text(d.copy(settings = d.settings.copy(backupHistory = false)), today), today)
        assertEquals(d.cards, slim.cards)
    }

    @Test fun editMoveDelete() {
        var d = WalletData.fresh(today)
        d = Cards.add(d, "A", "1", Cards.CODE_128, 0)
        d = Cards.add(d, "B", "2", Cards.CODE_128, 0)
        val b = d.cards[1].id
        d = Cards.move(d, b, -1)
        assertEquals(listOf("B", "A"), d.cards.map { it.name })
        d = Cards.edit(d, b, "Bee", "123", Cards.EAN_13, 0)
        assertEquals(Cards.CODE_128, d.cards[0].format) // 123 can't be an EAN-13
        d = Cards.delete(d, b)
        assertEquals(listOf("A"), d.cards.map { it.name })
    }
}
