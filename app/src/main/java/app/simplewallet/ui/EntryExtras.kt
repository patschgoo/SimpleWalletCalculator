package app.simplewallet.ui

import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import app.simplewallet.Receipts
import app.simplewallet.WalletViewModel
import app.simplewallet.core.Favourite
import app.simplewallet.core.Favs
import app.simplewallet.core.Money
import app.simplewallet.core.Tags
import app.simplewallet.core.TxKind
import app.simplewallet.core.WalletData
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** The tag picked on + stays picked for the next entries until it is taken off (pick 6A). */
object StickyTag {
    private fun prefs(ctx: Context) = ctx.getSharedPreferences("sticky_tag", Context.MODE_PRIVATE)
    fun get(ctx: Context, d: WalletData): List<String> =
        prefs(ctx).getString("tags", "")?.split('\n')?.map { it.trim() }?.filter { it.isNotEmpty() }?.distinctBy { it.lowercase() } ?: emptyList()
    fun set(ctx: Context, tags: List<String>) { prefs(ctx).edit().putString("tags", tags.joinToString("\n")).apply() }
}

/**
 * The small chips under the account on + (14 Dec picks): Note (1B), Tag (6A), Receipt (2A) and Split (15A).
 * Each opens only what it needs, so + stays short.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun EntryExtras(vm: WalletViewModel, e: Entry, f: Form, amt: Long?) {
    val p = P
    val d = vm.data
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var tagOpen by remember { mutableStateOf(false) }
    var photoOpen by remember { mutableStateOf(false) }
    var viewPhoto by remember { mutableStateOf(false) }
    val spend = f.kind == TxKind.OUT
    // Also for an entry already there, e.g. an imported one (25 Dec pick 25A); a part of a split stays as it is.
    val old = (e as? Entry.Edit)?.let { ed -> d.txs.firstOrNull { it.id == ed.txId } }
    val canPeople = spend && f.foreign == null && !f.noBudget && !laterPlan(vm, e, f, old).later && (e !is Entry.Edit || (old?.kind == TxKind.OUT && old.group == null && old.fx == null && !old.ro))
    val canSplit = spend && f.foreign == null && !f.noBudget && (e !is Entry.Edit || (old?.kind == TxKind.OUT && old.group == null))

    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val file = Receipts.cameraFile(ctx)
        if (!ok) { file.delete(); return@rememberLauncherForActivityResult }
        scope.launch {
            val name = withContext(Dispatchers.IO) { Receipts.keep(ctx, FileProvider.getUriForFile(ctx, ctx.packageName + ".files", file)).also { file.delete() } }
            if (name == null) vm.showToast(tr("Couldn't read that picture.")) else f.photo = name
        }
    }
    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) scope.launch {
            val name = withContext(Dispatchers.IO) { Receipts.keep(ctx, uri) }
            if (name == null) vm.showToast(tr("Couldn't read that picture.")) else f.photo = name
        }
    }

    // Hold + › Photo of a receipt: the camera opens right away (25 Dec pick 21A).
    fun takePhoto() {
        vm.lock.openingOwnScreen()
        try { val file = Receipts.cameraFile(ctx).also { it.delete() }; camera.launch(FileProvider.getUriForFile(ctx, ctx.packageName + ".files", file)) }
        catch (ex: Exception) { vm.showToast(tr("Couldn't open the camera.")) }
    }
    var snapped by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    androidx.compose.runtime.LaunchedEffect(e) { if (e is Entry.New && e.snap && !snapped) { snapped = true; takePhoto() } }

    // ---- the Lent tab: I lent / I borrowed (pick 8A) ----
    if (f.kind == TxKind.LEND && e is Entry.New && !e.later) Segmented(listOf(false to tr("I lent"), true to tr("I borrowed")), f.borrow, { f.borrow = it }, height = 40.dp, fontSize = 13.sp, onSheet = true)

    // ---- the chips ----
    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (!f.memoOpen) Pill(tr("Note"), false, "note") { f.memoOpen = true }
        f.tags.forEach { t -> Pill("$t  ×", true, "tag") { f.tags = f.tags - t; if (e is Entry.New) StickyTag.set(ctx, f.tags) } }
        Pill(if (f.tags.isEmpty()) tr("Tag") else "+", false, if (f.tags.isEmpty()) "tag" else null) { tagOpen = true }
        if (f.kind == TxKind.OUT || f.kind == TxKind.IN) Pill(if (f.photo == null) tr("Receipt") else tr("Receipt ✓"), f.photo != null, "camera") {
            if (f.photo == null) photoOpen = true else viewPhoto = true
        }
        // How long it can go back, and the warranty, are set on the receipt (25 Dec pick 120 A).
        if (f.photo != null) Pill(f.care()?.let { careShort(it, vm.today) } ?: tr("Remind me"), f.care() != null, "bell") { viewPhoto = true }
    }
    // Second row (audit 4 pick 24A): Favourite and Split, so the chips take two short rows, also in German.
    val favOn = spend && f.favOn(d)
    val splitOpen = f.split.isNotEmpty() || f.people.isNotEmpty()
    // 25 Dec picks 67 A, 69 A. A planned one has its own budget switch.
    val asksLater = laterPlan(vm, e, f, old).asks
    val canParts = canPart(vm, e, f)
    val canBudget = spend && !asksLater && e !is Entry.Later && !f.noBudget && !partsOn(vm, e, f)
    if (spend || (canSplit && !splitOpen)) FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        // Favourite (pick 14C): star this name for the chips above the amount.
        if (spend) Pill(tr("Favourite"), favOn, "star") { f.favTouched = true; f.fav = !favOn }
        if (canSplit && !splitOpen) Pill(tr("Split"), false, "split") {
            val other = d.categories.firstOrNull { !it.isIncome && it.id != f.cat && it.onSpent }?.id ?: return@Pill
            f.split = listOf(other to "")
        }
        if (canParts && f.parts == 0) Pill(tr("Instalments"), false, "repeat") { f.parts = 6 }
        if (canBudget && f.inBudget == null) Pill(tr("Not in my budget"), false, "eyeOff") { f.inBudget = false }
    }
    if (canParts && f.parts > 1) InstalmentCard(f, amt ?: 0L)
    if (canBudget && f.inBudget != null) Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(p.surface).padding(horizontal = 14.dp)) {
        ToggleRow(tr("Count in my budget"), if (f.inBudget == false) tr("Off: it leaves the account, but not your limit") else null, f.inBudget != false, { f.inBudget = f.inBudget == false })
    }
    // Once starred: keep the price too, as a small switch instead of another chip (pick 24A).
    if (favOn && (amt ?: 0L) > 0 && f.foreign == null) ToggleRow(tr("Same price each time"), null, f.favPriceOn(d), { f.favPrice = !f.favPriceOn(d) })
    if (f.memoOpen) InputField(f.memo, { f.memo = it.take(300) }, tr("Note (optional)"), icon = "note")

    // ---- split: the other parts; the first category keeps the rest ----
    if (canSplit && splitOpen) {
        // 25 Dec pick 41A: the same payment over categories, or over the people you paid for.
        if (canPeople || f.people.isNotEmpty()) Segmented(listOf(false to tr("Categories"), true to tr("People")), f.people.isNotEmpty(), { on ->
            if (on != f.people.isNotEmpty()) {
                val other = d.categories.firstOrNull { !it.isIncome && it.id != f.cat && it.onSpent }?.id
                if (on) { f.people = listOf(PersonPart("")); f.split = emptyList() } else { f.people = emptyList(); f.split = listOfNotNull(other?.let { it to "" }) }
            }
        }, height = 40.dp, fontSize = 13.sp, onSheet = true)
        if (f.people.isNotEmpty()) Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(p.surface).padding(horizontal = 12.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { PeopleSplit(vm, f, amt ?: 0L) }
    }
    if (canSplit && f.split.isNotEmpty()) {
        var pickFor by remember { mutableStateOf(-1) }
        val parts = f.split.map { (c, a) -> c to (Money.parse(a) ?: 0L) }
        val rest = (amt ?: 0L) - parts.sumOf { it.second }
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(p.surface).padding(horizontal = 12.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            val main = d.categories.firstOrNull { it.id == f.cat }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.heightIn(min = 40.dp)) {
                main?.let { CatDot(it) }
                Text(main?.name ?: "", color = p.text, fontSize = 14.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(Money.format(rest), style = num(15.sp, color = if (rest <= 0) p.warn else p.text))
            }
            f.split.forEachIndexed { i, (cid, a) ->
                val c = d.categories.firstOrNull { it.id == cid }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).tap { pickFor = i }.heightIn(min = 44.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        c?.let { CatDot(it) }
                        Text(c?.name ?: "", color = p.text, fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    InputField(a, { v -> f.split = f.split.mapIndexed { j, x -> if (j == i) x.first to v else x } }, "0,00", Modifier.width(110.dp), numeric = true, bg = p.surface2)
                    Box(Modifier.size(36.dp).clip(RoundedCornerShape(10.dp)).tap { f.split = f.split.filterIndexed { j, _ -> j != i } }, contentAlignment = Alignment.Center) { LineIcon("close", p.muted, 16.dp) }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                TextButtonSmall(tr("+ Split again")) {
                    val used = f.split.map { it.first }.toSet() + f.cat
                    d.categories.firstOrNull { !it.isIncome && it.onSpent && it.id !in used }?.id?.let { f.split = f.split + (it to "") }
                }
            }
            if (rest <= 0 && (amt ?: 0L) > 0) EvenText(tr("Leave something for the first category, or remove a part."), color = p.warn, fontSize = 12.sp)
        }
        if (pickFor >= 0) CategoryPicker(app.simplewallet.core.Cats.spent(d, f.split.getOrNull(pickFor)?.first ?: f.cat), f.split.getOrNull(pickFor)?.first ?: "",
            onPick = { id -> val i = pickFor; f.split = f.split.mapIndexed { j, x -> if (j == i) id to x.second else x }; pickFor = -1 }, onClose = { pickFor = -1 })
    }

    // ---- tag picker ----
    if (tagOpen) {
        var typed by remember { mutableStateOf("") }
        val known = Tags.all(d).filter { k -> f.tags.none { it.equals(k, true) } }
        BottomPanel(tr("Tag"), onClose = { tagOpen = false }) {
            EvenText(tr("Tags group entries across categories, like a trip or a wedding. The tag stays on for your next entries until you take it off."), color = p.muted, fontSize = 13.sp)
            InputField(typed, { typed = it.take(40) }, tr("New tag, e.g. Italien 2027"), icon = "tag")
            if (Tags.clean(typed).isNotEmpty()) SoftButton(tr("Add “%1\$s”", Tags.clean(typed)), Modifier.fillMaxWidth(), bg = p.accSoft, fg = p.acc) {
                f.tags = (f.tags + Tags.clean(typed)).distinctBy { it.lowercase() }; if (e is Entry.New) StickyTag.set(ctx, f.tags); tagOpen = false
            }
            if (known.isNotEmpty()) FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                known.take(20).forEach { k -> Pill(k, false, "tag") { f.tags = f.tags + k; if (e is Entry.New) StickyTag.set(ctx, f.tags); tagOpen = false } }
            }
        }
    }

    // ---- receipt: camera or gallery ----
    if (photoOpen) BottomPanel(tr("Receipt"), onClose = { photoOpen = false }) {
        EvenText(tr("Kept only in the app, never in your Gallery. Backup files take it along."), color = p.muted, fontSize = 13.sp)
        SoftButton(tr("Take a photo"), Modifier.fillMaxWidth(), bg = p.accSoft, fg = p.acc) {
            photoOpen = false
            takePhoto()
        }
        SoftButton(tr("Pick from Gallery"), Modifier.fillMaxWidth(), bg = p.surface) {
            photoOpen = false
            vm.lock.openingOwnScreen()
            try { gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) } catch (ex: Exception) { vm.showToast(tr("Couldn't open the Gallery.")) }
        }
    }
    if (viewPhoto) f.photo?.let { name ->
        ReceiptViewer(vm, f, name, (listOf(f.note.trim()) + listOfNotNull(amt?.takeIf { it > 0 }?.let { a -> f.foreign?.let { Money.format(a, c = app.simplewallet.core.Currency.of(it)) } ?: Money.format(a) })).filter { it.isNotEmpty() }.joinToString(" · "),
            onClose = { viewPhoto = false }, onRemove = { f.photo = null; f.setCare(null); viewPhoto = false })
    }
}

@Composable
private fun CatDot(c: app.simplewallet.core.Category) {
    val col = P.cat(c.color)
    Box(Modifier.size(28.dp).clip(RoundedCornerShape(8.dp)).background(col.copy(alpha = if (P.dark) 0.2f else 0.13f)), contentAlignment = Alignment.Center) { LineIcon(catIcon(c), col, 14.dp) }
}

/** What is set on a receipt, for its chip: the first day that comes. */
private fun careShort(c: app.simplewallet.core.Care, today: java.time.LocalDate): String {
    val first = listOfNotNull(c.returnBy, c.warrantyBy, c.remindBy).let { l -> l.filter { !it.isBefore(today) }.minOrNull() ?: l.max() }
    return when (first) {
        c.returnBy -> tr("Return by %1\$s", dateText(first, today))
        c.warrantyBy -> tr("Warranty until %1\$s", dateText(first, today))
        else -> tr("Reminder %1\$s", dateText(first, today))
    }
}

/** A receipt photo with what it belongs to and "Remind me": how long it can go back, the warranty, or a day of your own (25 Dec pick 120 A). */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ReceiptViewer(vm: WalletViewModel, f: Form, name: String, about: String, onClose: () -> Unit, onRemove: () -> Unit) {
    val p = P
    val ctx = LocalContext.current
    val bmp = remember(name) { try { Receipts.bitmap(ctx, name) } catch (e: Exception) { null } }
    var picking by remember { mutableStateOf(false) }
    BottomPanel(tr("Receipt"), onClose = onClose) {
        if (about.isNotEmpty()) EvenText(about, color = p.muted, fontSize = 14.sp, modifier = Modifier.padding(horizontal = 4.dp))
        if (bmp != null) Image(bmp.asImageBitmap(), tr("Receipt"), Modifier.fillMaxWidth().heightIn(max = 360.dp).clip(RoundedCornerShape(12.dp)), contentScale = ContentScale.Fit)
        else EvenText(tr("The photo is missing on this phone."), color = p.muted, fontSize = 14.sp)
        val today = vm.today
        val back = app.simplewallet.core.Care.returnBy(f.date)
        val until = app.simplewallet.core.Care.warrantyBy(f.date)
        EvenText(tr("Remind me"), color = p.muted, fontSize = 13.sp, fontWeight = FontWeight.Medium, modifier = Modifier.padding(horizontal = 4.dp))
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            // Too late to bring it back: not offered.
            if (f.kind == TxKind.OUT && (f.careReturn || !back.isBefore(today))) Pill(tr("Return: %1\$s days", app.simplewallet.core.Care.RETURN_DAYS), f.careReturn) { f.careReturn = !f.careReturn }
            if (f.kind == TxKind.OUT && (f.careWarranty || !until.isBefore(today))) Pill(tr("Warranty: %1\$s years", app.simplewallet.core.Care.WARRANTY_YEARS), f.careWarranty) { f.careWarranty = !f.careWarranty }
            Pill(f.careDay?.let { dateText(it, today) + "  ×" } ?: tr("Other day"), f.careDay != null, "calendar") { if (f.careDay != null) f.careDay = null else picking = true }
        }
        fun said(what: app.simplewallet.core.Care.What, last: java.time.LocalDate) = maxOf(app.simplewallet.core.Care.from(what, last), today)
        if (f.careReturn) EvenText(tr("Return by %1\$s, reminder on %2\$s.", dateText(back, today), dateText(said(app.simplewallet.core.Care.What.RETURN, back), today)), color = p.muted, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 4.dp))
        if (f.careWarranty) EvenText(tr("Warranty until %1\$s, reminder on %2\$s.", dateText(until, today), dateText(said(app.simplewallet.core.Care.What.WARRANTY, until), today)), color = p.muted, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 4.dp))
        if (f.care() != null) {
            if (!vm.data.settings.remindOn) EvenText(tr("Payment reminders are off, so nothing comes. Settings › “Reminders & lock” turns them on."), color = p.warn, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 4.dp))
            else EvenText(tr("Kept with the entry when you save it."), color = p.muted, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 4.dp))
        }
        BigButton(tr("Done")) { onClose() }
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { TextButtonSmall(tr("Remove photo"), p.warn) { onRemove() } }
    }
    if (picking) DatePickDialog(vm.today.plusMonths(1), { f.careDay = maxOf(it, vm.today); picking = false }) { picking = false }
}

/**
 * The chips above the amount on + (pick 14C): starred favourites first (with their price, if kept), then recent names.
 * Tap fills the sheet; hold a favourite to take its star off.
 */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
internal fun FavRow(vm: WalletViewModel, f: Form) {
    val p = P
    val d = vm.data
    // The other kinds (25 Dec pick 4A): who paid you, the last moves, the people you lent to.
    if (f.kind == TxKind.MOVE) {
        val moves = Favs.recentMoves(d, vm.today)
        val name = { id: String -> d.accounts.firstOrNull { it.id == id }?.name ?: "" }
        if (moves.isNotEmpty()) RecentRow { moves.forEach { (a, b) -> RecentChip("move", "${name(a)} → ${name(b)}", f.acct == a && f.to == b) { f.acct = a; f.to = b } } }
        return
    }
    if (f.kind == TxKind.LEND) {
        val who = Favs.recentPeople(d, vm.today)
        if (who.isNotEmpty()) RecentRow { who.forEach { n -> RecentChip("user", n, false) { f.note = n } } }
        return
    }
    if (f.kind == TxKind.IN) {
        val names = Favs.recentIn(d, vm.today)
        if (names.isNotEmpty()) RecentRow { names.forEach { v -> RecentChip(d.categories.firstOrNull { it.id == v.categoryId }?.let { catIcon(it) } ?: "cash", v.name, false) { f.fillFav(d, v) } } }
        return
    }
    val favs = Favs.all(d)
    val recent = Favs.recent(d, vm.today, 6)
    if (favs.isEmpty() && recent.isEmpty()) return
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(if (favs.isEmpty()) tr("Recent") else if (recent.isEmpty()) tr("Favourites") else tr("Favourites and recent"),
            color = p.muted, fontSize = 12.sp, fontWeight = FontWeight.Medium, modifier = Modifier.padding(horizontal = 4.dp))
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            favs.forEach { v -> FavChip(v, true, d.settings.hideAmounts, { f.fillFav(d, v) }) {
                vm.update(tr("%1\$s is no longer a favourite", v.name)) { Favs.unstar(it, v.name) }
            } }
            recent.forEach { v -> FavChip(v, false, d.settings.hideAmounts, { f.fillFav(d, v) }, null) }
        }
    }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun FavChip(v: Favourite, star: Boolean, /** "Hide amounts" is on: dots for the price (25 Dec pick 111 A). */ dots: Boolean, onTap: () -> Unit, onHold: (() -> Unit)?) {
    val p = P
    val label = v.name + (v.amountCents?.let { if (dots) " ••" else " " + Money.format(it) } ?: "")
    var held by remember { mutableStateOf(false) }
    Box {
    HoldMenu(held, listOfNotNull(HoldItem("pencil", tr("Fill in"), go = onTap), onHold?.let { HoldItem("star", tr("Remove star"), danger = true, go = it) })) { held = false }
    Row(
        Modifier.heightIn(min = 36.dp).clip(androidx.compose.foundation.shape.CircleShape)
            .background(if (star) p.accSoft else androidx.compose.ui.graphics.Color.Transparent)
            .then(if (star) Modifier else Modifier.border(1.dp, p.line, androidx.compose.foundation.shape.CircleShape))
            .combinedClickable(onClick = onTap, onLongClick = if (onHold != null) ({ held = true }) else null)
            .padding(start = 11.dp, end = 14.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        LineIcon("star", if (star) p.acc else p.muted, 16.dp)
        Text(label, color = if (star) p.acc else p.text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
    }
}

/** "Recent" and its chips in one line that scrolls sideways. */
@Composable
private fun RecentRow(chips: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(tr("Recent"), color = P.muted, fontSize = 12.sp, fontWeight = FontWeight.Medium, modifier = Modifier.padding(horizontal = 4.dp))
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) { chips() }
    }
}

@Composable
private fun RecentChip(icon: String, text: String, on: Boolean, onTap: () -> Unit) {
    val p = P
    Row(
        Modifier.touch48().heightIn(min = 36.dp).clip(androidx.compose.foundation.shape.CircleShape).background(if (on) p.accSoft else androidx.compose.ui.graphics.Color.Transparent)
            .border(1.dp, if (on) p.acc else p.line, androidx.compose.foundation.shape.CircleShape).tap(onTap).padding(start = 11.dp, end = 14.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        LineIcon(icon, if (on) p.acc else p.muted, 16.dp)
        Text(text, color = if (on) p.acc else p.text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}
