package eu.belgium.valeriya.book.ui

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import com.journeyapps.barcodescanner.ScanContract
import com.journeyapps.barcodescanner.ScanOptions

/**
 * Returns a function that opens the barcode scanner. The scanner (ZXing) is part of this app, so it works
 * offline and without Google Play services. Its screen asks for the camera permission itself.
 * With [itemCodes] it also reads the QR codes with which this app shares items.
 */
@Composable
fun rememberBarcodeScanner(itemCodes: Boolean = false, onCode: (String) -> Unit): () -> Unit {
    val context = LocalContext.current
    val scanner = rememberLauncherForActivityResult(ScanContract()) { result ->
        val code = result.contents
        if (code != null) {
            onCode(code)
        } else if (result.originalIntent?.getBooleanExtra("MISSING_CAMERA_PERMISSION", false) == true) {
            Toast.makeText(context, CAMERA_REFUSED, Toast.LENGTH_LONG).show()
        }
    }
    return {
        val formats = listOf(ScanOptions.EAN_13, ScanOptions.UPC_A) + if (itemCodes) listOf(ScanOptions.QR_CODE) else emptyList()
        scanner.launch(
            ScanOptions()
                .setDesiredBarcodeFormats(formats)
                .setPrompt(if (itemCodes) "Point at a barcode or a shared QR code" else "Point at the barcode")
                .setOrientationLocked(false) // the manifest decides: portrait
                .setBeepEnabled(false),
        )
    }
}

const val CAMERA_REFUSED = "Allow the camera for this app in Android's settings to use this."
