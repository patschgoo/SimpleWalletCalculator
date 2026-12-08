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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
import app.simplewallet.core.Tx
import app.simplewallet.core.TxKind
import java.time.YearMonth
import java.time.format.TextStyle
import java.util.Locale

fun monthName(m: YearMonth): String = m.month.getDisplayName(TextStyle.FULL, Locale.ENGLISH)

/** Entries newest first; hidden ones only when asked for. */
fun sortedTxs(l: Ledger, showHidden: Boolean): List<Tx> =
    l.booked.filter { showHidden || "t:${it.id}" !in l.data.hidden }
        .sortedWith(compareByDescending<Tx> { it.date }.thenByDescending { it.id })

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun HomeScreen(vm: WalletViewModel, ui: Ui, fmt: Fmt) {
    val p = P
    val d = vm.data
    val l = Ledger(d)
    val today = vm.today
    val s = d.settings
    val wrap = Ops.pendingWrapUp(d, today)
    val all = sortedTxs(l, ui.showHidden)
    val q = ui.query.trim().lowercase()
    val filtered = if (ui.showAllRecent && q.isNotEmpty()) all.filter { t ->
        (t.title + " " + (l.category(t.categoryId)?.name ?: "") + " " + (l.account(t.accountId)?.name ?: "")).lowercase().contains(q)
    } else all
    val shown = if (ui.showAllRecent) filtered else filtered.take(5)
    val hiddenTx = d.txs.count { "t:${it.id}" in d.hidden }

    LazyColumn(
        Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 0.dp, bottom = 24.dp)
    ) {
        block {
            Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    if (s.homeShows != HomeShows.ACCOUNTS) {
                        Text("Total balance", color = p.muted, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                        Text(fmt.big(l.total), style = num(30.sp, FontWeight.Medium, p.text), maxLines = 1)
                    } else {
                        Text(monthName(YearMonth.from(today)), color = p.text, fontSize = 24.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
                IconButtonBox(if (s.hideAmounts) "eyeOff" else "eye", "Hide or show amounts", tint = p.muted) {
                    vm.update { it.copy(settings = it.settings.copy(hideAmounts = !it.settings.hideAmounts)) }
                }
            }
        }
        if (wrap != null) block { WrapUpCard(vm, wrap, fmt) }
        block { HeroCard(vm, ui, fmt) }
        if (s.homeShows != HomeShows.TOTAL) {
            val accts = d.accounts.filter { it.showOnHome }
            if (accts.isNotEmpty()) block {
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    accts.forEach { a ->
                        val bal = l.shown(a.id)
                        // Tap: open the account. Hold: sort accounts.
                        Card(Modifier.widthIn(min = 132.dp).clip(RoundedCornerShape(20.dp)).combinedClickable(onClick = { ui.accountOpen = a.id }, onLongClick = { ui.page = Page.ACCOUNTS }), padding = 14.dp) {
                            Chip(a.icon, p.accSoft, p.acc, 32.dp, 18.dp, 10.dp)
                            Gap(10.dp)
                            Text(a.name, color = p.muted, fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1)
                            Text(fmt.big(bal), style = num(18.sp, FontWeight.SemiBold, if (bal < 0) p.warn else p.text), maxLines = 1)
                        }
                    }
                }
            }
        }

        // ---- Recent ----
        block {
            Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Recent", color = p.text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                Text(if (d.txs.isEmpty()) "" else "Tap an entry to edit", color = p.muted, fontSize = 13.sp)
            }
        }
        if (ui.showAllRecent) block {
            InputField(ui.query, { ui.query = it }, "Search, e.g. Amazon or Fuel", icon = "search")
        }
        if (shown.isEmpty()) block {
            Card {
                Text(
                    when {
                        d.txs.isEmpty() -> "Nothing yet. Tap + to log what you spend."
                        q.isNotEmpty() -> "Nothing matches “${ui.query.trim()}”."
                        else -> "Everything here is hidden."
                    },
                    color = p.muted, fontSize = 14.sp
                )
            }
        }
        // Each row is its own item so a long "Show all" list stays fast; together they look like one card.
        val footer = filtered.size > 5 || ui.showAllRecent || hiddenTx > 0
        itemsIndexed(shown, key = { _, t -> t.id }) { i, t ->
            val top = if (i == 0) 20.dp else 0.dp
            val bottom = if (i == shown.lastIndex && !(footer && shown.isNotEmpty())) 20.dp else 0.dp
            Box(
                Modifier.padding(top = if (i == 0) 16.dp else 0.dp)
                    .clip(RoundedCornerShape(topStart = top, topEnd = top, bottomStart = bottom, bottomEnd = bottom))
                    .background(p.surface).padding(horizontal = 16.dp)
            ) {
                Column {
                    if (i > 0) Divider()
                    TxRow(t, l, fmt, today, "t:${t.id}" in d.hidden) { ui.entry = Entry.Edit(t.id) }
                }
            }
        }
        // "Show all" sits inside the card, small and centred, like "N more on the Money tab".
        if (footer) item(key = "recent-footer") {
            Row(
                Modifier.fillMaxWidth().padding(top = if (shown.isEmpty()) 8.dp else 0.dp)
                    .clip(RoundedCornerShape(topStart = if (shown.isEmpty()) 20.dp else 0.dp, topEnd = if (shown.isEmpty()) 20.dp else 0.dp, bottomStart = 20.dp, bottomEnd = 20.dp))
                    .background(p.surface).padding(start = 8.dp, end = 8.dp, bottom = 6.dp),
                horizontalArrangement = Arrangement.Center
            ) {
                if (filtered.size > 5 || ui.showAllRecent) {
                    TextButtonSmall(if (ui.showAllRecent) "Show less" else "Show all ${filtered.size}") {
                        ui.showAllRecent = !ui.showAllRecent; if (!ui.showAllRecent) ui.query = ""
                    }
                }
                if (hiddenTx > 0) {
                    TextButtonSmall(if (ui.showHidden) "Hide $hiddenTx hidden again" else "$hiddenTx hidden · Show", color = p.muted) { ui.showHidden = !ui.showHidden }
                }
            }
        }

        // ---- Coming up ----
        block { ComingUp(vm, ui, fmt) }
        // ---- Recurring ----
        block { RecurringSummary(vm, ui, fmt) }
    }
}

/** A list item with the usual 16 dp gap above it. */
private fun LazyListScope.block(content: @Composable () -> Unit) {
    item { Box(Modifier.padding(top = 16.dp)) { content() } }
}

@Composable
private fun WrapUpCard(vm: WalletViewModel, w: Ops.WrapUp, fmt: Fmt) {
    val p = P
    val acct = Ledger(vm.data).account(vm.data.settings.defaultAccountId)
    Card {
        Text("${monthName(w.month)} is done", color = p.text, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
        Gap(4.dp)
        val line = if (w.stats.over) "You spent ${fmt.small(w.stats.spentCents)} of ${fmt.plain(w.stats.limitCents)}, ${fmt.small(-w.stats.leftCents)} over."
        else "You spent ${fmt.small(w.stats.spentCents)} of ${fmt.plain(w.stats.limitCents)}. ${fmt.small(w.leftover)} left over."
        Text(line, color = p.muted, fontSize = 14.sp, lineHeight = 20.sp)
        Text("A new month has started: your limit is back to full. Balances and savings stay as they are.", color = p.muted, fontSize = 13.sp, lineHeight = 18.sp)
        Gap(12.dp)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (w.canPutAside > 0 && acct != null) {
                SoftButton("Put ${fmt.plain(w.canPutAside)} aside", Modifier.weight(1f), bg = p.posSoft, fg = p.pos) {
                    vm.update("${fmt.plain(w.canPutAside)} put aside in ${acct.name}") { d -> Ops.applyWrapUp(d, w, vm.today) }
                }
            }
            SoftButton(if (w.canPutAside > 0) "Not now" else "Got it", Modifier.weight(1f)) {
                vm.update { Ops.dismissWrapUp(it, vm.today) }
            }
        }
    }
}

@Composable
private fun HeroCard(vm: WalletViewModel, ui: Ui, fmt: Fmt) {
    val p = P
    val l = Ledger(vm.data)
    val today = vm.today
    val month = YearMonth.from(today)
    val st = l.monthStats(month)
    val pace = l.pace(today)
    val travel = vm.data.settings.travelMode
    // With a trip budget, the card counts down the trip instead of the month.
    val tripBudget = if (travel) vm.data.settings.travelBudgetCents else 0L
    val trip = tripBudget > 0
    val over = if (trip) l.tripLeft < 0 else st.over
    val left = if (trip) l.tripLeft else st.leftCents
    val base = if (trip) tripBudget else st.limitCents
    val leftFrac = if (base > 0) (left.toFloat() / base).coerceIn(0f, 1f) else 0f
    val bar by animateFloatAsState(leftFrac, tween(500), label = "hero")
    val big = if (over) fmt.small(-left) else fmt.small(left)
    val size = when { big.length <= 7 -> 48.sp; big.length <= 9 -> 42.sp; else -> 36.sp }
    val paceText = when {
        trip && over -> "Over the trip budget · savings still unlocked"
        trip -> "Travel mode · savings unlocked"
        over -> "Time to ease up"
        travel -> "≈ ${fmt.small(pace.perDayCents)} a day for the rest of the month"
        st.limitCents == 0L && vm.data.settings.limitMode == LimitMode.KEEP -> "Nothing above what you keep"
        st.limitCents == 0L -> "No limit set"
        pace.ahead -> "Faster than planned · ≈ ${fmt.small(pace.perDayCents)} a day left"
        else -> "On track · ≈ ${fmt.small(pace.perDayCents)} a day left"
    }
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(if (over) p.overBg else if (travel) TRAVEL else p.hero)
            .tap { ui.go(Tab.BUDGET) }.padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(if (trip) (if (over) "Over trip budget" else "Left of trip budget") else if (travel) "Travel mode · savings unlocked" else if (over) "Over budget in ${monthName(month)}" else "Left to spend in ${monthName(month)}", color = p.heroInk.copy(alpha = 0.85f), fontSize = 13.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
            if (travel) Box(Modifier.clip(CircleShape).background(p.heroTrack).tap {
                val spent = Ledger(vm.data, today).tripSpent
                val (next, used) = Ops.setTravel(vm.data, false, today)
                vm.update("Travel mode off · trip spending ${Money.format(spent)}" + (if (used > 0) " · used ${Money.format(used)} of savings" else " · savings locked again")) { next }
            }.padding(horizontal = 12.dp, vertical = 6.dp)) {
                Text("Turn off", color = p.heroInk, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            } else Box(Modifier.clip(CircleShape).background(p.heroTrack).padding(horizontal = 10.dp, vertical = 4.dp)) {
                Text(if (pace.daysLeft == 1) "Last day" else "${pace.daysLeft} days left", color = p.heroInk, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            }
        }
        Text((if (over) "−" else "") + big.removePrefix("−"), style = num(size, FontWeight.Medium, p.heroInk), maxLines = 1)
        BoxWithConstraints(Modifier.fillMaxWidth().height(14.dp)) {
            Box(Modifier.align(Alignment.Center).fillMaxWidth().height(6.dp).clip(CircleShape).background(p.heroTrack)) {
                if (bar > 0f) Box(Modifier.fillMaxWidth(bar).height(6.dp).clip(CircleShape).background(p.heroFill))
            }
            // Pace marker: where the bar "should" be today if spending were even.
            val markerX = maxWidth * (1f - pace.fraction).coerceIn(0f, 1f)
            if (st.limitCents > 0 && !trip) Box(Modifier.offset(x = markerX - 1.dp).width(2.dp).height(14.dp).clip(RoundedCornerShape(1.dp)).background(p.heroInk.copy(alpha = 0.55f)))
        }
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(if (trip) "${fmt.small(l.tripSpent)} of ${fmt.plain(tripBudget)} spent on this trip"
                else if (travel) "${fmt.small(st.spentCents)} spent · all your money counts"
                else if (vm.data.settings.limitMode == LimitMode.KEEP) "${fmt.small(st.spentCents)} spent · only unlocked accounts count" + (if (vm.data.settings.keepCents > 0) " · keeping ${fmt.plain(vm.data.settings.keepCents)}" else "") else "${fmt.small(st.spentCents)} of ${fmt.plain(st.limitCents)} spent", color = p.heroInk.copy(alpha = 0.85f), fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(paceText, color = p.heroInk.copy(alpha = 0.85f), fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun ComingUp(vm: WalletViewModel, ui: Ui, fmt: Fmt) {
    val p = P
    val d = vm.data
    val l = Ledger(d)
    val today = vm.today
    data class Row3(val name: String, val sub: String, val icon: String?, val letter: String?, val chipBg: Color, val chipFg: Color, val amount: String, val tone: Color, val date: java.time.LocalDate? = null, val onClick: () -> Unit)
    val rows = ArrayList<Row3>()
    fun Row3.on(day: java.time.LocalDate?) = copy(date = day)
    fun whenText(day: java.time.LocalDate?, none: String) = when {
        day == null -> none
        day.isBefore(today) -> "Was due " + dateText(day, today) + " · tap to mark done"
        day == today -> "Today · tap to mark done"
        else -> inDays(l.daysUntil(day, today)).replaceFirstChar { it.uppercase() }
    }
    // Entries you dated in the future wait here until their day.
    l.scheduled.filter { "t:${it.id}" !in d.hidden }.forEach { t ->
        val plus = t.kind == TxKind.IN || t.kind == TxKind.REPAY
        val cat = l.category(t.categoryId)
        rows.add(Row3(t.title.ifBlank { cat?.name ?: "Entry" }, inDays(l.daysUntil(t.date, today)).replaceFirstChar { it.uppercase() } + " · " + (l.account(t.accountId)?.name ?: ""),
            cat?.icon ?: "calendar", null, if (cat != null) p.cat(cat.color).copy(alpha = 0.15f) else p.surface2, if (cat != null) p.cat(cat.color) else p.muted,
            (if (plus) "+" else "−") + fmt.small(t.amountCents), if (plus) p.pos else p.text) { ui.entry = Entry.Edit(t.id) }.on(t.date))
    }
    d.recurring.sortedBy { it.nextDate }.forEach { r ->
        val c = Color(r.color)
        rows.add(Row3(r.name, inDays(l.daysUntil(r.nextDate, today)).replaceFirstChar { it.uppercase() } + " · " + (l.account(r.accountId)?.name ?: ""), null, r.name.take(1).uppercase(), c, inkOn(c), (if (r.income) "+" else "−") + fmt.small(r.amountCents), if (r.income) p.pos else p.text) { ui.recurringOpen = r.id }.on(r.nextDate))
    }
    l.openPlanned.filter { "p:${it.id}" !in d.hidden }.forEach { pl ->
        rows.add(Row3(pl.name, whenText(pl.date, "No date yet") + " · " + (l.account(pl.accountId)?.name ?: ""), "gift", null, p.surface2, p.muted, "−" + fmt.small(pl.amountCents), p.text) { ui.itemForm = ItemForm.edit(pl) }.on(pl.date))
    }
    if (d.settings.showOwed) l.openOwed.filter { "o:${it.id}" !in d.hidden }.forEach { o ->
        rows.add(Row3(if (o.lent) "${o.name} owes you" else o.name, if (o.lent) "Lent " + dateText(o.since, today) else whenText(o.expected, "No date yet") + " · " + (l.account(o.accountId)?.name ?: ""), if (o.lent) "user" else "receipt", null, p.posSoft, p.pos, "+" + fmt.small(l.owedLeft(o)), p.pos) { ui.itemForm = ItemForm.edit(o) }.on(o.expected))
    }
    // Soonest first; things without a date at the end. The full lists are on the Money tab.
    val sorted = rows.sortedBy { it.date ?: today.plusYears(50) }
    val total = sorted.size
    rows.clear(); rows.addAll(sorted.take(6))
    Card {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Coming up", color = p.text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            TextButtonSmall("See all") { ui.go(Tab.MONEY) }
        }
        if (rows.isEmpty()) Text("Nothing coming up. Pick a later day or “Later, no date” when you add something with +.", color = p.muted, fontSize = 14.sp, lineHeight = 19.sp, modifier = Modifier.padding(vertical = 6.dp))
        rows.forEachIndexed { i, r ->
            if (i > 0) Divider()
            Row(Modifier.fillMaxWidth().tap(r.onClick).padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                if (r.letter != null) Box(Modifier.clip(RoundedCornerShape(12.dp)).border(1.dp, p.line, RoundedCornerShape(12.dp))) { LetterChip(r.letter, r.chipBg, r.chipFg) }
                else Chip(r.icon ?: "grid", r.chipBg, r.chipFg)
                Column(Modifier.weight(1f)) {
                    Text(r.name, color = p.text, fontSize = 16.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(r.sub, color = p.muted, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Text(r.amount, style = num(16.sp, FontWeight.SemiBold, r.tone))
            }
        }
        if (total > rows.size) Text("${total - rows.size} more on the Money tab", color = p.acc, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 4.dp).tap { ui.go(Tab.MONEY) })
    }
}

@Composable
private fun RecurringSummary(vm: WalletViewModel, ui: Ui, fmt: Fmt) {
    val p = P
    val l = Ledger(vm.data)
    val recs = vm.data.recurring
    Card(onClick = { openRecurring(ui, vm.data.settings) }) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Chip("repeat", p.accSoft, p.acc)
            Column(Modifier.weight(1f)) {
                Text("Recurring payments", color = p.text, fontSize = 16.sp, fontWeight = FontWeight.Medium)
                Text(if (recs.isEmpty()) "Subscriptions, rent, insurance" else recs.count { !it.income }.let { n -> recs.count { it.income }.let { i -> listOfNotNull(if (n > 0) "$n payment${if (n == 1) "" else "s"}" else null, if (i > 0) "$i income" else null).joinToString(" · ") + " · outside your limit" } }, color = p.muted, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Text(fmt.small(l.recurringPerMonth), style = num(15.sp, FontWeight.SemiBold, p.text))
            Text("/mo", color = p.muted, fontSize = 12.sp)
            LineIcon("chevron", p.muted, 16.dp)
        }
        if (recs.isNotEmpty()) {
            Gap(10.dp)
            Row(horizontalArrangement = Arrangement.spacedBy((-6).dp)) {
                recs.take(8).forEach { r -> Box(Modifier.width(22.dp).height(22.dp).clip(CircleShape).background(p.surface).padding(2.dp).clip(CircleShape).background(Color(r.color)).border(1.dp, p.line, CircleShape)) }
            }
        }
    }
}

/** Dark or light text, whichever reads better on [c]. */
fun inkOn(c: Color): Color {
    val lum = 0.2126f * c.red + 0.7152f * c.green + 0.0722f * c.blue
    return if (lum > 0.6f) Color(0xFF16171A) else Color.White
}
