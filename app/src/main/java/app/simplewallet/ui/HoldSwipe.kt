package app.simplewallet.ui

import android.os.Build
import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.input.pointer.util.addPointerInputChange
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.simplewallet.WalletViewModel
import app.simplewallet.core.Account
import app.simplewallet.core.AccountKind
import app.simplewallet.core.Bulk
import app.simplewallet.core.Ops
import app.simplewallet.core.Tx
import app.simplewallet.core.TxKind
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

/** One line of a menu that opens when something is held (25 Dec pick 98 A). */
internal class HoldItem(val icon: String, val label: String, val danger: Boolean = false, val go: () -> Unit)

/** The same small menu for everything that can be held: what fits, nothing happens before a tap. */
@Composable
internal fun HoldMenu(open: Boolean, items: List<HoldItem>, onClose: () -> Unit) {
    val p = P
    DropdownMenu(expanded = open, onDismissRequest = onClose, modifier = Modifier.background(p.surface2)) {
        items.forEach { x ->
            val c = if (x.danger) p.warn else p.text
            DropdownMenuItem(
                text = { Text(x.label, color = c, fontSize = 15.sp, fontWeight = FontWeight.Medium) },
                leadingIcon = { LineIcon(x.icon, if (x.danger) p.warn else p.acc, 20.dp) },
                onClick = { onClose(); x.go() }
            )
        }
    }
}

/** The kinds of entry that can be written again. */
private val AGAIN = setOf(TxKind.OUT, TxKind.IN, TxKind.MOVE, TxKind.LEND, TxKind.BILL)

internal fun canAgain(t: Tx): Boolean = t.kind in AGAIN && t.trade == null

/** The same thing again, today (25 Dec pick 20 A). */
internal fun addAgain(ui: Ui, t: Tx) { ui.entry = Entry.New(if (t.kind == TxKind.BILL) TxKind.OUT else t.kind, like = t.id) }

/** What fits an entry that is held. */
private fun entryItems(vm: WalletViewModel, ui: Ui, t: Tx, hidden: Boolean): List<HoldItem> = listOfNotNull(
    if (canAgain(t)) HoldItem("repeat", tr("Add again today")) { addAgain(ui, t) } else null,
    if (t.kind == TxKind.OUT && t.trade == null && refundLeft(vm.ledger, t) > 0) HoldItem("undo", tr("Got money back")) { ui.entry = Entry.New(kind = TxKind.IN, refundOf = t.id) } else null,
    if (!Bulk.locked(t)) HoldItem("check", tr("Select several")) { selTap(vm, ui, t) } else null,
    HoldItem(if (hidden) "eye" else "eyeOff", if (hidden) tr("Show again") else tr("Hide")) {
        vm.update(if (hidden) tr("Showing it again") else tr("Hidden · still counted")) { Ops.toggleHidden(it, "t:${t.id}") }
    },
    if (canDelete(t)) HoldItem("trash", tr("Delete"), danger = true) { askDelete(vm, t) } else null
)

/** A goal's entry is undone on the goal itself. */
private fun canDelete(t: Tx) = !t.ro && t.kind != TxKind.GOAL

/** An entry in a list: a tap opens it, holding it shows the menu, a short swipe to the left uncovers Again and Delete (25 Dec picks 98 A, 99 B). */
@Composable
internal fun EntryRow(vm: WalletViewModel, ui: Ui, fmt: Fmt, t: Tx, showAccount: Boolean, /** Fees and taxes of a trade belong to it. */ own: Boolean = true, onOpen: () -> Unit) {
    val hidden = "t:${t.id}" in vm.data.hidden
    val selecting = ui.selTx.isNotEmpty()
    var menu by remember { mutableStateOf(false) }
    val row = @Composable {
        Box {
            TxRowCompact(t, vm.ledger, fmt, vm.today, hidden, showAccount, selected = t.id in ui.selTx, selecting = selecting,
                onLongClick = if (!own) null else ({ if (selecting) selTap(vm, ui, t) else menu = true })) {
                if (selecting) { if (own) selTap(vm, ui, t) } else onOpen()
            }
            HoldMenu(menu, if (menu) entryItems(vm, ui, t, hidden) else emptyList()) { menu = false }
        }
    }
    val buttons = if (!own || selecting) emptyList() else listOfNotNull(
        if (canAgain(t)) HoldItem("repeat", tr("Again")) { addAgain(ui, t) } else null,
        if (canDelete(t)) HoldItem("trash", tr("Delete"), danger = true) { askDelete(vm, t) } else null
    )
    if (buttons.isEmpty()) row() else SwipeRow(ui.swiped == t.id, { ui.swiped = if (it) t.id else if (ui.swiped == t.id) null else ui.swiped }, buttons, row)
}

/** [content] slides left under a finger and stays open with [buttons] on the right; swiped back, tapped or another row opened, it closes. */
@Composable
private fun SwipeRow(open: Boolean, setOpen: (Boolean) -> Unit, buttons: List<HoldItem>, content: @Composable () -> Unit) {
    val p = P
    val one = 84.dp
    val wide = with(LocalDensity.current) { one.toPx() } * buttons.size
    val x = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val isOpen by rememberUpdatedState(open)
    val change by rememberUpdatedState(setOpen)
    LaunchedEffect(open, wide) { x.animateTo(if (open) -wide else 0f, tween(180)) }
    Box {
        if (x.value < 0f) Row(Modifier.matchParentSize().padding(vertical = 5.dp), horizontalArrangement = Arrangement.End) {
            buttons.forEach { b ->
                Column(
                    Modifier.width(one).fillMaxHeight().padding(start = 6.dp).clip(RoundedCornerShape(12.dp)).background(if (b.danger) p.warnSoft else p.accSoft).tap { change(false); b.go() },
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center
                ) {
                    val c = if (b.danger) p.warn else p.acc
                    LineIcon(b.icon, c, 16.dp)
                    FitLabel(b.label, c, 12.5.sp, FontWeight.SemiBold)
                }
            }
        }
        Box(
            Modifier.offset { IntOffset(x.value.roundToInt(), 0) }.background(p.surface).pointerInput(wide) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val was = isOpen
                    var at = x.value
                    fun move(by: Float) { at = (at + by).coerceIn(-wide * 1.1f, 0f); val to = at; scope.launch { x.snapTo(to) } }
                    // To the right on a closed row is left for the page behind it.
                    val drag = awaitHorizontalTouchSlopOrCancellation(down.id) { c, over -> if (over < 0f || was) { c.consume(); move(over) } }
                    if (drag != null) {
                        horizontalDrag(drag.id) { move(it.positionChange().x); it.consume() }
                        val to = if (was) at < -wide * 0.8f else at < -wide * 0.3f
                        if (to != was) change(to) else scope.launch { x.animateTo(if (to) -wide else 0f, tween(180)) }
                    }
                }
            }
        ) {
            content()
            // Uncovered, a tap on the row only closes it.
            if (open) Box(Modifier.matchParentSize().tap { change(false) }.semanticsLabel(tr("Close")))
        }
    }
}

/** Holding an account, on Home and in Money: its bills or stocks, and what else can be done with it. [content] gets what to call when held. */
@Composable
internal fun AccountHold(vm: WalletViewModel, ui: Ui, fmt: Fmt, a: Account, content: @Composable (() -> Unit) -> Unit) {
    var menu by remember(a.id) { mutableStateOf(false) }
    var peek by remember(a.id) { mutableStateOf(false) }
    val other = vm.data.accounts.firstOrNull { it.id != a.id && !it.archived }
    Box {
        content { menu = true }
        HoldMenu(menu, listOfNotNull(
            if (a.kind == AccountKind.CASH) HoldItem("cash", tr("Bills and coins")) { peek = true }
            else if (a.kind == AccountKind.DEPOT && a.stocks.isNotEmpty()) HoldItem(if (a.crypto) "coin" else "trend", if (a.crypto) tr("Coins") else tr("Stocks")) { peek = true } else null,
            if (a.coinsOnly) null else HoldItem("adjust", tr("Correct balance")) { ui.entry = Entry.SetBalance(a.id) },
            if (a.coinsOnly || other == null) null else HoldItem("move", tr("Move money")) { ui.entry = Entry.New(TxKind.MOVE, a.id, other.id) },
            HoldItem("menu", tr("Sort accounts")) { ui.openPage(Page.ACCOUNTS) }
        )) { menu = false }
    }
    if (peek) { if (a.kind == AccountKind.DEPOT) DepotPeekDialog(vm, ui, fmt, a.id) { peek = false } else CashPeekDialog(vm, ui, a.id) { peek = false } }
}

/** A swipe to the left or right on [this], for months and stories (25 Dec pick 100 A). Null: nothing that way. */
@Composable
internal fun Modifier.flick(onLeft: (() -> Unit)?, onRight: (() -> Unit)?): Modifier {
    val left by rememberUpdatedState(onLeft)
    val right by rememberUpdatedState(onRight)
    return pointerInput(Unit) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            var sum = 0f
            val drag = awaitHorizontalTouchSlopOrCancellation(down.id) { c, over -> c.consume(); sum = over } ?: return@awaitEachGesture
            val done = horizontalDrag(drag.id) { sum += it.positionChange().x; it.consume() }
            if (done && sum < -32.dp.toPx()) left?.invoke() else if (done && sum > 32.dp.toPx()) right?.invoke()
        }
    }
}

/**
 * The four pages lie side by side: a swipe anywhere goes to the next one (25 Dec pick 101 A). Rows and things that
 * scroll sideways on the page take the swipe first.
 */
@Composable
internal fun SwipePages(on: Boolean, tab: Tab, go: (Tab) -> Unit, content: @Composable () -> Unit) {
    val x = remember { Animatable(0f) }
    var width by remember { mutableFloatStateOf(1f) }
    val scope = rememberCoroutineScope()
    val now by rememberUpdatedState(tab)
    val to by rememberUpdatedState(go)
    Box(Modifier.fillMaxSize().then(if (!on) Modifier else Modifier.pointerInput(Unit) {
        width = size.width.toFloat()
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            var sum = 0f
            val speed = VelocityTracker()
            fun next(): Tab? = Tab.entries.getOrNull(now.ordinal + if (sum < 0) 1 else -1)
            // It follows the finger, and hardly moves where there is no further page.
            fun follow() { val s = sum * if (next() == null) 0.12f else 1f; scope.launch { x.snapTo(s) } }
            val drag = awaitHorizontalTouchSlopOrCancellation(down.id) { c, over -> c.consume(); sum = over } ?: return@awaitEachGesture
            follow()
            val done = horizontalDrag(drag.id) { sum += it.positionChange().x; speed.addPointerInputChange(it); it.consume(); follow() }
            val v = speed.calculateVelocity().x
            val page = next()
            val far = abs(sum) > width * 0.28f || (abs(v) > 700.dp.toPx() && v * sum > 0 && abs(sum) > 24.dp.toPx())
            scope.launch {
                if (done && far && page != null) {
                    val side = if (sum < 0) -1 else 1
                    x.animateTo(side * width, tween(120))
                    to(page)
                    x.snapTo(-side * width * 0.4f)
                }
                x.animateTo(0f, tween(180))
            }
        }
    })) {
        Box(Modifier.fillMaxSize().graphicsLayer { translationX = x.value }) { content() }
    }
}

/** A page's place: kept while another one is open, and back on top with a second tap on its name in the bar (25 Dec pick 102 A). */
@Composable
internal fun pageScroll(ui: Ui): ScrollState {
    val s = rememberScrollState()
    OnTop(ui) { s.animateScrollTo(0) }
    return s
}

@Composable
internal fun pageList(ui: Ui): LazyListState {
    val s = rememberLazyListState()
    OnTop(ui) { s.animateScrollToItem(0) }
    return s
}

@Composable
private fun OnTop(ui: Ui, go: suspend () -> Unit) {
    val before = remember { ui.toTop }
    LaunchedEffect(ui.toTop) { if (ui.toTop != before) go() }
}

/** One short buzz when something was saved, paid or deleted (25 Dec pick 103 A). It follows the phone's own touch vibration switch. */
@Composable
internal fun Buzz(vm: WalletViewModel) {
    val view = LocalView.current
    val before = remember { vm.buzz }
    LaunchedEffect(vm.buzz) {
        if (vm.buzz != before) view.performHapticFeedback(if (Build.VERSION.SDK_INT >= 30) HapticFeedbackConstants.CONFIRM else HapticFeedbackConstants.CONTEXT_CLICK)
    }
}
