package app.simplewallet.ui

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.core.graphics.drawable.toBitmap
import app.simplewallet.WalletViewModel
import app.simplewallet.core.PayApps
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

const val GOOGLE_WALLET = "com.google.android.apps.walletnfcrel"
private const val PLAY_SERVICES = "com.google.android.gms"

/** Wallets people use most, shown first in the list, with a name for when the app isn't on the phone. */
private val KNOWN = linkedMapOf(
    GOOGLE_WALLET to "Google Wallet",
    "com.paypal.android.p2pmobile" to "PayPal",
    "com.samsung.android.spay" to "Samsung Wallet",
    "com.imaginecurve.curve.prd" to "Curve"
)

data class PayApp(val pkg: String, val label: String, val installed: Boolean)

private fun launchable(pm: PackageManager, pkg: String) = pm.getLaunchIntentForPackage(pkg) != null

private fun label(pm: PackageManager, pkg: String): String? =
    runCatching { pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString() }.getOrNull()

/** The app as a Pay button: its real name, or the known name when it was uninstalled (tapping then opens the Play Store). */
fun payApp(ctx: Context, pkg: String): PayApp? {
    val pm = ctx.packageManager
    if (launchable(pm, pkg)) return PayApp(pkg, label(pm, pkg) ?: KNOWN[pkg] ?: pkg, true)
    return KNOWN[pkg]?.let { PayApp(pkg, it, false) }
}

/** Does this tap-to-pay service say it is for payments (aid-group category="payment")? */
private fun isPayment(pm: PackageManager, si: ServiceInfo, meta: String): Boolean {
    val x = try { si.loadXmlMetaData(pm, meta) } catch (_: Exception) { null } ?: return false
    try {
        var ev = x.eventType
        while (ev != org.xmlpull.v1.XmlPullParser.END_DOCUMENT) {
            if (ev == org.xmlpull.v1.XmlPullParser.START_TAG && x.name == "aid-group") {
                val cat = x.getAttributeValue("http://schemas.android.com/apk/res/android", "category")
                    ?: (0 until x.attributeCount).firstOrNull { x.getAttributeName(it) == "category" }?.let { x.getAttributeValue(it) }
                if (cat == "payment") return true
            }
            ev = x.next()
        }
    } catch (_: Exception) {
    } finally {
        x.close()
    }
    return false
}

/** Apps on this phone that can pay by tapping, best known first. Google Pay's tap service lives in Play services: that means Google Wallet. */
fun findPayApps(ctx: Context): List<PayApp> {
    val pm = ctx.packageManager
    val found = linkedSetOf<String>()
    listOf(
        "android.nfc.cardemulation.action.HOST_APDU_SERVICE" to "android.nfc.cardemulation.host_apdu_service",
        "android.nfc.cardemulation.action.OFF_HOST_APDU_SERVICE" to "android.nfc.cardemulation.off_host_apdu_service"
    ).forEach { (action, meta) ->
        runCatching { pm.queryIntentServices(Intent(action), PackageManager.GET_META_DATA) }.getOrDefault(emptyList()).forEach { r ->
            val si = r.serviceInfo ?: return@forEach
            if (isPayment(pm, si, meta)) found += if (si.packageName == PLAY_SERVICES) GOOGLE_WALLET else si.packageName
        }
    }
    KNOWN.keys.forEach { if (launchable(pm, it)) found += it }
    val apps = found.filter { it != ctx.packageName && launchable(pm, it) }.map { it to (label(pm, it) ?: KNOWN[it] ?: it) }
    val sorted = PayApps.sortFound(apps, KNOWN.keys.toList()).map { PayApp(it.first, it.second, true) }
    // Google Wallet is always offered: without it on the phone its button opens the Play Store.
    return if (sorted.any { it.pkg == GOOGLE_WALLET }) sorted else listOf(PayApp(GOOGLE_WALLET, "Google Wallet", false)) + sorted
}

/** Every app with a home-screen icon, by name, for "Other app…". */
fun allApps(ctx: Context): List<PayApp> {
    val pm = ctx.packageManager
    val i = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
    return runCatching { pm.queryIntentActivities(i, 0) }.getOrDefault(emptyList())
        .mapNotNull { r -> r.activityInfo?.packageName?.let { it to r.loadLabel(pm).toString() } }
        .filter { it.first != ctx.packageName }.distinctBy { it.first }
        .sortedBy { it.second.lowercase() }.map { PayApp(it.first, it.second, true) }
}

/** Opens the app, or its Play Store page when it isn't installed. */
fun openPayApp(ctx: Context, vm: WalletViewModel, app: PayApp) {
    val tries = listOfNotNull(
        ctx.packageManager.getLaunchIntentForPackage(app.pkg),
        Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=${app.pkg}")),
        Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=${app.pkg}"))
    )
    for (i in tries) {
        try { ctx.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); return } catch (_: Exception) { }
    }
    vm.showToast(tr("Couldn't open %1\$s", app.label))
}

@Composable
internal fun AppIcon(pkg: String, size: androidx.compose.ui.unit.Dp = 26.dp, fallback: String = "") {
    val ctx = LocalContext.current
    val icon by produceState<ImageBitmap?>(null, pkg) {
        value = withContext(Dispatchers.IO) {
            runCatching { ctx.packageManager.getApplicationIcon(pkg).toBitmap(96, 96).asImageBitmap() }.getOrNull()
        }
    }
    val bm = icon
    if (bm != null) Image(bm, null, Modifier.size(size).clip(RoundedCornerShape(size / 4)))
    else LetterChip(fallback.take(1).uppercase(), P.surface2, P.text, size)
}

fun Modifier.dashedBorder(color: Color, radius: androidx.compose.ui.unit.Dp): Modifier = drawBehind {
    val w = 1.5.dp.toPx()
    drawRoundRect(
        color, topLeft = Offset(w / 2, w / 2), size = size.copy(size.width - w, size.height - w),
        cornerRadius = CornerRadius(radius.toPx()), style = Stroke(w, pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 4.dp.toPx())))
    )
}

/**
 * Money › Pay & cards: the pay apps as app icons, four to a row, name underneath. "+ Add" fills a free spot in the
 * last row; when the rows are full (or none are added yet) a slim "+ Add pay app" bar sits underneath.
 * In Edit mode each icon gets a remove button and can be dragged to a new place.
 */
@Composable
fun PayButtons(vm: WalletViewModel, ui: Ui) {
    val p = P
    val ctx = LocalContext.current
    val list = vm.data.settings.payApps
    val apps = remember(list) { list.mapNotNull { payApp(ctx, it) } }
    val edit = ui.payEdit && apps.isNotEmpty()
    val bounds = remember { mutableStateMapOf<String, Rect>() }
    var drag by remember { mutableStateOf<String?>(null) }
    var off by remember { mutableStateOf(Offset.Zero) }
    val per = 4

    fun save(l: List<String>) = vm.update(undoable = false) { it.copy(settings = it.settings.copy(payApps = l)) }
    fun add() { ui.payEdit = false; ui.payAdd = 1 }

    @Composable
    fun Slot(modifier: Modifier, label: String, content: @Composable () -> Unit) {
        Column(modifier, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(5.dp)) {
            content()
            Text(label, color = p.text, fontSize = 11.sp, lineHeight = 13.sp, maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
        }
    }

    @Composable
    fun Icon(a: PayApp, modifier: Modifier) {
        val dragging = drag == a.pkg
        Slot(
            modifier.onGloballyPositioned { bounds[a.pkg] = it.boundsInRoot() }
                .zIndex(if (dragging) 1f else 0f)
                .graphicsLayer { if (dragging) { translationX = off.x; translationY = off.y; scaleX = 1.08f; scaleY = 1.08f } }
                .then(
                    if (edit) Modifier.pointerInput(list) {
                        detectDragGestures(
                            onDragStart = { drag = a.pkg; off = Offset.Zero },
                            onDrag = { c, d -> c.consume(); off += d },
                            onDragEnd = {
                                val from = list.indexOf(a.pkg)
                                val c = bounds[a.pkg]?.center?.plus(off)
                                val to = if (c == null) from else list.indices.minByOrNull { i ->
                                    bounds[list[i]]?.center?.let { (it - c).getDistanceSquared() } ?: Float.MAX_VALUE
                                } ?: from
                                drag = null; off = Offset.Zero
                                if (to != from) save(PayApps.move(list, from, to))
                            },
                            onDragCancel = { drag = null; off = Offset.Zero }
                        )
                    } else Modifier.clip(RoundedCornerShape(14.dp)).semantics(mergeDescendants = true) { role = Role.Button }.tap { openPayApp(ctx, vm, a) }
                ),
            a.label
        ) {
            Box(Modifier.size(60.dp)) {
                Box(
                    Modifier.align(Alignment.Center).size(54.dp).clip(RoundedCornerShape(16.dp)).background(p.acc),
                    contentAlignment = Alignment.Center
                ) { AppIcon(a.pkg, 34.dp, a.label) }
                if (edit) Box(
                    Modifier.align(Alignment.TopEnd).offset(x = 8.dp, y = (-8).dp).size(32.dp).clip(CircleShape)
                        .semantics { role = Role.Button; contentDescription = tr("Remove %1\$s", a.label) }
                        .tap { val l = PayApps.remove(list, a.pkg); save(l); if (l.isEmpty()) ui.payEdit = false },
                    contentAlignment = Alignment.Center
                ) {
                    Box(Modifier.size(22.dp).clip(CircleShape).background(p.warn), contentAlignment = Alignment.Center) {
                        LineIcon("close", p.bg, 12.dp)
                    }
                }
            }
        }
    }

    @Composable
    fun AddIcon(modifier: Modifier) {
        Slot(modifier.clip(RoundedCornerShape(14.dp)).semantics(mergeDescendants = true) { role = Role.Button }.tap { add() }, tr("Add")) {
            Box(Modifier.size(60.dp), contentAlignment = Alignment.Center) {
                Box(Modifier.size(54.dp).clip(RoundedCornerShape(16.dp)).dashedBorder(p.dash, 16.dp), contentAlignment = Alignment.Center) {
                    LineIcon("plus", p.acc, 22.dp)
                }
            }
        }
    }

    val spot = !edit && apps.size % per != 0
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        apps.chunked(per).forEachIndexed { r, row ->
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                row.forEach { Icon(it, Modifier.weight(1f)) }
                val last = r == (apps.size - 1) / per
                if (last && spot) AddIcon(Modifier.weight(1f))
                repeat(per - row.size - (if (last && spot) 1 else 0)) { Spacer(Modifier.weight(1f)) }
            }
        }
        if (!spot && !edit) Row(
            Modifier.fillMaxWidth().heightIn(min = 44.dp).clip(RoundedCornerShape(14.dp)).dashedBorder(p.dash, 14.dp)
                .semantics(mergeDescendants = true) { role = Role.Button }.tap { add() }
                .padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center
        ) {
            Text(tr("+ Add pay app"), color = p.acc, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
            if (apps.isEmpty()) Text("  ·  " + tr("Google Wallet, PayPal…"), color = p.muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (edit) EvenText(tr("Drag to reorder"), color = p.muted, fontSize = 12.sp, modifier = Modifier.padding(start = 4.dp))
    }
}

/** Add a pay app: the tap-to-pay apps found on the phone, then "Other app…" with every app. */
@Composable
fun PayAppSheet(vm: WalletViewModel, ui: Ui) {
    val ctx = LocalContext.current
    val step = ui.payAdd
    Sheet(step != 0, onClose = { ui.payAdd = 0 }) {
        if (step == 0) return@Sheet
        val p = P
        val added = vm.data.settings.payApps
        var query by remember { mutableStateOf("") }
        val apps by produceState<List<PayApp>?>(null, step) {
            value = withContext(Dispatchers.IO) { if (step == 1) findPayApps(ctx) else allApps(ctx) }
        }
        if (step == 1) SheetHeader(tr("Add a pay app"), tr("Apps on this phone that can pay by tapping"), onClose = { ui.payAdd = 0 })
        else {
            SheetHeader(tr("Other app"), tr("Any app on this phone, e.g. your bank's"), onClose = { ui.payAdd = 0 })
            InputField(query, { query = it }, tr("Search"), icon = "search")
        }
        val shown = apps
        if (shown == null) EvenText(tr("Looking…"), color = p.muted, fontSize = 14.sp)
        else shown.filter { query.isBlank() || it.label.contains(query.trim(), ignoreCase = true) }.forEach { a ->
            val on = a.pkg in added
            val sub = when {
                on -> tr("Added")
                step == 2 -> null
                !a.installed -> tr("Not on this phone yet: opens the Play Store")
                else -> null
            }
            Row(
                Modifier.fillMaxWidth().heightIn(min = 56.dp).clip(RoundedCornerShape(14.dp)).background(p.surface)
                    .semantics(mergeDescendants = true) { role = Role.Button }
                    .tap {
                        if (!on) vm.update(undoable = false) { it.copy(settings = it.settings.copy(payApps = PayApps.add(it.settings.payApps, a.pkg))) }
                        ui.payAdd = 0
                    }
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                AppIcon(a.pkg, 32.dp, a.label)
                Column(Modifier.weight(1f)) {
                    Text(a.label, color = p.text, fontSize = 15.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (sub != null) Text(sub, color = p.muted, fontSize = 12.sp)
                }
                if (on) LineIcon("check", p.acc, 18.dp)
            }
        }
        if (step == 1) Row(
            Modifier.fillMaxWidth().heightIn(min = 56.dp).clip(RoundedCornerShape(14.dp)).background(p.surface)
                .semantics(mergeDescendants = true) { role = Role.Button }.tap { ui.payAdd = 2 }
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            LetterChip("…", p.surface2, p.text, 32.dp)
            Column(Modifier.weight(1f)) {
                Text(tr("Other app…"), color = p.text, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                Text(tr("Pick any app on this phone"), color = p.muted, fontSize = 12.sp)
            }
        }
    }
}
