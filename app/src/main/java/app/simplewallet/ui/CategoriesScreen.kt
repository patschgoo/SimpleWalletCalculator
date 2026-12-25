package app.simplewallet.ui

import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.simplewallet.WalletViewModel
import app.simplewallet.core.Money
import app.simplewallet.core.Ops

val CAT_COLORS = listOf(0xFF16A34AL, 0xFF0D9488L, 0xFF0284C7L, 0xFF4F46E5L, 0xFF7C3AEDL, 0xFF65A30DL, 0xFFDB2777L, 0xFFE11D48L, 0xFFEA580CL, 0xFFA16207L, 0xFF64748BL)

@Composable
fun CategoriesScreen(vm: WalletViewModel, ui: Ui, fmt: Fmt) {
    val p = P
    val d = vm.data
    // Spending or money in (Salary, Tax back, Gift…): the same page for both. "On +" switches them on and off.
    var tab by remember { mutableStateOf(0) }
    val moneyIn = tab == 1
    val cats = app.simplewallet.core.Cats.page(d, moneyIn)
    // The category open in the small sheet ("" = a new one), and the one to delete.
    var edit by remember { mutableStateOf<String?>(null) }
    var gone by remember { mutableStateOf<String?>(null) }
    var sort by remember { mutableStateOf(false) }
    Column(
        Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars).verticalScroll(rememberScrollState())
            .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        PageHeader(tr("Categories"), trailing = if (tab == 2) null else ({ TextButtonSmall(if (sort) tr("Done") else tr("Sort")) { sort = !sort } })) { if (sort) sort = false else ui.page = null }
        Segmented(listOf(0 to tr("Spending"), 1 to tr("Money in"), 2 to tr("On +")), tab, { tab = it; sort = false })
        if (tab == 2) { CategorySwitches(vm); return@Column }
        if (sort) {
            // Your order, everywhere (25 Dec pick 86 A), and "Most used first" (B, off at first).
            Card(padding = 0.dp) { Column(Modifier.padding(horizontal = 16.dp)) {
                ToggleRow(tr("Most used first"), tr("By itself, on + and in pickers. Ones you drag stay where you put them."), d.settings.catsByUse, { vm.setSettings { it.copy(catsByUse = !it.catsByUse) } })
            } }
            DragRows(cats, { it.id }, { it.name }, { a, b -> vm.update { app.simplewallet.core.Cats.move(it, moneyIn, a, b) } }) { c ->
                val col = p.cat(c.color)
                Chip(catIcon(c), col.copy(alpha = if (p.dark) 0.2f else 0.13f), col, 36.dp, 19.dp, 11.dp)
                Text(c.name, color = p.text, fontSize = 15.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            }
            return@Column
        }
        EvenText(if (moneyIn) tr("For money you receive. Income ones count as income; the others (tax back, gifts, things sold) are other money in. Received money can also use a spending category: then it's money back.")
            else tr("Tap a category to change it. Limits per category are optional; the pencil on Home or Budget changes the monthly limit."), color = p.muted, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 4.dp))
        (cats.map { it.id } + "__new").chunked(3).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { id ->
                    val cat = cats.firstOrNull { it.id == id }
                    if (cat == null) {
                        Column(
                            Modifier.weight(1f).clip(RoundedCornerShape(18.dp)).border(1.5.dp, p.dash, RoundedCornerShape(18.dp))
                                .tap { edit = "" }.padding(12.dp),
                            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Chip("plus", p.surface2, p.muted, 36.dp, 18.dp, 11.dp)
                            EvenText(tr("New"), color = p.muted, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            Text(" ", fontSize = 11.sp)
                        }
                    } else {
                        val col = p.cat(cat.color)
                        val shown = if (moneyIn) cat.onReceived else cat.onSpent
                        Column(
                            Modifier.weight(1f).alpha(if (shown) 1f else 0.5f).clip(RoundedCornerShape(18.dp)).background(p.surface)
                                .then(if (p.dark) Modifier.border(1.dp, p.edge, RoundedCornerShape(18.dp)) else Modifier)
                                .tap { edit = cat.id }.padding(12.dp),
                            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Chip(catIcon(cat), col.copy(alpha = if (p.dark) 0.2f else 0.13f), col, 36.dp, 19.dp, 11.dp)
                            Text(cat.name, color = p.text, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            EvenText(if (!shown) tr("Off on +") else if (moneyIn) (if (cat.asIncome) tr("Income") else tr("Other money in")) else if (cat.limitCents > 0) fmt.plain(cat.limitCents) else tr("No limit"), color = p.muted, fontSize = 11.sp)
                        }
                    }
                }
                repeat(3 - row.size) { Box(Modifier.weight(1f)) }
            }
        }
    }
    edit?.let { id -> CategorySheet(vm, fmt, id, moneyIn, onDelete = { gone = id }) { edit = null } }
    gone?.let { id -> d.categories.firstOrNull { it.id == id }?.let { c -> DeleteCategoryDialog(vm, c, { gone = null }) { edit = null; gone = null } } }
}

/** One category in a small sheet with Save; the tiles behind it stay where they are (25 Dec pick 87 A). [id] "" = a new one. */
@Composable
private fun CategorySheet(vm: WalletViewModel, fmt: Fmt, id: String, moneyIn: Boolean, onDelete: () -> Unit, onClose: () -> Unit) {
    val p = P
    val was = vm.data.categories.firstOrNull { it.id == id }
    val first = remember { was ?: app.simplewallet.core.Category("", "", 0xFF0284C7, "gift", isIncome = moneyIn) }
    var c by remember { mutableStateOf(first) }
    var limit by remember { mutableStateOf(if (first.limitCents > 0) Money.toInput(first.limitCents) else "") }
    var keep by remember { mutableStateOf(first.keepSince != null) }
    var allPics by remember { mutableStateOf(false) }
    val col = p.cat(c.color)
    val cents = if (limit.isBlank()) 0L else Money.parse(limit)
    val leave = guarded(vm, c, limit, keep, onClose = onClose)
    val taken = vm.data.categories.any { it.id != id && it.isIncome == moneyIn && it.name.equals(c.name.trim(), true) }
    BottomForm(leave, footer = {
        SaveButton(if (c.name.isBlank()) tr("Enter a name") else if (taken) tr("You already have one with this name") else if (cents == null) tr("Check the limit") else if (was == null) tr("Add") else tr("Save"),
            c.name.isNotBlank() && !taken && cents != null) {
            val done = c.copy(name = c.name.trim(), limitCents = cents ?: 0L)
            vm.update(if (was == null) tr("%1\$s added", done.name) else null) { d0 ->
                val (d1, cid) = if (was == null) Ops.addCategory(d0, done.name, done.color, done.icon, moneyIn = moneyIn) else d0 to id
                val d2 = Ops.updateCategory(d1, done.copy(id = cid, keepSince = d1.categories.first { it.id == cid }.keepSince))
                val on = keep && done.limitCents > 0
                if (on == (d2.categories.first { it.id == cid }.keepSince != null)) d2 else app.simplewallet.core.Limits.keepLeft(d2, cid, on, vm.ledger.curMonth)
            }
            onClose()
        }
    }) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Chip(catIcon(c), col.copy(alpha = if (p.dark) 0.2f else 0.13f), col, 48.dp, 24.dp, 14.dp)
            EvenText(was?.name ?: tr("New category"), Modifier.weight(1f), color = p.text, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
            IconButtonBox("close", tr("Close"), onClick = leave)
        }
        Gap(12.dp)
        InputField(c.name, { c = c.copy(name = it) }, tr("Name"), icon = "pencil")
        if (!moneyIn) {
            Gap(14.dp)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                EvenText(tr("Monthly limit"), color = p.text, fontSize = 15.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                InputField(limit, { limit = it }, tr("No limit"), Modifier.weight(1f), numeric = true)
            }
            // Off at first (25 Dec pick 55 A).
            if (was != null && (cents ?: 0L) > 0) {
                val l = vm.ledger
                val left = maxOf(0L, l.monthStats(l.curMonth).byCategory.firstOrNull { it.category.id == id }?.leftCents ?: 0L)
                Gap(6.dp)
                ToggleRow(tr("Keep what's left for next month"), tr("%1\$s left in %2\$s: %3\$s starts with %4\$s.", fmt.small(left), monthName(l.curMonth), monthName(l.curMonth.plusMonths(1)), fmt.small((cents ?: 0L) + left)), keep, onFlip = { keep = !keep })
            }
        }
        Gap(14.dp)
        EvenText(tr("Colour"), color = p.muted, fontSize = 13.sp, fontWeight = FontWeight.Medium)
        Gap(6.dp)
        // Eleven colours plus "your own" (a shade + brightness picker), six per row across the full width.
        var ownPicker by remember { mutableStateOf(false) }
        val own = c.color !in CAT_COLORS
        (CAT_COLORS.map { it as Long? } + listOf(null)).chunked(6).forEach { row ->
            Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
                row.forEach { cc ->
                    val on = if (cc == null) own else cc == c.color
                    val fill = if (cc == null) {
                        if (own) Modifier.background(p.cat(c.color)) else Modifier.background(androidx.compose.ui.graphics.Brush.sweepGradient(RAINBOW))
                    } else Modifier.background(p.cat(cc))
                    Box(Modifier.size(40.dp).clip(CircleShape).then(fill).border(if (on) 3.dp else 0.dp, if (on) p.text else Color.Transparent, CircleShape)
                        .tap { if (cc == null) ownPicker = true else c = c.copy(color = cc) }
                        .semanticsLabel(if (cc == null) tr("Your colour") else tr("Colour")),
                        contentAlignment = Alignment.Center
                    ) { if (cc == null && !own) LineIcon("plus", Color.White, 18.dp) }
                }
            }
        }
        if (ownPicker) {
            val hsv = FloatArray(3).also { android.graphics.Color.colorToHSV(c.color.toInt(), it) }
            AccentPicker(if (own) hsv[0] else 140f, if (own) (hsv[2] - 0.45f).coerceIn(0f, 1f) * 2f else 0.5f, { h, b ->
                val argb = Color.hsl(h.coerceIn(0f, 359.9f), 0.72f, 0.32f + 0.2f * b).toArgb().toLong() and 0xFFFFFFFFL
                c = c.copy(color = argb)
            }) { ownPicker = false }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            EvenText(tr("Picture"), color = p.muted, fontSize = 13.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
            TextButtonSmall(if (allPics) tr("Show less") else tr("Show all")) { allPics = !allPics }
        }
        (if (allPics) Ic.categoryChoices else (listOf(first.icon) + Ic.categoryChoices).distinct().take(12)).chunked(6).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(bottom = 6.dp)) {
                row.forEach { icon ->
                    val on = icon == c.icon
                    Box(
                        Modifier.weight(1f).height(44.dp).clip(RoundedCornerShape(12.dp)).background(if (on) col.copy(alpha = 0.18f) else p.surface2)
                            .tap { c = c.copy(icon = icon) },
                        contentAlignment = Alignment.Center
                    ) { LineIcon(CatArt.choiceKey(c, icon), if (on) col else p.muted, 20.dp) }
                }
            }
        }
        Gap(8.dp)
        DirectionCards(c) { c = it }
        if (moneyIn) {
            Gap(14.dp)
            EvenText(tr("Counts as"), color = p.muted, fontSize = 13.sp, fontWeight = FontWeight.Medium)
            Gap(6.dp)
            Segmented(listOf(true to tr("Income"), false to tr("Other money in")), c.asIncome, { v -> c = c.copy(asIncome = v) })
        }
        if (was != null && id != "other" && id != app.simplewallet.core.MoneyIn.SALARY) {
            Gap(8.dp)
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { TextButtonSmall(tr("Delete category"), p.warn, onDelete) }
        }
    }
}

/** "Where should its 23 entries go?" (25 Dec pick 88 A): the words it learned go along. */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun DeleteCategoryDialog(vm: WalletViewModel, c: app.simplewallet.core.Category, onClose: () -> Unit, onDone: () -> Unit) {
    val p = P
    val d = vm.data
    val n = Ops.categoryUses(d, c.id)
    val near = remember { app.simplewallet.core.Cats.near(d, c.id) }
    var into by remember { mutableStateOf(near.lastOrNull()?.id ?: "other") }
    var more by remember { mutableStateOf(false) }
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onClose,
        title = { EvenText(tr("Delete %1\$s?", c.name)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (n == 0) EvenText(tr("Nothing uses it yet."), color = p.muted, fontSize = 14.sp)
                else {
                    EvenText(if (n == 1) tr("Where should its entry go?") else tr("Where should its %1\$s entries go?", n), color = p.muted, fontSize = 14.sp)
                    androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        (near + d.categories.filter { it.id == into && it !in near }).forEach { x -> Pill(x.name, x.id == into, catIcon(x), p.cat(x.color)) { into = x.id } }
                        Pill(tr("More…"), false) { more = true }
                    }
                    if (d.learned.any { it.value == c.id }) EvenText(tr("The words it learned go along."), color = p.muted, fontSize = 13.sp)
                }
            }
        },
        confirmButton = { TextButtonSmall(tr("Delete"), p.warn) {
            val to = d.categories.firstOrNull { it.id == into }?.name ?: tr("Other")
            vm.update(if (n == 0) tr("%1\$s deleted", c.name) else tr("Deleted %1\$s · its entries moved to %2\$s", c.name, to)) { Ops.deleteCategory(it, c.id, into) }
            onDone()
        } },
        dismissButton = { TextButtonSmall(tr("Cancel"), p.muted, onClose) },
        containerColor = p.surface
    )
    if (more) CategoryPicker(app.simplewallet.core.Cats.page(d, c.isIncome).filter { it.id != c.id }, into, onPick = { into = it; more = false }) { more = false }
}

/**
 * Settings › Categories › On + (pick 1E): the categories exactly as + shows them, for spending and for money coming
 * in. Tapping one hides or shows it there; hidden ones stay on old entries and in Budget, and "More…" on + can still
 * use one.
 */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun CategorySwitches(vm: WalletViewModel) {
    val p = P
    val d = vm.data
    var receive by remember { mutableStateOf(false) }
    EvenText(tr("Looks just like +. Tap a category to hide or show it there; old entries and Budget keep it."),
        color = p.muted, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 4.dp))
    Segmented(listOf(false to tr("When I spend"), true to tr("When money comes in")), receive, { receive = it }, fitLabels = true)
    @Composable fun Label(text: String, c: Color) =
        Text(text, color = c, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 4.dp, top = 6.dp))
    @Composable fun Group(list: List<app.simplewallet.core.Category>, received: Boolean, back: Boolean = false) {
        androidx.compose.foundation.layout.FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            list.forEach { c ->
                val col = p.cat(c.color)
                // Other always shows for spending: entries without a match go there.
                val fixed = !received && c.id == "other"
                val on = if (received) c.onReceived else c.onSpent || fixed
                Row(
                    Modifier.heightIn(min = 36.dp).alpha(if (on) 1f else 0.5f).clip(RoundedCornerShape(12.dp)).background(p.surface)
                        .semantics(mergeDescendants = true) { role = Role.Switch; toggleableState = ToggleableState(on); contentDescription = c.name }
                        .tap { if (!fixed) vm.update { app.simplewallet.core.Cats.setOn(it, c.id, received = received, on = !on) } }
                        .padding(start = 9.dp, end = 12.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    LineIcon(catIcon(c), col, 16.dp)
                    Text(c.name, color = p.text, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                    if (back) Text("↩", color = p.pos, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    if (!on) LineIcon("eyeOff", p.muted, 14.dp)
                }
            }
        }
    }
    val other = d.categories.filter { it.id == "other" && !it.isIncome }
    if (!receive) {
        Label("↑ " + tr("Spending"), p.moneyOut)
        Group(app.simplewallet.core.Cats.page(d, false).filter { it.id != "other" }, false)
        val only = d.categories.filter { !it.isIncome && it.spendOnly }
        if (only.isNotEmpty()) EvenText(tr("%1\$s are only for spending.", only.joinToString(", ") { it.name }), color = p.muted, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 4.dp))
        if (other.isNotEmpty()) { Label("⇅ " + tr("Both ways"), p.acc); Group(other, false) }
    } else {
        Label("↓ " + tr("Money in"), p.pos)
        Group(d.categories.filter { it.isIncome || it.id in app.simplewallet.core.MoneyIn.IN_SPENDING }, true)
        val income = d.categories.filter { it.isIncome && it.asIncome }
        if (income.isNotEmpty()) EvenText(tr("%1\$s count as income.", income.joinToString(", ") { it.name }), color = p.muted, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 4.dp))
        Label("↩ " + tr("Money back (refunds)"), p.pos)
        Group(d.categories.filter { !it.isIncome && app.simplewallet.core.Cats.canReceive(it) && it.id != "other" && it.id !in app.simplewallet.core.MoneyIn.IN_SPENDING }, true, back = true)
        EvenText(tr("A refund lowers what you spent there."), color = p.muted, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 4.dp))
        if (other.isNotEmpty()) { Label("⇅ " + tr("Both ways"), p.acc); Group(other, true) }
    }
}

/**
 * Edit sheet cards (pick 2A): which ways a category is used on +. Lit up = shown there.
 */
@Composable
private fun DirectionCards(c: app.simplewallet.core.Category, set: (app.simplewallet.core.Category) -> Unit) {
    val p = P
    @Composable fun RowScope.DirCard(arrow: String, col: Color, title: String, sub: String, on: Boolean, can: Boolean, flip: () -> Unit) {
        Column(
            Modifier.weight(1f).alpha(if (can) 1f else 0.4f).clip(RoundedCornerShape(16.dp)).background(if (on && can) col.copy(alpha = 0.16f) else p.surface2)
                .border(2.dp, if (on && can) col else Color.Transparent, RoundedCornerShape(16.dp))
                .semantics(mergeDescendants = true) { role = Role.Switch; toggleableState = ToggleableState(on && can); contentDescription = title }
                .tap { if (can) flip() }.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(arrow, color = col, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold)
            Text(title, color = p.text, fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold)
            EvenText(sub, color = p.muted, fontSize = 12.sp)
        }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (c.isIncome) {
            DirCard("↑", p.moneyOut, tr("Spent"), tr("Money in can't be spent"), false, false) {}
            DirCard("↓", p.pos, tr("Received"), tr("Shows when money comes in"), c.onReceived, true) {
                set(c.copy(onReceived = !c.onReceived))
            }
        } else {
            val fixed = c.id == "other"
            DirCard("↑", p.moneyOut, tr("Spent"), if (fixed) tr("Always shows when you pay") else tr("Shows when you pay"), c.onSpent || fixed, true) {
                if (!fixed) set(c.copy(onSpent = !c.onSpent))
            }
            DirCard("↩", p.pos, tr("Refunds"), if (c.spendOnly) tr("Only for spending") else tr("Money back lowers %1\$s", c.name), c.onReceived, app.simplewallet.core.Cats.canReceive(c)) {
                set(c.copy(onReceived = !c.onReceived))
            }
        }
    }
    EvenText(tr("Lit up = shown on + for that. Off only hides it there."), color = p.muted, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 4.dp))
}
