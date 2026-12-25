package app.simplewallet.ui

import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.background
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import app.simplewallet.WalletViewModel
import app.simplewallet.core.HomeParts
import kotlin.math.roundToInt

/**
 * Rows that change places by dragging the ≡ on the right. A screen reader gets "Move up" and "Move down" on it instead.
 * [onMove] is called once, when the finger lifts.
 */
@Composable
internal fun <T> DragRows(items: List<T>, id: (T) -> String, name: (T) -> String, onMove: (Int, Int) -> Unit, row: @Composable RowScope.(T) -> Unit) {
    val p = P
    val step = with(LocalDensity.current) { 64.dp.toPx() }
    var held by remember { mutableStateOf<String?>(null) }
    var dy by remember { mutableFloatStateOf(0f) }
    val now by rememberUpdatedState(items)
    val move by rememberUpdatedState(onMove)
    val from = items.indexOfFirst { id(it) == held }
    val to = if (from < 0) -1 else (from + (dy / step).roundToInt()).coerceIn(0, items.lastIndex)
    Column(Modifier.fillMaxWidth()) {
        items.forEachIndexed { i, x -> key(id(x)) {
            val mine = i == from
            // The others make room while one is dragged past them.
            val shift = when { from < 0 || mine -> 0f; i in (from + 1)..to -> -step; i in to until from -> step; else -> 0f }
            Row(
                Modifier.fillMaxWidth().height(64.dp).zIndex(if (mine) 1f else 0f).offset { IntOffset(0, (if (mine) dy else shift).roundToInt()) }.padding(vertical = 4.dp)
                    .then(if (mine) Modifier.shadow(8.dp, RoundedCornerShape(16.dp)) else Modifier).clip(RoundedCornerShape(16.dp)).background(if (mine) p.surface2 else p.surface).padding(start = 16.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                row(x)
                Box(
                    Modifier.size(48.dp).semantics {
                        contentDescription = tr("Move %1\$s", name(x))
                        customActions = listOfNotNull(
                            if (i > 0) CustomAccessibilityAction(tr("Move up")) { move(i, i - 1); true } else null,
                            if (i < items.lastIndex) CustomAccessibilityAction(tr("Move down")) { move(i, i + 1); true } else null)
                    }.pointerInput(id(x)) {
                        detectVerticalDragGestures(
                            onDragStart = { held = id(x); dy = 0f },
                            onDragCancel = { held = null; dy = 0f },
                            onDragEnd = {
                                val a = now.indexOfFirst { id(it) == held }
                                val b = (a + (dy / step).roundToInt()).coerceIn(0, now.lastIndex)
                                held = null; dy = 0f
                                if (a >= 0 && a != b) move(a, b)
                            }) { c, d -> c.consume(); dy += d }
                    }, contentAlignment = Alignment.Center) { LineIcon("menu", p.muted, 18.dp) }
            }
        } }
    }
}

/** Home › Arrange: the order of Home's parts, and which ones you see (25 Dec pick 81 A). */
@Composable
fun ArrangeHomeScreen(vm: WalletViewModel, ui: Ui) {
    val p = P
    val s = vm.data.settings
    val wide = isWideLayout()
    val off = HomeParts.off(s, wide)
    fun name(id: String) = when (id) {
        HomeParts.TOTAL -> tr("Total balance"); HomeParts.LEFT -> tr("Left to spend"); HomeParts.ACCOUNTS -> tr("Accounts"); HomeParts.RECENT -> tr("Recent")
        HomeParts.COMING -> tr("Coming up"); HomeParts.MONTH -> tr("This month"); else -> tr("Recurring")
    }
    SettingsPage(tr("Arrange Home"), ui) {
        DragRows(HomeParts.order(s), { it }, ::name, { a, b -> vm.setSettings { HomeParts.move(it, a, b) } }) { id ->
            EvenText(name(id), Modifier.weight(1f), color = if (id in off) p.muted else p.text, fontSize = 16.sp, fontWeight = FontWeight.Medium)
            Box(Modifier.size(56.dp, 48.dp).semantics(mergeDescendants = true) { role = Role.Switch; toggleableState = ToggleableState(id !in off); contentDescription = name(id) }
                .tap { vm.setSettings { HomeParts.switch(it, id, wide) } }, contentAlignment = Alignment.Center) { Switch(id !in off) }
        }
        EvenText(tr("Drag ≡ to move a part. Switch off what you don't need."), color = p.muted, fontSize = 13.sp, modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp))
        if (off.isNotEmpty() && s.homeOff != null || s.homeOrder.isNotEmpty()) TextButtonSmall(tr("Put back as it was")) {
            vm.setSettings { it.copy(homeOrder = emptyList(), homeOff = null, homeShows = app.simplewallet.core.HomeShows.BOTH) }
        }
    }
}
