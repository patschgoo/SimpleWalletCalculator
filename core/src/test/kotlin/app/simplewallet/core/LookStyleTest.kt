package app.simplewallet.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class LookStyleTest {
    private val day = LocalDate.of(2026, 12, 8)

    @Test fun defaultsAreCalm() {
        val s = Settings()
        assertEquals(LookStyle.CALM, s.lookStyle)
        assertEquals(LookStyle.CALM, LookStyles.matching(s))
        assertEquals(LookStyle.CALM, LookStyles.current(s))
        // Applying Calm to fresh settings changes nothing.
        assertEquals(s, applyStyle(s, LookStyle.CALM))
    }

    @Test fun compactSetsItsBundle() {
        val s = applyStyle(Settings(), LookStyle.COMPACT)
        assertEquals(LookStyle.COMPACT, s.lookStyle)
        assertEquals(ComingStyle.COMPACT, s.comingStyle)
        assertEquals(RecurringTotalStyle.SPLIT, s.recurringTotalStyle)
        assertEquals(MoneySummaryStyle.SPLIT, s.moneySummaryStyle)
        assertEquals(MoneyListStyle.TICK, s.moneyListStyle)
        assertEquals(PaidStyle.BRACKETS, s.paidStyle)
        assertFalse(s.colorAcctIcons)
        assertEquals(LookStyle.COMPACT, LookStyles.current(s))
    }

    @Test fun colourfulSetsItsBundle() {
        val s = applyStyle(Settings(), LookStyle.COLOURFUL)
        assertEquals(LookStyle.COLOURFUL, s.lookStyle)
        assertTrue(s.colorAcctIcons)
        assertTrue(s.colorCatIcons)
        assertEquals(GoalAmtColor.COLOR, s.goalAmounts)
        assertEquals(ComingStyle.TILES, s.comingStyle)
        assertEquals(LookStyle.COLOURFUL, LookStyles.matching(s))
    }

    @Test fun backToCalmRestoresTheDefaults() {
        val back = applyStyle(applyStyle(Settings(), LookStyle.COLOURFUL), LookStyle.CALM)
        assertEquals(Settings(), back)
    }

    @Test fun stylesLeaveOtherSettingsAlone() {
        val s0 = Settings(theme = ThemeMode.DARK, accent = "custom", language = Lang.DE, roundBig = Rounding.TEN, recentAccount = true, dateStyle = "mdy", homeShows = HomeShows.TOTAL)
        val s = applyStyle(s0, LookStyle.COMPACT)
        assertEquals(ThemeMode.DARK, s.theme)
        assertEquals("custom", s.accent)
        assertEquals(Lang.DE, s.language)
        assertEquals(Rounding.TEN, s.roundBig)
        assertTrue(s.recentAccount)
        assertEquals("mdy", s.dateStyle)
        assertEquals(HomeShows.TOTAL, s.homeShows)
    }

    @Test fun presetsAreAllDifferent() {
        val bundles = LookStyles.PRESETS.map { LookStyles.bundle(it) }
        assertEquals(bundles.size, bundles.toSet().size)
    }

    @Test fun changingOneLookOptionMakesItCustom() {
        val s = applyStyle(Settings(), LookStyle.COMPACT)
        val changed = LookStyles.afterChange(s.copy(paidStyle = PaidStyle.TWO_LINES))
        assertEquals(LookStyle.CUSTOM, changed.lookStyle)
        // A setting outside the bundle keeps the style.
        val other = LookStyles.afterChange(s.copy(dateStyle = "dmy", roundSmall = Rounding.EURO))
        assertEquals(LookStyle.COMPACT, other.lookStyle)
        // Custom picked again changes no setting.
        val custom = applyStyle(s, LookStyle.CUSTOM)
        assertEquals(LookStyle.CUSTOM, custom.lookStyle)
        assertEquals(s.comingStyle, custom.comingStyle)
    }

    @Test fun styleSurvivesSaveAndLoad() {
        val d0 = WalletData.fresh(day)
        for (style in LookStyles.PRESETS) {
            val d = d0.copy(settings = applyStyle(d0.settings, style))
            assertEquals(style, WalletJson.read(WalletJson.write(d), day).settings.lookStyle)
        }
        val custom = d0.copy(settings = LookStyles.afterChange(applyStyle(d0.settings, LookStyle.COMPACT).copy(outColor = OutColor.GREY)))
        val back = WalletJson.read(WalletJson.write(custom), day).settings
        assertEquals(LookStyle.CUSTOM, back.lookStyle)
        assertEquals(OutColor.GREY, back.outColor)
    }

    @Test fun oldFilesGetTheStyleTheyMatch() {
        val d0 = WalletData.fresh(day)
        val compact = d0.copy(settings = applyStyle(d0.settings, LookStyle.COMPACT))
        val text = WalletJson.write(compact).replace("\"look\"", "\"x9\"")
        assertEquals(LookStyle.COMPACT, WalletJson.read(text, day).settings.lookStyle)
        val mixed = d0.copy(settings = d0.settings.copy(comingStyle = ComingStyle.DATES))
        assertEquals(LookStyle.CUSTOM, WalletJson.read(WalletJson.write(mixed).replace("\"look\"", "\"x9\""), day).settings.lookStyle)
    }

    @Test fun aStoredStyleWhoseSettingsChangedReadsAsCustom() {
        val d0 = WalletData.fresh(day)
        val d = d0.copy(settings = applyStyle(d0.settings, LookStyle.COLOURFUL).copy(colorCatIcons = false))
        assertNotEquals(LookStyle.COLOURFUL, WalletJson.read(WalletJson.write(d), day).settings.lookStyle)
    }

    @Test fun rememberWhereIWasDrivesEveryView() {
        val p0 = Views.withDefault(Views.togglePin(ViewPrefs(), Views.BUDGET), Views.CAL, 0)
        val on = Views.rememberAll(p0, true)
        Views.ALL.forEach { assertTrue(Views.remembers(on, it)) }
        val off = Views.rememberAll(on, false)
        Views.ALL.forEach { assertFalse(Views.remembers(off, it)) }
        // The defaults chosen before stay.
        assertEquals(0, Views.default(off, Views.CAL))
        assertEquals(0, Views.start(off, Views.CAL, 2))
        val back = WalletJson.read(WalletJson.write(WalletData.fresh(day).let { it.copy(settings = it.settings.copy(views = on)) }), day).settings.views
        assertTrue(back.remember)
    }
}
