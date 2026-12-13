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
            recentAccount = true, inColor = InColor.GREY, outColor = OutColor.RED
        )
        val back = WalletJson.read(WalletJson.write(d0.copy(settings = s)), day).settings
        assertEquals(s.comingStyle, back.comingStyle)
        assertEquals(s.recurringTotalStyle, back.recurringTotalStyle)
        assertEquals(s.moneySummaryStyle, back.moneySummaryStyle)
        assertEquals(s.moneyListStyle, back.moneyListStyle)
        assertEquals(true, back.recentAccount)
        assertEquals(InColor.GREY, back.inColor)
        assertEquals(OutColor.RED, back.outColor)
    }

    @Test fun oldFilesGetTheDefaults() {
        val text = WalletJson.write(WalletData.fresh(day)).replace("\"comingStyle\"", "\"x1\"").replace("\"inColor\"", "\"x2\"")
        val back = WalletJson.read(text, day).settings
        assertEquals(ComingStyle.TILES, back.comingStyle)
        assertEquals(InColor.GREEN, back.inColor)
    }

    @Test fun blueMoneyInBecomesGrey() {
        val text = WalletJson.write(WalletData.fresh(day)).replace("\"inColor\":\"GREEN\"", "\"inColor\":\"BLUE\"")
        assertEquals(InColor.GREY, WalletJson.read(text, day).settings.inColor)
    }

    @Test fun goalAmountColoursSurviveAndOldSwitchMigrates() {
        val d0 = WalletData.fresh(day)
        val s = d0.settings.copy(goalAmounts = GoalAmtColor.COLOR, goalAmtColor = 0xFF60A5FAL)
        val back = WalletJson.read(WalletJson.write(d0.copy(settings = s)), day).settings
        assertEquals(GoalAmtColor.COLOR, back.goalAmounts)
        assertEquals(0xFF60A5FAL, back.goalAmtColor)
        assertEquals(GoalAmtColor.PLAIN, WalletJson.read(WalletJson.write(d0.copy(settings = d0.settings.copy(goalAmounts = GoalAmtColor.PLAIN))), day).settings.goalAmounts)
        // Files from before: "goalAmts": true meant each goal's own colour, false meant grey.
        val old = WalletJson.write(d0.copy(settings = d0.settings.copy(goalAmounts = GoalAmtColor.COLOR))).replace(Regex(",?\"goalAmts2\":\"\\w+\""), "").replace(Regex(",?\"goalAmtColor\":-?\\d+"), "")
        val o = WalletJson.read(old, day).settings
        assertEquals(GoalAmtColor.COLOR, o.goalAmounts)
        assertEquals(0L, o.goalAmtColor)
        assertEquals(GoalAmtColor.GREY, WalletJson.read(WalletJson.write(d0).replace(Regex(",?\"goalAmts2\":\"\\w+\""), ""), day).settings.goalAmounts)
    }
}
