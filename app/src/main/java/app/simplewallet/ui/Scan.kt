package app.simplewallet.ui

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import app.simplewallet.WalletViewModel
import app.simplewallet.core.Cards
import com.journeyapps.barcodescanner.CaptureActivity
import com.journeyapps.barcodescanner.ScanContract
import com.journeyapps.barcodescanner.ScanOptions

/** The scan screen: ZXing's own, but upright. Everything is read on the phone, nothing goes online. */
class ScanActivity : CaptureActivity()

/**
 * Scans a barcode or QR code with the camera, all on the phone. [onCode] gets the text and its format (as in
 * [Cards.FORMATS]). The scan screen asks for the camera itself; going back gives nothing.
 */
@Composable
internal fun rememberScanner(vm: WalletViewModel, formats: List<String> = Cards.FORMATS, onCode: (String, String?) -> Unit): () -> Unit {
    val scan = rememberLauncherForActivityResult(ScanContract()) { r ->
        val text = r.contents?.trim()
        if (!text.isNullOrEmpty()) onCode(text, r.formatName?.takeIf { it in Cards.FORMATS })
        else if (r.originalIntent?.getBooleanExtra("MISSING_CAMERA_PERMISSION", false) == true) vm.showToast(noCamera())
    }
    return {
        vm.lock.openingOwnScreen()
        try {
            scan.launch(ScanOptions().setCaptureActivity(ScanActivity::class.java).setDesiredBarcodeFormats(formats)
                .setPrompt(tr("Point the camera at the code")).setBeepEnabled(false).setOrientationLocked(false)
                // 2 = normal and inverted codes in turn (light bars on dark, as some cards have).
                .addExtra("SCAN_TYPE", 2))
        } catch (_: Exception) { vm.showToast(tr("The scanner isn't available.")) }
    }
}

/**
 * Opens the phone's camera app for a photo into the given file. Since the app has its own scanner, Android only lets
 * it open the camera app once the camera is allowed, so this asks first. [onPhoto] gets false when there is no photo.
 */
@Composable
internal fun rememberCamera(vm: WalletViewModel, onPhoto: (Boolean) -> Unit): (Uri) -> Unit {
    val ctx = LocalContext.current
    var waiting by rememberSaveable { mutableStateOf<String?>(null) }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture(), onPhoto)
    fun open(uri: Uri) {
        vm.lock.openingOwnScreen()
        try { camera.launch(uri) } catch (_: Exception) { vm.showToast(tr("Couldn't open the camera.")) }
    }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        vm.lock.ownScreenClosed()
        val uri = waiting; waiting = null
        if (ok && uri != null) open(Uri.parse(uri))
        else { if (!ok) vm.showToast(noCamera()); onPhoto(false) }
    }
    return { uri ->
        if (ContextCompat.checkSelfPermission(ctx, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) open(uri)
        else { waiting = uri.toString(); vm.lock.openingOwnScreen(); ask.launch(Manifest.permission.CAMERA) }
    }
}

private fun noCamera() = tr("Allow the camera for SimpleWallet in Android's settings first.")
