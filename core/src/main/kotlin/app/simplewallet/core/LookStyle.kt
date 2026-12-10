package app.simplewallet.core

/**
 * Settings › Look › Style: three ready-made looks, each a bundle of the single look settings, or your own mix.
 * [CALM] is the app's default look. Changing one of the bundled settings by hand afterwards makes it [CUSTOM].
 */
enum class LookStyle { CALM, COMPACT, COLOURFUL, CUSTOM }

/** The look settings a style sets together. Information choices (dates, rounding, what Home shows) stay apart. */
data class LookBundle(
    val comingStyle: ComingStyle,
    val recurringTotalStyle: RecurringTotalStyle,
    val moneySummaryStyle: MoneySummaryStyle,
    val moneyListStyle: MoneyListStyle,
    val paidStyle: PaidStyle,
    val inColor: InColor,
    val outColor: OutColor,
    val overColor: WarnColor,
    val minusColor: WarnColor,
    val colorAcctIcons: Boolean,
    val colorCatIcons: Boolean,
    val goalAmountsColored: Boolean,
)

object LookStyles {
    /** The ready-made styles, in the order Settings shows them. */
    val PRESETS = listOf(LookStyle.CALM, LookStyle.COMPACT, LookStyle.COLOURFUL)

    /** What each ready-made style sets; null for [LookStyle.CUSTOM]. */
    fun bundle(style: LookStyle): LookBundle? = when (style) {
        // Today's defaults: tiles, buttons, plain grey icons.
        LookStyle.CALM -> bundleOf(Settings())
        // More on screen: one-line lists, bars instead of tiles, tick off, Paid on one line.
        LookStyle.COMPACT -> LookBundle(
            ComingStyle.COMPACT, RecurringTotalStyle.SPLIT, MoneySummaryStyle.SPLIT, MoneyListStyle.TICK, PaidStyle.BRACKETS,
            InColor.GREEN, OutColor.RED, WarnColor.RED, WarnColor.RED,
            colorAcctIcons = false, colorCatIcons = false, goalAmountsColored = false,
        )
        // Coloured icons, coloured bars and goal colours; tiles and buttons like Calm.
        LookStyle.COLOURFUL -> LookBundle(
            ComingStyle.TILES, RecurringTotalStyle.SPLIT, MoneySummaryStyle.SPLIT, MoneyListStyle.BUTTONS, PaidStyle.TWO_LINES,
            InColor.GREEN, OutColor.RED, WarnColor.RED, WarnColor.RED,
            colorAcctIcons = true, colorCatIcons = true, goalAmountsColored = true,
        )
        LookStyle.CUSTOM -> null
    }

    fun bundleOf(s: Settings): LookBundle = LookBundle(
        s.comingStyle, s.recurringTotalStyle, s.moneySummaryStyle, s.moneyListStyle, s.paidStyle,
        s.inColor, s.outColor, s.overColor, s.minusColor, s.colorAcctIcons, s.colorCatIcons, s.goalAmountsColored,
    )

    /** The first ready-made style whose bundle is what [s] has now, else [LookStyle.CUSTOM]. */
    fun matching(s: Settings): LookStyle = PRESETS.firstOrNull { bundle(it) == bundleOf(s) } ?: LookStyle.CUSTOM

    /** The style to show as picked: the stored one while its settings are still all in place, else Custom. */
    fun current(s: Settings): LookStyle = if (s.lookStyle != LookStyle.CUSTOM && bundle(s.lookStyle) == bundleOf(s)) s.lookStyle else LookStyle.CUSTOM

    /** After one look setting was changed by hand: the picked style stays only if its settings are still all in place. */
    fun afterChange(s: Settings): Settings = s.copy(lookStyle = current(s))
}

/** Settings › Look › Style: sets every look setting of [style] at once and remembers it as picked. Custom changes nothing. */
fun applyStyle(settings: Settings, style: LookStyle): Settings {
    val b = LookStyles.bundle(style) ?: return settings.copy(lookStyle = LookStyle.CUSTOM)
    return settings.copy(
        comingStyle = b.comingStyle, recurringTotalStyle = b.recurringTotalStyle, moneySummaryStyle = b.moneySummaryStyle,
        moneyListStyle = b.moneyListStyle, paidStyle = b.paidStyle, inColor = b.inColor, outColor = b.outColor,
        overColor = b.overColor, minusColor = b.minusColor, colorAcctIcons = b.colorAcctIcons, colorCatIcons = b.colorCatIcons,
        goalAmountsColored = b.goalAmountsColored, lookStyle = style,
    )
}
