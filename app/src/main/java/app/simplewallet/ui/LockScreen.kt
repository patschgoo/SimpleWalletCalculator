package app.simplewallet.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import app.simplewallet.MainActivity
import app.simplewallet.WalletViewModel
import kotlinx.coroutines.delay

/** A line-drawn fingerprint (no emoji), the same as in the mock-up. */
@Composable
fun FingerprintIcon(color: Color, size: Dp) {
    val paths = remember {
        listOf(
            "M12 11c0 3.5-1 6.5-3 9", "M8.5 5.6A6 6 0 0 1 18 10.5c0 1.6-.1 3.1-.4 4.5", "M6 8.5A6 6 0 0 0 6 13c0 1.6-.4 3-1.1 4.2",
            "M15 12c0 2.8-.6 5.3-1.6 7.5", "M9 11a3 3 0 0 1 6 0", "M17.4 18c-.3.8-.6 1.5-1 2.2", "M4 5.5A9 9 0 0 1 12 2a9 9 0 0 1 8.6 6.3"
        ).map { PathParser().parsePathString(it).toPath() }
    }
    androidx.compose.foundation.Canvas(Modifier.size(size)) {
        val k = this.size.width / 24f
        scale(k, k, pivot = androidx.compose.ui.geometry.Offset.Zero) {
            paths.forEach { drawPath(it, color, style = Stroke(width = 1.5f, cap = StrokeCap.Round)) }
        }
    }
}

/** The app's wallet mark in an accent square. */
@Composable
private fun LockLogo() {
    val p = P
    Box(Modifier.size(56.dp).clip(RoundedCornerShape(16.dp)).background(p.acc), contentAlignment = Alignment.Center) {
        LineIcon("bank", p.accInk, 28.dp)
    }
}

/**
 * Four dots and a number pad. [fingerprint] puts a fingerprint key bottom left (starts a scan).
 * Calls [onPin] with all four digits and clears itself after a wrong one.
 */
@Composable
fun PinPad(title: String, sub: String?, error: String?, fingerprint: (() -> Unit)?, errorTick: Int = 0, onPin: (String) -> Boolean) {
    val p = P
    var pin by remember { mutableStateOf("") }
    // Keyed on a counter too: the same "Wrong PIN" again must show again.
    var shownError by remember(error, errorTick) { mutableStateOf(error) }
    Column(Modifier.fillMaxWidth().widthIn(max = 380.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(title, color = p.text, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
        if (sub != null) { Gap(4.dp); Text(sub, color = p.muted, fontSize = 13.sp, textAlign = TextAlign.Center) }
        Gap(18.dp)
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            repeat(4) { i ->
                val filled = i < pin.length
                Box(Modifier.size(14.dp).clip(CircleShape).then(if (filled) Modifier.background(p.text) else Modifier.border(1.5.dp, p.muted, CircleShape)))
            }
        }
        Box(Modifier.height(28.dp), contentAlignment = Alignment.Center) {
            if (shownError != null) Text(shownError!!, color = p.over, fontSize = 13.sp, fontWeight = FontWeight.Medium)
        }
        val keys = listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "fp", "0", "del")
        keys.chunked(3).forEach { row ->
            Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                row.forEach { k ->
                    val mod = Modifier.weight(1f).aspectRatio(1.25f).clip(RoundedCornerShape(20.dp))
                    when (k) {
                        "fp" -> if (fingerprint != null) Box(mod.tap(fingerprint).semanticsLabel(tr("Use fingerprint")), contentAlignment = Alignment.Center) { FingerprintIcon(p.acc, 30.dp) } else Spacer(Modifier.weight(1f))
                        "del" -> Box(mod.tap { pin = pin.dropLast(1) }.semanticsLabel(tr("Delete")), contentAlignment = Alignment.Center) { LineIcon("backspace", p.text, 24.dp) }
                        else -> Box(mod.background(p.surface2).tap {
                            if (pin.length < 4) {
                                pin += k; shownError = null
                                if (pin.length == 4) { val ok = onPin(pin); if (!ok) pin = "" }
                            }
                        }, contentAlignment = Alignment.Center) { Text(k, color = p.text, fontSize = 24.sp, fontWeight = FontWeight.Medium) }
                    }
                }
            }
        }
    }
}

/** Shown over everything while the app is locked: PIN pad with a fingerprint key; the scan starts by itself. */
@Composable
fun LockScreen(vm: WalletViewModel) {
    val p = P
    val lock = vm.lock
    val act = LocalContext.current as? MainActivity
    val bio = lock.useBio && act?.canUseBiometric() == true
    var error by remember { mutableStateOf<String?>(null) }
    var tries by remember { mutableStateOf(0) }
    var noScreenLock by remember { mutableStateOf(false) }
    var now by remember { mutableStateOf(android.os.SystemClock.elapsedRealtime()) }
    LaunchedEffect(Unit) { if (bio) act?.promptBiometric() }
    LaunchedEffect(lock.waitUntil) { while (android.os.SystemClock.elapsedRealtime() < lock.waitUntil) { now = android.os.SystemClock.elapsedRealtime(); delay(500) }; now = android.os.SystemClock.elapsedRealtime() }
    val waitSec = ((lock.waitUntil - now + 999) / 1000).coerceAtLeast(0)
    Column(Modifier.fillMaxSize().background(p.bg).windowInsetsPadding(WindowInsets.safeDrawing).padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Spacer(Modifier.weight(0.6f))
        LockLogo()
        Gap(16.dp)
        PinPad(tr("Enter your PIN"), if (bio) tr("Or use your fingerprint") else null,
            if (waitSec > 0) tr("Too many tries. Wait %1\$s s.", waitSec) else error,
            if (bio) ({ act?.promptBiometric() }) else null, tries) { pin ->
            val ok = lock.tryPin(pin)
            if (!ok) tries++
            if (!ok) error = if (lock.waitUntil > android.os.SystemClock.elapsedRealtime()) tr("Too many tries. Wait %1\$s s.", lock.waitSeconds) else tr("Wrong PIN")
            ok
        }
        Spacer(Modifier.weight(1f))
        if (noScreenLock) EvenText(tr("Your phone has no screen lock, so the PIN can't be reset. Set up a screen lock in Android's settings, then tap here again."),
            color = p.muted, fontSize = 13.sp, textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().widthIn(max = 380.dp).clip(RoundedCornerShape(14.dp)).background(p.surface).padding(12.dp))
        TextButtonSmall(tr("Forgot PIN?"), p.muted) { if (act?.forgotPin() == false) noScreenLock = true }
    }
}

/** Set a new PIN: type it, then once more. */
@Composable
fun PinSetupDialog(onDone: (String?) -> Unit) {
    val p = P
    var first by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var tries by remember { mutableStateOf(0) }
    Dialog(onDismissRequest = { onDone(null) }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(Modifier.fillMaxSize().background(p.bg).windowInsetsPadding(WindowInsets.safeDrawing).padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Row(Modifier.fillMaxWidth()) { TextButtonSmall(tr("Cancel"), p.muted) { onDone(null) } }
            Spacer(Modifier.weight(0.5f))
            if (first == null) PinPad(tr("Choose a 4-digit PIN"), tr("You'll use it when your fingerprint doesn't work."), error, null, tries) { pin -> first = pin; error = null; true }
            else PinPad(tr("Type it once more"), null, error, null, tries) { pin ->
                if (pin == first) { onDone(pin); true } else { first = null; tries++; error = tr("The PINs didn't match. Start again."); false }
            }
            Spacer(Modifier.weight(1f))
        }
    }
}

/** Asks for the current PIN before a lock setting is loosened (turning it off, a longer wait, a new PIN). */
@Composable
fun PinCheckDialog(vm: WalletViewModel, onDone: (Boolean) -> Unit) {
    val p = P
    val lock = vm.lock
    var error by remember { mutableStateOf<String?>(null) }
    var tries by remember { mutableStateOf(0) }
    Dialog(onDismissRequest = { onDone(false) }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(Modifier.fillMaxSize().background(p.bg).windowInsetsPadding(WindowInsets.safeDrawing).padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Row(Modifier.fillMaxWidth()) { TextButtonSmall(tr("Cancel"), p.muted) { onDone(false) } }
            Spacer(Modifier.weight(0.5f))
            PinPad(tr("Enter your PIN"), tr("To change the app lock"), error, null, tries) { pin ->
                val ok = lock.checkPin(pin)
                if (!ok) tries++
                if (ok) onDone(true)
                else error = if (lock.waitUntil > android.os.SystemClock.elapsedRealtime()) tr("Too many tries. Wait %1\$s s.", lock.waitSeconds) else tr("Wrong PIN")
                ok
            }
            Spacer(Modifier.weight(1f))
        }
    }
}
