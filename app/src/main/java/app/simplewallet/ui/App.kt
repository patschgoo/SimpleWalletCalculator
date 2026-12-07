package app.simplewallet.ui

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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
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
import app.simplewallet.core.Cents
import app.simplewallet.core.Money
import app.simplewallet.core.Settings
import app.simplewallet.core.ThemeMode
import app.simplewallet.core.TxKind
import java.time.YearMonth

enum class Tab { HOME, BUDGET, MONEY, SETTINGS }
enum class Page { RECURRING, CATEGORIES, ACCOUNTS }

/** What the entry sheet is doing. */
sealed class Entry {
    /** [fromPlus]: opened with the + button, so it may start on the type used last. */
    data class New(val kind: TxKind = TxKind.OUT, val accountId: String? = null, val toAccountId: String? = null, val fromPlus: Boolean = false) : Entry()
    data class Edit(val txId: Long) : Entry()
    data class SetBalance(val accountId: String) : Entry()
    data class Aside(val accountId: String, val takeOut: Boolean) : Entry()
    object Limit : Entry()
    data class CategoryLimit(val categoryId: String) : Entry()
    object Goal : Entry()
    data class PayCard(val cardId: String) : Entry()
}

/** Screen state that is not saved. */
@Stable
class Ui {
    var tab by mutableStateOf(Tab.HOME)
    var page by mutableStateOf<Page?>(null)
    var entry by mutableStateOf<Entry?>(null)
    var accountOpen by mutableStateOf<String?>(null)
    var recurringOpen by mutableStateOf<String?>(null)
    var recurringForm by mutableStateOf<RecurringForm?>(null)
    var itemForm by mutableStateOf<ItemForm?>(null)
    var stockForm by mutableStateOf<StockForm?>(null)
    var budgetMonth by mutableStateOf<YearMonth?>(null)
    var showAllRecent by mutableStateOf(false)
    var query by mutableStateOf("")
    var showHidden by mutableStateOf(false)
    var owedPeek by mutableStateOf(false)

    fun go(t: Tab) { tab = t; page = null }
}

/** Formats money with the user's rounding and the hide-amounts switch. */
class Fmt(private val s: Settings) {
    val hidden = s.hideAmounts
    fun small(c: Cents): String = if (hidden) "•••• €" else Money.format(c, s.roundSmall)
    fun big(c: Cents): String = if (hidden) "•••• €" else Money.format(c, s.roundBig)
    /** Not affected by hiding (e.g. limits you set yourself). */
    fun plain(c: Cents): String = Money.format(c, s.roundSmall)
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun WalletApp(vm: WalletViewModel) {
    val d = vm.data
    val systemDark = isSystemInDarkTheme()
    val dark = when (d.settings.theme) { ThemeMode.SYSTEM -> systemDark; ThemeMode.LIGHT -> false; ThemeMode.DARK -> true }
    val pal = palette(dark, d.settings.accent)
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
    val ui = remember { Ui() }

    // Plain text defaults: no extra letter spacing or tall line boxes from Material's body style.
    val base = androidx.compose.ui.text.TextStyle(fontSize = 16.sp, letterSpacing = 0.sp, lineHeight = androidx.compose.ui.unit.TextUnit.Unspecified)
    val typography = androidx.compose.material3.Typography(bodyLarge = base, bodyMedium = base.copy(fontSize = 14.sp), bodySmall = base.copy(fontSize = 12.sp))
    MaterialTheme(colorScheme = scheme, typography = typography) {
        CompositionLocalProvider(LocalPalette provides pal) {
            val fmt = Fmt(d.settings)
            if (!d.settings.setupDone) {
                SetupScreen(vm)
                return@CompositionLocalProvider
            }
            Box(Modifier.fillMaxSize().background(pal.bg)) {
                val imeOpen = androidx.compose.foundation.layout.WindowInsets.isImeVisible
                Column(Modifier.fillMaxSize().then(if (ui.entry == null) Modifier.imePadding() else Modifier)) {
                    Box(Modifier.weight(1f)) {
                        when (ui.page) {
                            Page.RECURRING -> RecurringScreen(vm, ui, fmt)
                            Page.CATEGORIES -> CategoriesScreen(vm, ui, fmt)
                            Page.ACCOUNTS -> AccountsScreen(vm, ui, fmt)
                            null -> when (ui.tab) {
                                Tab.HOME -> HomeScreen(vm, ui, fmt)
                                Tab.BUDGET -> BudgetScreen(vm, ui, fmt)
                                Tab.MONEY -> MoneyScreen(vm, ui, fmt)
                                Tab.SETTINGS -> SettingsScreen(vm, ui, fmt)
                            }
                        }
                    }
                    // While typing, the keyboard takes the nav's place.
                    if (!imeOpen) BottomNav(ui, vm)
                }
                if (ui.page != null) BackHandler { ui.page = null }
                else if (ui.tab != Tab.HOME) BackHandler { ui.tab = Tab.HOME }

                AccountSheet(vm, ui, fmt)
                RecurringDetailSheet(vm, ui, fmt)
                RecurringFormSheet(vm, ui)
                ItemFormSheet(vm, ui)
                StockFormSheet(vm, ui)
                EntrySheet(vm, ui, fmt)
                ToastBar(vm)
            }
        }
    }
}

/** What + adds: something that fits the page you're on (if that's switched on), otherwise a new entry. */
private fun plus(ui: Ui, vm: WalletViewModel) {
    val s = vm.data.settings
    val acct = s.defaultAccountId
    when {
        s.plusFollowsPage && (ui.page == Page.RECURRING || (ui.page == null && ui.tab == Tab.BUDGET && s.recurringInBudget)) ->
            ui.recurringForm = RecurringForm.new(acct, vm.today)
        s.plusFollowsPage && ui.page == null && ui.tab == Tab.MONEY -> ui.itemForm = ItemForm.new(acct)
        else -> ui.entry = Entry.New(fromPlus = true)
    }
}

@Composable
private fun BottomNav(ui: Ui, vm: WalletViewModel) {
    val p = P
    Column(Modifier.fillMaxWidth().background(p.surface)) {
        Box(Modifier.fillMaxWidth().height(1.dp).background(p.line.copy(alpha = if (p.dark) 1f else 0.6f)))
        Row(
            Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.navigationBars).height(72.dp).padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            NavItem("Home", "nav_home", ui.tab == Tab.HOME && ui.page == null) { ui.go(Tab.HOME) }
            NavItem("Budget", "nav_budget", ui.tab == Tab.BUDGET && ui.page == null) { ui.go(Tab.BUDGET) }
            Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                Box(
                    Modifier.size(56.dp).shadow(8.dp, RoundedCornerShape(18.dp), ambientColor = p.acc, spotColor = p.acc)
                        .clip(RoundedCornerShape(18.dp)).background(p.acc).tap { plus(ui, vm) }
                        .semanticsLabel("Log spending"),
                    contentAlignment = Alignment.Center
                ) { LineIcon("plus", p.accInk, 26.dp) }
            }
            NavItem("Money", "nav_money", ui.tab == Tab.MONEY && ui.page == null) { ui.go(Tab.MONEY) }
            NavItem("Settings", "nav_settings", ui.tab == Tab.SETTINGS && ui.page == null) { ui.go(Tab.SETTINGS) }
        }
    }
}

@Composable
private fun androidx.compose.foundation.layout.RowScope.NavItem(label: String, icon: String, on: Boolean, onClick: () -> Unit) {
    val p = P
    Column(
        Modifier.weight(1f).heightIn(min = 56.dp).clip(RoundedCornerShape(14.dp)).tap(onClick),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center
    ) {
        Box(Modifier.width(52.dp).height(30.dp).clip(RoundedCornerShape(99.dp)).background(if (on) p.accSoft else Color.Transparent), contentAlignment = Alignment.Center) {
            LineIcon(icon, if (on) p.acc else p.muted, 22.dp)
        }
        Text(label, color = if (on) p.text else p.muted, fontSize = 12.sp, fontWeight = if (on) FontWeight.Bold else FontWeight.Medium)
    }
}

@Composable
private fun ToastBar(vm: WalletViewModel) {
    val p = P
    val t = vm.toast
    Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.navigationBars).padding(start = 16.dp, end = 16.dp, bottom = 88.dp), contentAlignment = Alignment.BottomCenter) {
        AnimatedVisibility(t != null, enter = fadeIn(), exit = fadeOut()) {
            val shown = t ?: return@AnimatedVisibility
            Row(
                Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(RoundedCornerShape(14.dp)).background(p.text).tap { vm.dismissToast() }
                    .padding(start = 16.dp, end = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(shown.text, color = p.bg, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f).padding(vertical = 12.dp), maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (shown.undo != null) {
                    Box(Modifier.heightIn(min = 44.dp).clip(RoundedCornerShape(10.dp)).tap { vm.undoToast() }.padding(horizontal = 10.dp), contentAlignment = Alignment.Center) {
                        Text("Undo", color = p.bg.copy(alpha = 0.85f), fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}
