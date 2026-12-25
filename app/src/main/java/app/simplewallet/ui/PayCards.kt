package app.simplewallet.ui

import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.simplewallet.WalletViewModel
import app.simplewallet.core.Cards
import app.simplewallet.core.LoyaltyCard
import com.google.mlkit.vision.barcode.common.Barcode as MlBarcode
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.MultiFormatWriter
import com.google.zxing.common.BitMatrix

/** The Add / Edit card sheet. [format] null = a barcode whose kind is worked out from the number. */
data class CardForm(
    val editId: String? = null,
    val name: String = "",
    val number: String = "",
    val format: String? = null,
    val color: Long = Cards.COLORS[0]
) {
    companion object {
        fun of(c: LoyaltyCard) = CardForm(c.id, c.name, c.number, c.format, c.color)
    }
}

/** Square codes; everything else is a line barcode. */
private val SQUARE = setOf(Cards.QR, "AZTEC", "DATA_MATRIX")

/**
 * Money tab › Pay & cards (only with the Settings switch on). Nothing added yet: one welcome card with
 * "+ Pay app" and "+ Loyalty card". Otherwise the pay app icons, then the loyalty cards as an overlapping
 * stack (each shows its top strip, the last one in full), and slim dashed bars to add more.
 */
@Composable
fun PayCardsSection(vm: WalletViewModel, ui: Ui) {
    val p = P
    val cards = vm.data.cards
    val hasApps = vm.data.settings.payApps.isNotEmpty()
    SectionLabel(tr("Pay & cards")) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (hasApps) { if (ui.payEdit) TextButtonSmall(tr("Done")) { ui.payEdit = false } else SmallIconButton("pencil", tr("Edit")) { ui.payEdit = true } }
            if (hasApps || cards.isNotEmpty()) PayAdd(ui)
        }
    }
    if (!hasApps && cards.isEmpty()) {
        Card {
            Text(tr("Pay and show cards from here"), color = p.text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            Gap(4.dp)
            EvenText(tr("Open your pay app in one tap, and show loyalty cards as a barcode at the till."), color = p.muted, fontSize = 14.sp, lineHeight = 19.sp)
            Gap(4.dp)
            ButtonRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SoftButton(tr("+ Pay app"), Modifier.weight(1f), bg = p.acc, fg = p.accInk) { ui.payAdd = 1 }
                SoftButton(tr("+ Loyalty card"), Modifier.weight(1f)) { ui.cardForm = CardForm() }
            }
        }
        return
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        PayButtons(vm, ui)
        Gap(4.dp)
        if (cards.isNotEmpty()) CardStack(cards) { ui.cardShow = it }
    }
}

/** "+ Add": a pay app or a loyalty card. */
@Composable
private fun PayAdd(ui: Ui) {
    val p = P
    var open by remember { mutableStateOf(false) }
    Box {
        AddLink { open = true }
        androidx.compose.material3.DropdownMenu(expanded = open, onDismissRequest = { open = false }, modifier = Modifier.background(p.surface2)) {
            listOf<Pair<String, () -> Unit>>(tr("Loyalty card") to { ui.cardForm = CardForm() }, tr("Pay app") to { ui.payEdit = false; ui.payAdd = 1 }).forEach { (label, go) ->
                androidx.compose.material3.DropdownMenuItem(text = { Text(label, color = p.text, fontSize = 15.sp, fontWeight = FontWeight.Medium, maxLines = 1) }, onClick = { open = false; go() })
            }
        }
    }
}

/** Loyalty cards overlapping like in a wallet: a 46dp strip of each, the last one shown whole. Tap one to show it. */
@Composable
private fun CardStack(cards: List<LoyaltyCard>, onShow: (String) -> Unit) {
    val strip = 46.dp
    val full = 112.dp
    Box(Modifier.fillMaxWidth().height(strip * (cards.size - 1) + full)) {
        cards.forEachIndexed { i, c ->
            val last = i == cards.lastIndex
            Column(
                Modifier.fillMaxWidth().offset(y = strip * i).height(full)
                    .shadow(if (i == 0) 0.dp else 6.dp, RoundedCornerShape(16.dp))
                    .clip(RoundedCornerShape(16.dp)).background(Color(c.color))
                    .semantics(mergeDescendants = true) { role = Role.Button }.tap { onShow(c.id) }
                    .padding(horizontal = 16.dp, vertical = 12.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(c.name, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                    Text(if (c.format in SQUARE) tr("QR code") else tr("Tap to show"), color = Color.White.copy(alpha = 0.85f), fontSize = 12.sp, fontWeight = FontWeight.Medium, maxLines = 1)
                }
                if (last) {
                    Spacer(Modifier.weight(1f))
                    Text("•••• " + c.number.takeLast(4), color = Color.White.copy(alpha = 0.85f), fontSize = 13.sp, letterSpacing = 1.sp)
                }
            }
        }
    }
}

/** A card shown full screen at the till: white, the screen at full brightness and kept on. */
@Composable
fun CardShowScreen(vm: WalletViewModel, ui: Ui) {
    val cards = vm.data.cards
    val start = ui.cardShow?.let { id -> cards.indexOfFirst { it.id == id } }?.takeIf { it >= 0 } ?: return
    val act = LocalContext.current as? Activity
    DisposableEffect(act) {
        val w = act?.window
        val before = w?.attributes?.screenBrightness ?: WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
        w?.let { it.attributes = it.attributes.apply { screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_FULL } }
        w?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onDispose {
            w?.let { it.attributes = it.attributes.apply { screenBrightness = before } }
            w?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }
    BackHandler { ui.cardShow = null }
    val ink = Color(0xFF15171A)
    val grey = Color(0xFF61656D)
    // Swipe left or right to the other cards; the dots show where you are.
    val pager = rememberPagerState(initialPage = start) { cards.size }
    // Looked at, not only swiped past: the app icon's "My cards" opens this one next time (25 Dec pick 118).
    val ctx = LocalContext.current
    androidx.compose.runtime.LaunchedEffect(pager.currentPage) {
        kotlinx.coroutines.delay(1500)
        cards.getOrNull(pager.currentPage)?.let { app.simplewallet.CardUse.shown(ctx, it.id) }
    }
    Column(
        Modifier.fillMaxSize().background(Color.White)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { }
            .windowInsetsPadding(WindowInsets.statusBars).windowInsetsPadding(WindowInsets.navigationBars)
            .padding(vertical = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // The pencil on top changes the card you see, like everywhere.
        Box(Modifier.fillMaxWidth().padding(horizontal = 20.dp), contentAlignment = Alignment.CenterEnd) {
            IconButtonBox("pencil", tr("Edit"), bg = Color(0xFFEEEEE9), tint = ink) { cards.getOrNull(pager.currentPage)?.let { c -> ui.cardShow = null; ui.cardForm = CardForm.of(c) } }
        }
        HorizontalPager(pager, Modifier.weight(1f).fillMaxWidth(), key = { cards.getOrNull(it)?.id ?: it }) { i ->
            val card = cards.getOrNull(i) ?: return@HorizontalPager
            Column(
                Modifier.fillMaxSize().padding(horizontal = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(20.dp)
            ) {
                Box(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Color(card.color)).padding(16.dp),
                    contentAlignment = Alignment.Center
                ) { Text(card.name, color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                val square = card.format in SQUARE
                val matrix = remember(card.number, card.format) { encode(card.number, card.format) }
                // The code takes the space that's left, so the number below it is never pushed off a short or sideways screen.
                androidx.compose.foundation.layout.BoxWithConstraints(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    if (matrix != null) {
                        val pad = if (square) 8.dp else 12.dp
                        val room = (maxHeight - pad * 2).coerceAtLeast(40.dp)
                        val m = if (square) Modifier.size(minOf(maxWidth * 0.8f, 320.dp, room)) else Modifier.fillMaxWidth().height(minOf(150.dp, room))
                        Box(Modifier.background(Color.White).padding(pad)) { Bars(matrix, m) }
                    } else EvenText(tr("This number can't be drawn as a code. Show the number instead."), color = grey, fontSize = 14.sp, textAlign = TextAlign.Center)
                }
                Text(Cards.spaced(card.number), color = ink, fontSize = 22.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 1.5.sp, textAlign = TextAlign.Center)
                Text(tr("Screen at full brightness"), color = grey, fontSize = 13.sp)
            }
        }
        if (cards.size > 1) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                cards.indices.forEach { i ->
                    Box(Modifier.size(7.dp).clip(CircleShape).background(if (i == pager.currentPage) ink else Color(0xFFC9C8C2)))
                }
            }
            val others = cards.filterIndexed { i, _ -> i != pager.currentPage }.map { it.name }
            val list = if (others.size > 2) others.take(2).joinToString(", ") + " …" else others.joinToString(", ")
            Text(tr("Swipe for %1\$s", list), color = grey, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = 20.dp))
        }
        Row(Modifier.padding(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(
                Modifier.weight(1f).heightIn(min = 56.dp).clip(RoundedCornerShape(16.dp)).background(Color(0xFFEEEEE9)).tap { ui.cardShow = null },
                contentAlignment = Alignment.Center
            ) { Text(tr("Done"), color = ink, fontSize = 16.sp, fontWeight = FontWeight.Bold) }
        }
    }
}

/** The code's modules, one cell each, or null when the number can't be drawn in any format. */
private fun encode(number: String, format: String): BitMatrix? {
    val hints = mapOf(EncodeHintType.MARGIN to 0, EncodeHintType.CHARACTER_SET to "UTF-8")
    fun tryOne(f: String): BitMatrix? = runCatching {
        MultiFormatWriter().encode(number, BarcodeFormat.valueOf(f), 0, 0, hints)
    }.getOrNull()
    return tryOne(format) ?: tryOne(Cards.CODE_128) ?: tryOne(Cards.QR)
}

/** Draws a code black on white; each run of dark cells in a row is one rectangle. */
@Composable
private fun Bars(m: BitMatrix, modifier: Modifier) {
    Canvas(modifier) {
        val cw = size.width / m.width
        val ch = size.height / m.height
        for (y in 0 until m.height) {
            var x = 0
            while (x < m.width) {
                if (!m.get(x, y)) { x++; continue }
                val start = x
                while (x < m.width && m.get(x, y)) x++
                // A hair wider so neighbouring cells never leave a thin gap.
                drawRect(Color.Black, Offset(start * cw, y * ch), Size((x - start) * cw + 0.5f, ch + 0.5f))
            }
        }
    }
}

/** Scans a card's code with Google's scanner (no camera permission needed); [onCode] gets the text and its format. */
private fun scan(ctx: Context, vm: WalletViewModel, onCode: (String, String?) -> Unit) {
    try {
        com.google.mlkit.vision.codescanner.GmsBarcodeScanning.getClient(ctx).startScan()
            .addOnSuccessListener { b -> b.rawValue?.takeIf { it.isNotBlank() }?.let { onCode(it.trim(), formatName(b.format)) } }
            .addOnFailureListener { vm.showToast(tr("The scanner isn't available. Type the number instead.")) }
    } catch (_: Exception) {
        vm.showToast(tr("The scanner isn't available. Type the number instead."))
    }
}

private fun formatName(f: Int): String? {
    return when (f) {
        MlBarcode.FORMAT_QR_CODE -> Cards.QR
        MlBarcode.FORMAT_CODE_128 -> Cards.CODE_128
        MlBarcode.FORMAT_EAN_13 -> Cards.EAN_13
        MlBarcode.FORMAT_EAN_8 -> Cards.EAN_8
        MlBarcode.FORMAT_UPC_A -> "UPC_A"
        MlBarcode.FORMAT_UPC_E -> "UPC_E"
        MlBarcode.FORMAT_CODE_39 -> "CODE_39"
        MlBarcode.FORMAT_CODE_93 -> "CODE_93"
        MlBarcode.FORMAT_CODABAR -> "CODABAR"
        MlBarcode.FORMAT_ITF -> "ITF"
        MlBarcode.FORMAT_PDF417 -> "PDF_417"
        MlBarcode.FORMAT_AZTEC -> "AZTEC"
        MlBarcode.FORMAT_DATA_MATRIX -> "DATA_MATRIX"
        else -> null
    }
}

/** Add or edit a loyalty card: scan it or type the number, a name and a colour. */
@Composable
fun CardFormSheet(vm: WalletViewModel, ui: Ui) {
    val f = ui.cardForm
    val ctx = LocalContext.current
    Sheet(f != null, onClose = { vm.close(ui.cardFormSlot.typed) { ui.cardForm = null } }) {
        if (f == null) return@Sheet
        val p = P
        SheetHeader(if (f.editId != null) tr("Edit card") else tr("New card"), onClose = { vm.close(ui.cardFormSlot.typed) { ui.cardForm = null } })
        BigButton(tr("Scan the card's code"), true, bg = p.accSoft, fg = p.acc, sub = tr("Barcode or QR code, with the camera")) {
            scan(ctx, vm) { text, format -> ui.cardForm = ui.cardForm?.copy(number = text, format = format) }
        }
        InputField(f.name, { ui.cardForm = f.copy(name = it) }, tr("Name, e.g. Lidl Plus"), icon = "pencil")
        InputField(f.number, { v -> ui.cardForm = f.copy(number = v.trim()) }, tr("Card number"), icon = "card")
        val square = f.format in SQUARE
        Segmented(listOf(false to tr("Barcode"), true to tr("QR code")), square, { q ->
            ui.cardForm = f.copy(format = if (q) Cards.QR else null)
        })
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(tr("Colour"), color = p.muted, fontSize = 13.sp, fontWeight = FontWeight.Medium, modifier = Modifier.padding(end = 4.dp))
            Cards.COLORS.forEach { c ->
                val on = c == f.color
                Box(
                    Modifier.size(32.dp).clip(CircleShape).then(if (on) Modifier.border(2.dp, p.text, CircleShape) else Modifier)
                        .padding(if (on) 4.dp else 0.dp).clip(CircleShape).background(Color(c))
                        .semantics { selected = on; role = Role.RadioButton }.tap { ui.cardForm = f.copy(color = c) }
                )
            }
        }
        val number = f.number.trim()
        val format = f.format ?: Cards.guessFormat(number)
        val ok = f.name.isNotBlank() && number.isNotEmpty()
        if (number.isNotEmpty() && !Cards.fits(number, format)) EvenText(tr("This number doesn't fit that code, so it's shown as a plain barcode."), color = p.muted, fontSize = 13.sp)
        FormFooter {
            SaveButton(if (f.name.isBlank()) tr("Enter a name") else if (!ok) tr("Enter the card number") else if (f.editId != null) tr("Save") else tr("Save card"), ok) {
                val id = f.editId
                vm.update(if (id == null) tr("Added %1\$s", f.name.trim()) else trAs("toast.saved", "Saved")) { d ->
                    if (id == null) Cards.add(d, f.name, number, format, f.color) else Cards.edit(d, id, f.name, number, format, f.color)
                }
                ui.cardForm = null
            }
        }
        if (f.editId != null) {
            val id = f.editId
            val i = vm.data.cards.indexOfFirst { it.id == id }
            if (vm.data.cards.size > 1) ButtonRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SoftButton(tr("Move up"), Modifier.weight(1f), fg = if (i > 0) p.text else p.muted) { if (i > 0) vm.remember { Cards.move(it, id, -1) } }
                SoftButton(tr("Move down"), Modifier.weight(1f), fg = if (i < vm.data.cards.size - 1) p.text else p.muted) { if (i < vm.data.cards.size - 1) vm.remember { Cards.move(it, id, 1) } }
            }
            DeleteLine {
                vm.ask(tr("Delete %1\$s?", f.name), null, tr("Delete")) {
                    vm.update(tr("%1\$s deleted", f.name)) { Cards.delete(it, id) }
                    ui.cardForm = null
                }
            }
        }
    }
}
