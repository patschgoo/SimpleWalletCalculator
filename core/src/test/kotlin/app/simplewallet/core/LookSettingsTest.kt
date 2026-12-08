package app.simplewallet.core

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class LookSettingsTest {
    private val day = LocalDate.of(2026, 12, 8)

    @Test fun lookChoicesSurviveSaveAndLoad() {
        val d0 = WalletData.fresh(day)
        val s = d0.settings.copy(
            comingStyle = ComingStyle.DATES, recurringTotalStyle = RecurringTotalStyle.DAYS30,
            moneySummaryStyle = MoneySummaryStyle.SPLIT, moneyListStyle = MoneyListStyle.TICK,
            recentAccount = true, inColor = InColor.BLUE, outColor = OutColor.RED
        )
        val back = WalletJson.read(WalletJson.write(d0.copy(settings = s)), day).settings
        assertEquals(s.comingStyle, back.comingStyle)
        assertEquals(s.recurringTotalStyle, back.recurringTotalStyle)
        assertEquals(s.moneySummaryStyle, back.moneySummaryStyle)
        assertEquals(s.moneyListStyle, back.moneyListStyle)
        assertEquals(true, back.recentAccount)
        assertEquals(InColor.BLUE, back.inColor)
        assertEquals(OutColor.RED, back.outColor)
    }

    @Test fun oldFilesGetTheDefaults() {
        val text = WalletJson.write(WalletData.fresh(day)).replace("\"comingStyle\"", "\"x1\"").replace("\"inColor\"", "\"x2\"")
        val back = WalletJson.read(text, day).settings
        assertEquals(ComingStyle.TILES, back.comingStyle)
        assertEquals(InColor.GREEN, back.inColor)
    }
}
