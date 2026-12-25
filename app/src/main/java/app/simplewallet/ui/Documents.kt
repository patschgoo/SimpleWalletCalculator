package app.simplewallet.ui

import android.app.Activity
import android.graphics.BitmapFactory
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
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
import androidx.core.content.FileProvider
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import app.simplewallet.DocVault
import app.simplewallet.MainActivity
import app.simplewallet.SavedDoc
import app.simplewallet.WalletViewModel
import app.simplewallet.core.Docs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** The Add document sheet. The photos are JPEG bytes in memory until they are encrypted on Save. */
class DocForm(
    val name: String = "",
    val kind: String = "passport",
    val expiry: String = "",
    val front: ByteArray? = null,
    val back: ByteArray? = null,
    /** A photo came from the Gallery, so its original is still there (pick 5B). */
    val gallery: Boolean = false,
    /** Changing this one, opened with its photos (25 Dec pick 121 A). */
    val edit: DocOpen? = null
) {
    /** The photos differ from the saved ones, so they have to be locked again. */
    val newPhotos: Boolean get() = edit == null || front !== edit.frontBytes || back !== edit.backBytes

    fun copy(name: String = this.name, kind: String = this.kind, expiry: String = this.expiry, front: ByteArray? = this.front, back: ByteArray? = this.back, gallery: Boolean = this.gallery) =
        DocForm(name, kind, expiry, front, back, gallery, edit)
}

/** An unlocked document on screen. Its pictures exist only in memory and go when it closes. */
class DocOpen(val doc: SavedDoc, val front: ImageBitmap, val back: ImageBitmap?, val frontBytes: ByteArray, val backBytes: ByteArray?)

private fun kindIcon(kind: String) = when (kind) { "passport" -> "passport"; "licence" -> "car"; "id" -> "idcard"; else -> "doc" }
private fun kindName(kind: String) = tr(Docs.KINDS.firstOrNull { it.first == kind }?.second ?: "Other")

/** "Expired on 16 Dec", "Expires in 2 months": from three months before (25 Dec pick 119 A); null = still good. */
internal fun docWarn(expiry: String, today: java.time.LocalDate): String? {
    val last = Docs.lastDay(expiry) ?: return null
    return when {
        Docs.over(expiry, today) -> tr("Expired on %1\$s", dateText(last, today))
        !Docs.soon(expiry, today) -> null
        else -> when (val m = java.time.temporal.ChronoUnit.MONTHS.between(today, last)) {
            0L -> tr("Expires on %1\$s", dateText(last, today))
            1L -> tr("Expires in 1 month")
            else -> tr("Expires in %1\$s months", m)
        }
    }
}

/** A kept expiry: "03/2031", or the day in the app's own style; [typed] = as the form reads it. */
private fun expiryText(expiry: String, typed: Boolean = false): String =
    if (expiry.count { it == '/' } == 2) Docs.lastDay(expiry)?.let { shortDate(it, true, if (typed && Dates.style != "mdy") "dmy" else Dates.style) } ?: expiry else expiry

private val NO_LOCK = "Documents need a screen lock on your phone (PIN, pattern or password). Set one in your phone's settings, then try again."

/** Screenshots, screen recording and the Recent apps preview are blocked while a document or its photos are on screen. */
@Composable
private fun SecureWhileShown() {
    val act = LocalContext.current as? Activity
    DisposableEffect(act) {
        (act as? MainActivity)?.let { it.secureHold++ }
        act?.window?.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        onDispose { (act as? MainActivity)?.let { it.secureHold--; it.applySecure() } }
    }
}

/**
 * Money tab › Documents (Settings switch, off by default; 13 Dec picks 2B, 3A): its own section under Pay & cards.
 * Plain rows with a lock: name, front/back and expiry. Never a picture until you unlock one.
 */
@Composable
fun DocumentsSection(vm: WalletViewModel, ui: Ui) {
    val p = P
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) { if (ui.docs == null) ui.docs = withContext(Dispatchers.IO) { DocVault.list(ctx) } }
    val docs = ui.docs ?: emptyList()
    SectionLabel(tr("Documents")) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            LineIcon("lock", p.muted, 13.dp)
            Text(tr("Only on this phone"), color = p.muted, fontSize = 12.sp, fontWeight = FontWeight.Medium, maxLines = 1)
            AddLink { ui.docForm = DocForm() }
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (docs.isEmpty()) Card {
            Text(tr("Passport, driving licence, ID card"), color = p.text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            Gap(4.dp)
            EvenText(tr("Photos of your documents, locked with your fingerprint and kept only on this phone. Never in backups, the cloud or your Gallery."), color = p.muted, fontSize = 14.sp, lineHeight = 19.sp)
        } else Card(padding = 0.dp) {
            Column(Modifier.padding(horizontal = 16.dp, vertical = 2.dp)) {
                docs.forEachIndexed { i, doc ->
                    if (i > 0) Divider()
                    val sub = listOfNotNull(if (doc.hasBack) tr("Front + back") else tr("Front only"), doc.expiry.takeIf { it.isNotEmpty() }?.let { tr("expires %1\$s", expiryText(it)) }).joinToString(" · ")
                    val warn = docWarn(doc.expiry, vm.today)
                    Row(
                        Modifier.fillMaxWidth().semantics(mergeDescendants = true) { role = Role.Button }
                            .tap { openDoc(ctx as? FragmentActivity, vm, ui, doc, scope) }.padding(vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Chip(kindIcon(doc.kind), p.surface2, p.text)
                        Column(Modifier.weight(1f)) {
                            Text(doc.name, color = p.text, fontSize = 16.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(warn ?: sub, color = if (warn != null) p.warn else p.muted, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        LineIcon("lock", p.muted, 16.dp)
                    }
                }
            }
        }
    }
}

/** Fingerprint, face or phone PIN every time (pick 4A), then the photos are decrypted in memory and shown. */
private fun openDoc(act: FragmentActivity?, vm: WalletViewModel, ui: Ui, doc: SavedDoc, scope: CoroutineScope) {
    act ?: return
    if (!DocVault.ready(act)) { vm.showToast(tr(NO_LOCK)); return }
    DocVault.unlock(act, tr("Unlock %1\$s", doc.name), onOk = {
        scope.launch {
            val r = runCatching { withContext(Dispatchers.IO) { DocVault.read(act, doc).let { (f, b) -> DocOpen(doc, DocVault.picture(f).asImageBitmap(), b?.let { DocVault.picture(it) }?.asImageBitmap(), f, b) } } }
            r.onSuccess { ui.docOpen = it }
            r.onFailure { e ->
                vm.showToast(
                    if (e is android.security.keystore.UserNotAuthenticatedException) tr("Couldn't unlock. Try again with your fingerprint or phone PIN.")
                    else tr("This document can't be opened anymore, for example because the phone's screen lock was removed. Delete it and add it again.")
                )
            }
        }
    }, onFail = { vm.showToast(it) })
}

/** The Add document sheet (pick 5B): camera first, Gallery too, with a reminder that the Gallery keeps its original. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DocFormSheet(vm: WalletViewModel, ui: Ui) {
    val f = ui.docForm
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var back by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    fun take(bytes: ByteArray?, fromGallery: Boolean) {
        val cur = ui.docForm ?: return
        if (bytes == null) { vm.showToast(tr("Couldn't read that picture.")); return }
        val n = if (back) cur.copy(back = bytes) else cur.copy(front = bytes)
        ui.docForm = if (fromGallery) n.copy(gallery = true) else n
    }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val file = DocVault.cameraFile(ctx)
        if (!ok) { file.delete(); return@rememberLauncherForActivityResult }
        scope.launch {
            val bytes = withContext(Dispatchers.IO) {
                DocVault.load(ctx, FileProvider.getUriForFile(ctx, ctx.packageName + ".files", file)).also { file.delete() }
            }
            take(bytes, false)
        }
    }
    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) scope.launch { take(withContext(Dispatchers.IO) { DocVault.load(ctx, uri) }, true) }
    }
    fun shoot(isBack: Boolean) {
        back = isBack
        vm.lock.openingOwnScreen()
        try {
            val file = DocVault.cameraFile(ctx).also { it.delete() }
            camera.launch(FileProvider.getUriForFile(ctx, ctx.packageName + ".files", file))
        } catch (e: Exception) { vm.showToast(tr("Couldn't open the camera.")) }
    }
    fun pick(isBack: Boolean) {
        back = isBack
        vm.lock.openingOwnScreen()
        try { gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) } catch (e: Exception) { vm.showToast(tr("Couldn't open the Gallery.")) }
    }

    if (f != null) SecureWhileShown()
    Sheet(f != null, onClose = { vm.close(ui.docFormSlot.typed) { ui.docForm = null } }) {
        if (f == null) return@Sheet
        val p = P
        SheetHeader(if (f.edit != null) tr("Edit document") else tr("Add document"), onClose = { vm.close(ui.docFormSlot.typed) { ui.docForm = null } })
        InputField(f.name, { ui.docForm = f.copy(name = it) }, tr("Name, e.g. Passport"), icon = "pencil")
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Docs.KINDS.forEach { (k, _) ->
                Pill(kindName(k), f.kind == k) {
                    // The name follows the kind until you type your own.
                    val auto = f.name.isBlank() || Docs.KINDS.any { kindName(it.first) == f.name }
                    ui.docForm = f.copy(kind = k, name = if (auto && k != "other") kindName(k) else f.name)
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PhotoSlot(tr("Front"), f.front, Modifier.weight(1f), { shoot(false) }, { pick(false) }) { ui.docForm = f.copy(front = null) }
            PhotoSlot(tr("Back (optional)"), f.back, Modifier.weight(1f), { shoot(true) }, { pick(true) }) { ui.docForm = f.copy(back = null) }
        }
        InputField(f.expiry, { ui.docForm = f.copy(expiry = it) }, tr("Expires (optional), e.g. 03/2031"), icon = "calendar")
        val expiry = Docs.expiry(f.expiry, Dates.style == "mdy")
        if (expiry == null) EvenText(tr("Write it like 03/2031, or with the day like %1\$s.", shortDate(java.time.LocalDate.of(2031, 3, 16), true, if (Dates.style == "mdy") "mdy" else "dmy")), color = p.warn, fontSize = 13.sp)
        if (f.gallery) Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(p.warnSoft).padding(horizontal = 12.dp, vertical = 8.dp)) {
            EvenText(tr("From Gallery: the app keeps a locked copy. The original stays in your Gallery, so delete it there afterwards."), color = p.warn, fontSize = 13.sp, lineHeight = 17.sp)
        } else EvenText(tr("Photos from the camera go straight into the app, never into your Gallery."), color = p.muted, fontSize = 13.sp, lineHeight = 17.sp)
        val name = f.name.trim().ifEmpty { kindName(f.kind) }
        SaveButton(tr("Save on this phone"), f.front != null && expiry != null && !busy) {
            val act = ctx as? FragmentActivity ?: return@SaveButton
            fun saved(list: List<SavedDoc>) { ui.docs = list; ui.docForm = null; vm.showToast(tr("%1\$s saved on this phone", name)) }
            if (f.edit != null && !f.newPhotos) {
                // Only the name or the date: the photos stay locked as they are.
                busy = true
                scope.launch {
                    val r = runCatching { withContext(Dispatchers.IO) { DocVault.update(act, f.edit.doc.id, name, f.kind, expiry ?: "", null); DocVault.list(act) } }
                    busy = false
                    r.onSuccess { saved(it) }.onFailure { vm.showToast(tr("Couldn't save it. Try again.")) }
                }
                return@SaveButton
            }
            if (!DocVault.ready(act)) { vm.showToast(tr(NO_LOCK)); return@SaveButton }
            val front = f.front ?: return@SaveButton
            DocVault.unlock(act, tr("Save %1\$s", name), onOk = {
                busy = true
                scope.launch {
                    val r = runCatching { withContext(Dispatchers.IO) { if (f.edit != null) DocVault.update(act, f.edit.doc.id, name, f.kind, expiry ?: "", front to f.back) else DocVault.add(act, name, f.kind, expiry ?: "", front, f.back); DocVault.list(act) } }
                    busy = false
                    r.onSuccess { saved(it) }
                    r.onFailure { vm.showToast(tr("Couldn't lock it. Try again with your fingerprint or phone PIN.")) }
                }
            }, onFail = { vm.showToast(it) })
        }
    }
}

/** Front or back: Camera and Gallery buttons, or the photo with × to take it away. */
@Composable
private fun PhotoSlot(label: String, bytes: ByteArray?, modifier: Modifier, onCamera: () -> Unit, onGallery: () -> Unit, onClear: () -> Unit) {
    val p = P
    val thumb = remember(bytes) {
        bytes?.let { b -> BitmapFactory.decodeByteArray(b, 0, b.size, BitmapFactory.Options().apply { inSampleSize = 4 })?.asImageBitmap() }
    }
    Box(modifier.height(140.dp).clip(RoundedCornerShape(14.dp)).dashedBorder(p.dash, 14.dp), contentAlignment = Alignment.Center) {
        if (thumb != null) {
            Image(thumb, label, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            Box(
                Modifier.align(Alignment.TopEnd).padding(4.dp).size(40.dp).clip(CircleShape)
                    .semantics { role = Role.Button; contentDescription = tr("Remove %1\$s", label) }.tap(onClear),
                contentAlignment = Alignment.Center
            ) { Box(Modifier.size(28.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.6f)), contentAlignment = Alignment.Center) { LineIcon("close", Color.White, 16.dp) } }
        } else Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(label, color = p.muted, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
            SmallAction(tr("Camera"), "camera", p.acc, p.accInk, onCamera)
            SmallAction(tr("Gallery"), "image", p.surface2, p.text, onGallery)
        }
    }
}

@Composable
private fun SmallAction(text: String, icon: String, bg: Color, fg: Color, onClick: () -> Unit) {
    Row(
        Modifier.heightIn(min = 36.dp).clip(RoundedCornerShape(10.dp)).background(bg)
            .semantics(mergeDescendants = true) { role = Role.Button }.tap(onClick).padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        LineIcon(icon, fg, 16.dp)
        Text(text, color = fg, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

/**
 * A document full screen on black (pick 6A): Front / Back, pinch to zoom, no screenshots. Closes by itself after a
 * minute (tap the timer for one more), when you leave the app, and when the app lock comes on.
 */
@Composable
fun DocShowScreen(vm: WalletViewModel, ui: Ui) {
    val o = ui.docOpen ?: return
    val ctx = LocalContext.current
    SecureWhileShown()
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val obs = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_STOP) ui.docOpen = null }
        owner.lifecycle.addObserver(obs)
        onDispose { owner.lifecycle.removeObserver(obs) }
    }
    if (vm.lock.locked) LaunchedEffect(Unit) { ui.docOpen = null }
    var left by remember(o) { mutableIntStateOf(60) }
    LaunchedEffect(o) {
        while (left > 0) { delay(1000); left-- }
        if (ui.docOpen === o) ui.docOpen = null
    }
    BackHandler { ui.docOpen = null }
    var showBack by remember(o) { mutableStateOf(false) }
    val white = Color(0xFFF1F2F4)
    val grey = Color(0xFF9BA1AB)
    val acc = P.acc
    Column(
        Modifier.fillMaxSize().background(Color.Black)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { }
            .windowInsetsPadding(WindowInsets.statusBars).windowInsetsPadding(WindowInsets.navigationBars)
            .padding(vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(
                Modifier.size(48.dp).clip(RoundedCornerShape(14.dp)).background(Color(0xFF1A1C21))
                    .semantics { role = Role.Button; contentDescription = tr("Close") }.tap { ui.docOpen = null },
                contentAlignment = Alignment.Center
            ) { LineIcon("close", white, 20.dp) }
            Column(Modifier.weight(1f)) {
                Text(o.doc.name, color = white, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(tr("Only on this phone"), color = grey, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            // The same form, filled in (25 Dec pick 121 A).
            Box(
                Modifier.size(48.dp).clip(RoundedCornerShape(14.dp)).background(Color(0xFF1A1C21))
                    .semantics { role = Role.Button; contentDescription = tr("Edit") }.tap {
                        ui.docForm = DocForm(o.doc.name, o.doc.kind, expiryText(o.doc.expiry, typed = true), o.frontBytes, o.backBytes, edit = o)
                        ui.docOpen = null
                    },
                contentAlignment = Alignment.Center
            ) { LineIcon("pencil", white, 20.dp) }
            // Countdown; a tap gives one more minute.
            Row(
                Modifier.heightIn(min = 40.dp).clip(CircleShape).background(acc.copy(alpha = 0.18f))
                    .semantics(mergeDescendants = true) { role = Role.Button; contentDescription = tr("One more minute") }
                    .tap { left += 60 }.padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                LineIcon("timer", acc, 15.dp)
                Text("%d:%02d".format(left / 60, left % 60), color = acc, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
            }
        }
        if (o.back != null) Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp).clip(RoundedCornerShape(12.dp)).background(Color(0xFF22252B)).padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            listOf(false to tr("Front"), true to trAs("doc.back", "Back")).forEach { (b, label) ->
                val on = showBack == b
                Box(
                    Modifier.weight(1f).heightIn(min = 40.dp).clip(RoundedCornerShape(9.dp)).background(if (on) acc.copy(alpha = 0.16f) else Color.Transparent)
                        .semantics { role = Role.Tab }.tap { showBack = b },
                    contentAlignment = Alignment.Center
                ) { Text(label, color = if (on) acc else grey, fontSize = 14.sp, fontWeight = FontWeight.SemiBold) }
            }
        }
        val pic = if (showBack && o.back != null) o.back else o.front
        ZoomImage(pic, o.doc.name, Modifier.weight(1f).fillMaxWidth().padding(horizontal = 16.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
            Row(
                Modifier.clip(CircleShape).background(Color(0xFF22252B)).padding(horizontal = 10.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                LineIcon("eyeOff", grey, 14.dp)
                Text(tr("No screenshots"), color = grey, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            }
        }
        Text(
            tr("Closes by itself after 1 minute and when you leave the app."), color = grey, fontSize = 13.sp, lineHeight = 18.sp,
            textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)
        )
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            Text(
                tr("Delete"), color = P.warn, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.heightIn(min = 44.dp).clip(RoundedCornerShape(10.dp)).semantics { role = Role.Button }
                    .tap {
                        val doc = o.doc
                        vm.ask(tr("Delete %1\$s?", doc.name), tr("The photos are removed from this phone for good."), tr("Delete")) {
                            DocVault.delete(ctx, doc.id)
                            ui.docs = DocVault.list(ctx)
                            ui.docOpen = null
                            vm.showToast(tr("%1\$s deleted", doc.name))
                        }
                    }.padding(horizontal = 16.dp, vertical = 12.dp)
            )
        }
    }
}

/** Pinch to zoom and drag; back to fit when zoomed all the way out. */
@Composable
private fun ZoomImage(bmp: ImageBitmap, label: String, modifier: Modifier) {
    var scale by remember(bmp) { mutableFloatStateOf(1f) }
    var off by remember(bmp) { mutableStateOf(Offset.Zero) }
    Box(modifier.clip(RoundedCornerShape(12.dp)), contentAlignment = Alignment.Center) {
        Image(
            bmp, label,
            Modifier.fillMaxSize()
                .pointerInput(bmp) {
                    detectTransformGestures { _, pan, zoom, _ ->
                        scale = (scale * zoom).coerceIn(1f, 5f)
                        off = if (scale <= 1f) Offset.Zero else off + pan
                    }
                }
                .graphicsLayer { scaleX = scale; scaleY = scale; translationX = off.x; translationY = off.y },
            contentScale = ContentScale.Fit
        )
    }
}
