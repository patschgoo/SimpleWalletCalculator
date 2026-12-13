package app.simplewallet.ui

import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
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
    val cats = d.categories.filter { it.isIncome == moneyIn }
    var sel by remember(moneyIn) { mutableStateOf(cats.firstOrNull()?.id) }
    val c = cats.firstOrNull { it.id == sel } ?: cats.firstOrNull()
    Column(
        Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars).verticalScroll(rememberScrollState())
            .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        PageHeader(tr("Categories")) { ui.page = null }
        Segmented(listOf(0 to tr("Spending"), 1 to tr("Money in"), 2 to tr("On +")), tab, { tab = it })
        if (tab == 2) { CategorySwitches(vm); return@Column }
        EvenText(if (moneyIn) tr("For money you receive. Income ones count as income; the others (tax back, gifts, things sold) are other money in. Received money can also use a spending category: then it's money back.")
            else tr("Tap a category to change it. Limits per category are optional; the monthly limit is in Settings."), color = p.muted, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 4.dp))
        if (c != null) {
            val col = p.cat(c.color)
            Card {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Chip(catIcon(c), col.copy(alpha = if (p.dark) 0.2f else 0.13f), col, 48.dp, 24.dp, 14.dp)
                    Box(Modifier.weight(1f)) {
                        // Saved a moment after typing stops (not on every letter); an empty name is never saved.
                        var name by remember(c.id) { mutableStateOf(c.name) }
                        LaunchedEffect(c.id, name) {
                            kotlinx.coroutines.delay(700)
                            val t = name.trim()
                            if (t.isNotEmpty() && t != c.name) vm.update { d -> d.categories.firstOrNull { it.id == c.id }?.let { Ops.updateCategory(d, it.copy(name = t)) } ?: d }
                        }
                        InputField(name, { name = it }, tr("Name"), bg = p.surface2)
                    }
                }
                Gap(14.dp)
                EvenText(tr("Picture"), color = p.muted, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                Gap(6.dp)
                Ic.categoryChoices.chunked(6).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(bottom = 6.dp)) {
                        row.forEach { icon ->
                            val on = icon == c.icon
                            Box(
                                Modifier.weight(1f).height(44.dp).clip(RoundedCornerShape(12.dp)).background(if (on) col.copy(alpha = 0.18f) else p.surface2)
                                    .tap { vm.update { Ops.updateCategory(it, c.copy(icon = icon)) } },
                                contentAlignment = Alignment.Center
                            ) { LineIcon(CatArt.choiceKey(c, icon), if (on) col else p.muted, 20.dp) }
                        }
                    }
                }
                Gap(8.dp)
                EvenText(tr("Colour"), color = p.muted, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                Gap(6.dp)
                // Eleven colours plus "your own" (a shade + brightness picker), six per row across the full width.
                var ownPicker by remember(c.id) { mutableStateOf(false) }
                val own = c.color !in CAT_COLORS
                (CAT_COLORS.map { it as Long? } + listOf(null)).chunked(6).forEach { row ->
                    Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
                        row.forEach { cc ->
                            val on = if (cc == null) own else cc == c.color
                            val fill = if (cc == null) {
                                if (own) Modifier.background(p.cat(c.color)) else Modifier.background(androidx.compose.ui.graphics.Brush.sweepGradient(RAINBOW))
                            } else Modifier.background(p.cat(cc))
                            Box(Modifier.size(40.dp).clip(CircleShape).then(fill).border(if (on) 3.dp else 0.dp, if (on) p.text else Color.Transparent, CircleShape)
                                .tap { if (cc == null) ownPicker = true else vm.update { Ops.updateCategory(it, c.copy(color = cc)) } }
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
                        vm.update { Ops.updateCategory(it, c.copy(color = argb)) }
                    }) { ownPicker = false }
                }
                Gap(14.dp)
                if (moneyIn) {
                    EvenText(tr("Counts as"), color = p.muted, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                    Gap(6.dp)
                    Segmented(listOf(true to tr("Income"), false to tr("Other money in")), c.asIncome, { v -> vm.update { Ops.updateCategory(it, c.copy(asIncome = v)) } })
                } else
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Column(Modifier.weight(1f).tap { ui.entry = Entry.CategoryLimit(c.id) }) {
                        EvenText(tr("Monthly limit · tap to type"), color = p.text, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                        Text(if (c.limitCents > 0) fmt.plain(c.limitCents) else tr("No limit"), style = num(18.sp, color = p.acc))
                    }
                    IconButtonBox("minus", tr("Lower limit"), bg = p.surface2, size = 40.dp) { vm.update { Ops.updateCategory(it, c.copy(limitCents = maxOf(0, c.limitCents - 1_000))) } }
                    IconButtonBox("plus", tr("Raise limit"), bg = p.surface2, size = 40.dp) { vm.update { Ops.updateCategory(it, c.copy(limitCents = c.limitCents + 1_000)) } }
                }
                if (c.id != "other" && c.id != app.simplewallet.core.MoneyIn.SALARY) {
                    Gap(12.dp)
                    SoftButton(tr("Delete category"), Modifier.fillMaxWidth(), fg = p.warn) {
                        val into = if (moneyIn) tr("Income") else tr("Other")
                        vm.ask(tr("Delete %1\$s?", c.name), tr("Its entries move to %1\$s.", into), tr("Delete")) {
                            vm.update(tr("Deleted %1\$s · its entries moved to %2\$s", c.name, into)) { Ops.deleteCategory(it, c.id) }
                            sel = null
                        }
                    }
                }
            }
        }
        (cats.map { it.id } + "__new").chunked(3).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { id ->
                    val cat = cats.firstOrNull { it.id == id }
                    if (cat == null) {
                        Column(
                            Modifier.weight(1f).clip(RoundedCornerShape(18.dp)).border(1.5.dp, p.dash, RoundedCornerShape(18.dp))
                                .tap { vm.update { dd -> val (d2, nid) = Ops.addCategory(dd, tr("New category"), 0xFF0284C7, "gift", moneyIn = moneyIn); sel = nid; d2 } }.padding(12.dp),
                            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Chip("plus", p.surface2, p.muted, 36.dp, 18.dp, 11.dp)
                            EvenText(tr("New"), color = p.muted, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            Text(" ", fontSize = 11.sp)
                        }
                    } else {
                        val col = p.cat(cat.color)
                        val on = c?.id == cat.id
                        val shown = if (moneyIn) cat.onReceived else cat.onSpent
                        Column(
                            Modifier.weight(1f).alpha(if (shown || on) 1f else 0.5f).clip(RoundedCornerShape(18.dp)).background(p.surface)
                                .then(if (on) Modifier.border(1.5.dp, col, RoundedCornerShape(18.dp)) else if (p.dark) Modifier.border(1.dp, p.edge, RoundedCornerShape(18.dp)) else Modifier)
                                .tap { sel = cat.id }.padding(12.dp),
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
}

/**
 * Every category once, with a Spent and a Received switch: off only hides it from + (old entries, Budget
 * and Chart keep it). One-way categories have just the switch that fits (Tax back: Received only).
 */
@Composable
private fun CategorySwitches(vm: WalletViewModel) {
    val p = P
    val d = vm.data
    EvenText(tr("Pick which categories show on +. Switched off ones stay on old entries and in Budget, and \"More…\" on + can still use one."),
        color = p.muted, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 4.dp))
    @Composable fun Head(title: String) {
        Row(Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 2.dp), verticalAlignment = Alignment.CenterVertically) {
            EvenText(title, color = p.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            Text(tr("Spent"), color = p.muted, fontSize = 11.sp, modifier = Modifier.width(52.dp), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
            androidx.compose.foundation.layout.Spacer(Modifier.width(6.dp))
            Text(tr("Received"), color = p.muted, fontSize = 11.sp, modifier = Modifier.width(52.dp), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        }
    }
    @Composable fun SwitchCell(can: Boolean, on: Boolean, label: String, flip: () -> Unit) {
        Box(Modifier.width(52.dp), contentAlignment = Alignment.Center) {
            if (can) Box(Modifier.semantics(mergeDescendants = true) { role = Role.Switch; toggleableState = ToggleableState(on); contentDescription = label }.tap(flip).padding(vertical = 6.dp)) { Switch(on) }
            else Text("–", color = p.dash, fontSize = 14.sp)
        }
    }
    listOf(tr("Spending") to d.categories.filter { !it.isIncome }, tr("Money in") to d.categories.filter { it.isIncome }).forEach { (title, list) ->
        Card(padding = 12.dp) {
            Head(title)
            list.forEach { c ->
                val col = p.cat(c.color)
                Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Chip(catIcon(c), col.copy(alpha = if (p.dark) 0.2f else 0.13f), col, 34.dp, 18.dp, 10.dp)
                    EvenText(c.name, color = p.text, fontSize = 14.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                    // Other always shows for spending: entries without a match go there.
                    SwitchCell(app.simplewallet.core.Cats.canSpend(c), c.onSpent || c.id == "other", tr("%1\$s on Spent", c.name)) {
                        vm.update { app.simplewallet.core.Cats.setOn(it, c.id, received = false, on = !c.onSpent) }
                    }
                    SwitchCell(app.simplewallet.core.Cats.canReceive(c), c.onReceived, tr("%1\$s on Received", c.name)) {
                        vm.update { app.simplewallet.core.Cats.setOn(it, c.id, received = true, on = !c.onReceived) }
                    }
                }
            }
        }
    }
}
