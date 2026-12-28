package app.simplewallet.ui

import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.clearAndSetSemantics
import android.app.Activity
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import app.simplewallet.WalletViewModel
import app.simplewallet.core.ViewPrefs
import app.simplewallet.core.Views
import app.simplewallet.core.Cents
import app.simplewallet.core.Money
import app.simplewallet.core.Settings
import app.simplewallet.core.ThemeMode
import app.simplewallet.core.TxKind
import java.time.YearMonth
import kotlinx.coroutines.flow.first

enum class Tab { HOME, BUDGET, MONEY, SETTINGS }
enum class Page {
    RECURRING, CATEGORIES, ACCOUNTS, RATES, CALC, ENTRIES, HELP, LEARNED, COMING,
    /** Settings' own pages: the six rows of the Settings tab, and Look › Customise. */
    SET_BUDGET, SET_ACCOUNTS, SET_CATEGORIES, SET_PRIVACY, SET_LOOK, SET_CUSTOMISE, SET_BACKUP,
    /** Settings › Share with a partner (pick 12). */
    SET_SHARE,
    /** Money › Past trips (25 Dec pick 78 A). */
    TRIPS,
    /** Settings › Backup & about › Recently deleted (pick 109 B). */
    TRASH,
    /** Home › Arrange (25 Dec pick 81 A). */
    ARRANGE,
    /** Settings › Backup & about › Moving to a new phone (25 Dec pick 115 A). */
    MOVE
}

/** What the entry sheet is doing. */
sealed class Entry {
    /** [fromPlus]: opened with the + button, so it may start on the type used last. */
    data class New(val kind: TxKind = TxKind.OUT, val accountId: String? = null, val toAccountId: String? = null, val fromPlus: Boolean = false, /** Reopened from a half-typed draft after Android closed the app. */ val draft: Boolean = false,
        /** From the calculator widget's ✓: the amount, in [currency] (14 Dec pick 5A). */ val amountCents: Long? = null, val currency: String? = null,
        /** From the Quick log widget: the category to start on. */ val categoryId: String? = null,
        /** From the Quick log widget: a favourite without a price, filled in (audit 4 pick 27A). */ val fav: String? = null,
        /** A refund for this purchase, filled in from it (14 Dec pick 5A). */ val refundOf: Long? = null,
        /** What for, already typed in another form. */ val name: String? = null,
        /** Opened to plan something: starts without a day, and always waits under Coming up (25 Dec pick 7A). */ val later: Boolean = false,
        /** "Add another" (25 Dec pick 19A): the day kept from the one before; [turn] makes each one a new request. */ val day: java.time.LocalDate? = null, val noDay: Boolean = false, val turn: Int = 0,
        /** "Add again today" (pick 20A): the entry to copy. */ val like: Long? = null,
        /** A receipt photo already kept in the app (shared into it, pick 23A), or opened to take one ([snap], pick 21A). */ val photo: String? = null, val snap: Boolean = false) : Entry()
    /** A planned payment, move or loan, or expected money, opened from Coming up in the same form as + ([Later]). */
    data class Later(val id: String) : Entry()
    data class Edit(val txId: Long) : Entry()
    data class SetBalance(val accountId: String) : Entry()
    data class Aside(val accountId: String, val takeOut: Boolean) : Entry()
    object Limit : Entry()
    /** "Part of this is saved already" from the budget sheet (28 Dec pick 4A). */
    object KeepSaved : Entry()
    data class CategoryLimit(val categoryId: String) : Entry()
    object Goal : Entry()
    data class PayCard(val cardId: String) : Entry()
}

/**
 * Screen state that is not saved, except the switchable views (tab, Budget view, calendar mode): those start
 * how you left them or from their defaults, as Settings › Screens says (see [Views]).
 */
@Stable
class Ui(private val mem: app.simplewallet.ViewMemory? = null, private val prefs: () -> ViewPrefs = { ViewPrefs() }) {
    private fun start(id: String) = Views.start(prefs(), id, mem?.get(id))

    private var tabState by mutableStateOf(Tab.entries.getOrElse(start(Views.TAB)) { Tab.HOME })
    var tab: Tab
        get() = tabState
        set(v) {
            val from = tabState
            tabState = v
            mem?.set(Views.TAB, v.ordinal)
            if (from == Tab.BUDGET && v != Tab.BUDGET) leftBudget()
        }
    private var pageState by mutableStateOf<Page?>(null)
    /** Pages opened with [openPage] under the one shown: Back (null) goes to the last of them instead of the tab. */
    private var pageParents by mutableStateOf<List<Page>>(emptyList())
    var page: Page?
        get() = pageState
        set(v) {
            if (v == null && pageParents.isNotEmpty()) { pageState = pageParents.last(); pageParents = pageParents.dropLast(1) }
            else { pageState = v; if (v == null) pageParents = emptyList() }
        }
    /** The setting to light up on the page that opens now ([SettingsIndex]). */
    var findSetting by mutableStateOf<String?>(null)
    /** Typed in the search on top of Settings; still there after Back. */
    var settingQuery by mutableStateOf("")
    fun openSetting(label: String) {
        val x = SettingsIndex.of(label) ?: return
        findSetting = x.label
        x.via?.let { openPage(it) }
        openPage(x.page)
    }
    /** Opens [p] on top of the page shown now (Settings › Look › Customise…), so Back comes back to it. */
    fun openPage(p: Page) { pageState?.let { if (it != p) pageParents = pageParents + it }; pageState = p }
    var entry by mutableStateOf<Entry?>(null)
    /** What is typed in the entry sheet, and which [entry] it was filled for: kept here, so the app lock doesn't empty it (25 Dec pick 104 A). */
    internal val form = Form()
    internal var formFor by mutableStateOf<Entry?>(null)
    /** Counting cash with something changed ([CashPockets]): closing asks first (pick 107 A). */
    internal var countKept by mutableStateOf<CountKept?>(null)
    internal val slots get() = listOf(recurringFormSlot, itemFormSlot, stockFormSlot, tradeSlot, cardFormSlot, docFormSlot)
    /** Something is typed in a form that isn't saved yet. */
    internal fun typing(): Boolean = (entry != null && formFor == entry && form.typed(entry!!)) || slots.any { it.typed } || (accountOpen != null && countKept?.account == accountOpen)
    /** Closes every sheet, whatever is in it. */
    internal fun closeSheets() {
        entry = null; recurringForm = null; itemForm = null; stockForm = null; trade = null; cardForm = null; docForm = null
        accountOpen = null; recurringOpen = null; stockPage = null; tradeEdit = null; goalSheet = null; payAdd = 0; sum = null; recAsk = null; cardShow = null; countKept = null
    }
    /** What the entries page shows (an account, a category in a month, or a day). */
    var entriesFilter by mutableStateOf<EntryFilter?>(null)
    /** "How this number is made" is open for this number (25 Dec pick 48 A). */
    var sum by mutableStateOf<SumAsk?>(null)
    /** The fresh start's question or its sheet (28 Dec picks 3B, 5B). */
    var fresh by mutableStateOf<FreshAsk?>(null)
    fun showEntries(f: EntryFilter) { entriesFilter = f; page = Page.ENTRIES; accountOpen = null }
    var accountOpen by mutableStateOf<String?>(null)
    /** A cash account whose Count my cash should open as soon as its sheet shows (Home nudge, pick 9A). */
    var countCash by mutableStateOf<String?>(null)
    /** A goal's sheet opened from outside the Goals list (the goals widget). */
    var goalSheet by mutableStateOf<String?>(null)
    var recurringOpen by mutableStateOf<String?>(null)
    var tourAgain by mutableStateOf(false)
    /** A subscription just typed as spending: "Netflix isn't in your recurring payments" (25 Dec pick 9A), its entry. */
    var recAsk by mutableStateOf<Long?>(null)
    internal val recurringFormSlot = FormSlot<RecurringForm>(prefilled = { it.editId == null && (it.name.isNotBlank() || it.amount.isNotBlank()) })
    var recurringForm by recurringFormSlot
    internal val itemFormSlot = FormSlot<ItemForm>()
    var itemForm by itemFormSlot
    internal val stockFormSlot = FormSlot<StockForm>()
    var stockForm by stockFormSlot
    /** A stock's own page, and its Buy / Sell / Dividend sheet (13 Dec picks 4C, 6A, 7B, 9A). */
    var stockPage by mutableStateOf<StockRef?>(null)
    internal val tradeSlot = FormSlot<TradeForm>(same = { a, b -> a == b || (b.live && a == b.copy(price = a.price, priceAt = a.priceAt, live = a.live)) })
    var trade by tradeSlot
    /** A buy or sale opened from a stock's or coin's History to change it (19 Dec pick 3A). */
    var tradeEdit by mutableStateOf<Long?>(null)
    /** Money › Pay & cards: the card form, and the card shown full screen. */
    internal val cardFormSlot = FormSlot<CardForm>()
    var cardForm by cardFormSlot
    var cardShow by mutableStateOf<String?>(null)
    /** Money › Documents: the list (read once), the add sheet, and the unlocked document (pictures in memory only). */
    var docs by mutableStateOf<List<app.simplewallet.SavedDoc>?>(null)
    internal val docFormSlot = FormSlot<DocForm>()
    var docForm by docFormSlot
    var docOpen by mutableStateOf<DocOpen?>(null)
    /** Pay apps: the add sheet (0 closed, 1 pay apps, 2 any app) and Edit mode (remove, drag to reorder). */
    var payAdd by mutableStateOf(0)
    var payEdit by mutableStateOf(false)
    /** One month for the whole Budget tab: the list, the donut and the calendar all follow it. */
    var budgetMonth by mutableStateOf<YearMonth?>(null)
    // Budget tab: List, Chart or Calendar, and where the calendar stands.
    private var budgetViewState by mutableStateOf(start(Views.BUDGET))
    var budgetView: Int
        get() = budgetViewState
        set(v) { budgetViewState = v; mem?.set(Views.BUDGET, v) }
    private var calModeState by mutableStateOf(start(Views.CAL))
    var calMode: Int
        get() = calModeState
        set(v) { calModeState = v; mem?.set(Views.CAL, v) }
    var calMonth: YearMonth?
        get() = budgetMonth
        set(v) { budgetMonth = v }
    var calDay by mutableStateOf<java.time.LocalDate?>(null)
    /** Week view: the Monday of the week shown (null = this week). */
    var calWeek by mutableStateOf<java.time.LocalDate?>(null)
    var calPicked by mutableStateOf<java.time.LocalDate?>(null)
    var calYear by mutableStateOf<Int?>(null)
    // Year view Tiles or Chart goes with "Calendar shows".
    private var calYearChartState by mutableStateOf(Views.remembers(prefs(), Views.CAL) && mem?.get(YEAR_CHART) == 1)
    var calYearChart: Boolean
        get() = calYearChartState
        set(v) { calYearChartState = v; mem?.set(YEAR_CHART, if (v) 1 else 0) }
    /** Home's "4 things to look at" is open (25 Dec pick 79 A). */
    var asksOpen by mutableStateOf(false)
    /** The day looked at in the calendar: + and "+ Add here" start on it (25 Dec pick 85 A). */
    fun calendarDay(today: java.time.LocalDate): java.time.LocalDate? = if (tab != Tab.BUDGET || page != null || budgetView != 1) null else when (calMode) {
        0 -> calDay
        1 -> calPicked?.takeIf { YearMonth.from(it) == (calMonth ?: YearMonth.from(today)) }
        3 -> calPicked?.takeIf { p -> (calWeek ?: today.with(java.time.temporal.TemporalAdjusters.previousOrSame(app.simplewallet.core.Region.firstDay))).let { !p.isBefore(it) && !p.isAfter(it.plusDays(6)) } }
        else -> null
    }?.takeIf { it != today }
    /** Entries picked with a long press (pick 16A); the bottom bar turns into the selection bar. */
    var selTx by mutableStateOf<Set<Long>>(emptySet())
    fun toggleSel(id: Long) { selTx = if (id in selTx) selTx - id else selTx + id }
    var showHidden by mutableStateOf(false)
    var owedPeek by mutableStateOf(false)

    /** The entry whose Again and Delete are uncovered. */
    var swiped by mutableStateOf<Long?>(null)
    /** Goes up with each tap on the tab you are on: its page scrolls to the top. */
    var toTop by mutableStateOf(0)
    /** The pages open now, the one shown last. */
    val openPages get() = pageParents + listOfNotNull(pageState)
    /** A tap in the bar: another page, or up to the top of this one. */
    fun tapTab(t: Tab) { if (t == tab && page == null) toTop++ else go(t) }

    fun go(t: Tab) { settingQuery = ""; tab = t; pageParents = emptyList(); page = null }

    /**
     * Leaving the Budget tab: it comes back on this month, and with Start fresh the views go back to their
     * defaults (except ones set to always remember).
     */
    private fun leftBudget() {
        budgetMonth = null; calDay = null; calWeek = null; calPicked = null; calYear = null
        val p = prefs()
        if (!Views.remembers(p, Views.BUDGET)) budgetViewState = Views.default(p, Views.BUDGET)
        if (!Views.remembers(p, Views.CAL)) { calModeState = Views.default(p, Views.CAL); calYearChartState = false }
    }

    private companion object { const val YEAR_CHART = "calYearChart" }
}

/** With "Hide amounts" on, every amount in [text] becomes •••• € (or $••••, in the chosen currency). */
fun maskAmounts(text: String, hide: Boolean): String {
    if (!hide) return text
    // Every currency, not just the main one: toasts for accounts kept in ¥ or $ are hidden too.
    val main = Money.currency
    var out = text
    for (c in (listOf(main) + app.simplewallet.core.Currency.ALL).distinctBy { it.code }) {
        val sym = Regex.escape(c.symbol)
        val styles = listOf(main, c).distinctBy { it.group to it.decimal }
        for (st in styles) {
            val g = Regex.escape(if (st.group == ' ') "\u00A0" else st.group.toString())
            val num = "\\d{1,3}($g\\d{3})*(${Regex.escape(st.decimal.toString())}\\d{1,2})?"
            val re = if (c.before) Regex("(≈\u00A0)?[−+-]?${sym}${num}") else Regex("(≈\u00A0)?[−+-]?${num}\u00A0${sym}")
            out = re.replace(out, Money.withSymbol("••••", c))
        }
    }
    return out
}

/** Formats money with the user's rounding and the hide-amounts switch. */
class Fmt(private val s: Settings) {
    val hidden = s.hideAmounts
    /** "Show amounts in": another currency amounts are shown in (display only, at the saved rate). */
    val view: app.simplewallet.core.CurrencyInfo? = s.showIn?.takeIf { it != s.currency && (s.rates[it] ?: 0.0) > 0 }?.let { app.simplewallet.core.Currency.of(it) }
    private val viewRate: Double = view?.let { s.rates[it.code] } ?: 1.0
    val showing: Boolean get() = view != null
    private fun shown(c: Cents, r: app.simplewallet.core.Rounding): String {
        val v = view ?: return Money.format(c, r)
        val t = Money.format(Math.round(c * viewRate), r, c = v)
        return if (t.contains('≈')) t else "≈\u00A0$t"
    }
    fun small(c: Cents): String = if (hidden) Money.withSymbol("••••", view ?: Money.currency) else shown(c, s.roundSmall)
    fun big(c: Cents): String = if (hidden) Money.withSymbol("••••", view ?: Money.currency) else shown(c, s.roundBig)
    /** Limits, goals and amounts in messages: hidden too when amounts are hidden (limits can tell what you have). */
    fun plain(c: Cents): String = small(c)
    /** A short whole number without the symbol, in the shown currency (calendar day cells and tiles). */
    fun short(c: Cents): String {
        if (hidden) return "••"
        val cur = view ?: Money.currency
        return Money.format(if (view != null) Math.round(c * viewRate) else c, app.simplewallet.core.Rounding.EURO, c = cur)
            .replace(cur.symbol, "").replace('\u00A0', ' ').trim()
    }
    /** In [code] (an account kept in another currency), not converted; null code = like [small]. */
    fun inCur(c: Cents, code: String?): String = if (code == null) small(c)
        else if (hidden) Money.withSymbol("••••", app.simplewallet.core.Currency.of(code)) else Money.format(c, s.roundSmall, c = app.simplewallet.core.Currency.of(code))
    /** In the main currency, whatever is shown (e.g. under the net worth). */
    fun main(c: Cents): String = if (hidden) Money.withSymbol("••••") else Money.format(c, s.roundBig)
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun WalletApp(vm: WalletViewModel) {
    val d = vm.data
    // Setup just finished: now is the time to ask about notifications (not on top of the first screen).
    val actx = androidx.compose.ui.platform.LocalContext.current
    // After setup and the tour, so the notification question never pops up over a tour card.
    androidx.compose.runtime.LaunchedEffect(d.settings.setupDone && d.settings.tourSeen) { if (d.settings.setupDone && d.settings.tourSeen) (actx as? app.simplewallet.MainActivity)?.reminders() }
    // Every amount in the app is shown in the chosen currency and number style; weeks and clock follow the settings.
    applyRegion(actx, d.settings)
    if (Tr.lang != d.settings.language) Tr.lang = d.settings.language
    Dates.style = Dates.of(d.settings)
    val systemDark = isSystemInDarkTheme()
    val dark = when (d.settings.theme) { ThemeMode.SYSTEM -> systemDark; ThemeMode.LIGHT -> false; ThemeMode.DARK -> true }
    val pal = palette(dark, d.settings.accent, d.settings.accentHue, d.settings.accentBright, wallpaperAccent()).let { if (dark && d.settings.blackTheme) it.black() else it }.withMoney(d.settings.inColor, d.settings.outColor).withWarn(d.settings.overColor, d.settings.minusColor)
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as Activity).window
            val c = WindowCompat.getInsetsController(window, view)
            c.isAppearanceLightStatusBars = !dark
            c.isAppearanceLightNavigationBars = !dark
        }
    }
    val scheme = if (dark) darkColorScheme(primary = pal.acc, onPrimary = pal.accInk, surface = pal.surface, background = pal.bg, onSurface = pal.text, surfaceContainerHigh = pal.surface)
    else lightColorScheme(primary = pal.acc, onPrimary = pal.accInk, surface = pal.surface, background = pal.bg, onSurface = pal.text, surfaceContainerHigh = pal.surface)
    val appCtx = androidx.compose.ui.platform.LocalContext.current
    // A half-typed new entry comes back if Android closed the app in the background.
    val ui = remember { Ui(vm.views) { vm.data.settings.views }.also { u -> if (EntryDraft.has(appCtx)) u.entry = Entry.New(draft = true) } }

    // Plain text defaults: no extra letter spacing or tall line boxes from Material's body style.
    val base = androidx.compose.ui.text.TextStyle(fontFamily = Inter, fontSize = 16.sp, letterSpacing = 0.sp, lineHeight = androidx.compose.ui.unit.TextUnit.Unspecified)
    // Dialogs and the date picker use the other text styles, so they get Inter too.
    val typography = androidx.compose.material3.Typography().let { t ->
        fun androidx.compose.ui.text.TextStyle.inter() = copy(fontFamily = Inter, letterSpacing = 0.sp)
        t.copy(
            displayLarge = t.displayLarge.inter(), displayMedium = t.displayMedium.inter(), displaySmall = t.displaySmall.inter(),
            headlineLarge = t.headlineLarge.inter(), headlineMedium = t.headlineMedium.inter(), headlineSmall = t.headlineSmall.inter().copy(fontWeight = FontWeight.SemiBold),
            titleLarge = t.titleLarge.inter(), titleMedium = t.titleMedium.inter(), titleSmall = t.titleSmall.inter(),
            labelLarge = t.labelLarge.inter().copy(fontWeight = FontWeight.SemiBold), labelMedium = t.labelMedium.inter(), labelSmall = t.labelSmall.inter(),
            bodyLarge = base, bodyMedium = base.copy(fontSize = 14.sp), bodySmall = base.copy(fontSize = 12.sp)
        )
    }
    MaterialTheme(colorScheme = scheme, typography = typography) {
        CompositionLocalProvider(LocalPalette provides pal, LocalCatIconStyle provides d.settings.catIconStyle) {
            val fmt = Fmt(d.settings)
            // Where each page was scrolled to; kept here, so the app lock doesn't lose it.
            val places = androidx.compose.runtime.saveable.rememberSaveableStateHolder()
            // The wallet couldn't be opened: say so and offer the newest good copy, never setup over it.
            val rec = vm.recovery
            if (rec != null) {
                if (vm.lock.locked) LockScreen(vm)
                else Box(Modifier.fillMaxSize()) {
                    RecoveryScreen(vm, rec)
                    ToastBar(vm, top = false)
                }
                return@CompositionLocalProvider
            }
            if (!d.settings.setupDone) {
                // Messages (like "That file isn't a SimpleWallet backup") show on the first-start screen too.
                Box(Modifier.fillMaxSize()) {
                    SetupScreen(vm)
                    ToastBar(vm, top = false)
                }
                return@CompositionLocalProvider
            }
            // App lock: nothing of your money is drawn until it's unlocked.
            if (vm.lock.locked) {
                LockScreen(vm)
                return@CompositionLocalProvider
            }
            // Once after setup (and from Help › Show the tour again): three short cards.
            if (!d.settings.tourSeen || ui.tourAgain) {
                TourScreen { if (ui.tourAgain) ui.tourAgain = false else vm.remember { it.copy(settings = it.settings.copy(tourSeen = true)) } }
                return@CompositionLocalProvider
            }
            // Widget, app shortcuts, Quick Settings tile, budget notes: open what was asked for (only ever unlocked).
            val quick = app.simplewallet.QuickAdd.pending
            androidx.compose.runtime.LaunchedEffect(quick) { if (quick != null) {
                // A draft that just came back is filled in first, so the question can name it.
                androidx.compose.runtime.snapshotFlow { ui.entry == null || ui.formFor == ui.entry }.first { it }
                app.simplewallet.QuickAdd.pending = null; app.simplewallet.QuickAdd.open(quick, ui, vm) } }
            androidx.compose.runtime.LaunchedEffect(vm.lockGone) {
                if (vm.lockGone) {
                    // After the "Backup restored" message.
                    kotlinx.coroutines.delay(3000)
                    vm.lockGone = false
                    vm.showToast(tr("App lock is off on this phone"), action = tr("Turn on") to { ui.page = Page.SET_PRIVACY })
                }
            }
            Box(Modifier.fillMaxSize().background(pal.bg)) {
                val imeOpen = androidx.compose.foundation.layout.WindowInsets.isImeVisible
                // From about 840 dp (tablets, phones turned sideways) the menu is a rail on the left and pages are capped at 840 dp.
                val wide = isWideLayout()
                val sheetOpen = ui.entry != null || ui.recAsk != null || ui.accountOpen != null || ui.recurringOpen != null || vm.paidChange != null || ui.recurringForm != null || ui.itemForm != null || ui.stockForm != null || ui.stockPage != null || ui.trade != null || ui.cardForm != null || ui.goalSheet != null || ui.tradeEdit != null || ui.payAdd != 0 || ui.docForm != null
                // Behind an open sheet nothing is read out, so a screen reader stays inside the sheet.
                Row(Modifier.fillMaxSize().then(if (sheetOpen) Modifier.clearAndSetSemantics { } else Modifier)) {
                if (wide) SideRail(ui, vm)
                Column(Modifier.weight(1f).fillMaxHeight().then(if (ui.entry == null) Modifier.imePadding() else Modifier)) {
                    // The last change couldn't be saved: a banner on top (it takes the status bar space from the page).
                    if (vm.saveFailed) SaveFailedBanner(vm)
                    Box(Modifier.weight(1f).then(if (vm.saveFailed) Modifier.consumeWindowInsets(WindowInsets.statusBars) else Modifier)) {
                        CappedWidth(wide) {
                        SwipePages(ui.page == null && ui.selTx.isEmpty() && !sheetOpen, ui.tab, { ui.go(it) }) { places.SaveableStateProvider(ui.page?.name ?: ui.tab.name) {
                        when (ui.page) {
                            Page.RECURRING -> RecurringScreen(vm, ui, fmt)
                            Page.CATEGORIES -> CategoriesScreen(vm, ui, fmt)
                            Page.ACCOUNTS -> AccountsScreen(vm, ui, fmt)
                            Page.TRIPS -> PastTripsScreen(vm, ui, fmt)
                            Page.MOVE -> MovePage(vm, ui)
                            Page.ARRANGE -> ArrangeHomeScreen(vm, ui)
                            Page.TRASH -> TrashScreen(vm, ui, fmt)
                            Page.RATES -> RatesScreen(vm, ui)
                            Page.CALC -> CalculatorScreen(vm, ui)
                            Page.ENTRIES -> EntriesScreen(vm, ui, fmt)
                            Page.HELP -> HelpScreen(vm, ui)
                            Page.LEARNED -> LearnedScreen(vm, ui)
                            Page.COMING -> ComingUpScreen(vm, ui, fmt)
                            Page.SET_BUDGET -> SettingsBudgetPage(vm, ui, fmt)
                            Page.SET_ACCOUNTS -> SettingsAccountsPage(vm, ui, fmt)
                            Page.SET_CATEGORIES -> SettingsCategoriesPage(vm, ui, fmt)
                            Page.SET_PRIVACY -> SettingsPrivacyPage(vm, ui, fmt)
                            Page.SET_LOOK -> SettingsLookPage(vm, ui, fmt)
                            Page.SET_CUSTOMISE -> SettingsCustomisePage(vm, ui, fmt)
                            Page.SET_BACKUP -> SettingsBackupPage(vm, ui, fmt)
                            Page.SET_SHARE -> SettingsSharePage(vm, ui, fmt)
                            null -> when (ui.tab) {
                                Tab.HOME -> HomeScreen(vm, ui, fmt)
                                Tab.BUDGET -> BudgetScreen(vm, ui, fmt)
                                Tab.MONEY -> MoneyScreen(vm, ui, fmt)
                                Tab.SETTINGS -> SettingsScreen(vm, ui, fmt)
                            }
                        }
                        } }
                        }
                    }
                    // While typing, the keyboard takes the nav's place. Wide screens have the side rail instead.
                    if (ui.selTx.isNotEmpty()) SelectBar(vm, ui, fmt)
                    else if (!imeOpen && !wide) BottomNav(ui, vm)
                }
                }
                // A new tab or page ends a selection.
                androidx.compose.runtime.LaunchedEffect(ui.tab, ui.page) { ui.selTx = emptySet(); ui.swiped = null }
                // A page that was closed starts on top the next time; the ones under it keep their place.
                val open = ui.openPages
                val before = remember { mutableSetOf<Page>() }
                androidx.compose.runtime.LaunchedEffect(open) { (before - open.toSet()).forEach { places.removeState(it.name) }; before.clear(); before += open }
                Buzz(vm)
                if (ui.selTx.isNotEmpty()) BackHandler { ui.selTx = emptySet() }
                else if (ui.page != null) BackHandler { ui.page = null }
                else if (ui.tab != Tab.HOME) BackHandler { ui.tab = Tab.HOME }

                AccountSheet(vm, ui, fmt)
                RecurringDetailSheet(vm, ui, fmt)
                RecurringFormSheet(vm, ui, fmt)
                ItemFormSheet(vm, ui)
                StockPageSheet(vm, ui, fmt)
                TradeSheet(vm, ui, fmt)
                TradeEditSheet(vm, ui, fmt)
                StockFormSheet(vm, ui)
                EntrySheet(vm, ui, fmt)
                RecAskSheet(vm, ui)
                ui.sum?.let { a -> SumSheet(vm, ui, fmt, a) { ui.sum = null } }
                ui.fresh?.let { a -> FreshSheet(vm, ui, fmt, a) { ui.fresh = null } }
                SharedFileHost(vm, ui, fmt)
                PaidChangeSheet(vm, ui)
                ui.goalSheet?.let { id -> GoalSheet(vm, fmt, id) { ui.goalSheet = null } }
                CardFormSheet(vm, ui)
                PayAppSheet(vm, ui)
                CardShowScreen(vm, ui)
                DocFormSheet(vm, ui)
                DocShowScreen(vm, ui)
                // While a sheet is open, messages show at the top so they don't cover its buttons or the number pad.
                ToastBar(vm, top = sheetOpen)
                // Once after an update, never over something you opened (25 Dec pick 91 A).
                if (!sheetOpen && vm.confirm == null && ui.page == null && app.simplewallet.QuickAdd.pending == null && d.settings.setupDone) NewsSheet(vm, ui)
                // Guessed bills to check right away, and bills a goal moved (13 Dec picks 1A, 6A).
                GuessedBillsHost(vm, ui)
                vm.confirm?.let { q ->
                    androidx.compose.material3.AlertDialog(
                        onDismissRequest = { vm.confirm = null; if (!q.safe) q.onNo?.invoke() },
                        title = { EvenText(q.title) },
                        text = q.body?.let { b -> { EvenText(b, color = pal.muted, fontSize = 14.sp) } },
                        // One dialog style everywhere: grey Cancel; orange only for deleting or removing, else the accent.
                        confirmButton = {
                            val yes = @Composable { TextButtonSmall(q.yes, if (q.danger) pal.warn else pal.acc) { vm.confirm = null; q.action() } }
                            val more = q.more
                            if (more == null) yes()
                            else Column(horizontalAlignment = Alignment.End) {
                                yes()
                                TextButtonSmall(more.first, if (q.danger) pal.warn else pal.acc) { vm.confirm = null; more.second() }
                                TextButtonSmall(q.no ?: tr("Cancel"), pal.muted) { vm.confirm = null; q.onNo?.invoke() }
                            }
                        },
                        dismissButton = if (q.more != null) null else ({ TextButtonSmall(q.no ?: tr("Cancel"), if (q.safe) pal.warn else pal.muted) { vm.confirm = null; q.onNo?.invoke() } }),
                        containerColor = pal.surface
                    )
                }
            }
        }
    }
}

/**
 * + always logs spending, on every tab and page (pages add their own things with their own "+ Add").
 * Holding it opens the other kinds right above the thumb (25 Dec pick 21A).
 */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
internal fun PlusButton(vm: WalletViewModel, ui: Ui, modifier: Modifier = Modifier, menuAtStart: Boolean = false) {
    val p = P
    var menu by remember { mutableStateOf(menuAtStart) }
    Box(modifier) {
        Box(
            Modifier.size(56.dp).shadow(6.dp, androidx.compose.foundation.shape.CircleShape, ambientColor = p.acc, spotColor = p.acc)
                .clip(androidx.compose.foundation.shape.CircleShape).background(p.acc)
                .combinedClickable(onClick = { ui.entry = Entry.New(fromPlus = true, day = ui.calendarDay(vm.today)) }, onLongClick = { menu = true }, onLongClickLabel = tr("Other kinds"))
                .semanticsLabel(tr("Log spending")),
            contentAlignment = Alignment.Center
        ) { LineIcon("plus", p.accInk, 26.dp) }
        if (menu) PlusMenu(vm, ui) { menu = false }
    }
}

@Composable
private fun PlusMenu(vm: WalletViewModel, ui: Ui, onClose: () -> Unit) {
    val p = P
    val gap = with(androidx.compose.ui.platform.LocalDensity.current) { 12.dp.roundToPx() }
    val place = remember(gap) { object : androidx.compose.ui.window.PopupPositionProvider {
        // Above the button and centred on it; beside or under it where there is no room.
        override fun calculatePosition(anchorBounds: androidx.compose.ui.unit.IntRect, windowSize: androidx.compose.ui.unit.IntSize, layoutDirection: androidx.compose.ui.unit.LayoutDirection, popupContentSize: androidx.compose.ui.unit.IntSize): androidx.compose.ui.unit.IntOffset {
            val x = (anchorBounds.center.x - popupContentSize.width / 2).coerceIn(gap, maxOf(gap, windowSize.width - popupContentSize.width - gap))
            val y = anchorBounds.top - popupContentSize.height - gap
            return androidx.compose.ui.unit.IntOffset(x, if (y >= gap) y else minOf(anchorBounds.bottom + gap, windowSize.height - popupContentSize.height - gap).coerceAtLeast(gap))
        }
    } }
    val cash = app.simplewallet.core.HomeWidget.cashAccountId(vm.data)
    val kinds = listOfNotNull(
        Triple("arrowIn", tr("Received"), Entry.New(TxKind.IN)),
        cash?.let { Triple("cash", tr("Spent in cash"), Entry.New(TxKind.OUT, accountId = it)) },
        Triple("move", tr("Move"), Entry.New(TxKind.MOVE)),
        Triple("user", tr("Lent"), Entry.New(TxKind.LEND)),
        Triple("camera", tr("Photo of a receipt"), Entry.New(TxKind.OUT, snap = true))
    )
    androidx.compose.ui.window.Popup(place, onDismissRequest = onClose, properties = androidx.compose.ui.window.PopupProperties(focusable = true)) {
        Column(Modifier.shadow(12.dp, RoundedCornerShape(18.dp)).clip(RoundedCornerShape(18.dp)).background(p.surface)
            .then(if (p.dark) Modifier.border(1.dp, p.edge, RoundedCornerShape(18.dp)) else Modifier).padding(vertical = 6.dp).width(androidx.compose.foundation.layout.IntrinsicSize.Max)) {
            kinds.forEach { (icon, label, open) ->
                Row(Modifier.fillMaxWidth().heightIn(min = 50.dp).tap { onClose(); ui.entry = open }.padding(horizontal = 18.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    LineIcon(icon, p.acc, 20.dp)
                    Text(label, color = p.text, fontSize = 15.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold, maxLines = 1)
                }
            }
        }
    }
}

@Composable
private fun BottomNav(ui: Ui, vm: WalletViewModel) {
    val p = P
    Column(Modifier.fillMaxWidth().background(p.bg)) {
        Box(Modifier.fillMaxWidth().height(1.dp).background(p.line))
        Row(
            Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.navigationBars).heightIn(min = 64.dp).padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            NavItem(tr("Home"), "nav_home", ui.tab == Tab.HOME && ui.page == null) { ui.tapTab(Tab.HOME) }
            NavItem(tr("Budget"), "nav_budget", ui.tab == Tab.BUDGET && ui.page == null) { ui.tapTab(Tab.BUDGET) }
            Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                PlusButton(vm, ui, Modifier.offset(y = (-8).dp))
            }
            NavItem(tr("Money"), "nav_money", ui.tab == Tab.MONEY && ui.page == null) { ui.tapTab(Tab.MONEY) }
            NavItem(trAs("tab.settings", "Settings"), "nav_settings", ui.tab == Tab.SETTINGS && ui.page == null) { ui.tapTab(Tab.SETTINGS) }
        }
    }
}

/** Tablets and phones turned sideways (840 dp and wider): side rail, capped pages, two columns on Home. */
@Composable
internal fun isWideLayout(): Boolean = androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp >= 840

/** On wide screens the page sits centred at most 840 dp wide; on phones [content] is drawn as it is. */
@Composable
private fun CappedWidth(wide: Boolean, content: @Composable () -> Unit) {
    if (!wide) { content(); return }
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Box(Modifier.widthIn(max = 840.dp).fillMaxSize()) { content() }
    }
}

/** The bottom menu as a rail on the left for wide screens: the round + on top, then the same four tabs. */
@Composable
private fun SideRail(ui: Ui, vm: WalletViewModel) {
    val p = P
    Row(Modifier.fillMaxHeight()) {
        androidx.compose.material3.NavigationRail(
            containerColor = p.bg,
            header = {
                PlusButton(vm, ui, Modifier.padding(top = 8.dp, bottom = 8.dp))
            }
        ) {
            RailItem(tr("Home"), "nav_home", ui.tab == Tab.HOME && ui.page == null) { ui.tapTab(Tab.HOME) }
            RailItem(tr("Budget"), "nav_budget", ui.tab == Tab.BUDGET && ui.page == null) { ui.tapTab(Tab.BUDGET) }
            RailItem(tr("Money"), "nav_money", ui.tab == Tab.MONEY && ui.page == null) { ui.tapTab(Tab.MONEY) }
            RailItem(trAs("tab.settings", "Settings"), "nav_settings", ui.tab == Tab.SETTINGS && ui.page == null) { ui.tapTab(Tab.SETTINGS) }
        }
        Box(Modifier.width(1.dp).fillMaxHeight().background(p.line))
    }
}

@Composable
private fun androidx.compose.foundation.layout.ColumnScope.RailItem(label: String, icon: String, on: Boolean, onClick: () -> Unit) {
    val p = P
    androidx.compose.material3.NavigationRailItem(
        selected = on,
        onClick = onClick,
        icon = { LineIcon(icon, if (on) p.acc else p.muted, 22.dp) },
        label = { Text(label, color = if (on) p.acc else p.muted, fontSize = 12.sp, fontWeight = if (on) FontWeight.SemiBold else FontWeight.Medium, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis) },
        alwaysShowLabel = true,
        colors = androidx.compose.material3.NavigationRailItemDefaults.colors(indicatorColor = p.accSoft)
    )
}

@Composable
private fun androidx.compose.foundation.layout.RowScope.NavItem(label: String, icon: String, on: Boolean, onClick: () -> Unit) {
    val p = P
    Column(
        Modifier.weight(1f).heightIn(min = 56.dp).clip(RoundedCornerShape(14.dp)).tap(onClick)
            .semantics(mergeDescendants = true) { selected = on; role = androidx.compose.ui.semantics.Role.Tab },
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterVertically)
    ) {
        LineIcon(icon, if (on) p.acc else p.muted, 22.dp)
        // Grows with large text only as far as the word still fits its fifth of the bar.
        Text(label, color = if (on) p.acc else p.muted, fontSize = (12f * minOf(1f, 1.2f / androidx.compose.ui.platform.LocalDensity.current.fontScale)).sp, fontWeight = if (on) FontWeight.SemiBold else FontWeight.Medium, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun ToastBar(vm: WalletViewModel, top: Boolean) {
    val p = P
    val t = vm.toast
    val place = if (top) Modifier.windowInsetsPadding(WindowInsets.statusBars).padding(start = 16.dp, end = 16.dp, top = 8.dp)
    else Modifier.windowInsetsPadding(WindowInsets.navigationBars).imePadding().padding(start = 16.dp, end = 16.dp, bottom = 88.dp)
    Box(Modifier.fillMaxSize().then(place), contentAlignment = if (top) Alignment.TopCenter else Alignment.BottomCenter) {
        // Read out as soon as it shows ("Netflix deleted, Undo").
        AnimatedVisibility(t != null, Modifier.semantics { liveRegion = androidx.compose.ui.semantics.LiveRegionMode.Polite }, enter = fadeIn(), exit = fadeOut()) {
            val shown = t ?: return@AnimatedVisibility
            Row(
                Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(RoundedCornerShape(14.dp)).background(p.text).tap { vm.dismissToast() }
                    .padding(start = 16.dp, end = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(maskAmounts(shown.text, vm.data.settings.hideAmounts), color = p.bg, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f).padding(vertical = 12.dp), maxLines = 4, overflow = TextOverflow.Ellipsis)
                shown.action?.let { (label, go) ->
                    Box(Modifier.heightIn(min = 48.dp).clip(RoundedCornerShape(10.dp)).tap { vm.dismissToast(); go() }.padding(horizontal = 10.dp), contentAlignment = Alignment.Center) {
                        EvenText(label, color = p.bg.copy(alpha = 0.85f), fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    }
                }
                if (shown.undo != null) {
                    Box(Modifier.heightIn(min = 48.dp).clip(RoundedCornerShape(10.dp)).tap { vm.undoToast() }.padding(horizontal = 10.dp), contentAlignment = Alignment.Center) {
                        EvenText(tr("Undo"), color = p.bg.copy(alpha = 0.85f), fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}
