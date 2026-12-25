package app.simplewallet.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.ui.graphics.luminance
import app.simplewallet.core.ComingStyle
import app.simplewallet.core.Coming
import app.simplewallet.core.Health
import app.simplewallet.core.UpcomingKind
import app.simplewallet.core.upcoming
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.simplewallet.WalletViewModel
import app.simplewallet.core.HomeShows
import app.simplewallet.core.Ledger
import app.simplewallet.core.LimitMode
import app.simplewallet.core.Money
import app.simplewallet.core.Ops
import app.simplewallet.core.Currency
import app.simplewallet.core.Tx
import app.simplewallet.core.TxKind
import java.time.YearMonth
import java.time.format.TextStyle
import java.util.Locale

/** The month on its own ("Grudzień"): Polish and others bend the name inside a date. */
fun monthName(m: YearMonth): String = m.month.getDisplayName(TextStyle.FULL_STANDALONE, appLocale()).let { n ->
    // Some phones answer with a number for the standalone form.
    if (n.any { it.isDigit() }) m.month.getDisplayName(TextStyle.FULL, appLocale()) else n
}

/** Entries newest first; hidden ones only when asked for. */
fun sortedTxs(l: Ledger, showHidden: Boolean): List<Tx> =
    l.booked.filter { (showHidden || "t:${it.id}" !in l.data.hidden) && !(it.kind == TxKind.GOAL && it.title == app.simplewallet.core.Goals.INTERNAL) }
        .sortedWith(compareByDescending<Tx> { it.date }.thenByDescending { it.id })

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun HomeScreen(vm: WalletViewModel, ui: Ui, fmt: Fmt) {
    val p = P
    val d = vm.data
    val l = vm.ledger
    val today = vm.today
    val s = d.settings
    val wrap = Ops.pendingWrapUp(d, today)
    // A goal entry in Recent opens its goal sheet with "This entry … · Undo it" (decision 8 A).
    var goalEntry by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf<Tx?>(null) }
    val all = sortedTxs(l, ui.showHidden)
    val q = ui.query.trim().lowercase()
    // Spending without a category counts as Other, like in Budget.
    fun catOf(t: app.simplewallet.core.Tx) = t.categoryId ?: if (t.kind == app.simplewallet.core.TxKind.OUT) "other" else null
    val rc = ui.recentCat.takeIf { ui.showAllRecent }
    val rt = ui.recentTag.takeIf { ui.showAllRecent }
    val filtered = if (ui.showAllRecent && (q.isNotEmpty() || rc != null || rt != null)) all.filter { t ->
        (rc == null || catOf(t) == rc) && (rt == null || t.tags.any { it.equals(rt, true) }) &&
        (q.isEmpty() || (t.title + " " + (l.category(t.categoryId)?.name ?: "") + " " + (l.account(t.accountId)?.name ?: "") + " " + t.memo + " " + t.tags.joinToString(" ")).lowercase().contains(q))
    } else all
    val shown = if (ui.showAllRecent) filtered else filtered.take(5)
    val hiddenTx = d.txs.count { "t:${it.id}" in d.hidden }

    // "Check my data": a card only when something in the data looks off.
    val health = rememberHealth(vm)
    val healthShown = Health.quiet(health, s.healthIgnored).isNotEmpty()

    // What you have: balance, notices, limit, accounts, Recent.
    val wide = isWideLayout()
    val havePane: LazyListScope.() -> Unit = {
        block {
            Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    if (s.homeShows != HomeShows.ACCOUNTS) {
                        EvenText(tr("Total balance"), color = p.muted, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                        fmt.big(l.total).let { t -> Box(Modifier.tap { ui.sum = SumAsk(app.simplewallet.core.Sums.Of.TOTAL) }) { FitLine(t, num(fitSize(t, 30.sp, 15), FontWeight.Medium, p.text)) } }
                        if (fmt.showing) Text("= " + fmt.main(l.total), color = p.muted, fontSize = 13.sp, maxLines = 1)
                        // Goal money is set aside inside its accounts, so it is already in the total (no extra line).
                    } else {
                        Text(monthName(YearMonth.from(today)), color = p.text, fontSize = 24.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
                if (s.calcHome) {
                    // Quick way to the currency calculator, switched on in Settings.
                    val cf = Currency.of(calcFromOf(s)).symbol
                    val ct = Currency.of(calcToOf(s)).symbol
                    Box(Modifier.touch48().clip(RoundedCornerShape(99.dp)).background(p.surface2).tap { ui.page = Page.CALC }.semanticsLabel(tr("Currency calculator")).padding(horizontal = 12.dp, vertical = 8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                            LineIcon("calc", p.text, 16.dp)
                            Text("$cf → $ct", color = p.text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                        }
                    }
                }
                IconButtonBox(if (s.hideAmounts) "eyeOff" else "eye", tr("Hide or show amounts"), tint = p.muted) {
                    vm.update { it.copy(settings = it.settings.copy(hideAmounts = !it.settings.hideAmounts)) }
                }
            }
        }
        // "Did Lohn arrive?": recurring payments with Ask me first that are due wait here until you say yes.
        if (app.simplewallet.core.AskFirst.toAsk(d, today).isNotEmpty()) block { AskFirstCards(vm, fmt) }
        // Two weeks before the last salary or payment (22 Dec pick 7A).
        if (app.simplewallet.core.Life.headsUp(d, today).isNotEmpty()) block { EndingCards(vm, ui, fmt) }
        // One account won't cover a bill in the next days (25 Dec pick 39A).
        val short = app.simplewallet.core.Shortage.toShow(l, today)
        if (short.isNotEmpty()) block { ShortageCard(vm, ui, fmt, short.first()) }
        // Lent until a day that has passed (25 Dec pick 45A), one at a time.
        app.simplewallet.core.People.lateToShow(l, today).firstOrNull()?.let { o -> block { LateCard(vm, fmt, o) } }
        // Payments read from your bank app's notifications (pick 11A), waiting for Add / Skip.
        if (s.bankNotifs) item { BankNotifCard(vm, fmt) }
        if (wrap != null) block { WrapUpCard(vm, wrap, fmt) }
        // Once, after the update that brought money-in categories: older received money was sorted by name.
        if (d.inSorted.isNotEmpty()) block { InSortedCard(vm, ui) }
        // A currency in use without a rate is counted 1:1 until one is set: say so.
        val missing = Ops.missingRates(d)
        if (missing.isNotEmpty()) block {
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(p.warnSoft).tap { ui.page = Page.RATES }.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                EvenText("⚠ " + (if (missing.size == 1) tr("No rate for %1\$s yet", curLabel(missing[0])) else tr("%1\$s currencies have no rate", missing.size)), color = p.warn, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                EvenText(tr("Set rates"), color = p.warn, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            }
        }
        if (healthShown) block { HealthHomeCard(vm, ui, fmt, health) }
        block { HeroCard(vm, ui, fmt) }
        if (s.homeShows != HomeShows.TOTAL) {
            val accts = d.accounts.filter { it.showOnHome && !it.archived }
            if (accts.isNotEmpty()) block {
                Row(Modifier.bleed(16.dp).horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    accts.forEach { a ->
                        val bal = l.shown(a.id)
                        // Tap: open the account. Hold: sort accounts.
                        // Small icon beside the name, card a bit wider so long names fit (14 Dec "less space" pick 3A).
                        Card(Modifier.width(160.dp).clip(RoundedCornerShape(20.dp)).combinedClickable(onClick = { ui.accountOpen = a.id }, onLongClick = { ui.page = Page.ACCOUNTS }), padding = 14.dp) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Chip(a.icon, p.surface2, p.text, 22.dp, 14.dp, 7.dp)
                                Text(a.name, color = p.muted, fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            Gap(6.dp)
                            val amt = fmt.acctShown(l, a)
                            FitLine(amt, num(fitSize(amt, 18.sp, 10), FontWeight.SemiBold, if (bal < 0) p.minus else p.text))
                            fmt.acctReal(l, a)?.let { Text(it, color = p.muted, fontSize = 12.sp, maxLines = 1, softWrap = false) }
                        }
                    }
                }
            }
        }
        // Cash entries still missing their bills, or with guessed ones to check (Settings › Cash bills on Home).
        // Under the total and account cards, above Recent (user ask 13 Dec).
        val unsure = if (s.cashBillsCard) app.simplewallet.core.Cash.unsure(d) else emptyList()
        if (unsure.isNotEmpty()) block { CashBillsHomeCard(vm, ui, unsure) }
        // Cash not counted for two weeks (pick 9A): a gentle nudge; Later hides it for a week.
        app.simplewallet.core.BalanceCheck.ask(d, today)?.let { a -> block { MatchCard(vm, ui, fmt, a) } }
        app.simplewallet.core.Cash.nudge(d, l, today)?.let { a -> block { CountNudgeCard(vm, ui, a) } }

        // ---- Recent ----
        block {
            Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                EvenText(tr("Recent"), color = p.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                if (filtered.size > 5 && !ui.showAllRecent) TextButtonSmall(tr("See all")) { ui.showAllRecent = true }
            }
        }
        if (ui.showAllRecent) block {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                InputField(ui.query, { ui.query = it }, tr("Search, e.g. Amazon or Fuel"), icon = "search", focus = true)
                // Only categories your entries use, most used first.
                val used = all.mapNotNull { catOf(it) }.groupingBy { it }.eachCount().entries.sortedByDescending { it.value }
                    .mapNotNull { (id, _) -> l.category(id) }
                if (used.size > 1) Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Pill(tr("All"), rc == null) { ui.recentCat = null }
                    used.forEach { c -> Pill(c.name, rc == c.id, catIcon(c), P.cat(c.color)) { ui.recentCat = if (rc == c.id) null else c.id } }
                }
                // Tags (pick 6A): tap one to list its entries and see what it adds up to.
                val tags = app.simplewallet.core.Tags.all(d)
                if (tags.isNotEmpty()) Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    tags.forEach { tg -> Pill(tg, rt.equals(tg, true), "tag") { ui.recentTag = if (rt.equals(tg, true)) null else tg } }
                }
                if (rt != null) EvenText(tr("%1\$s · %2\$s spent", rt, fmt.small(app.simplewallet.core.Tags.total(d, rt))), color = p.text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(horizontal = 4.dp))
            }
        }
        if (shown.isEmpty()) item {
            Card(Modifier.padding(top = 4.dp)) {
                Text(
                    when {
                        d.txs.isEmpty() -> tr("Nothing yet. Tap + to log what you spend.")
                        q.isNotEmpty() -> tr("Nothing matches “%1\$s”.", ui.query.trim())
                        rc != null -> tr("Nothing in %1\$s here.", l.category(rc)?.name ?: "")
                        else -> tr("Everything here is hidden.")
                    },
                    color = p.muted, fontSize = 14.sp
                )
            }
        }
        // Once (audit 4 pick 22A): holding an entry selects several; until "Got it" or the first long press.
        if (shown.size >= 2 && ui.selTx.isEmpty()) item(key = "holdHint") {
            val ctx = androidx.compose.ui.platform.LocalContext.current
            val prefs = remember { ctx.getSharedPreferences("hints", android.content.Context.MODE_PRIVATE) }
            var seen by remember { mutableStateOf(prefs.getBoolean("hold", false)) }
            if (!seen) Row(Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 4.dp).clip(RoundedCornerShape(14.dp)).background(p.accSoft).padding(start = 14.dp, end = 6.dp),
                verticalAlignment = Alignment.CenterVertically) {
                EvenText(tr("Hold an entry to select several"), color = p.acc, fontSize = 13.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                TextButtonSmall(tr("Got it")) { prefs.edit().putBoolean("hold", true).apply(); seen = true }
            }
        }
        // Each row is its own item so a long "Show all" list stays fast; together they look like one card.
        val footer = ui.showAllRecent || hiddenTx > 0
        itemsIndexed(shown, key = { _, t -> t.id }) { i, t ->
            val top = if (i == 0) 20.dp else 0.dp
            val bottom = if (i == shown.lastIndex && !(footer && shown.isNotEmpty())) 20.dp else 0.dp
            Box(
                Modifier.padding(top = if (i == 0) 4.dp else 0.dp)
                    .clip(RoundedCornerShape(topStart = top, topEnd = top, bottomStart = bottom, bottomEnd = bottom))
                    .background(p.surface).padding(horizontal = 16.dp)
            ) {
                Column {
                    val newDay = i == 0 || shown[i - 1].date != t.date
                    // The whole day's sum, unless the list is filtered or cut off in the middle of it.
                    if (newDay) DayHeader(dayLabel(t.date, today), l, if (ui.query.isBlank() && ui.recentCat == null && ui.recentTag == null) l.dayEntries(t.date) else shown.filter { it.date == t.date }, fmt, i == 0)
                    else Divider()
                    TxRowCompact(t, l, fmt, today, "t:${t.id}" in d.hidden, s.recentAccount, selected = t.id in ui.selTx, selecting = ui.selTx.isNotEmpty(), onLongClick = { selTap(vm, ui, t) }) { if (ui.selTx.isNotEmpty()) selTap(vm, ui, t) else if (t.kind != TxKind.GOAL) { ui.entry = Entry.Edit(t.id) } else { goalEntry = t } }
                }
            }
        }
        // "Show all" sits inside the card, small and centred, like "See all N" under Coming up.
        if (footer) item(key = "recent-footer") {
            Row(
                Modifier.fillMaxWidth().padding(top = if (shown.isEmpty()) 8.dp else 0.dp)
                    .clip(RoundedCornerShape(topStart = if (shown.isEmpty()) 20.dp else 0.dp, topEnd = if (shown.isEmpty()) 20.dp else 0.dp, bottomStart = 20.dp, bottomEnd = 20.dp))
                    .background(p.surface).padding(start = 8.dp, end = 8.dp, bottom = 6.dp),
                horizontalArrangement = Arrangement.Center
            ) {
                if (ui.showAllRecent) {
                    TextButtonSmall(tr("Show less")) {
                        ui.showAllRecent = !ui.showAllRecent; if (!ui.showAllRecent) { ui.query = ""; ui.recentCat = null; ui.recentTag = null }
                    }
                }
                if (hiddenTx > 0) {
                    TextButtonSmall(if (ui.showHidden) tr("Hide the %1\$s again", hiddenTx) else tr("%1\$s hidden · Show", hiddenTx), color = p.muted) { ui.showHidden = !ui.showHidden }
                }
            }
        }
    }
    // What's next: Coming up, recurring.
    val nextPane: LazyListScope.() -> Unit = {
        // ---- Coming up ----
        block { ComingUp(vm, ui, fmt) }
        // ---- This month in Budget (tablets and landscape only, where the right column has room) ----
        if (wide) block { MonthSummary(vm, ui, fmt) }
        // ---- Recurring ----
        block { RecurringSummary(vm, ui, fmt) }
    }
    val pad = PaddingValues(start = 16.dp, end = 16.dp, top = 0.dp, bottom = 24.dp)
    if (wide) {
        // Tablets and landscape: two columns side by side, each scrolling on its own.
        Row(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars)) {
            LazyColumn(Modifier.weight(1f).fillMaxHeight(), contentPadding = pad, content = havePane)
            LazyColumn(Modifier.weight(1f).fillMaxHeight(), contentPadding = pad, content = nextPane)
        }
    } else {
        // Phones: one list, the same order as always.
        LazyColumn(
            Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars),
            contentPadding = pad
        ) {
            havePane(this)
            nextPane(this)
        }
    }
    goalEntry?.let { t -> t.sourceId?.let { gid -> GoalSheet(vm, fmt, gid, entryId = t.id) { goalEntry = null } } }
}

/** A list item with the usual 16 dp gap above it. */
private fun LazyListScope.block(content: @Composable () -> Unit) {
    item { Box(Modifier.padding(top = 16.dp)) { content() } }
}

@Composable
private fun InSortedCard(vm: WalletViewModel, ui: Ui) {
    val p = P
    val d = vm.data
    val n = app.simplewallet.core.MoneyIn.sortedCount(d)
    Card {
        EvenText(tr("Received money now has categories"), color = p.text, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
        Gap(4.dp)
        EvenText(tr("%1\$s received entries got one from their names, like Tax refund → Tax back or Pizza Lena → Eating out (money back).", n),
            color = p.muted, fontSize = 13.sp, lineHeight = 18.sp)
        Gap(12.dp)
        ButtonRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SoftButton(tr("Undo"), Modifier.weight(1f)) { vm.update(tr("Put back as before")) { app.simplewallet.core.MoneyIn.undo(it) } }
            if (n > 0) SoftButton(tr("See them"), Modifier.weight(1f)) {
                ui.showEntries(EntryFilter(tr("Sorted received money"), txIds = d.inSorted.keys.mapNotNull { it.toLongOrNull() }.toSet()))
            }
            SoftButton(tr("Got it"), Modifier.weight(1f)) { vm.update { it.copy(inSorted = emptyMap()) } }
        }
    }
}

@Composable
private fun WrapUpCard(vm: WalletViewModel, w: Ops.WrapUp, fmt: Fmt) {
    val p = P
    val acct = vm.ledger.account(vm.data.settings.defaultAccountId)
    Card {
        EvenText(tr("%1\$s is done", monthName(w.month)), color = p.text, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
        // A payday month start: say which days the month ran (audit 4 pick 12B).
        val per = vm.ledger.period
        if (per.custom) EvenText(shortDate(per.start(w.month)) + " – " + shortDate(per.end(w.month)), color = p.muted, fontSize = 12.sp)
        Gap(4.dp)
        if (w.stats.limitCents > 0) LimitSum(w.stats, fmt) else SumLine(tr("Everyday spending"), fmt.small(w.stats.spentCents), p.text)
        Gap(4.dp)
        EvenText(tr("A new month has started: your limit is back to full. Balances and savings stay as they are."), color = p.muted, fontSize = 13.sp, lineHeight = 18.sp)
        Gap(12.dp)
        ButtonRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (w.canPutAside > 0 && acct != null) {
                // Equal buttons; the amount sits small under "Set aside".
                Column(Modifier.weight(1f).height(48.dp).clip(RoundedCornerShape(12.dp)).background(p.posSoft).tap {
                    vm.update(tr("%1\$s set aside in %2\$s", fmt.plain(w.canPutAside), acct.name)) { d -> Ops.applyWrapUp(d, w, vm.today) }
                }.padding(horizontal = 8.dp, vertical = 6.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                    FitLabel(tr("Set aside"), p.pos, 14.sp, FontWeight.SemiBold, extra = 0.dp)
                    Text(fmt.plain(w.canPutAside), color = p.pos, fontSize = 12.sp, fontWeight = FontWeight.Medium, maxLines = 1)
                }
            }
            SoftButton(if (w.canPutAside > 0) tr("Not now") else tr("Got it"), Modifier.weight(1f)) {
                vm.update { Ops.dismissWrapUp(it, vm.today) }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun HeroCard(vm: WalletViewModel, ui: Ui, fmt: Fmt) {
    val p = P
    val l = vm.ledger
    val today = vm.today
    val month = l.curMonth
    val st = l.monthStats(month)
    val pace = l.pace(today)
    val travel = vm.data.settings.travelMode
    // Travel mode with a trip budget: two buttons switch between the trip budget and the monthly one.
    val hasTrip = travel && vm.data.settings.tripBudgetOn && vm.data.settings.travelBudgetCents > 0
    var showMonth by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf(false) }
    val trip = hasTrip && !showMonth
    val tripBudget = if (trip) l.toMain(vm.data.settings.travelBudgetCents, l.tripCur) else 0L
    val over = if (trip) l.tripLeft < 0 else st.over
    val left = if (trip) l.tripLeft else st.leftCents
    val base = if (trip) tripBudget else st.limitCents
    val leftFrac = if (base > 0) (left.toFloat() / base).coerceIn(0f, 1f) else 0f
    val bar by animateFloatAsState(leftFrac, tween(500), label = "hero")
    // The trip budget shows in the trip currency, exactly.
    val tripC = if (trip) l.tripCur else null
    val big = if (tripC != null) fmt.inCur(if (over) -l.tripLeftNative else l.tripLeftNative, tripC) else if (over) fmt.small(-left) else fmt.small(left)
    val size = when { big.length <= 8 -> 44.sp; big.length <= 10 -> 38.sp; else -> 32.sp }
    val paceText = when {
        trip && over -> tr("Over the trip budget · savings still unlocked")
        trip -> tr("Travel mode · savings unlocked")
        over -> tr("Time to ease up")
        travel -> tr("≈ %1\$s a day for the rest of the month", fmt.small(pace.perDayCents))
        st.limitCents == 0L && vm.data.settings.limitMode == LimitMode.KEEP -> tr("Nothing above what you keep")
        st.limitCents == 0L -> tr("No limit set")
        pace.ahead -> tr("Faster than planned · ≈ %1\$s a day left", fmt.small(pace.perDayCents))
        else -> tr("On track · ≈ %1\$s a day left", fmt.small(pace.perDayCents))
    }
    val limitSet = base > 0
    Column {
    if (hasTrip) {
        val tc = app.simplewallet.core.Currency.of(l.tripCur ?: vm.data.settings.currency)
        Row(Modifier.padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Pill(tr("Trip") + " " + tc.symbol, !showMonth, icon = "plane") { showMonth = false }
            Pill(tr("Month") + " " + Money.currency.symbol, showMonth) { showMonth = true }
        }
    }
    Card(onClick = { ui.go(Tab.BUDGET) }, padding = 20.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            EvenText(if (trip) (if (over) tr("Over trip budget") else tr("Left of trip budget")) else if (travel) tr("Travel mode") else if (l.period.custom) (if (over) tr("Over budget until %1\$s", shortDate(l.period.end(month))) else tr("Left until %1\$s", shortDate(l.period.end(month)))) else if (over) tr("Over budget in %1\$s", monthName(month)) else tr("Left to spend in %1\$s", monthName(month)),
                color = if (over) p.over else p.muted, fontSize = 14.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
            if (travel) Box(Modifier.touch48().heightIn(min = 40.dp).clip(CircleShape).background(TRAVEL).tap { askEndTrip(vm, fmt) }.padding(horizontal = 14.dp), contentAlignment = Alignment.Center) {
                EvenText(tr("Turn off"), color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            } else SmallIconButton("pencil", tr("Change the limit")) { ui.entry = Entry.Limit }
        }
        Gap(4.dp)
        FlowRow(verticalArrangement = Arrangement.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text((if (over) "−" else "") + big.removePrefix("−"), style = num(size, FontWeight.SemiBold, if (over) p.over else p.text), maxLines = 1,
                modifier = Modifier.alignByBaseline().tap { ui.sum = SumAsk(app.simplewallet.core.Sums.Of.LEFT, trip = trip) })
            if (limitSet) Text(tr("of %1\$s", if (tripC != null) fmt.inCur(vm.data.settings.travelBudgetCents, tripC) else fmt.plain(base)), style = num(15.sp, FontWeight.Normal, p.muted), modifier = Modifier.alignByBaseline())
        }
        // Travelling with a trip currency: what's left, in it.
        val tripCur = vm.data.settings.tripCurrency?.takeIf { travel && it != vm.data.settings.currency && vm.data.settings.rates[it] != null }
        if (tripC != null && left > 0) Text("≈ " + fmt.main(left), style = num(14.sp, FontWeight.Medium, p.muted))
        else if (tripCur != null && left > 0) Text("≈ " + fmt.inCur(l.fromMain(left, tripCur), tripCur), style = num(14.sp, FontWeight.Medium, p.muted))
        Gap(14.dp)
        BoxWithConstraints(Modifier.fillMaxWidth().height(16.dp)) {
            val track = Modifier.align(Alignment.Center).fillMaxWidth().height(10.dp).clip(CircleShape)
            if (over) Box(track.border(2.dp, p.over, CircleShape))
            else Box(track.background(p.track)) {
                if (bar > 0f) Box(Modifier.fillMaxWidth(bar).height(10.dp).clip(CircleShape).background(if (travel) TRAVEL else p.acc))
            }
            // Pace marker: where the bar "should" be today if everyday spending were even (bills are set aside from day 1).
            val markerX = maxWidth * (1f - pace.markFraction).coerceIn(0f, 1f)
            if (st.limitCents > 0 && !trip) Box(Modifier.offset(x = markerX - 1.dp).width(2.dp).height(16.dp).clip(RoundedCornerShape(1.dp)).background(p.text.copy(alpha = 0.45f)))
        }
        // Per day and days left in one line under the bar (14 Dec "less space" pick 1A).
        Gap(10.dp)
        val first = when {
            trip -> (tripC?.let { fmt.inCur(l.tripSpentNative, it) } ?: fmt.small(l.tripSpent)) to tr("on this trip")
            over -> fmt.plain(0L) to tr("a day left")
            !limitSet -> "–" to tr("no limit set")
            else -> "≈ ${fmt.small(pace.perDayCents)}" to tr("a day")
        }
        val second = if (pace.daysLeft == 1) tr("Last day") to tr("of the month") else tr("%1\$s days", pace.daysLeft) to tr("left")
        Text(androidx.compose.ui.text.buildAnnotatedString {
            listOf(first, second).forEachIndexed { i, (v, t) ->
                if (i > 0) append(" · ")
                pushStyle(androidx.compose.ui.text.SpanStyle(color = p.text, fontWeight = FontWeight.SemiBold, fontFeatureSettings = "tnum"))
                append(v.replace(' ', '\u00A0')); pop()
                append("\u00A0"); append(t)
            }
        }, color = p.muted, fontSize = 13.sp)
        // "Spend up to" mode: the real money behind the limit, after bills still due (decision 3 A).
        if (!trip && !travel && vm.data.settings.limitMode == LimitMode.SPEND) {
            val fab = l.freeAfterBills()
            Gap(6.dp)
            FlowRow(Modifier.tap { ui.sum = SumAsk(app.simplewallet.core.Sums.Of.FREE_BILLS) }.padding(vertical = 3.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(tr("Free after bills still due:"), color = p.muted, fontSize = 12.sp)
                Text(fmt.plain(fab), style = num(12.sp, FontWeight.SemiBold, if (fab < 0) p.over else p.text))
            }
        }
        val note = when {
            trip || travel -> paceText.takeIf { trip && over }
            vm.data.settings.limitMode == LimitMode.KEEP -> tr("Only free money counts") + (if (vm.data.settings.keepCents > 0) tr(" · keep at least %1\$s", fmt.plain(vm.data.settings.keepCents)) else "")
            !over && pace.ahead -> tr("Faster than planned")
            else -> null
        }
        if (note != null) { Gap(10.dp); Text(note, color = p.muted, fontSize = if (vm.data.settings.limitMode == LimitMode.KEEP && !trip && !travel) 12.sp else 13.sp, maxLines = 2) }
    }
}
    }

@Composable
private fun ComingUp(vm: WalletViewModel, ui: Ui, fmt: Fmt) {
    val p = P
    val d = vm.data
    val l = vm.ledger
    val today = vm.today
    data class Row3(val name: String, val sub: String, val icon: String?, val letter: String?, val chipBg: Color, val chipFg: Color, val amount: String, val tone: Color, val date: java.time.LocalDate? = null, val tile: Color? = null, val acct: String = "", val onClick: () -> Unit)
    val rows = ArrayList<Row3>()
    fun Row3.on(day: java.time.LocalDate?, account: String? = null) = copy(date = day, acct = account ?: "")
    fun whenText(day: java.time.LocalDate?, none: String) = when {
        day == null -> none
        day.isBefore(today) -> tr("Was due ") + dateText(day, today) + tr(" · tap to mark done")
        day == today -> tr("Today · tap to mark done")
        else -> inDays(l.daysUntil(day, today)).replaceFirstChar { it.uppercase() }
    }
    // The same list as the Coming up page (ARC-08), so "See all N" counts what that page shows.
    val items = l.upcoming(Coming.until(today), d.settings.showOwed)
    items.take(6).forEach { u ->
        val acct = l.account(u.accountId)?.name ?: ""
        when (u.kind) {
            // Entries you dated in the future wait here until their day.
            UpcomingKind.ENTRY -> {
                val cat = l.category(u.categoryId)
                val sign = if (!u.counts) "" else if (u.income) "+" else "−"
                val tone = if (!u.counts) p.muted else if (u.income) p.moneyIn else p.moneyOut
                rows.add(Row3(u.name.ifBlank { cat?.name ?: tr("Entry") }, inDays(l.daysUntil(u.date ?: today, today)).replaceFirstChar { it.uppercase() } + " · " + acct,
                    cat?.let { catIcon(it) } ?: "calendar", null, if (cat != null) p.cat(cat.color).copy(alpha = 0.15f) else p.surface2, if (cat != null) p.cat(cat.color) else p.muted,
                    sign + fmt.small(u.cents), tone) { u.id.toLongOrNull()?.let { ui.entry = Entry.Edit(it) } }.on(u.date, acct))
            }
            UpcomingKind.RECURRING -> d.recurring.firstOrNull { it.id == u.id }?.let { r ->
                val c = recBase(d, r, p)
                val day = u.date ?: r.nextDate
                rows.add(Row3(r.name, inDays(l.daysUntil(day, today)).replaceFirstChar { it.uppercase() } + " · " + acct, recCategory(d, r)?.let { catIcon(it) } ?: if (r.isMove) "move" else null, if (recCategory(d, r) == null && !r.isMove) r.name.take(1).uppercase() else null, if (recCategory(d, r) != null) c.copy(alpha = 0.15f) else if (r.isMove) p.surface2 else c, if (recCategory(d, r) != null) c else if (r.isMove) p.muted else inkOn(c), (if (r.income) "+" else if (r.isMove) "" else "−") + recAmount(app.simplewallet.core.Life.on(r, day), fmt), if (r.isMove) p.muted else if (r.income) p.moneyIn else p.moneyOut) { ui.recurringOpen = r.id }.on(day, acct).copy(tile = c))
            }
            UpcomingKind.PLANNED -> d.planned.firstOrNull { it.id == u.id }?.let { pl ->
                rows.add(Row3(pl.name, whenText(pl.date, tr("No date yet")) + " · " + acct, "gift", null, p.surface2, p.muted, (if (pl.kind == TxKind.MOVE) "" else "−") + fmt.small(pl.amountCents), if (pl.kind == TxKind.MOVE) p.muted else p.moneyOut) { ui.entry = Entry.Later(pl.id) }.on(pl.date, acct))
            }
            UpcomingKind.DIVIDEND -> rows.add(Row3(tr("Dividend · %1\$s", u.name), "≈ " + inDays(l.daysUntil(u.date ?: today, today)).replaceFirstChar { it.uppercase() } + " · " + acct,
                "trend", null, p.posSoft, p.pos, "+" + fmt.small(u.cents), p.moneyIn) { openExpectedDividend(vm, ui, u) }.on(u.date, acct))
            UpcomingKind.OWED, UpcomingKind.EXPECTED -> d.owed.firstOrNull { it.id == u.id }?.let { o ->
                rows.add(Row3(if (o.lent && !o.deposit) tr("%1\$s owes you", o.name) else o.name, if (o.deposit) tr("Deposit") + (o.note.takeIf { it.isNotBlank() }?.let { " · $it" } ?: "") + (o.expected?.let { " · " + dateText(it, today) } ?: "") else if (o.lent) tr("Lent ") + dateText(o.since, today) else whenText(o.expected, tr("No date yet")) + " · " + acct, if (o.lent) "user" else "receipt", null, p.posSoft, p.pos, "+" + fmt.small(u.cents), p.moneyIn) { if (o.lent) ui.itemForm = ItemForm.edit(o) else ui.entry = Entry.Later(o.id) }.on(o.expected, if (o.lent) tr("Lent") else acct))
            }
        }
    }
    // Soonest first; things without a date at the end. The full list is on the Coming up page.
    val total = items.size
    fun short(day: java.time.LocalDate?) = when {
        day == null -> tr("No date")
        day.isBefore(today) -> tr("Due")
        day == today -> tr("Today")
        else -> inDays(l.daysUntil(day, today))
    }
    val style = d.settings.comingStyle
    Column {
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            EvenText(tr("Coming up"), color = p.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            TextButtonSmall(tr("See all")) { ui.page = Page.COMING }
        }
        Gap(4.dp)
        if (rows.isEmpty()) Card { EvenText(tr("Nothing coming up. Pick a later day or “Later, no date” when you add something with +."), color = p.muted, fontSize = 14.sp, lineHeight = 19.sp) }
        else when (style) {
            ComingStyle.TILES -> Row(Modifier.bleed(16.dp).horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                rows.forEach { r ->
                    val tile = r.tile?.let { p.tone(it) }
                    val bg = tile ?: if (r.tone == p.moneyIn && r.chipBg == p.posSoft) p.posSoft else p.surface
                    val ink = if (tile != null) inkOn(tile) else p.text
                    Column(
                        Modifier.width(138.dp).clip(RoundedCornerShape(18.dp)).background(bg)
                            .then(if (tile == null && p.dark) Modifier.border(1.dp, p.edge, RoundedCornerShape(18.dp)) else tile?.let { t -> p.edgeFor(t)?.let { Modifier.border(1.dp, it, RoundedCornerShape(18.dp)) } } ?: Modifier)
                            .tap(r.onClick).padding(14.dp)
                    ) {
                        Text(short(r.date).replaceFirstChar { it.uppercase() }, color = ink.copy(alpha = 0.85f), fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                        Gap(4.dp)
                        Text(r.name, color = ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        FitLine(r.amount, num(fitSize(r.amount, 18.sp, 10), FontWeight.Bold, if (tile != null) ink else r.tone))
                    }
                }
            }
            ComingStyle.COMPACT -> Card(padding = 0.dp) {
                Column(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
                    rows.forEachIndexed { i, r ->
                        if (i > 0) Divider()
                        Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).tap(r.onClick).padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            if (r.letter != null) Box(Modifier.size(34.dp).clip(CircleShape).background(r.chipBg).border(1.dp, p.line, CircleShape), contentAlignment = Alignment.Center) {
                                Text(r.letter, color = r.chipFg, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                            } else Chip(r.icon ?: "grid", r.chipBg, r.chipFg, 34.dp, 17.dp, 17.dp)
                            Text(r.name, color = p.text, fontSize = 15.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                            Column(horizontalAlignment = Alignment.End) {
                                Text(r.amount, style = num(15.sp, FontWeight.SemiBold, r.tone))
                                Text(short(r.date), color = p.muted, fontSize = 12.sp, maxLines = 1)
                            }
                        }
                    }
                }
            }
            ComingStyle.DATES -> Card(padding = 0.dp) {
                Column(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
                    rows.forEachIndexed { i, r ->
                        if (i > 0) Divider()
                        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min).tap(r.onClick).padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                            Column(Modifier.width(40.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(r.date?.dayOfMonth?.toString() ?: "–", style = num(20.sp, FontWeight.Bold, p.text))
                                Text(r.date?.month?.getDisplayName(TextStyle.SHORT, appLocale())?.removeSuffix(".") ?: tr("any"), color = p.muted, fontSize = 12.sp, maxLines = 1)
                            }
                            Box(Modifier.width(1.dp).fillMaxHeight().background(p.line))
                            Column(Modifier.weight(1f)) {
                                Text(r.name, color = p.text, fontSize = 16.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                // The date is already on the left, so only say if it's due and where it's paid from.
                                val due = when { r.date == null -> null; r.date.isBefore(today) -> tr("Due"); r.date == today -> tr("Today"); else -> null }
                                Text(listOfNotNull(due, r.acct.ifBlank { null }).joinToString(" · ").ifBlank { r.sub }, color = p.muted, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            Text(r.amount, style = num(16.sp, FontWeight.SemiBold, r.tone))
                        }
                    }
                }
            }
        }
        if (total > rows.size) Text(tr("See all %1\$s", total), color = p.acc, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.heightIn(min = 48.dp).tap { ui.page = Page.COMING }.padding(start = 4.dp, top = 14.dp, end = 8.dp))
    }
}

/** "December in Budget": money in, everyday spending, recurring paid and the difference. Shown on wide screens. */
@Composable
private fun MonthSummary(vm: WalletViewModel, ui: Ui, fmt: Fmt) {
    val p = P
    val month = vm.ledger.curMonth
    val st = vm.ledger.monthStats(month)
    Column {
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            EvenText(tr("%1\$s in Budget", monthName(month)), color = p.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            TextButtonSmall(tr("Open")) { ui.budgetMonth = null; ui.go(Tab.BUDGET) }
        }
        Gap(4.dp)
        Card(onClick = { ui.budgetMonth = null; ui.go(Tab.BUDGET) }) {
            SummaryLine(tr("Money in"), "+" + fmt.small(st.moneyInCents), if (st.moneyInCents > 0) p.moneyIn else p.text)
            SummaryLine(tr("Everyday spending"), (if (st.spentCents > 0) "−" else "") + fmt.small(st.spentCents), p.text)
            SummaryLine(tr("Recurring paid"), (if (st.recurringCents > 0) "−" else "") + fmt.small(st.recurringCents), p.text)
            Box(Modifier.fillMaxWidth().padding(vertical = 6.dp).height(1.dp).background(p.line))
            val diff = st.differenceCents
            SummaryLine(tr("Difference"), (if (diff > 0) "+" else if (diff < 0) "−" else "") + fmt.small(kotlin.math.abs(diff)), if (diff > 0) p.moneyIn else if (diff < 0) p.moneyOut else p.text, bold = true)
        }
    }
}

@Composable
private fun SummaryLine(label: String, amount: String, color: Color, bold: Boolean = false) {
    val p = P
    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = p.text, fontSize = 14.sp, fontWeight = if (bold) FontWeight.SemiBold else FontWeight.Normal, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        Text(amount, style = num(14.sp, FontWeight.SemiBold, color), maxLines = 1)
    }
}

@Composable
private fun RecurringSummary(vm: WalletViewModel, ui: Ui, fmt: Fmt) {
    val p = P
    val l = vm.ledger
    val recs = vm.data.recurring.filter { app.simplewallet.core.Life.counts(it, vm.today) }
    Card(onClick = { openRecurring(ui, vm.data.settings) }) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Chip("repeat", p.surface2, p.text)
            Column(Modifier.weight(1f)) {
                Text(tr("Recurring"), color = p.text, fontSize = 16.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                // The monthly total sits in the line under the title, so the title never has to wrap.
                val counts = recs.count { !it.income && !it.isMove }.let { n -> recs.count { it.income }.let { i -> listOfNotNull(if (n > 0) (if (n == 1) tr("1 payment") else tr("%1\$s payments", n)) else null, if (i > 0) (if (i == 1) tr("1 income") else tr("%1\$s income", i)) else null).joinToString(" · ") } }
                // Monthly total on one line, the counts on the next, so neither gets cut.
                Text(
                    if (recs.isEmpty()) androidx.compose.ui.text.AnnotatedString(tr("Subscriptions, rent, insurance"))
                    else androidx.compose.ui.text.buildAnnotatedString {
                        pushStyle(androidx.compose.ui.text.SpanStyle(color = p.text, fontWeight = FontWeight.SemiBold, fontFeatureSettings = "tnum"))
                        append(fmt.small(l.recurringPerMonth)); pop()
                        append(tr(" a month"))
                    },
                    color = p.muted, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis
                )
                if (recs.isNotEmpty() && counts.isNotEmpty()) Text(counts, color = p.muted, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            LineIcon("chevron", p.muted, 16.dp)
        }
        if (recs.isNotEmpty()) {
            Gap(10.dp)
            Row(horizontalArrangement = Arrangement.spacedBy((-6).dp)) {
                recs.take(8).forEach { r -> Box(Modifier.width(22.dp).height(22.dp).clip(CircleShape).background(p.surface).padding(2.dp).clip(CircleShape).background(recBase(vm.data, r, p)).border(1.dp, p.line, CircleShape)) }
            }
        }
    }
}

/** Dark or light text, whichever reads better on [c]. */
fun inkOn(c: Color): Color {
    val lum = 0.2126f * c.red + 0.7152f * c.green + 0.0722f * c.blue
    return if (lum > 0.6f) Color(0xFF16171A) else Color.White
}

/** Lets a sideways-scrolling row run to the screen edges past the list's [by] side padding. */
fun Modifier.bleed(by: androidx.compose.ui.unit.Dp): Modifier = this.layout { m, c ->
    val extra = by.roundToPx() * 2
    val pl = m.measure(c.copy(minWidth = c.maxWidth + extra, maxWidth = c.maxWidth + extra))
    layout(c.maxWidth, pl.height) { pl.place(-extra / 2, 0) }
}

/** Home: cash entries that still need their bills (pick 5A + 7C). Looks right / Change for guesses, Pick for the rest. */
@Composable
private fun CashBillsHomeCard(vm: WalletViewModel, ui: Ui, unsure: List<app.simplewallet.core.Tx>) {
    val p = P
    var pickTx by remember { mutableStateOf<Long?>(null) }
    Card(padding = 0.dp) {
        Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(Modifier.size(32.dp).clip(CircleShape).background(p.warnSoft), contentAlignment = Alignment.Center) { LineIcon("cash", p.warn, 16.dp) }
                Column(Modifier.weight(1f)) {
                    EvenText(unsureTitle(unsure.size), color = p.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                    EvenText(tr("So your counted bills and coins stay right"), color = p.muted, fontSize = 12.sp)
                }
            }
            unsure.take(3).forEach { t -> UnsureRow(vm, t) { pickTx = it } }
            if (unsure.size > 3) TextButtonSmall(tr("%1\$s more in the cash account", unsure.size - 3)) {
                app.simplewallet.core.Cash.sideOf(vm.data, unsure[3])?.let { ui.accountOpen = it.first.id }
            }
        }
    }
    BillsDialogHost(vm, pickTx) { pickTx = null }
}

/** "Count your cash?" (pick 9A): the cash wasn't counted for two weeks. Count now opens the count; Later waits a week. */
@Composable
private fun CountNudgeCard(vm: WalletViewModel, ui: Ui, a: app.simplewallet.core.Account) {
    val p = P
    Card(padding = 0.dp) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(p.posSoft), contentAlignment = Alignment.Center) { LineIcon("cash", p.pos, 20.dp) }
                Column(Modifier.weight(1f)) {
                    EvenText(tr("Count your cash?"), color = p.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                    val on = a.cashCountedOn
                    EvenText(if (on == null) tr("%1\$s wasn't counted in the app yet", a.name)
                        else tr("Last counted %1\$s days ago", java.time.temporal.ChronoUnit.DAYS.between(on, vm.today).toString()), color = p.muted, fontSize = 12.sp)
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SoftButton(tr("Count now"), Modifier.weight(1f), bg = p.accSoft, fg = p.acc) { ui.countCash = a.id; ui.accountOpen = a.id }
                SoftButton(tr("Later"), Modifier.weight(1f)) { vm.update(tr("I'll ask again in a week")) { app.simplewallet.core.Cash.snooze(it, a.id, vm.today) } }
            }
        }
    }
}

/** "Konto 1 is 350 € short for the rent" (25 Dec pick 39A): Home adds all accounts together, but a bill leaves one of them. */
@Composable
private fun ShortageCard(vm: WalletViewModel, ui: Ui, fmt: Fmt, s: app.simplewallet.core.Shortage.Short) {
    val p = P
    val l = vm.ledger
    val code = l.curOf(l.account(s.accountId)).takeIf { it != app.simplewallet.core.Money.currency.code }
    val name = l.account(s.accountId)?.name ?: ""
    val from = l.account(s.fromId)
    Card {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Chip("bank", p.warnSoft, p.warn)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                EvenText(tr("%1\$s is %2\$s short for %3\$s", name, fmt.inCur(s.missingCents, code), s.name), color = p.text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                EvenText(tr("%1\$s due %2\$s, %3\$s left there by then.", fmt.inCur(s.needCents, code), if (s.date == vm.today) tr("today") else dateText(s.date, vm.today), fmt.inCur(s.hasCents, code)) +
                    (from?.let { " " + tr("%1\$s has enough.", it.name) } ?: ""), color = p.muted, fontSize = 13.sp, lineHeight = 18.sp)
            }
        }
        Gap(12.dp)
        ButtonRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SoftButton(tr("Later"), Modifier.weight(1f)) { vm.remember { app.simplewallet.core.Shortage.later(it, s, vm.today) } }
            if (from != null) SoftButton(tr("Move %1\$s", fmt.inCur(s.missingCents, code)), Modifier.weight(1f), bg = p.accSoft, fg = p.acc) {
                ui.entry = Entry.New(app.simplewallet.core.TxKind.MOVE, from.id, s.accountId, amountCents = s.missingCents)
            }
        }
    }
}
