package app.simplewallet.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import app.simplewallet.WalletViewModel
import kotlinx.coroutines.launch
import kotlin.math.roundToInt
import kotlin.properties.ReadWriteProperty
import kotlin.reflect.KProperty

/**
 * A form open in the app: what is in it now and what it opened with, so a stray tap beside it only asks when something
 * was changed (25 Dec pick 106 A). It lives in [Ui], so the app lock doesn't empty it (pick 104 A).
 */
internal class FormSlot<T : Any>(private val prefilled: (T) -> Boolean = { false }, private val same: (T, T) -> Boolean = { a, b -> a == b }) : ReadWriteProperty<Any?, T?> {
    private var now by mutableStateOf<T?>(null)
    private var start: T? = null
    val typed: Boolean get() = now?.let { n -> start?.let { !same(it, n) } ?: false || prefilled(n) } ?: false
    override fun getValue(thisRef: Any?, property: KProperty<*>): T? = now
    override fun setValue(thisRef: Any?, property: KProperty<*>, value: T?) {
        if (now == null || value == null) start = value
        now = value
    }
}

/** "Discard what you typed?" when [typed], else closes at once. Keep typing is the big answer; a tap beside the question keeps it too. */
internal fun WalletViewModel.close(typed: Boolean, close: () -> Unit) {
    if (!typed) close()
    else confirm = WalletViewModel.Confirm(tr("Discard what you typed?"), null, tr("Keep typing"), {}, tr("Discard"), close, safe = true)
}

/** For forms that keep what is typed themselves: [values] now against what they were when the form opened. */
@Composable
internal fun guarded(vm: WalletViewModel, vararg values: Any?, onClose: () -> Unit): () -> Unit {
    val now by rememberUpdatedState(values.toList())
    val start = remember { values.toList() }
    val close by rememberUpdatedState(onClose)
    return remember(vm) { { vm.close(now != start) { close() } } }
}

/** A sheet you can pull down to close it (25 Dec pick 97 A), from its top line or once its content is at the top. */
@Composable
internal fun Modifier.pullClose(on: Boolean, onClose: () -> Unit): Modifier {
    if (!on) return this
    val scope = rememberCoroutineScope()
    val close by rememberUpdatedState(onClose)
    val far = with(LocalDensity.current) { 110.dp.toPx() }
    val fast = with(LocalDensity.current) { 900.dp.toPx() }
    var y by remember { mutableFloatStateOf(0f) }
    val back = remember { Animatable(0f) }
    fun end(speed: Float) {
        val go = y > far || (speed > fast && y > far / 6)
        if (go) close()
        scope.launch {
            // Closing, it slides out from where it is and is gone by then; a question first, or not far enough, and it goes back up.
            if (go) kotlinx.coroutines.delay(280)
            back.snapTo(y)
            back.animateTo(0f) { y = value }
        }
    }
    val nested = remember(far) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (y <= 0f || available.y >= 0f) return Offset.Zero
                val used = maxOf(available.y, -y)
                y += used
                return Offset(0f, used)
            }
            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                // Only the finger pulls it, not the swing of a list that reaches its top.
                if (source != NestedScrollSource.UserInput || available.y <= 0f) return Offset.Zero
                y += available.y
                return Offset(0f, available.y)
            }
            override suspend fun onPreFling(available: Velocity): Velocity {
                if (y <= 0f) return Velocity.Zero
                end(available.y)
                return available
            }
        }
    }
    val drag = rememberDraggableState { d -> y = maxOf(0f, y + d) }
    return this.offset { IntOffset(0, y.roundToInt()) }.nestedScroll(nested).draggable(drag, Orientation.Vertical, onDragStopped = { v -> end(v) })
}
