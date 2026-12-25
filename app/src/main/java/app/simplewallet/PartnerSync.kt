package app.simplewallet

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.DocumentsContract
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import androidx.core.content.ContextCompat
import androidx.lifecycle.viewModelScope
import app.simplewallet.core.Partner
import app.simplewallet.ui.tr
import app.simplewallet.ui.trN
import com.google.android.gms.nearby.Nearby
import com.google.android.gms.nearby.connection.AdvertisingOptions
import com.google.android.gms.nearby.connection.ConnectionInfo
import com.google.android.gms.nearby.connection.ConnectionLifecycleCallback
import com.google.android.gms.nearby.connection.ConnectionResolution
import com.google.android.gms.nearby.connection.ConnectionsClient
import com.google.android.gms.nearby.connection.DiscoveredEndpointInfo
import com.google.android.gms.nearby.connection.DiscoveryOptions
import com.google.android.gms.nearby.connection.EndpointDiscoveryCallback
import com.google.android.gms.nearby.connection.Payload
import com.google.android.gms.nearby.connection.PayloadCallback
import com.google.android.gms.nearby.connection.PayloadTransferUpdate
import com.google.android.gms.nearby.connection.Strategy
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * The shared key with the partner's phone (pick 12). It is kept only in the app's preferences, itself locked
 * with a key in Android Keystore. It is never in wallet.json or a backup file. The shared folder's address is kept here too.
 */
object PartnerKeys {
    private const val PREFS = "partner"
    private const val ALIAS = "simplewallet.partner.v1"
    private fun prefs(ctx: Context) = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private fun keystoreKey(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        val spec = KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).setKeySize(256).build()
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").apply { init(spec) }.generateKey()
    }

    private fun b64(b: ByteArray) = android.util.Base64.encodeToString(b, android.util.Base64.NO_WRAP)
    private fun unb64(s: String) = android.util.Base64.decode(s, android.util.Base64.NO_WRAP)

    fun save(ctx: Context, key: ByteArray) {
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.ENCRYPT_MODE, keystoreKey())
        prefs(ctx).edit().putString("key", b64(c.iv + c.doFinal(key))).commit()
    }

    fun get(ctx: Context): ByteArray? = try {
        val box = unb64(prefs(ctx).getString("key", null) ?: return null)
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.DECRYPT_MODE, keystoreKey(), GCMParameterSpec(128, box, 0, 12))
        c.doFinal(box, 12, box.size - 12)
    } catch (e: Exception) { null }

    /** "Remove partner's phone": the key goes; the next pairing makes a new one. */
    fun forget(ctx: Context) {
        PartnerFolder.uri(ctx)?.let { AutoBackupFolder.release(ctx, it.toString()) }
        prefs(ctx).edit().clear().commit()
    }

    fun folder(ctx: Context): String? = prefs(ctx).getString("folder", null)
    fun setFolder(ctx: Context, uri: String?) { prefs(ctx).edit().apply { if (uri == null) remove("folder") else putString("folder", uri) }.apply() }
}

/** Packets in and out of the wallet. Call on the main thread. */
object PartnerSync {
    /** This phone's packet, locked with the key. Local changes are noted first, so they win against older ones. */
    fun outgoing(ctx: Context, vm: WalletViewModel): ByteArray? {
        val key = PartnerKeys.get(ctx) ?: return null
        if (vm.data.share == null) return null
        val (d1, text) = Partner.packet(vm.data, System.currentTimeMillis(), vm.today)
        vm.remember { d1 }
        return Partner.seal(key, text)
    }

    /** Takes in the partner's packet. Returns the number of entries that came in or changed, or null when it can't be used. */
    fun incoming(ctx: Context, vm: WalletViewModel, bytes: ByteArray, quiet: Boolean): Int? {
        val key = PartnerKeys.get(ctx) ?: return null
        val text = Partner.open(key, bytes) ?: return null
        val r = Partner.apply(vm.data, text, System.currentTimeMillis())
        val err = r.error
        if (err != null) {
            if (err.startsWith(Partner.OTHER_MAIN)) vm.showToast(tr("Not synced: your partner's main currency is %1\$s, yours is %2\$s. Pick the same one on both phones.", err.removePrefix(Partner.OTHER_MAIN), vm.data.settings.currency))
            return null
        }
        val name = r.data.share?.partnerName?.ifBlank { null } ?: tr("partner")
        val msg = when {
            r.changed > 0 -> trN(r.changed, "%1\$s entries new or changed from %2\$s", r.changed.toString(), name)
            quiet -> null
            else -> tr("Up to date with %1\$s", name)
        }
        vm.update(msg, undoable = false) { r.data }
        return r.changed
    }
}

/**
 * The optional shared folder (pick 12a C): each phone writes its own locked file there and reads the partner's.
 * Each phone writes only its own file, so the two never write the same file. Works in any folder both phones can
 * open (Nextcloud, or a cloud app that offers folders in Android's picker).
 */
object PartnerFolder {
    private fun fileName(id: String) = "SimpleWallet-share-$id.swshare"

    fun uri(ctx: Context): Uri? = PartnerKeys.folder(ctx)?.let { runCatching { Uri.parse(it) }.getOrNull() }
        ?.takeIf { u -> ctx.contentResolver.persistedUriPermissions.any { it.uri == u && it.isWritePermission } }

    private fun children(ctx: Context, tree: Uri): Map<String, String> {
        val found = HashMap<String, String>()
        val treeId = DocumentsContract.getTreeDocumentId(tree)
        ctx.contentResolver.query(DocumentsContract.buildChildDocumentsUriUsingTree(tree, treeId),
            arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_DISPLAY_NAME), null, null, null)?.use { c ->
            while (c.moveToNext()) { val id = c.getString(0); val name = c.getString(1); if (id != null && name != null) found[name] = id }
        }
        return found
    }

    /** The partner's file (any other share file while the partner isn't known yet). Off the main thread. */
    fun read(ctx: Context, me: String, partnerId: String?): List<ByteArray> = try {
        val tree = uri(ctx) ?: return emptyList()
        children(ctx, tree).filter { (name, _) ->
            if (partnerId != null) name == fileName(partnerId) else name.startsWith("SimpleWallet-share-") && name != fileName(me)
        }.mapNotNull { (_, id) ->
            runCatching { ctx.contentResolver.openInputStream(DocumentsContract.buildDocumentUriUsingTree(tree, id))?.use { it.readBytes() } }.getOrNull()
        }
    } catch (e: Exception) { emptyList() }

    /** Writes this phone's own file, replacing the last one. Off the main thread. */
    fun write(ctx: Context, me: String, bytes: ByteArray): Boolean = try {
        val tree = uri(ctx) ?: throw java.io.IOException("no folder")
        val cr = ctx.contentResolver
        val doc = children(ctx, tree)[fileName(me)]?.let { DocumentsContract.buildDocumentUriUsingTree(tree, it) }
            ?: DocumentsContract.createDocument(cr, DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree)), "application/octet-stream", fileName(me))
            ?: throw java.io.IOException("not created")
        cr.openOutputStream(doc, "wt")?.use { it.write(bytes) } != null
    } catch (e: Exception) { false }

    /** Reads the partner's file, takes it in, then writes this phone's own. */
    fun sync(ctx: Context, vm: WalletViewModel, quiet: Boolean) {
        val st = vm.data.share ?: return
        if (uri(ctx) == null) return
        val app = ctx.applicationContext
        vm.viewModelScope.launch {
            val files = withContext(Dispatchers.IO) { read(app, st.me, st.partnerId) }
            var took = false
            for (f in files) if (PartnerSync.incoming(app, vm, f, quiet) != null) took = true
            val out = PartnerSync.outgoing(app, vm) ?: return@launch
            val ok = withContext(Dispatchers.IO) { write(app, st.me, out) }
            if (!quiet && !ok) vm.showToast(tr("Couldn't write to the shared folder"))
            else if (!quiet && !took && files.isEmpty()) vm.showToast(tr("Nothing from %1\$s in the folder yet", vm.data.share?.partnerName?.ifBlank { null } ?: tr("partner")))
        }
    }

    /** Leaving the app: just this phone's file, so the partner gets the latest. */
    fun writeOnly(ctx: Context, vm: WalletViewModel) {
        val st = vm.data.share ?: return
        if (uri(ctx) == null) return
        val out = PartnerSync.outgoing(ctx, vm) ?: return
        val app = ctx.applicationContext
        Thread { write(app, st.me, out) }.start()
    }
}

/**
 * Nearby sync (picks 12a C, 2A): both phones tap Sync now; they find each other over Bluetooth or Wi-Fi (no
 * internet), swap their locked packets and hang up. Only the paired phone is connected to; anything else can't open the packet anyway.
 */
@SuppressLint("MissingPermission")
class PartnerNearby(
    private val ctx: Context,
    private val me: String,
    /** The partner's id; null while this phone waits for its first sync (then anyone with the key may answer). */
    private val partner: String?,
    private val outgoing: ByteArray,
    private val onIncoming: (ByteArray) -> Boolean,
    private val onDone: (ok: Boolean, reason: String?) -> Unit
) {
    private val client: ConnectionsClient = Nearby.getConnectionsClient(ctx)
    private val main = Handler(Looper.getMainLooper())
    private var endpoint: String? = null
    private var got = false
    private var sent = false
    private var sentId = 0L
    private var finished = false

    companion object {
        const val SERVICE = "app.simplewallet.share"

        fun permissions(): Array<String> = when {
            Build.VERSION.SDK_INT >= 33 -> arrayOf(Manifest.permission.BLUETOOTH_ADVERTISE, Manifest.permission.BLUETOOTH_CONNECT, Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.NEARBY_WIFI_DEVICES)
            Build.VERSION.SDK_INT >= 31 -> arrayOf(Manifest.permission.BLUETOOTH_ADVERTISE, Manifest.permission.BLUETOOTH_CONNECT, Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.ACCESS_FINE_LOCATION)
            else -> arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
        }

        fun allowed(ctx: Context): Boolean = permissions().all { ContextCompat.checkSelfPermission(ctx, it) == PackageManager.PERMISSION_GRANTED }

        /** Android no longer turns Bluetooth on for Nearby by itself: the person has to. */
        fun bluetoothOn(ctx: Context): Boolean = try {
            (ctx.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager)?.adapter?.isEnabled == true
        } catch (e: Exception) { false }

        fun bluetoothSettings(): Intent = Intent(android.provider.Settings.ACTION_BLUETOOTH_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

        private fun frame(b: ByteArray): ByteArray = ByteArrayOutputStream().also { o -> DataOutputStream(o).apply { writeInt(b.size); write(b); flush() } }.toByteArray()
    }

    private val payloads = object : PayloadCallback() {
        override fun onPayloadReceived(endpointId: String, payload: Payload) {
            if (payload.type != Payload.Type.STREAM) return
            val input = payload.asStream()?.asInputStream() ?: return
            Thread {
                val bytes = try {
                    DataInputStream(input).use { s -> val n = s.readInt(); require(n in 1..(20 shl 20)); ByteArray(n).also { s.readFully(it) } }
                } catch (e: Exception) { null }
                main.post {
                    if (bytes == null) { finish(false, "read"); return@post }
                    if (!onIncoming(bytes)) { finish(false, "key"); return@post }
                    got = true; maybeDone()
                }
            }.start()
        }

        override fun onPayloadTransferUpdate(endpointId: String, update: PayloadTransferUpdate) {
            if (update.payloadId == sentId && update.status == PayloadTransferUpdate.Status.SUCCESS) main.post { sent = true; maybeDone() }
            if (update.payloadId == sentId && update.status == PayloadTransferUpdate.Status.FAILURE) main.post { finish(false, "send") }
        }
    }

    private val lifecycle = object : ConnectionLifecycleCallback() {
        override fun onConnectionInitiated(endpointId: String, info: ConnectionInfo) {
            if (partner == null || info.endpointName == partner) client.acceptConnection(endpointId, payloads)
            else client.rejectConnection(endpointId)
        }

        override fun onConnectionResult(endpointId: String, result: ConnectionResolution) {
            if (!result.status.isSuccess) return
            endpoint = endpointId
            client.stopAdvertising(); client.stopDiscovery()
            val p = Payload.fromStream(ByteArrayInputStream(frame(outgoing)))
            sentId = p.id
            client.sendPayload(endpointId, p)
        }

        override fun onDisconnected(endpointId: String) { main.post { if (!(got && sent)) finish(false, "lost") } }
    }

    private val discovery = object : EndpointDiscoveryCallback() {
        override fun onEndpointFound(endpointId: String, info: DiscoveredEndpointInfo) {
            // Only the paired phone. The phone with the smaller id asks, so the two don't both ask at once.
            val name = info.endpointName
            if (name == me || (partner != null && name != partner) || !name.matches(Regex("[0-9a-f]{12}"))) return
            if (me < name) client.requestConnection(me, endpointId, lifecycle)
        }

        override fun onEndpointLost(endpointId: String) {}
    }

    @SuppressLint("MissingPermission")
    fun start() {
        val strategy = Strategy.P2P_POINT_TO_POINT
        client.startAdvertising(me, SERVICE, lifecycle, AdvertisingOptions.Builder().setStrategy(strategy).build())
            .addOnFailureListener { main.post { finish(false, "start") } }
        client.startDiscovery(SERVICE, discovery, DiscoveryOptions.Builder().setStrategy(strategy).build())
            .addOnFailureListener { main.post { finish(false, "start") } }
        main.postDelayed({ finish(false, "timeout") }, 90_000)
    }

    private fun maybeDone() {
        if (got && sent) main.postDelayed({ finish(true, null) }, 1200)
    }

    fun stop() = finish(false, "cancel")

    private fun finish(ok: Boolean, reason: String?) {
        if (finished) return
        finished = true
        main.removeCallbacksAndMessages(null)
        try { client.stopAdvertising(); client.stopDiscovery(); client.stopAllEndpoints() } catch (e: Exception) { }
        onDone(ok, reason)
    }
}
