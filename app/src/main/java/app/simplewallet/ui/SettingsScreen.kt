package app.simplewallet.ui

import kotlinx.coroutines.launch
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.height
import androidx.compose.ui.graphics.Color
import app.simplewallet.core.OutColor
import app.simplewallet.core.PlusStart as PS
import app.simplewallet.core.InColor
import app.simplewallet.core.GoalAmtColor
import app.simplewallet.core.GOAL_GOLD
import app.simplewallet.core.MoneyListStyle
import app.simplewallet.core.PaidStyle
import app.simplewallet.core.CatIconStyle
import app.simplewallet.core.Lang
import app.simplewallet.core.Currency
import androidx.compose.foundation.layout.FlowRow
import app.simplewallet.core.MoneySummaryStyle
import app.simplewallet.core.RecurringTotalStyle
import app.simplewallet.core.ComingStyle
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import app.simplewallet.WalletViewModel
import app.simplewallet.core.FxStyle
import app.simplewallet.core.WarnColor
import app.simplewallet.core.Ops
import app.simplewallet.core.LimitMode
import app.simplewallet.core.Money
import app.simplewallet.core.Rounding
import app.simplewallet.core.Settings
import app.simplewallet.core.ThemeMode
import app.simplewallet.core.LookStyle
import app.simplewallet.core.LookStyles
import app.simplewallet.core.Views
import app.simplewallet.core.applyStyle

internal fun WalletViewModel.setSettings(change: (Settings) -> Settings) = update { it.copy(settings = change(it.settings)) }

/** For the single look settings: a picked style (Settings › Look › Style) becomes Custom once one of its settings changes. */
private fun WalletViewModel.setLook(change: (Settings) -> Settings) = update { it.copy(settings = LookStyles.afterChange(change(it.settings))) }

/**
 * The Settings tab: one card with six rows, each opening its own page with a one-line summary of what's set,
 * and Hide amounts under it because it's used often.
 */
@Composable
fun SettingsScreen(vm: WalletViewModel, ui: Ui, fmt: Fmt) {
    val p = P
    val d = vm.data
    val s = d.settings
    val ctx = LocalContext.current
    Column(
        Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars).verticalScroll(rememberScrollState())
            .padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            EvenText(tr("Settings"), color = p.text, fontSize = 24.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 4.dp).weight(1f))
            // (?) opens Help.
            Box(Modifier.size(48.dp).tap { ui.page = Page.HELP }.clearAndSetSemantics { contentDescription = tr("Help"); role = androidx.compose.ui.semantics.Role.Button }, contentAlignment = Alignment.Center) {
                Box(Modifier.size(32.dp).clip(CircleShape).border(1.5.dp, p.acc, CircleShape), contentAlignment = Alignment.Center) {
                    Text("?", color = p.acc, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                }
            }
        }

        val query = ui.settingQuery
        InputField(query, { ui.settingQuery = it }, tr("Find a setting"), icon = "search")
        if (query.isNotBlank()) { SettingHits(ui, query, SETTINGS_ICONS); return@Column }

        val budgetSum = if (s.limitMode == LimitMode.KEEP) tr("Keep at least %1\$s", fmt.plain(s.keepCents))
            else tr("%1\$s a month", fmt.plain(s.monthlyLimitCents))
        val missing = if (s.multiCurrency || d.accounts.any { it.currency != null } || d.recurring.any { it.currency != null }) Ops.missingRates(d) else emptyList()
        val accountsSum = (if (missing.isNotEmpty()) "⚠ " else "") + listOf(
            tr("%1\$s accounts", d.accounts.size), s.currency, if (s.liveRates) tr("live rates on") else tr("live rates off")).joinToString(" · ")
        val remindSum = (if (s.remindOn) when (s.remindDays) { 0 -> trAs("remind.same", "Same day"); 3 -> trAs("remind.3", "3 days before"); else -> trAs("remind.1", "1 day before") } else tr("Reminders off")) + (if (!s.budgetWarnOn) "" else " · " + when (s.budgetWarnAt) { 80 -> "80\u00A0%"; 100 -> "100\u00A0%"; else -> "80/100\u00A0%" })
        // Most important first, short enough for one line: the lock state, then reminders.
        val lockSum = if (vm.lock.on) tr("App lock on") else tr("App lock off")
        val themeSum = when (s.theme) { ThemeMode.SYSTEM -> tr("System theme"); ThemeMode.LIGHT -> tr("Light theme"); ThemeMode.DARK -> tr("Dark theme") }
        val langSum = langName(s.language)
        val version = appVersion(ctx)
        val upd = vm.updater.state
        val backupSum = lastBackupShort(s, vm.today) + " · " +
            (if (upd is app.simplewallet.UpdateState.Available) tr("%1\$s is ready", upd.version) else tr("Version %1\$s", version))
        Card(padding = 0.dp) {
            Column(Modifier.padding(horizontal = 16.dp)) {
                GroupRow("nav_budget", tr("Budget"), budgetSum) { ui.openPage(Page.SET_BUDGET) }
                Divider()
                GroupRow("bank", tr("Accounts & currency"), accountsSum) { ui.openPage(Page.SET_ACCOUNTS) }
                Divider()
                GroupRow("user", tr("Share with a partner"), d.share?.let { sh ->
                    if (sh.partnerId == null) tr("Waiting for the other phone") else tr("With %1\$s · %2\$s shared", sh.partnerName.ifBlank { tr("partner") }, d.accounts.count { it.shareId != null }.toString())
                } ?: tr("Off · share accounts and a budget")) { ui.openPage(Page.SET_SHARE) }
                Divider()
                GroupRow("grid", tr("Categories"), tr("%1\$s · pictures, colours, limits, words", d.categories.size)) { ui.openPage(Page.SET_CATEGORIES) }
                Divider()
                GroupRow("calendar", tr("Reminders & lock"), "$lockSum · $remindSum") { ui.openPage(Page.SET_PRIVACY) }
                Divider()
                GroupRow("sparkle", tr("Look"), listOf(styleName(LookStyles.current(s)), themeSum, langSum).joinToString(" · ")) { ui.openPage(Page.SET_LOOK) }
                Divider()
                GroupRow("down", tr("Backup & about"), backupSum) { ui.openPage(Page.SET_BACKUP) }
            }
        }
        Card(padding = 0.dp) {
            Column(Modifier.padding(horizontal = 16.dp)) {
                androidx.compose.runtime.CompositionLocalProvider(LocalRowIcons provides SETTINGS_ICONS) {
                    ToggleRow(tr("Hide amounts"), tr("Shows •••• for your money."), s.hideAmounts, { vm.setSettings { it.copy(hideAmounts = !it.hideAmounts) } })
                }
            }
        }
    }
}

/** One row of the Settings tab: icon, title, what's set now, and a chevron to its page. */
@Composable
private fun GroupRow(icon: String, title: String, summary: String, onClick: () -> Unit) {
    val p = P
    Row(Modifier.fillMaxWidth().tap(onClick).padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Chip(icon, p.accSoft, p.acc, 40.dp, 20.dp, 12.dp)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, color = p.text, fontSize = 16.sp, fontWeight = FontWeight.Medium)
            Text(summary, color = p.muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        LineIcon("chevron", p.muted, 16.dp)
    }
}

/** A Settings page: Back and the title on top, then its cards. Back (and the system back) returns to where it was opened. */
@Composable
internal fun SettingsPage(title: String, ui: Ui, content: @Composable ColumnScope.() -> Unit) {
    // Looked for from the search or from Help: lights up once, then it is a normal page.
    val find = remember { ui.findSetting }
    androidx.compose.runtime.LaunchedEffect(find) { ui.findSetting = null }
    androidx.compose.runtime.CompositionLocalProvider(LocalRowIcons provides SETTINGS_ICONS, LocalFind provides find?.let { tr(it) }) {
        Column(
            Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars).verticalScroll(rememberScrollState())
                .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            PageHeader(title) { ui.page = null }
            content()
        }
    }
}

fun styleName(st: LookStyle): String = when (st) {
    LookStyle.CALM -> tr("Calm"); LookStyle.COMPACT -> tr("Compact"); LookStyle.COLOURFUL -> tr("Colourful"); LookStyle.CUSTOM -> tr("Custom")
}

private fun appVersion(ctx: android.content.Context): String =
    try { ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName ?: "" } catch (e: Exception) { "" }

private fun lastBackupDay(s: Settings): java.time.LocalDate? =
    s.lastBackupAt?.let { runCatching { java.time.LocalDateTime.parse(it).toLocalDate() }.getOrNull() }

/** "Back up by itself": when the last one went into the folder and when the next is due, or that it didn't work. */
private fun autoBackupLine(st: app.simplewallet.AutoBackupFolder.Status, today: java.time.LocalDate): String {
    fun at(t: java.time.LocalDateTime): String {
        val wd = t.dayOfWeek.getDisplayName(java.time.format.TextStyle.SHORT, appLocale()).removeSuffix(".")
        return "$wd " + dateText(t.toLocalDate(), today) + ", " + app.simplewallet.core.Region.time(t.toLocalTime())
    }
    val fail = st.failedAt
    if (fail != null) return tr("Didn't work on %1\$s. Is the folder still there? Pick it again with Change.", at(fail))
    val ok = st.lastOk ?: return tr("The first backup is made now")
    val next = app.simplewallet.core.AutoBackup.next(ok.toLocalDate())
    return tr("Last: %1\$s · next: %2\$s", at(ok), next?.let { n -> n.dayOfWeek.getDisplayName(java.time.format.TextStyle.SHORT, appLocale()).removeSuffix(".") + " " + dateText(n, today) } ?: "")
}

/** "Last backup 3 days ago", for the Settings tab. */
private fun lastBackupShort(s: Settings, today: java.time.LocalDate): String {
    val day = lastBackupDay(s) ?: return tr("No backup yet")
    val n = java.time.temporal.ChronoUnit.DAYS.between(day, today)
    return if (n <= 0) tr("Backed up today") else if (n == 1L) tr("Backed up yesterday") else tr("Backed up %1\$s days ago", n)
}

/** Settings › Budget: the monthly budget, whether recurring payments count in it, and how amounts are rounded. */
@Composable
fun SettingsBudgetPage(vm: WalletViewModel, ui: Ui, fmt: Fmt) {
    val p = P
    val s = vm.data.settings
    SettingsPage(tr("Budget"), ui) {
        Card(padding = 0.dp) {
            Column(Modifier.padding(horizontal = 16.dp)) {
                if (s.limitMode == LimitMode.KEEP) NavRow(tr("Monthly budget"), fmt.plain(s.keepCents), tr("Keep at least this · spend what is above"), p.acc) { ui.entry = Entry.Limit }
                else {
                    NavRow(tr("Monthly budget"), fmt.plain(s.monthlyLimitCents), if (s.limitCountsRecurring) tr("Spend up to this · recurring counted") else tr("Spend up to this · recurring not counted"), p.acc) { ui.entry = Entry.Limit }
                    Divider()
                    ToggleRow(tr("Count recurring payments in my limit"),
                        if (s.limitCountsRecurring) tr("On: the month's recurring payments, paid and still due, come off Left this month too.") else tr("Off: Left this month is only everyday spending."),
                        s.limitCountsRecurring, {
                            val turningOn = !vm.data.settings.limitCountsRecurring
                            vm.update { it.copy(settings = it.settings.copy(limitCountsRecurring = !it.settings.limitCountsRecurring, limitRecAsk = false)) }
                            // Pick 2A: turning it on offers to raise the limit by the month's recurring payments.
                            if (turningOn) askRaiseLimit(vm)
                        })
                    // Where a month's rest goes (25 Dec pick 75 B).
                    var restOpen by remember { mutableStateOf(false) }
                    if (restOpen) RestSheet(vm) { restOpen = false }
                    Divider()
                    NavRow(tr("What's left at the month's end"), restName(vm, s.restTo)) { restOpen = true }
                }
            }
        }
        // When the budget month starts (14 Dec pick 5B): the 1st by default, a day, or when pay arrives.
        SectionLabel(tr("My month starts"))
        Card {
            var pickDay by remember { mutableStateOf(false) }
            val mode = if (s.monthStartPay) 2 else if (s.monthStart > 1 || pickDay) 1 else 0
            Segmented(listOf(0 to tr("1st"), 1 to tr("A day"), 2 to tr("Payday")), mode, { m ->
                pickDay = m == 1
                vm.setSettings { it.copy(monthStartPay = m == 2, monthStart = if (m == 1) (if (it.monthStart > 1) it.monthStart else 25) else 1) }
            }, fitLabels = true)
            Gap(10.dp)
            val per = vm.ledger.period
            val cur = vm.ledger.curMonth
            if (mode == 1) {
                DayGrid(s.monthStart) { n -> vm.setSettings { it.copy(monthStart = n) } }
                Gap(6.dp)
            }
            if (mode == 2 && !per.custom) EvenText(tr("Add your salary as recurring money in (monthly) first. Until then the month starts on the 1st."), color = p.warn, fontSize = 12.sp)
            else EvenText(if (mode == 0) tr("Budget, Home and widgets count the calendar month.") else tr("This month: %1\$s – %2\$s. Budget, Home and widgets count from that day.", shortDate(per.start(cur)), shortDate(per.end(cur))), color = p.muted, fontSize = 12.sp)
        }
    }
}

/** Settings › Accounts & currency: accounts, Pay & cards, live data, currencies and the currency calculator. */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun SettingsAccountsPage(vm: WalletViewModel, ui: Ui, fmt: Fmt) {
    val p = P
    val d = vm.data
    val s = d.settings
    val ctx = LocalContext.current
    fun set(change: (Settings) -> Settings) = vm.setSettings(change)
    var curDialog by remember { mutableStateOf<String?>(null) }
    var look by remember { mutableStateOf<String?>(null) }
    // Switching the main currency needs a rate for it: amounts are converted with it and saved rates worked out again.
    var switchAsk by remember { mutableStateOf<String?>(null) }
    fun reallySwitch(code: String) { vm.update(tr("Main currency: %1\$s", curLabel(code))) { Ops.switchMainCurrency(it, code) }; vm.refreshRates(force = true) }
    // Asks first: totals, budget and limits change currency, accounts keep what they hold.
    var confirmSwitch by remember { mutableStateOf<String?>(null) }
    fun doSwitch(code: String) { confirmSwitch = code }
    var importText by remember { mutableStateOf<String?>(null) }
    val csvPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) { val t = readCsv(ctx, uri); if (t == null) vm.showToast(tr("Couldn't read that file")) else importText = t }
    }
    importText?.let { t -> ImportSheet(vm, fmt, t) { importText = null } }
    confirmSwitch?.let { code ->
        val st = vm.data.settings
        val r = st.rates[code]
        AlertDialog(
            onDismissRequest = { confirmSwitch = null },
            title = { EvenText(tr("Switch main currency to %1\$s?", app.simplewallet.core.Currency.of(code).symbol)) },
            text = { EvenText(tr("Your accounts keep what they really hold. Totals, budget and limits switch to %1\$s at %2\$s = %3\$s.", code, Money.withSymbol("1"), r?.let { Money.withSymbol(rateText(it), app.simplewallet.core.Currency.of(code)) } ?: "?")) },
            confirmButton = { TextButtonSmall(tr("Switch to %1\$s", app.simplewallet.core.Currency.of(code).symbol), P.acc) { confirmSwitch = null; reallySwitch(code) } },
            dismissButton = { TextButtonSmall(tr("Cancel"), P.muted) { confirmSwitch = null } },
            containerColor = P.surface
        )
    }
    fun switchMain(code: String) {
        val st = vm.data.settings
        if (code == st.currency) return
        if (st.rates[code] != null) { doSwitch(code); return }
        vm.updateRatesNow(code) { if (vm.data.settings.rates[code] != null) doSwitch(code) else switchAsk = code }
    }
    switchAsk?.let { code -> RateDialog(vm, code) { r -> switchAsk = null; if (r != null) doSwitch(code) } }
    // "Show amounts in" needs a rate too.
    var showAsk by remember { mutableStateOf<String?>(null) }
    fun applyShow(code: String) = vm.update(tr("Amounts shown in %1\$s", curLabel(code))) { it.copy(settings = it.settings.copy(showIn = code.takeIf { c -> c != it.settings.currency })) }
    fun setShow(code: String) {
        val st = vm.data.settings
        if (code == st.currency || st.rates[code] != null) { applyShow(code); return }
        vm.updateRatesNow(code) { if (vm.data.settings.rates[code] != null) applyShow(code) else showAsk = code }
    }
    showAsk?.let { code -> RateDialog(vm, code) { r -> showAsk = null; if (r != null) applyShow(code) } }

    SettingsPage(tr("Accounts & currency"), ui) {
        when (curDialog) {
            "plusFixed" -> CurrencyListDialog(tr("New entries start in"), setOfNotNull(s.plusFixed), multi = false, first = (listOf(s.currency) + s.currencies + listOfNotNull(s.showIn, s.lastPicked)).distinct(),
                onPick = { c -> set { it.copy(plusStart = app.simplewallet.core.PlusStart.FIXED, plusFixed = c) }; curDialog = null }, onClose = { curDialog = null })
            "showAll" -> CurrencyListDialog(tr("Show amounts in"), setOf(s.showIn ?: s.currency), multi = false, first = (listOf(s.currency) + s.quickCurrencies + s.currencies).distinct(), onPick = { setShow(it) }, onClose = { curDialog = null })
            "mainAll" -> PickedListDialog(tr("Main currency"), listOf(s.currency) + s.quickCurrencies.filter { it != s.currency }.sorted(), setOf(s.currency), { switchMain(it) }) { curDialog = null }
            "favAll" -> PickedListDialog(tr("On +"), s.currencies.filter { it != s.currency }.sorted(), emptySet(), { curDialog = "fav" }) { if (curDialog == "favAll") curDialog = null }
            "main" -> CurrencyListDialog(tr("Main currency"), setOf(s.currency), multi = false, first = s.quickCurrencies.sorted(), onPick = { code ->
                switchMain(code)
            }, onClose = { curDialog = null })
            "quick" -> CurrencyListDialog(tr("Next to main currency"), s.quickCurrencies, multi = true, exclude = s.currency, first = s.quickCurrencies.sorted(), onPick = { code ->
                set { it.copy(quickCurrencies = if (code in it.quickCurrencies) it.quickCurrencies - code else it.quickCurrencies + code) }
            }, onClose = { curDialog = null })
            "fav" -> CurrencyListDialog(tr("On +"), s.currencies, multi = true, exclude = s.currency, first = s.currencies.sorted(), onPick = { code ->
                set { it.copy(currencies = if (code in it.currencies) it.currencies - code else it.currencies + code) }
            }, onClose = { curDialog = null; vm.refreshRates(force = true) })
        }

        Card(padding = 0.dp) {
            Column(Modifier.padding(horizontal = 16.dp)) {
                NavRow(tr("Accounts"), "${d.accounts.size}", tr("Rename, add, choose the default")) { ui.openPage(Page.ACCOUNTS) }
                Divider()
                ToggleRow(tr("Pay & cards"), tr("On the Money tab: buttons that open your pay apps (Google Wallet, PayPal…), and your loyalty cards shown as a barcode at the till."), s.payCards, { set { it.copy(payCards = !it.payCards) } })
                Divider()
                ToggleRow(tr("Documents"), tr("On the Money tab: photos of your passport, driving licence or ID card, locked with your fingerprint and kept only on this phone. Never in backups."), s.documents, { set { it.copy(documents = !it.documents) } })
            }
        }


        // From your bank (audit 4 pick 23A): import a bank's CSV and read bank app notifications, next to the accounts.
        // Were under Categories, where nobody looked for them (25 Dec pick 89 A).
        SectionLabel(tr("Cash"))
        Card(padding = 0.dp) {
            Column(Modifier.padding(horizontal = 16.dp)) {
                // Pick 7 note: the Home card about cash bills can be switched off (the cash account still shows them).
                ToggleRow(tr("Cash bills on Home"), if (s.cashBillsCard) tr("On: Home shows cash entries that still need their bills.") else tr("Off: you see them only in the cash account."), s.cashBillsCard, { set { it.copy(cashBillsCard = !it.cashBillsCard) } })
                Divider()
                // 13 Dec pick 4A: how much the app asks when it guesses the bills of a cash entry.
                Gap(10.dp)
                EvenText(tr("When the app guesses bills"), color = P.text, fontSize = 15.sp, fontWeight = FontWeight.Medium, modifier = Modifier.found(tr("When the app guesses bills")))
                Gap(6.dp)
                Segmented(listOf(app.simplewallet.core.GuessMode.ASK to tr("Ask me"), app.simplewallet.core.GuessMode.HOME to tr("Only Home"), app.simplewallet.core.GuessMode.TRUST to tr("Trust it")), s.guessMode, { v -> set { it.copy(guessMode = v) } }, fitLabels = true)
                Gap(4.dp)
                EvenText(when (s.guessMode) {
                    app.simplewallet.core.GuessMode.ASK -> tr("A short pop-up right away, and a note on your phone for payments booked while you were away.")
                    app.simplewallet.core.GuessMode.HOME -> tr("No pop-up. Guessed bills wait on Home and in the cash account.")
                    app.simplewallet.core.GuessMode.TRUST -> tr("The guess counts as right. You can still change an entry's bills.")
                }, color = P.muted, fontSize = 12.sp)
                Gap(10.dp)
            }
        }

        SectionLabel(tr("From your bank"))
        Card(padding = 0.dp) {
            Column(Modifier.padding(horizontal = 16.dp)) {
                NavRow(tr("Import from your bank"), sub = tr("A CSV file from your banking app or website")) {
                    vm.lock.openingOwnScreen()
                    csvPicker.launch(arrayOf("text/*", "application/csv", "application/vnd.ms-excel", "application/octet-stream"))
                }
                Divider()
                // Pick 11A: payments from banking app notifications wait on Home (off by default).
                ToggleRow(tr("Payments from bank app notifications"), tr("Reads only the banking and wallet apps below, in any currency. Each payment waits on Home with Add / Skip; nothing is booked by itself."), s.bankNotifs, {
                    val on = !s.bankNotifs
                    set { it.copy(bankNotifs = on) }
                    app.simplewallet.BankNotifs.setOn(ctx, on)
                    if (on && !app.simplewallet.BankNotifs.allowed(ctx)) { vm.lock.openingOwnScreen(); app.simplewallet.BankNotifs.openAccessSettings(ctx) }
                })
                // Which apps are read: known banks on the phone plus any added one (15 Dec pick 8A).
                if (s.bankNotifs) BankAppsRow()
                if (s.bankNotifs && !app.simplewallet.BankNotifs.allowed(ctx)) Row(Modifier.fillMaxWidth().padding(bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    EvenText(tr("Notification access is off, so nothing arrives yet."), color = p.warn, fontSize = 12.sp, modifier = Modifier.weight(1f))
                    TextButtonSmall(tr("Allow")) { vm.lock.openingOwnScreen(); app.simplewallet.BankNotifs.openAccessSettings(ctx) }
                }
            }
        }

        // One switch for everything that goes online for prices: exchange rates and stocks.
        SectionLabel(tr("Live data"))
        Card {
            val linked = d.accounts.any { a -> a.stocks.any { it.symbol != null && !it.coin } }
            val stockAt = d.accounts.mapNotNull { app.simplewallet.core.StockQuotes.lastUpdate(it) }.maxOrNull()
            ToggleRow(tr("Go online for rates and prices"),
                if (s.liveRates) tr("Exchange rates (European Central Bank, via frankfurter.app) and stock search and prices (Yahoo Finance). Only currency codes and stock names or tickers are sent.")
                else tr("Off: you type rates and stock prices yourself; they're remembered."),
                s.liveRates, {
                    set { it.copy(liveRates = !it.liveRates) }
                    vm.refreshRates(force = true); vm.refreshStocks()
                    app.simplewallet.StockPrices.schedule(ctx, app.simplewallet.core.StockQuotes.autoSymbols(vm.data).isNotEmpty())
                })
            if (s.liveRates) EvenText(listOfNotNull(
                tr("Rates fetched %1\$s", fetchedText(s.ratesFetched)),
                if (linked) tr("stock prices every morning, last %1\$s", fetchedText(stockAt)) else null).joinToString(" · "), color = p.muted, fontSize = 12.sp)
            // Coins have their own choice (15 Dec pick 3 note): by themselves, on tap, or typed.
            Gap(12.dp)
            Divider()
            Gap(12.dp)
            CoinPricesSetting(vm)
        }

        val missingNow = if (s.multiCurrency || d.accounts.any { it.currency != null } || d.recurring.any { it.currency != null }) Ops.missingRates(d) else emptyList()
        SectionLabel(tr("Currency"))
        if (missingNow.isNotEmpty()) EvenText("⚠ " + tr("No rate yet: %1\$s", missingNow.joinToString(", ")), color = p.warn, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 4.dp))
        Card {
            Row(verticalAlignment = Alignment.CenterVertically) {
                EvenText(tr("Main currency"), color = p.text, fontSize = 16.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f).found(tr("Main currency")))
                TextButtonSmall(tr("Edit")) { curDialog = "quick" }
            }
            Gap(10.dp)
            // Your main currency and its quick buttons (Edit). What doesn't fit in one row is behind "+N".
            val mainRow = listOf(s.currency) + s.quickCurrencies.filter { it != s.currency }.sorted()
            OneRowChips(mainRow.size, { i -> Pill(curLabel(mainRow[i]), s.currency == mainRow[i]) { switchMain(mainRow[i]) } }) { n -> Pill("+$n", false) { curDialog = "mainAll" } }
            Gap(6.dp)
            EvenText(tr("Your main currency: totals, budget and number style follow it. Switching converts at the saved rate; accounts keep what they really hold."), color = p.muted, fontSize = 12.sp)
            Gap(14.dp)
            // Display only: amounts shown in another currency at the saved rate; accounts keep what they hold.
            EvenText(tr("Show amounts in"), color = p.text, fontSize = 16.sp, fontWeight = FontWeight.Medium, modifier = Modifier.found(tr("Show amounts in")))
            Gap(8.dp)
            val showRow = (listOf(s.currency) + s.quickCurrencies + s.currencies + listOfNotNull(s.showIn, s.tripCurrency)).filter { it != s.currency }.distinct().sorted().let { listOf(s.currency) + it }
            val shownNow = s.showIn?.takeIf { it != s.currency && s.rates[it] != null } ?: s.currency
            OneRowChips(showRow.size, { i -> Pill(curLabel(showRow[i]), shownNow == showRow[i]) { setShow(showRow[i]) } }) { n -> Pill("+$n", false) { curDialog = "showAll" } }
            Gap(6.dp)
            EvenText(if (shownNow == s.currency) tr("Only changes what you see. Your accounts keep the currency they hold.")
                else tr("Shown in %1\$s at 1 %2\$s = %3\$s %1\$s. Your accounts keep what they hold.", shownNow, s.currency, s.rates[shownNow]?.let { rateText(it) } ?: "?"), color = p.muted, fontSize = 12.sp)
            Gap(8.dp)
            if (shownNow != s.currency) {
                ToggleRow(tr("+ compares with the shown currency"), tr("The + sheet shows rates and the Add amount in %1\$s. Entries are still kept in %2\$s.", shownNow, s.currency), s.plusFollowsShown, { set { it.copy(plusFollowsShown = !it.plusFollowsShown) } })
                Gap(8.dp)
            }
            // Which currency a new entry on + starts in. Cash accounts and moves keep their accounts' currency.
            // One row with a drop-down: Main / Shown / Last used / a currency you choose.
            Box {
                var startOpen by remember { mutableStateOf(false) }
                val startLabel = when (s.plusStart) {
                    PS.MAIN -> tr("Main")
                    PS.SHOWN -> tr("Shown")
                    PS.LAST -> tr("Last used")
                    PS.FIXED -> s.plusFixed?.let { curLabel(it) } ?: tr("Choose…")
                }
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).tap { startOpen = true }.padding(vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    EvenText(tr("New entries start in"), color = p.text, fontSize = 16.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f).found(tr("New entries start in")))
                    Text("$startLabel ▾", color = p.acc, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                }
                if (startOpen) {
                    val opts = listOf(
                        Triple(tr("Main currency") + " (" + s.currency + ")", s.plusStart == PS.MAIN) { set { it.copy(plusStart = PS.MAIN) } },
                        Triple(tr("Shown currency") + " (" + (s.showIn ?: s.currency) + ")", s.plusStart == PS.SHOWN) { set { it.copy(plusStart = PS.SHOWN) } },
                        Triple(tr("Last used") + (s.lastPicked?.let { " ($it)" } ?: ""), s.plusStart == PS.LAST) { set { it.copy(plusStart = PS.LAST) } },
                        Triple(tr("Choose…") + (s.plusFixed?.takeIf { s.plusStart == PS.FIXED }?.let { " ($it)" } ?: ""), s.plusStart == PS.FIXED) { curDialog = "plusFixed" }
                    )
                    BottomChoices(tr("New entries start in"), opts.map { it.first to it.second }, { i -> startOpen = false; opts[i].third() }) { startOpen = false }
                }
            }
            Gap(6.dp)
            EvenText(tr("Now: %1\$s. Cash accounts always use their own currency, moves the currency of the From account. Hold the sign on + to make a currency the default.", curLabel(app.simplewallet.core.PlusCurrency.default(s))), color = p.muted, fontSize = 12.sp)
            Gap(14.dp)
            ToggleRow(tr("Favourite currencies on +"), tr("Tap the currency sign on + for any currency. Your favourites show first."), s.multiCurrency, {
                set { it.copy(multiCurrency = !it.multiCurrency) }; vm.refreshRates()
            })
            if (s.multiCurrency) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    EvenText(tr("On +"), color = p.text, fontSize = 15.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f).found(tr("On +")))
                    TextButtonSmall(tr("Edit")) { curDialog = "fav" }
                }
                EvenText(tr("The currencies you can pick when you add something."), color = p.muted, fontSize = 12.sp)
                Gap(8.dp)
                val on = s.currencies.filter { it != s.currency }.sorted()
                if (on.isEmpty()) Pill(tr("+ Add"), false) { curDialog = "fav" }
                else OneRowChips(on.size, { i -> Pill(curLabel(on[i]), true) { curDialog = "fav" } }) { n -> Pill("+$n", false) { curDialog = "favAll" } }
                Gap(8.dp)
                TitleInfo(tr("In lists, entries in another currency show")) { look = if (look == "fx") null else "fx" }
            if (look == "fx") LookDialog(vm, look) { look = null }
                Segmented(listOf(FxStyle.BOTH to tr("Both amounts"), FxStyle.BADGE to tr("Small badge")), s.fxStyle, { v -> set { it.copy(fxStyle = v) } })
                Gap(4.dp)
                EvenText(if (s.fxStyle == FxStyle.BOTH) tr("The amount you paid, with the converted amount small underneath.") else tr("Your main currency amount, with a small currency badge by the title."), color = p.muted, fontSize = 12.sp)
            }
            if (s.multiCurrency || d.accounts.any { it.currency != null } || d.recurring.any { it.currency != null }) {
                val missing = Ops.missingRates(d)
                NavRow(tr("Exchange rates"), if (missing.isNotEmpty()) "⚠ ${missing.size}" else "",
                    sub = (if (missing.isNotEmpty()) tr("No rate yet: %1\$s", missing.joinToString(", ")) + "\n" else "") + tr("See, type and keep rates · last fetched %1\$s", fetchedText(s.ratesFetched)),
                    valueColor = p.warn) { ui.openPage(Page.RATES) }
                Gap(8.dp)
                EvenText(tr("Ask when my rate is older than"), color = p.text, fontSize = 15.sp, fontWeight = FontWeight.Medium, modifier = Modifier.found(tr("Ask when my rate is older than")))
                Gap(6.dp)
                Segmented(listOf(1 to tr("1 month"), 3 to tr("3 months"), 0 to tr("Never")), s.rateOldMonths, { v -> set { it.copy(rateOldMonths = v) } })
                Gap(4.dp)
                EvenText(tr("When you pick a currency on + whose rate is that old, + asks: get today's rate or keep yours."), color = p.muted, fontSize = 12.sp)
            }
            NavRow(tr("Currency calculator"), sub = tr("Check a price in your own money")) { ui.openPage(Page.CALC) }
            QuickSwitch(tr("Button on Travel card"), s.calcTravel, { look = if (look == "calcTravel") null else "calcTravel" }) { set { it.copy(calcTravel = !it.calcTravel) } }
            if (look == "calcTravel") LookDialog(vm, look) { look = null }
            QuickSwitch(tr("Button on Home"), s.calcHome, { look = if (look == "calcHome") null else "calcHome" }) { set { it.copy(calcHome = !it.calcHome) } }
            if (look == "calcHome") LookDialog(vm, look) { look = null }
        }
    }
}

/** Settings › Categories: the categories page, and how adding an entry picks one (recognition, learned words, +). */
@Composable
fun SettingsCategoriesPage(vm: WalletViewModel, ui: Ui, fmt: Fmt) {
    val d = vm.data
    val s = d.settings
    fun set(change: (Settings) -> Settings) = vm.setSettings(change)
    SettingsPage(tr("Categories"), ui) {
        Card(padding = 0.dp) {
            Column(Modifier.padding(horizontal = 16.dp)) {
                NavRow(tr("Categories"), "${d.categories.size}", tr("Pictures, colours and limits")) { ui.openPage(Page.CATEGORIES) }
            }
        }
        SectionLabel(tr("Adding entries"))
        Card(padding = 0.dp) {
            Column(Modifier.padding(horizontal = 16.dp)) {
                ToggleRow(tr("Recognise category from text"), tr("Type “Lidl”, “Shell” or “Amazon” and the category is picked for you. Shops and words from many countries, in 8 languages. It learns when you change it."), s.recognise, { set { it.copy(recognise = !it.recognise) } })
                if (d.learned.isNotEmpty()) {
                    Divider()
                    NavRow(tr("Learned words"), "${d.learned.size}", sub = tr("What it learned when you changed a category")) { ui.openPage(Page.LEARNED) }
                }
                Divider()
                ToggleRow(tr("+ opens on the type you used last"), if (s.plusRemembers) tr("On: starts on Received if you last added income, Spent if you last spent.") else tr("Off: always starts on Spent."), s.plusRemembers, { set { it.copy(plusRemembers = !it.plusRemembers) } })
            }
        }
    }
}

/** Settings › Reminders & lock: payment reminders, the app lock and hidden items. */
@Composable
fun SettingsPrivacyPage(vm: WalletViewModel, ui: Ui, fmt: Fmt) {
    val p = P
    val d = vm.data
    val s = d.settings
    val ctx = LocalContext.current
    fun set(change: (Settings) -> Settings) = vm.setSettings(change)
    // App lock lives in the app's own preferences (never in backups).
    val lock = vm.lock
    val act = ctx as? app.simplewallet.MainActivity
    var pinSetup by remember { mutableStateOf(false) }
    // Loosening the lock (off, a longer wait, a new PIN) asks for the current PIN first.
    var pinCheck by remember { mutableStateOf<(() -> Unit)?>(null) }
    pinCheck?.let { then -> PinCheckDialog(vm) { ok -> pinCheck = null; if (ok) then() } }
    if (pinSetup) PinSetupDialog { pin -> pinSetup = false; if (pin != null) { lock.setPin(pin); act?.applySecure(); vm.showToast(tr("App lock is on")) } }
    SettingsPage(tr("Reminders & lock"), ui) {
        SectionLabel(tr("Reminders"))
        Card {
            ToggleRow(tr("Payment reminders"), if (s.remindOn) tr("A note before each planned or recurring payment, around %1\$s.", clockText(s.remindAt)) else tr("Off: no notes about payments."), s.remindOn, {
                set { it.copy(remindOn = !it.remindOn) }
                (ctx as? app.simplewallet.MainActivity)?.let { a -> if (vm.data.settings.remindOn) a.askNotifyNow() else app.simplewallet.PaymentReminders.schedule(a, vm.data.settings.autoBackupOn) }
            })
            if (s.remindOn) {
                if (!app.simplewallet.PaymentReminders.canNotify(ctx)) NotifyOff { act?.openNotifySettings() }
                Gap(6.dp)
                EvenText(tr("How early"), color = p.text, fontSize = 16.sp, fontWeight = FontWeight.Medium, modifier = Modifier.found(tr("How early")))
                Gap(8.dp)
                Segmented(listOf(0 to trAs("remind.same", "Same day"), 1 to trAs("remind.1", "1 day before"), 3 to trAs("remind.3", "3 days before")), s.remindDays, { v -> set { it.copy(remindDays = v) } }, fitLabels = true)
                Gap(10.dp)
                RemindTime(s.remindAt) { v ->
                    set { it.copy(remindAt = v) }
                    (ctx as? app.simplewallet.MainActivity)?.reminders()
                }
                Gap(4.dp)
                ToggleRow(tr("Also money you expect"), tr("E.g. your paycheck or a tax refund."), s.remindIncome, { set { it.copy(remindIncome = !it.remindIncome) } })
            }
            // Budget warnings: a note at 80 % and/or 100 % of the month's limit (BudgetAlerts.kt).
            ToggleRow(tr("Warn me about my budget"), tr("One note when the month's limit is nearly or fully used."), s.budgetWarnOn, {
                set { it.copy(budgetWarnOn = !it.budgetWarnOn) }
                if (vm.data.settings.budgetWarnOn) (ctx as? app.simplewallet.MainActivity)?.askNotifyNow()
            })
            if (s.budgetWarnOn) {
                if (!s.remindOn && !app.simplewallet.PaymentReminders.canNotify(ctx)) NotifyOff { act?.openNotifySettings() }
                Gap(6.dp)
                EvenText(tr("Warn me at"), color = p.text, fontSize = 16.sp, fontWeight = FontWeight.Medium, modifier = Modifier.found(tr("Warn me at")))
                Gap(8.dp)
                Segmented(listOf(80 to "80\u00A0%", 100 to "100\u00A0%", 0 to tr("Both")), s.budgetWarnAt, { v -> set { it.copy(budgetWarnAt = v) } })
                Gap(4.dp)
                val catEx = vm.data.categories.firstOrNull { !it.isIncome && it.limitCents > 0 }
                ToggleRow(tr("Also for category limits"), if (catEx != null) tr("E.g. %1\$s %2\$s", catEx.name, fmt.plain(catEx.limitCents)) else tr("Only categories with a limit (Budget › Edit limits)."), s.budgetWarnCats, { set { it.copy(budgetWarnCats = !it.budgetWarnCats) } })
            }
        }

        SectionLabel(tr("App lock"))
        Card {
            ToggleRow(tr("App lock"), if (lock.on) tr("Opens with your PIN, or your fingerprint or face.") else tr("Off: anyone holding your phone can open the app."), lock.on, {
                if (lock.on) pinCheck = { lock.turnOff(); act?.applySecure(); vm.showToast(tr("App lock is off")) } else pinSetup = true
            })
            if (lock.on) {
                if (act?.canUseBiometric() == true) ToggleRow(tr("Fingerprint or face"), tr("The PIN still works when it doesn't."), lock.useBio, { lock.changeBio(!lock.useBio) })
                Gap(6.dp)
                EvenText(tr("Lock after"), color = p.text, fontSize = 16.sp, fontWeight = FontWeight.Medium, modifier = Modifier.found(tr("Lock after")))
                Gap(8.dp)
                Segmented(listOf(0 to tr("Right away"), 60 to tr("1 min"), 300 to tr("5 min")), lock.afterSec, { v -> if (v > lock.afterSec) pinCheck = { lock.changeAfter(v) } else lock.changeAfter(v) })
                Gap(6.dp)
                EvenText(tr("How long you can be in another app before it asks again."), color = p.muted, fontSize = 12.sp)
                ToggleRow(tr("Amounts in reminders on the lock screen"), tr("Off: “Tomorrow: Rent”, the amount shows after unlocking."), lock.notifyAmounts, { if (!lock.notifyAmounts) pinCheck = { lock.changeNotifyAmounts(true) } else lock.changeNotifyAmounts(false) })
                ToggleRow(tr("Mark paid without unlocking"), tr("From a reminder, while the app is locked."), lock.payUnlocked, { if (!lock.payUnlocked) pinCheck = { lock.changePayUnlocked(true) } else lock.changePayUnlocked(false) })
                ToggleRow(tr("Hide content in recent apps"), tr("Blank preview in the app switcher; screenshots are blocked too."), lock.hideRecents, { if (lock.hideRecents) pinCheck = { lock.changeHideRecents(false); act?.applySecure() } else { lock.changeHideRecents(true); act?.applySecure() } })
                NavRow(tr("Change PIN")) { pinCheck = { pinSetup = true } }
                EvenText(tr("Forgot the PIN? Your phone's screen lock opens the app and turns the lock off. Nothing is deleted."), color = p.muted, fontSize = 12.sp)
            }
        }

    }
}

/** Settings › Look: theme, language, three ready-made styles, accent colour, one switch for remembering screens, and Customise. */
@Composable
fun SettingsLookPage(vm: WalletViewModel, ui: Ui, fmt: Fmt) {
    val p = P
    val s = vm.data.settings
    fun set(change: (Settings) -> Settings) = vm.setSettings(change)
    var accentPick by remember { mutableStateOf(false) }
    if (accentPick) AccentPicker(s.accentHue, s.accentBright, onUse = { h, b -> set { it.copy(accent = "custom", accentHue = h, accentBright = b) } }, onClose = { accentPick = false })
    SettingsPage(tr("Look"), ui) {
        Card {
            EvenText(tr("Theme"), color = p.text, fontSize = 16.sp, fontWeight = FontWeight.Medium, modifier = Modifier.found(tr("Theme")))
            Gap(10.dp)
            Segmented(listOf(ThemeMode.SYSTEM to tr("System"), ThemeMode.LIGHT to tr("Light"), ThemeMode.DARK to tr("Dark")), s.theme, { t -> set { it.copy(theme = t) } })
            Gap(6.dp)
            EvenText(tr("System follows your phone's light or dark mode."), color = p.muted, fontSize = 12.sp)
            // Pick 17A: pure black instead of dark grey (saves battery on OLED screens).
            if (s.theme != ThemeMode.LIGHT) ToggleRow(tr("Pure black"), tr("Black background in dark mode. Deeper, and saves battery on OLED screens."), s.blackTheme, { set { it.copy(blackTheme = !it.blackTheme) } })
            Gap(14.dp)
            EvenText(tr("Language"), color = p.text, fontSize = 16.sp, fontWeight = FontWeight.Medium, modifier = Modifier.found(tr("Language")))
            Gap(10.dp)
            LangPicker(s.language) { l -> if (l != s.language) vm.update { withCategoryLanguage(it.copy(settings = it.settings.copy(language = l)), l) } }
            // Country, numbers, week and clock (15 Dec "work outside Germany" picks 1A, 5C, 7B).
            Gap(14.dp)
            CountryRow(s) { c -> set { it.copy(country = c) } }
            Gap(14.dp)
            RegionFormats(s) { ch -> set(ch) }
        }

        // Three ready-made styles, drawn small; picking one sets all its look settings at once.
        SectionLabel(tr("Rounding"))
        Card {
            EvenText(tr("Everyday amounts"), color = p.text, fontSize = 16.sp, fontWeight = FontWeight.Medium, modifier = Modifier.found(tr("Everyday amounts")))
            Gap(10.dp)
            Segmented(listOf(Rounding.EXACT to Money.format(1249), Rounding.EURO to Money.format(1200)), s.roundSmall, { r -> vm.setSettings { it.copy(roundSmall = r) } })
            Gap(6.dp)
            EvenText(tr("Spending, lists and budgets"), color = p.muted, fontSize = 12.sp)
            Gap(16.dp)
            EvenText(tr("Balances and totals"), color = p.text, fontSize = 16.sp, fontWeight = FontWeight.Medium, modifier = Modifier.found(tr("Balances and totals")))
            Gap(10.dp)
            Segmented(listOf(Rounding.EXACT to tr("Exact"), Rounding.EURO to Money.format(100), Rounding.TEN to Money.format(1000), Rounding.HUNDRED to Money.format(10000)), s.roundBig, { r -> vm.setSettings { it.copy(roundBig = r) } })
            Gap(6.dp)
            EvenText(tr("%1\$s shows as %2\$s · %3\$s as %4\$s", Money.format(3_328_456), Money.format(3_328_456, s.roundBig), Money.format(1249), Money.format(1249, s.roundSmall)), color = p.muted, fontSize = 12.sp)
        }

        SectionLabel(tr("Style"))
        val current = LookStyles.current(s)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            LookStyles.PRESETS.forEach { st ->
                val on = current == st
                Column(
                    Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).background(if (on) p.accSoft else p.surface)
                        .border(2.dp, if (on) p.acc else if (p.dark) p.edge else Color.Transparent, RoundedCornerShape(16.dp))
                        .tap { if (!on) vm.update(tr("Style: %1\$s", styleName(st))) { it.copy(settings = applyStyle(it.settings, st)) } }
                        .semanticsLabel((if (on) "✓ " else "") + styleName(st)).padding(6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    StyleMini(st)
                    Text(styleName(st), color = if (on) p.acc else p.text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                }
            }
        }
        if (current == LookStyle.CUSTOM) EvenText(tr("Custom: your own mix from Customise. Pick a style to start from it again."), color = p.muted, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 4.dp))

        Card {
            EvenText(tr("Accent colour"), color = p.text, fontSize = 16.sp, fontWeight = FontWeight.Medium, modifier = Modifier.found(tr("Accent colour")))
            Gap(8.dp)
            // Pick 18A: Android 12+ can take the colour from your wallpaper (Material You).
            val wall = s.accent == "wallpaper"
            if (android.os.Build.VERSION.SDK_INT >= 31) {
                ToggleRow(tr("Wallpaper colours"), tr("Takes the accent colour from your wallpaper, like Android's own apps."), wall, { set { it.copy(accent = if (wall) "cobalt" else "wallpaper") } })
                Gap(4.dp)
            }
            // Four ready colours and your own, all in one row.
            if (!wall) Row(Modifier.fillMaxWidth()) {
                ACCENTS.forEach { a ->
                    val c = if (p.dark) a.dark else a.light
                    val on = s.accent == a.id
                    Column(Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).tap { set { it.copy(accent = a.id) } }.semanticsLabel(tr(a.label)).padding(vertical = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(Modifier.size(48.dp).then(if (on) Modifier.border(2.dp, p.text, CircleShape) else Modifier).padding(4.dp).clip(CircleShape).background(c))
                        Text(tr(a.label), color = if (on) p.text else p.muted, fontSize = 12.sp, fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal, maxLines = 1)
                    }
                }
                val own = s.accent == "custom"
                val ownC = customAccent(s.accentHue, s.accentBright).let { if (p.dark) it.dark else it.light }
                Column(Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).tap { accentPick = true }.semanticsLabel(tr("Your own colour")).padding(vertical = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.size(48.dp).then(if (own) Modifier.border(2.dp, p.text, CircleShape) else Modifier).padding(4.dp).clip(CircleShape)
                        .background(if (own) androidx.compose.ui.graphics.SolidColor(ownC) else androidx.compose.ui.graphics.Brush.sweepGradient(RAINBOW)))
                    Text(if (own) tr("Yours") else tr("Own"), color = if (own) p.text else p.muted, fontSize = 12.sp, fontWeight = if (own) FontWeight.SemiBold else FontWeight.Normal, maxLines = 1)
                }
            }
        }

        Card(padding = 0.dp) {
            Column(Modifier.padding(horizontal = 16.dp)) {
                // One switch instead of a setting per screen: every view remembers, or every view starts fresh.
                ToggleRow(tr("Remember where I was"), rememberNote(s.views), s.views.remember, { set { it.copy(views = Views.rememberAll(it.views, !it.views.remember)) } })
                Divider()
                NavRow(tr("Customise…"), sub = tr("Coming up, lists, colours, dates and more")) { ui.openPage(Page.SET_CUSTOMISE) }
            }
        }
    }
}

/** Settings › Look › Customise: every single look setting. Changing one that a style sets makes the style Custom. */
@Composable
fun SettingsCustomisePage(vm: WalletViewModel, ui: Ui, fmt: Fmt) {
    val p = P
    val d = vm.data
    val s = d.settings
    fun set(change: (Settings) -> Settings) = vm.setLook(change)
    var look by remember { mutableStateOf<String?>(null) }
    SettingsPage(tr("Customise"), ui) {

        SectionLabel(tr("Colours"))
        Card {
            EvenText(tr("Money in"), color = p.text, fontSize = 16.sp, fontWeight = FontWeight.Medium, modifier = Modifier.found(tr("Money in")))
            Gap(10.dp)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                InColor.entries.forEach { v ->
                    val col = p.withMoney(v, s.outColor).moneyIn
                    ColourChoice("+" + Money.format(1200), col, s.inColor == v, Modifier.weight(1f), tr(v.name.lowercase().replaceFirstChar { it.uppercase() })) { set { it.copy(inColor = v) } }
                }
            }
            Gap(16.dp)
            EvenText(tr("Money out"), color = p.text, fontSize = 16.sp, fontWeight = FontWeight.Medium, modifier = Modifier.found(tr("Money out")))
            Gap(10.dp)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutColor.entries.forEach { v ->
                    val col = p.withMoney(s.inColor, v).moneyOut
                    ColourChoice(Money.format(-1200), col, s.outColor == v, Modifier.weight(1f), tr(v.name.lowercase().replaceFirstChar { it.uppercase() })) { set { it.copy(outColor = v) } }
                }
            }
            Gap(16.dp)
            EvenText(tr("Goal amounts"), color = p.text, fontSize = 16.sp, fontWeight = FontWeight.Medium, modifier = Modifier.found(tr("Goal amounts")))
            Gap(10.dp)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                // White, grey, or a colour: golden by default, or your own pick (user ask 13 Dec).
                ColourChoice(Money.format(26000), p.text, s.goalAmounts == GoalAmtColor.PLAIN, Modifier.weight(1f), tr("Plain")) { set { it.copy(goalAmounts = GoalAmtColor.PLAIN) } }
                ColourChoice(Money.format(26000), p.muted, s.goalAmounts == GoalAmtColor.GREY, Modifier.weight(1f), tr("Grey")) { set { it.copy(goalAmounts = GoalAmtColor.GREY) } }
                ColourChoice(Money.format(26000), p.goalAmount(s.copy(goalAmounts = GoalAmtColor.COLOR), 0xFFF472B6L), s.goalAmounts == GoalAmtColor.COLOR, Modifier.weight(1f), tr("Colour")) { set { it.copy(goalAmounts = GoalAmtColor.COLOR) } }
            }
            if (s.goalAmounts == GoalAmtColor.COLOR) {
                Gap(10.dp)
                // Your own colour: gold first (the default), then the goal colours, then "each goal's own".
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    GOAL_AMT_COLORS.forEach { c ->
                        val on = s.goalAmtColor == c
                        Box(Modifier.size(36.dp).clip(CircleShape).background(p.cat(c)).then(if (on) Modifier.border(3.dp, p.text, CircleShape) else Modifier)
                            .tap { set { it.copy(goalAmtColor = c) } }.semanticsLabel(if (c == GOAL_GOLD) tr("Gold") else tr("Colour")))
                    }
                    val own = s.goalAmtColor == 0L
                    Box(Modifier.weight(1f).heightIn(min = 36.dp).clip(RoundedCornerShape(99.dp)).background(if (own) p.accSoft else p.surface2).tap { set { it.copy(goalAmtColor = 0L) } }, contentAlignment = Alignment.Center) {
                        EvenText(tr("Each goal's"), color = if (own) p.acc else p.text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
            Gap(16.dp)
            // The Budget bar when recurring payments count in the limit (14 Dec pick 1B, with the user's note: colours to pick).
            EvenText(tr("Budget bar"), color = p.text, fontSize = 16.sp, fontWeight = FontWeight.Medium, modifier = Modifier.found(tr("Budget bar")))
            EvenText(tr("When recurring payments count in your limit, the bar shows them apart from everyday spending."), color = p.muted, fontSize = 12.sp)
            Gap(10.dp)
            SplitBar(BAR_SAMPLE, s, 0.4f)
            Gap(12.dp)
            BarColourRow(tr("Recurring"), BAR_COLORS, s.barRecColor.takeIf { it != 0L } ?: app.simplewallet.core.BAR_REC_DEFAULT) { c -> set { it.copy(barRecColor = c) } }
            Gap(8.dp)
            BarColourRow(tr("Everyday"), listOf(0L) + BAR_COLORS, s.barSpentColor) { c -> set { it.copy(barSpentColor = c) } }
            Gap(16.dp)
            EvenText(tr("Over budget"), color = p.text, fontSize = 16.sp, fontWeight = FontWeight.Medium, modifier = Modifier.found(tr("Over budget")))
            Gap(10.dp)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                WarnColor.entries.forEach { v ->
                    ColourChoice(Money.format(-4500), p.warnColor(v), s.overColor == v, Modifier.weight(1f), warnName(v)) { set { it.copy(overColor = v) } }
                }
            }
            Gap(16.dp)
            EvenText(tr("Minus and card debt"), color = p.text, fontSize = 16.sp, fontWeight = FontWeight.Medium, modifier = Modifier.found(tr("Minus and card debt")))
            Gap(10.dp)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                WarnColor.entries.forEach { v ->
                    ColourChoice(Money.format(-32000), p.warnColor(v), s.minusColor == v, Modifier.weight(1f), tr(v.name.lowercase().replaceFirstChar { it.uppercase() })) { set { it.copy(minusColor = v) } }
                }
            }
            Gap(8.dp)
            QuickSwitch(tr("Coloured account icons"), s.colorAcctIcons, { look = if (look == "acctIcons") null else "acctIcons" }) { set { it.copy(colorAcctIcons = !it.colorAcctIcons) } }
            if (look == "acctIcons") LookDialog(vm, look) { look = null }
            EvenText(tr("On the account buttons, e.g. “From” on +. Off: grey."), color = p.muted, fontSize = 12.sp)
            Gap(8.dp)
            QuickSwitch(tr("Coloured category icons"), s.colorCatIcons, { look = if (look == "catIcons") null else "catIcons" }) { set { it.copy(colorCatIcons = !it.colorCatIcons) } }
            if (look == "catIcons") LookDialog(vm, look) { look = null }
            EvenText(tr("On the category buttons, e.g. in planned payments. Off: grey."), color = p.muted, fontSize = 12.sp)
            Gap(16.dp)
            TitleInfo(tr("Category icons")) { look = if (look == "catStyle") null else "catStyle" }
            if (look == "catStyle") LookDialog(vm, look) { look = null }
            Segmented(listOf(CatIconStyle.SOLID to tr("Solid"), CatIconStyle.PICTURE to tr("3D pictures")), s.catIconStyle, { v -> set { it.copy(catIconStyle = v) } })
            Gap(6.dp)
            EvenText(tr("Solid: shapes in each category's colour. 3D pictures: colourful pictures on a tile in that colour."), color = p.muted, fontSize = 12.sp)
            Gap(8.dp)
            ToggleRow(tr("See-through widgets"), tr("The home-screen widgets let your wallpaper show through."), s.widgetClear, { set { it.copy(widgetClear = !it.widgetClear) } })
        }

        SectionLabel(tr("Home and lists"))
        Card {
            NavRow(tr("Arrange Home"), sub = tr("The order of its parts, and which ones you see")) { ui.openPage(Page.ARRANGE) }
            Gap(6.dp)
            EvenText(tr("Hide single accounts from Home in each account. They still count in the total."), color = p.muted, fontSize = 12.sp)
            ToggleRow(tr("Show money owed to you"), tr("Off: hidden on Home and Money. Still one tap away, and counted when it arrives."), s.showOwed, { set { it.copy(showOwed = !it.showOwed) }; ui.owedPeek = false })
            Divider()
            Gap(12.dp)
            TitleInfo(tr("Coming up on Home")) { look = if (look == "coming") null else "coming" }
            if (look == "coming") LookDialog(vm, look) { look = null }
            Segmented(listOf(ComingStyle.TILES to tr("Tiles"), ComingStyle.COMPACT to tr("Compact"), ComingStyle.DATES to tr("Dates")), s.comingStyle, { v -> set { it.copy(comingStyle = v) } })
            Gap(16.dp)
            TitleInfo(tr("Recurring total")) { look = if (look == "rec") null else "rec" }
            if (look == "rec") LookDialog(vm, look) { look = null }
            Segmented(listOf(RecurringTotalStyle.TILES to tr("Tiles"), RecurringTotalStyle.SPLIT to tr("Split bar"), RecurringTotalStyle.DAYS30 to tr("30 days")), s.recurringTotalStyle, { v -> set { it.copy(recurringTotalStyle = v) } })
            Gap(16.dp)
            TitleInfo(tr("Money summary")) { look = if (look == "sum") null else "sum" }
            if (look == "sum") LookDialog(vm, look) { look = null }
            Segmented(listOf(MoneySummaryStyle.TILES to tr("Free, set aside, stocks"), MoneySummaryStyle.SPLIT to tr("By account")), s.moneySummaryStyle, { v -> set { it.copy(moneySummaryStyle = v) } })
            Gap(16.dp)
            TitleInfo(tr("Money lists")) { look = if (look == "list") null else "list" }
            if (look == "list") LookDialog(vm, look) { look = null }
            Segmented(listOf(MoneyListStyle.BUTTONS to tr("Buttons"), MoneyListStyle.TICK to tr("Tick off")), s.moneyListStyle, { v -> set { it.copy(moneyListStyle = v) } })
            Gap(6.dp)
            EvenText(tr("For planned payments and money coming to you."), color = p.muted, fontSize = 13.sp)
            Gap(16.dp)
            TitleInfo(tr("“Paid” button")) { look = if (look == "paid") null else "paid" }
            if (look == "paid") LookDialog(vm, look) { look = null }
            Segmented(listOf(PaidStyle.BRACKETS to tr("In brackets"), PaidStyle.TWO_LINES to tr("Two lines")), s.paidStyle, { v -> set { it.copy(paidStyle = v) } })
            Gap(6.dp)
            EvenText(tr("In a planned payment or money owed to you."), color = p.muted, fontSize = 13.sp)
            Gap(16.dp)
            EvenText(tr("Dates"), color = p.text, fontSize = 16.sp, fontWeight = FontWeight.Medium, modifier = Modifier.found(tr("Dates")))
            Gap(10.dp)
            val sample = java.time.LocalDate.of(vm.today.year, 12, 8)
            Segmented(listOf("dmy", "mdy", "name").map { it to shortDate(sample, style = it) }, Dates.of(s), { v -> set { it.copy(dateStyle = v) } })
            Gap(6.dp)
            EvenText(tr("Used in lists, Coming up, the calendar and reminders."), color = p.muted, fontSize = 13.sp)
            Gap(4.dp)
            val hiddenCount = d.hidden.size
            ToggleRow(tr("Show hidden items"), if (hiddenCount == 0) tr("Nothing is hidden. Hide single entries, planned payments or people from their row.") else tr("%1\$s hidden. They always count in your totals.", hiddenCount), ui.showHidden, { ui.showHidden = !ui.showHidden })
            ToggleRow(tr("Show account in Recent"), tr("Under each amount, e.g. “Account 1”"), s.recentAccount, { set { it.copy(recentAccount = !it.recentAccount) } })
        }

        SectionLabel(tr("When a screen starts fresh"))
        Card {
            ViewDefaults(s.views) { v -> vm.setSettings { it.copy(views = v) } }
        }
    }
}

/** The look previews (i) of Accounts & currency and Customise: every option drawn small, tap one to use it. */
@Composable
private fun LookDialog(vm: WalletViewModel, which: String?, onClose: () -> Unit) {
    val d = vm.data
    val s = d.settings
    fun set(change: (Settings) -> Settings) = vm.setLook(change)
    when (which) {
        "fx" -> LookPreviewDialog(tr("In lists, entries in another currency show"), listOf(FxStyle.BOTH to tr("Both amounts"), FxStyle.BADGE to tr("Small badge")), s.fxStyle, { v -> set { it.copy(fxStyle = v) } }, onClose) { DrawFxStyle(it) }
        "coming" -> LookPreviewDialog(tr("Coming up on Home"), listOf(ComingStyle.TILES to tr("Tiles"), ComingStyle.COMPACT to tr("Compact"), ComingStyle.DATES to tr("Dates")), s.comingStyle, { v -> set { it.copy(comingStyle = v) } }, onClose) { DrawComing(it) }
        "rec" -> LookPreviewDialog(tr("Recurring total"), listOf(RecurringTotalStyle.TILES to tr("Tiles"), RecurringTotalStyle.SPLIT to tr("Split bar"), RecurringTotalStyle.DAYS30 to tr("30 days")), s.recurringTotalStyle, { v -> set { it.copy(recurringTotalStyle = v) } }, onClose) { DrawRecurringTotal(it) }
        "sum" -> LookPreviewDialog(tr("Money summary"), listOf(MoneySummaryStyle.TILES to tr("Free, set aside, stocks"), MoneySummaryStyle.SPLIT to tr("By account")), s.moneySummaryStyle, { v -> set { it.copy(moneySummaryStyle = v) } }, onClose) { DrawMoneySummary(it) }
        "list" -> LookPreviewDialog(tr("Money lists"), listOf(MoneyListStyle.BUTTONS to tr("Buttons"), MoneyListStyle.TICK to tr("Tick off")), s.moneyListStyle, { v -> set { it.copy(moneyListStyle = v) } }, onClose) { DrawMoneyList(it) }
        "calcTravel" -> LookPreviewDialog(tr("Button on Travel card"), listOf(false to tr("Off"), true to tr("On")), s.calcTravel, { v -> set { it.copy(calcTravel = v) } }, onClose) { DrawCalcTravel(it) }
        "acctIcons" -> LookPreviewDialog(tr("Coloured account icons"), listOf(false to tr("Off"), true to tr("On")), s.colorAcctIcons, { v -> set { it.copy(colorAcctIcons = v) } }, onClose) { on ->
            d.accounts.filter { !it.archived }.take(4).forEach { a -> MiniChip(a.icon, a.name, if (on) P.accountColor(d, a.id) else P.muted) } }
        "catIcons" -> LookPreviewDialog(tr("Coloured category icons"), listOf(false to tr("Off"), true to tr("On")), s.colorCatIcons, { v -> set { it.copy(colorCatIcons = v) } }, onClose) { on ->
            d.categories.filter { !it.isIncome }.take(4).forEach { c -> MiniChip(catIcon(c), c.name, if (on) P.cat(c.color) else P.muted) } }
        "catStyle" -> LookPreviewDialog(tr("Category icons"), listOf(CatIconStyle.SOLID to tr("Solid"), CatIconStyle.PICTURE to tr("3D pictures")), s.catIconStyle, { v -> set { it.copy(catIconStyle = v) } }, onClose) { v ->
            androidx.compose.runtime.CompositionLocalProvider(LocalCatIconStyle provides v) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    d.categories.filter { !it.isIncome }.take(4).forEach { c -> P.cat(c.color).let { col -> Chip(catIcon(c), col.copy(alpha = if (P.dark) 0.18f else 0.12f), col, 30.dp, 15.dp, 9.dp) } }
                }
            }
        }
        "calcHome" -> LookPreviewDialog(tr("Button on Home"), listOf(false to tr("Off"), true to tr("On")), s.calcHome, { v -> set { it.copy(calcHome = v) } }, onClose) { DrawCalcHome(it) }
        "paid" -> LookPreviewDialog(tr("“Paid” button"), listOf(PaidStyle.BRACKETS to tr("In brackets"), PaidStyle.TWO_LINES to tr("Two lines")), s.paidStyle, { v -> set { it.copy(paidStyle = v) } }, onClose) { DrawPaid(it) }
    }
}

/** Settings › Backup & about: backups, safety copies, Delete all data, updates, Help and the version. */
@Composable
fun SettingsBackupPage(vm: WalletViewModel, ui: Ui, fmt: Fmt) {
    val p = P
    val d = vm.data
    val s = d.settings
    val ctx = LocalContext.current
    fun set(change: (Settings) -> Settings) = vm.setSettings(change)
    // The picked backup's text and, for a locked file, when it was made.
    var pendingImport by remember { mutableStateOf<Pair<String, String?>?>(null) }
    var locked by remember { mutableStateOf(app.simplewallet.BackupLockStore.isOn(ctx)) }
    var safetyList by remember { mutableStateOf(false) }
    var deleteAsk by remember { mutableStateOf(false) }
    val importer = rememberBackupPicker(vm) { text, made -> pendingImport = text to made }
    // Older Android can't write to Downloads directly, so it asks where to save instead.
    val saver = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) vm.showToast(if (vm.saveTo(uri)) tr("Backup saved") else tr("Couldn't save the backup"))
    }
    // "Back up by itself": Android's folder picker; the app keeps the right to write there.
    val folderPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) { vm.useBackupFolder(uri); (ctx as? app.simplewallet.MainActivity)?.reminders() }
    }
    fun pickFolder() { vm.lock.openingOwnScreen(); folderPicker.launch(null) }
    var exportOpen by remember { mutableStateOf(false) }
    if (exportOpen) ExportSheet(vm, fmt) { exportOpen = false }
    SettingsPage(tr("Backup & about"), ui) {
        // "Check my data": what looks off in the money, each with a one-tap repair (the same list as Home's card).
        HealthSettingsCard(vm, ui, fmt)
        // 0 = everything, 1 = balances + this month's entries, 2 = balances only.
        val scope = if (s.backupHistory) 0 else if (s.backupMonth) 1 else 2
        SectionLabel(tr("Backup"))
        BackupLockCard(vm, locked) { locked = it }
        Card(padding = 0.dp) {
            Column(Modifier.padding(horizontal = 16.dp)) {
                ToggleRow(tr("Back up by itself"), if (locked) tr("Weekly, locked with your password, to a folder you pick. Pick a synced folder (Nextcloud, Drive) and it leaves the phone.") else tr("Weekly, to a folder you pick. Pick a synced folder (Nextcloud, Drive) and it leaves the phone."), s.autoBackupOn, {
                    when {
                        s.autoBackupOn -> vm.stopAutoBackup()
                        app.simplewallet.AutoBackupFolder.canWrite(ctx, s.autoBackupUri) -> {
                            set { it.copy(autoBackupOn = true) }
                            (ctx as? app.simplewallet.MainActivity)?.reminders()
                            if (app.simplewallet.AutoBackupFolder.due(ctx, vm.data, vm.today)) vm.runAutoBackup(showResult = false)
                        }
                        else -> pickFolder()
                    }
                })
                if (s.autoBackupOn && s.autoBackupUri != null) {
                    val st = vm.autoBackup
                    Divider()
                    Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        LineIcon(if (st.failed) "close" else "check", if (st.failed) p.warn else p.pos, 18.dp)
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(s.autoBackupFolder?.takeIf { it.isNotBlank() } ?: tr("Picked folder"), color = p.text, fontSize = 15.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            EvenText(autoBackupLine(st, vm.today), color = if (st.failed) p.warn else p.muted, fontSize = 12.sp)
                        }
                        TextButtonSmall(tr("Change")) { pickFolder() }
                    }
                }
                Divider()
                // Android's own backup: the app allows it; whether it is on can only be read on older Android.
                EvenText(when (app.simplewallet.AutoBackupFolder.androidBackupOn(ctx)) {
                    true -> tr("Android backup is on: Google also keeps a copy of wallet.json.")
                    false -> tr("Android backup is off on this phone: only your own backup files keep your data.")
                    null -> tr("Android backup: the app can't see if it's on. When it is (Android settings › Google › Backup), Google also keeps a copy of wallet.json.")
                }, color = p.muted, fontSize = 12.sp, lineHeight = 16.sp, modifier = Modifier.padding(vertical = 12.dp))
            }
        }
        Card {
            EvenText(tr("Backups include"), color = p.text, fontSize = 16.sp, fontWeight = FontWeight.Medium, modifier = Modifier.found(tr("Backups include")))
            Gap(8.dp)
            Segmented(listOf(0 to tr("Everything"), 1 to tr("This month"), 2 to tr("Balances")), scope, { v -> set { it.copy(backupHistory = v == 0, backupMonth = v != 2) } }, fitLabels = true)
            Gap(6.dp)
            Text(when (scope) {
                0 -> tr("Everything: all your entries, accounts, goals and settings.")
                1 -> tr("Balances, setup, open items and this month's entries; older entries are left out.")
                else -> tr("Balances, accounts, recurring, upcoming items and settings, but not what you bought.")
            }, color = p.muted, fontSize = 12.sp)
            Gap(8.dp)
            Divider()
            // Audit 4 pick 19A: receipt photos in backups can be switched off (on by default).
            ToggleRow(tr("Receipt photos in backups"), if (s.backupReceipts) tr("Backups carry your receipt photos, so a restore brings them back. Files get bigger.") else tr("Backups are smaller; receipt photos stay only on this phone."),
                s.backupReceipts, { set { it.copy(backupReceipts = !it.backupReceipts) } })
            Divider()
            NavRow(tr("Back up"), sub = if (s.backupHistory) tr("Saves a file with everything to your Downloads folder") else tr("Saves a file without your history to your Downloads folder")) {
                val name = vm.saveToDownloads()
                if (name != null) vm.showToast(tr("Saved to Downloads · %1\$s", name))
                else { vm.lock.openingOwnScreen(); saver.launch(app.simplewallet.BackupLockStore.fileName(ctx, "simplewallet-backup-${java.time.LocalDate.now()}")) }
            }
            Divider()
            NavRow(tr("Save backup elsewhere"), sub = tr("Pick a folder or drive yourself")) {
                vm.lock.openingOwnScreen()
                saver.launch(app.simplewallet.BackupLockStore.fileName(ctx, "simplewallet-backup-${java.time.LocalDate.now()}"))
            }
            Divider()
            NavRow(tr("Send a backup"), sub = tr("Share the file to Drive, mail or a chat")) {
                val f = try { vm.exportFile() } catch (e: Exception) { null }
                if (f == null) { vm.showToast(tr("Couldn't save the backup")); return@NavRow }
                val uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".files", f)
                val send = Intent(Intent.ACTION_SEND).setType("application/json").putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                vm.lock.openingOwnScreen()
                // Counts as backed up only when an app is picked (cancelling the sheet doesn't).
                val picked = android.app.PendingIntent.getBroadcast(ctx, 71, Intent(ctx, app.simplewallet.BackupSharedReceiver::class.java),
                    android.app.PendingIntent.FLAG_UPDATE_CURRENT or (if (android.os.Build.VERSION.SDK_INT >= 31) android.app.PendingIntent.FLAG_MUTABLE else 0))
                ctx.startActivity(Intent.createChooser(send, tr("Back up SimpleWallet"), picked.intentSender))
            }
            Divider()
            NavRow(tr("Restore a backup"), sub = tr("Replaces what's in the app now")) { importer() }
            Gap(4.dp)
            val lastDay = lastBackupDay(s)
            EvenText(lastDay?.let { ld -> java.time.temporal.ChronoUnit.DAYS.between(ld, vm.today).let { n -> if (n <= 0) tr("Last backup: today") else if (n == 1L) tr("Last backup: yesterday") else tr("Last backup: %1\$s days ago", n) } } ?: tr("Last backup: none yet"),
                color = p.muted, fontSize = 13.sp)
            Gap(16.dp)
            EvenText(tr("Remind me to back up"), color = p.text, fontSize = 16.sp, fontWeight = FontWeight.Medium, modifier = Modifier.found(tr("Remind me to back up")))
            Gap(8.dp)
            Segmented(listOf(0 to tr("Off"), 7 to tr("Weekly"), 30 to tr("Monthly")), s.backupRemind, { v -> set { it.copy(backupRemind = v) } }, fitLabels = true)
        }

        // Export to Excel / CSV / PDF (14 Dec pick 3A). Bank import and notifications moved to Accounts & currency (audit 4 pick 23A).
        SectionLabel(tr("Export"))
        Card(padding = 0.dp) {
            Column(Modifier.padding(horizontal = 16.dp)) {
                NavRow(tr("Export entries"), sub = tr("Excel, CSV or a PDF report")) { exportOpen = true }
            }
        }
        // Safety copies: made by themselves inside the app.
        Card {
            ToggleRow(tr("Safety copies on this phone"), tr("Made by themselves, kept inside the app. Delete all data never removes them."), s.safetyOn, { set { it.copy(safetyOn = !it.safetyOn) } })
            if (s.safetyOn) {
                EvenText(tr("How often"), color = p.text, fontSize = 15.sp, fontWeight = FontWeight.Medium, modifier = Modifier.found(tr("How often")))
                Gap(8.dp)
                Segmented(listOf(1 to tr("Daily"), 7 to tr("Weekly"), 30 to tr("Monthly")), s.safetyEvery, { v -> set { it.copy(safetyEvery = v) } }, fitLabels = true)
                Gap(12.dp)
                EvenText(tr("Keep"), color = p.text, fontSize = 15.sp, fontWeight = FontWeight.Medium, modifier = Modifier.found(tr("Keep")))
                Gap(8.dp)
                Segmented(listOf(3, 7, 14, 30).map { it to it.toString() }, s.safetyKeep, { v -> set { it.copy(safetyKeep = v) } })
                Gap(12.dp)
                EvenText(tr("What"), color = p.text, fontSize = 15.sp, fontWeight = FontWeight.Medium, modifier = Modifier.found(tr("What")))
                Gap(8.dp)
                Segmented(listOf(0 to tr("Everything"), 1 to tr("This month"), 2 to tr("Balances")), s.safetyScope, { v -> set { it.copy(safetyScope = v) } }, fitLabels = true)
                Gap(4.dp)
            }
            val copies = remember(safetyList, d) { vm.safetyCopies() }
            if (copies.isNotEmpty()) NavRow(tr("Restore an earlier copy"), "${copies.size}", tr("Picks one of the safety copies")) { safetyList = true }
        }

        Card(padding = 0.dp) {
            Column(Modifier.padding(horizontal = 16.dp)) {
                val gone = app.simplewallet.core.Trash.prune(d, vm.today).trash.size
                NavRow(tr("Recently deleted"), if (gone > 0) "$gone" else "", tr("Kept for 30 days")) { ui.page = Page.TRASH }
                Divider()
                NavRow(tr("Delete all data"), sub = tr("Empties the app. Backup files and safety copies stay."), valueColor = p.over) { deleteAsk = true }
            }
        }
        if (safetyList) androidx.compose.material3.AlertDialog(
            onDismissRequest = { safetyList = false },
            title = { EvenText(tr("Restore an earlier copy")) },
            text = {
                Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
                    EvenText(tr("What's in the app now is kept as a copy first."), color = p.muted, fontSize = 13.sp)
                    vm.safetyCopies().forEach { f ->
                        val n = f.name.removePrefix("copy-").removeSuffix(".json")
                        val day = runCatching { java.time.LocalDate.parse(n.take(10)) }.getOrNull()
                        val time = n.drop(11).take(4).let { if (it.length == 4) it.take(2) + ":" + it.drop(2) else "" }
                        val tag = when { n.contains("_before-restore") -> tr(" · before a restore"); n.contains("_before-delete") -> tr(" · before Delete all data"); n.contains("_before-update") -> tr(" · before an update"); else -> "" }
                        Row(Modifier.fillMaxWidth().tap {
                            safetyList = false
                            vm.ask(tr("Restore this copy?"), tr("Replaces what's in the app now. A copy of it is kept first."), tr("Restore"), danger = false) {
                                if (!vm.restoreSafety(f)) vm.showToast(tr("This copy couldn't be read"))
                            }
                        }.padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text((day?.let { dateText(it, vm.today) } ?: n) + " " + time + tag, color = p.text, fontSize = 15.sp, modifier = Modifier.weight(1f))
                            Text("${(f.length() + 1023) / 1024} KB", color = p.muted, fontSize = 13.sp)
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = { TextButtonSmall(tr("Close"), p.muted) { safetyList = false } },
            containerColor = p.surface
        )
        if (deleteAsk) {
            var typed by remember { mutableStateOf("") }
            val word = tr("DELETE")
            androidx.compose.material3.AlertDialog(
                onDismissRequest = { deleteAsk = false },
                title = { EvenText(tr("Delete all data?")) },
                text = {
                    Column(Modifier.verticalScroll(androidx.compose.foundation.rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        EvenText(tr("Removes every account, entry and setting from the app. Your backup files and safety copies are not deleted, so you can restore them."), color = p.text, fontSize = 14.sp)
                        InputField(typed, { typed = it }, tr("Type %1\$s", word), bg = p.surface)
                    }
                },
                confirmButton = { TextButtonSmall(tr("Delete"), if (typed.trim().equals(word, ignoreCase = true)) p.over else p.muted) {
                    if (typed.trim().equals(word, ignoreCase = true)) { deleteAsk = false; vm.deleteAll() }
                } },
                dismissButton = { TextButtonSmall(tr("Cancel"), p.muted) { deleteAsk = false } },
                containerColor = p.surface
            )
        }

        val version = appVersion(ctx)
        SectionLabel(tr("About"))
        Card {
            EvenText(tr("Kept in this app on your phone and in the backup files you make. Android's backup to your Google account can copy it too (encrypted with your screen lock). Your PIN is never in it."), color = p.muted, fontSize = 13.sp)
            Gap(10.dp)
            Divider()
            Gap(4.dp)
            UpdateRow(vm, version)
            Gap(4.dp)
            Divider()
            NavRow(tr("Help"), sub = tr("How things work, and the tour again")) { ui.openPage(Page.HELP) }
            Divider()
            Gap(14.dp)
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("SimpleWallet", color = p.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                Gap(2.dp)
                Text(tr("Version %1\$s", version), color = p.muted, fontSize = 12.sp)
                Gap(6.dp)
                Text(tr("Made by patschgo"), color = p.acc, fontSize = 13.sp, fontWeight = FontWeight.Medium)
            }
            Gap(6.dp)
        }
    }

    val picked = pendingImport
    if (picked != null) RestoreDialog(vm, fmt, picked.first, picked.second) { pendingImport = null }
}

private val SETTINGS_ICONS get() = mapOf(
    tr("Show money owed to you") to "user", tr("Favourite currencies on +") to "cash", tr("Go online for rates and prices") to "repeat", tr("Update rates now") to "down", tr("Exchange rates") to "repeat", tr("Also for recurring payments") to "repeat", tr("Show account in Recent") to "eye",
    tr("Monthly budget") to "nav_budget", tr("Count recurring payments in my limit") to "repeat", tr("Monthly savings goal") to "piggy", tr("Categories") to "grid", tr("Accounts") to "bank",
    tr("Recurring") to "repeat", tr("Hide amounts") to "eyeOff",
    tr("+ opens on the type you used last") to "repeat", tr("Recurring payments in the Budget tab") to "nav_budget",
    tr("Recognise category from text") to "sparkle", tr("Learned words") to "book", tr("Coloured account icons") to "card", tr("Coloured category icons") to "grid", tr("Show hidden items") to "eye",
    tr("Include history in backups") to "eye", tr("Back up by itself") to "repeat", tr("Remember where I was") to "undo", tr("Customise…") to "adjust", tr("Help") to "book", tr("Back up") to "down", tr("Save backup elsewhere") to "move", tr("Send a backup") to "share", tr("Restore a backup") to "up", tr("Lock backups with a password") to "lock", tr("Change backup password") to "key"
)

/** One choice of the money in/out colour: the sample amount in that colour. */
/** Android blocks this app's notifications: says so, with a button that asks again or opens the right settings page. */
@Composable
private fun NotifyOff(onAllow: () -> Unit) {
    val p = P
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        EvenText(tr("Notifications are off for SimpleWallet."), color = p.warn, fontSize = 13.sp, modifier = Modifier.weight(1f))
        TextButtonSmall(tr("Allow"), onClick = onAllow)
    }
}

/** A switch with an (i) that previews what it adds. */
@Composable
private fun QuickSwitch(label: String, on: Boolean, onInfo: () -> Unit, onFlip: () -> Unit) {
    Row(Modifier.fillMaxWidth().tap(onFlip).padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f)) { TitleInfo(label, onInfo) }
        Switch(on)
    }
}

/** Own colours for goal amounts: gold (default) first. */
/** Colours for the parts of the Budget bar; 0 in the everyday row is grey. */
private val BAR_COLORS = listOf(app.simplewallet.core.BAR_REC_DEFAULT, 0xFFDB2777L, 0xFF0284C7L, 0xFF0D9488L, 0xFFEA580CL, 0xFFCA8A04L)

/** A sample month for the bar preview: 300 recurring paid, 100 still due, 200 everyday, of 1.000. */
private val BAR_SAMPLE = app.simplewallet.core.Ledger.MonthStats(
    month = java.time.YearMonth.of(2026, 1), spentCents = 20_000, limitCents = 100_000, incomeCents = 0, savedCents = 0, billsCents = 0,
    byCategory = emptyList(), txCount = 0, recurringCents = 30_000, recurringDueCents = 10_000, countsRecurring = true
)

/** One row of colour dots for a part of the Budget bar. */
@Composable
private fun BarColourRow(label: String, colors: List<Long>, picked: Long, onPick: (Long) -> Unit) {
    val p = P
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = p.text, fontSize = 14.sp, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
        colors.forEach { c ->
            val on = picked == c
            Box(Modifier.size(32.dp).clip(CircleShape).background(if (c == 0L) p.muted else p.cat(c)).then(if (on) Modifier.border(3.dp, p.text, CircleShape) else Modifier)
                .tap { onPick(c) }.semanticsLabel(if (c == 0L) tr("Grey") else tr("Colour")))
        }
    }
}

private val GOAL_AMT_COLORS = listOf(GOAL_GOLD, 0xFFF472B6L, 0xFF4ADE80L, 0xFF60A5FAL, 0xFFA78BFAL)

@Composable
private fun ColourChoice(sample: String, color: Color, on: Boolean, modifier: Modifier, name: String, onClick: () -> Unit) {
    val p = P
    Box(
        modifier.heightIn(min = 48.dp).clip(RoundedCornerShape(12.dp)).background(p.surface2)
            .then(if (on) Modifier.border(2.dp, color, RoundedCornerShape(12.dp)) else Modifier)
            .tap(onClick).semanticsLabel(name),
        contentAlignment = Alignment.Center
    ) { Text(sample, style = num(15.sp, FontWeight.Bold, color)) }
}

/**
 * Opens the file picker for a backup and hands its text on; a file that can't be read shows a message. A locked
 * file first asks for its password or recovery key; then [onText] gets the opened text and when it was made.
 */
/** The biggest backup file the app opens: room for hundreds of receipt photos. */
private const val MAX_BACKUP_BYTES = 300_000_000

@Composable
fun rememberBackupPicker(vm: WalletViewModel, onText: (String, String?) -> Unit): () -> Unit {
    val ctx = LocalContext.current
    var lockedFile by remember { mutableStateOf<String?>(null) }
    lockedFile?.let { f -> UnlockBackupDialog(f, { text -> lockedFile = null; onText(text, app.simplewallet.core.BackupLock.made(f) ?: "") }, { lockedFile = null }) }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            // Read off the main thread: a backup with many receipt photos can be large (audit 4 pick 19A, SEC-002).
            // Only a file far beyond any backup (or one the phone has no memory for) is refused.
            val text = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                try { ctx.contentResolver.openInputStream(uri)?.use { input ->
                    val out = java.io.ByteArrayOutputStream()
                    val buf = ByteArray(64 * 1024)
                    while (out.size() <= MAX_BACKUP_BYTES) { val n = input.read(buf); if (n < 0) break; out.write(buf, 0, n) }
                    if (out.size() > MAX_BACKUP_BYTES) null else out.toString("UTF-8")
                } } catch (e: Exception) { null } catch (e: OutOfMemoryError) { null }
            }
            when {
                text == null -> vm.showToast(tr("Couldn't read that file"))
                app.simplewallet.core.BackupLock.isLocked(text) -> lockedFile = text
                else -> onText(text, null)
            }
        }
    }
    return { vm.lock.openingOwnScreen(); launcher.launch(arrayOf("application/json", "text/plain", "*/*")) }
}

/** "Restore this backup?" with what is in it; [text] is the open (unlocked) file. */
@Composable
internal fun RestoreDialog(vm: WalletViewModel, fmt: Fmt, text: String, made: String?, onClose: () -> Unit) = AlertDialog(
    onDismissRequest = onClose,
    title = { EvenText(tr("Restore this backup?")) },
    text = {
        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            BackupPreviewBox(vm, text, made, fmt)
            EvenText(tr("Everything in the app now is replaced by the backup. You can undo right after."))
        }
    },
    confirmButton = { TextButtonSmall(tr("Restore"), P.acc) { if (!vm.importText(text)) vm.showToast(tr("That file isn't a SimpleWallet backup")); onClose() } },
    dismissButton = { TextButtonSmall(tr("Cancel"), P.muted) { onClose() } },
    containerColor = P.surface
)

/** Opens a file shared into the app (25 Dec pick 23A), once the app is unlocked: bank import, receipt photo or backup. */
@Composable
internal fun SharedFileHost(vm: WalletViewModel, ui: Ui, fmt: Fmt) {
    val ctx = LocalContext.current
    var bank by remember { mutableStateOf<String?>(null) }
    var backup by remember { mutableStateOf<Pair<String, String?>?>(null) }
    var locked by remember { mutableStateOf<String?>(null) }
    val uri = app.simplewallet.Shared.pending
    androidx.compose.runtime.LaunchedEffect(uri) {
        if (uri == null) return@LaunchedEffect
        when (val w = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { app.simplewallet.Shared.read(ctx, uri) }) {
            is app.simplewallet.Shared.What.Photo ->
                if ((ui.entry as? Entry.New)?.draft == true) vm.showToast(tr("Finish or close the half-typed entry first"))
                else ui.entry = Entry.New(kind = app.simplewallet.core.TxKind.OUT, photo = w.name)
            is app.simplewallet.Shared.What.Bank -> bank = w.text
            is app.simplewallet.Shared.What.Backup -> backup = w.text to null
            is app.simplewallet.Shared.What.LockedBackup -> locked = w.text
            app.simplewallet.Shared.What.Unreadable -> vm.showToast(tr("Couldn't read that file"))
        }
        app.simplewallet.Shared.pending = null
    }
    bank?.let { t -> ImportSheet(vm, fmt, t) { bank = null } }
    locked?.let { t -> UnlockBackupDialog(t, { open -> locked = null; backup = open to (app.simplewallet.core.BackupLock.made(t) ?: "") }, { locked = null }) }
    backup?.let { (t, made) -> RestoreDialog(vm, fmt, t, made) { backup = null } }
}

private fun warnName(v: WarnColor): String = when (v) {
    WarnColor.PLAIN -> tr("Plain"); WarnColor.GREY -> tr("Grey"); WarnColor.RED -> tr("Red")
}

private fun inName(v: InColor): String = when (v) { InColor.PLAIN -> tr("Plain"); InColor.GREY -> tr("Grey"); InColor.GREEN -> tr("Green") }
private fun outName(v: OutColor): String = when (v) { OutColor.PLAIN -> tr("Plain"); OutColor.GREY -> tr("Grey"); OutColor.RED -> tr("Red") }

/** "Check for updates": checks only when tapped, downloads in the app, then installs it (Android 12+: no extra tap). */
@Composable
private fun UpdateRow(vm: WalletViewModel, version: String) {
    val p = P
    val ctx = LocalContext.current
    val u = vm.updater
    fun mb(b: Long) = String.format(java.util.Locale.GERMANY, "%.1f", b / 1_048_576.0)
    val install = { u.install(ctx) }
    when (val s = u.state) {
        app.simplewallet.UpdateState.Idle -> UpdLine(tr("Check for updates"), tr("You have %1\$s", version), tr("Check")) { u.check() }
        app.simplewallet.UpdateState.Checking -> UpdLine(tr("Checking…"), tr("You have %1\$s", version), null)
        app.simplewallet.UpdateState.UpToDate -> UpdLine(tr("You have the newest version"), tr("Checked just now"), tr("Check")) { u.check() }
        is app.simplewallet.UpdateState.Available -> UpdLine(tr("%1\$s is ready", s.version), tr("You have %1\$s · %2\$s MB · your data stays", version, mb(s.size)), tr("Install"), filled = true) { u.download(install) }
        is app.simplewallet.UpdateState.Downloading -> Column(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                EvenText(tr("Downloading %1\$s…", s.version), color = p.text, fontSize = 16.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                TextButtonSmall(tr("Cancel")) { u.cancel() }
            }
            val frac = if (s.total > 0) (s.done.toFloat() / s.total).coerceIn(0f, 1f) else 0f
            Box(Modifier.fillMaxWidth().height(6.dp).clip(CircleShape).background(p.surface2)) {
                Box(Modifier.fillMaxWidth(frac).height(6.dp).clip(CircleShape).background(p.acc))
            }
            Gap(6.dp)
            EvenText(tr("%1\$s of %2\$s MB", mb(s.done), mb(s.total)), color = p.muted, fontSize = 12.sp)
        }
        is app.simplewallet.UpdateState.Ready -> UpdLine(tr("%1\$s downloaded", s.version), tr("Your data stays."), tr("Install"), filled = true, onClick = install)
        is app.simplewallet.UpdateState.Installing -> UpdLine(tr("Installing %1\$s…", s.version), tr("The app closes for a moment. Your data stays."), null)
        is app.simplewallet.UpdateState.NeedsPermission -> UpdLine(tr("Allow installs first"), tr("Turn on “Allow from this source” for SimpleWallet, come back and tap Install. Only needed once."), tr("Install"), filled = true, onClick = install)
        is app.simplewallet.UpdateState.Failed -> UpdLine(if (s.download) tr("Download didn't finish") else tr("Couldn't check"), tr("Are you online? Try again."), tr("Try again")) { u.check() }
    }
}

@Composable
private fun UpdLine(title: String, sub: String?, button: String?, filled: Boolean = false, onClick: () -> Unit = {}) {
    val p = P
    Row(Modifier.found(title).fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            EvenText(title, color = p.text, fontSize = 16.sp, fontWeight = FontWeight.Medium)
            if (sub != null) EvenText(sub, color = p.muted, fontSize = 12.sp)
        }
        if (button != null) Box(
            Modifier.heightIn(min = 48.dp).clip(RoundedCornerShape(12.dp))
                .then(if (filled) Modifier.background(p.acc) else Modifier.border(1.5.dp, p.line, RoundedCornerShape(12.dp)))
                .tap(onClick).padding(horizontal = 16.dp),
            contentAlignment = Alignment.Center
        ) { Text(button, color = if (filled) p.accInk else p.acc, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, textAlign = androidx.compose.ui.text.style.TextAlign.Center) }
    }
}

/** A small chip with an icon, for the coloured-icons previews. */
@Composable
private fun MiniChip(icon: String, name: String, iconColor: Color) {
    val p = P
    Row(Modifier.clip(CircleShape).border(1.dp, p.line, CircleShape).padding(horizontal = 7.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        LineIcon(icon, iconColor, 12.dp)
        Text(name, color = p.muted, fontSize = 10.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
    }
}

/** "9:00", the way the app's language writes it. */
internal fun clockText(minutes: Int): String =
    java.time.LocalTime.of(minutes / 60, minutes % 60).format(java.time.format.DateTimeFormatter.ofLocalizedTime(java.time.format.FormatStyle.SHORT).withLocale(appLocale()))

/** What time the reminders come (25 Dec pick 37A): three usual times, or any other. */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
private fun RemindTime(at: Int, onPick: (Int) -> Unit) {
    val p = P
    var picking by remember { mutableStateOf(false) }
    val usual = listOf(540, 720, 1080)
    EvenText(tr("What time"), color = p.text, fontSize = 16.sp, fontWeight = FontWeight.Medium, modifier = Modifier.found(tr("What time")))
    Gap(8.dp)
    Segmented(usual.map { it to clockText(it) } + (-1 to if (at in usual) trAs("remind.other", "Other") else clockText(at)), if (at in usual) at else -1, { if (it < 0) picking = true else onPick(it) }, fitLabels = true)
    if (!picking) return
    val st = androidx.compose.material3.rememberTimePickerState(at / 60, at % 60, android.text.format.DateFormat.is24HourFormat(LocalContext.current))
    androidx.compose.material3.AlertDialog(
        onDismissRequest = { picking = false },
        title = { EvenText(tr("When should reminders come?")) },
        text = { androidx.compose.material3.TimePicker(st) },
        confirmButton = { TextButtonSmall(tr("Save"), p.acc) { onPick(st.hour * 60 + st.minute); picking = false } },
        dismissButton = { TextButtonSmall(tr("Cancel"), p.muted) { picking = false } },
        containerColor = p.surface
    )
}
