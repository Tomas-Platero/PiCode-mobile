package dev.picode.mobile.ui.pair

import dev.picode.mobile.i18n.localized
import dev.picode.mobile.R
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import android.content.Context
import androidx.compose.material3.Button
import androidx.compose.ui.platform.LocalContext
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.codescanner.GmsBarcodeScannerOptions
import com.google.mlkit.vision.codescanner.GmsBarcodeScanning
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.picode.mobile.ui.theme.PiCodeColors

@Composable
fun PairScreen(
  pairing: Boolean,
  error: String?,
  onPair: (String) -> Unit,
  onBack: () -> Unit,
  /** Set when Android keeps the app away from the local network. */
  onAllow: (() -> Unit)? = null,
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  var scanError by rememberSaveable { mutableStateOf<String?>(null) }

  Column(
    modifier = modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()).padding(24.dp),
    verticalArrangement = Arrangement.spacedBy(16.dp),
  ) {
    TextButton(onClick = onBack) { Text(stringResource(R.string.action_back), color = PiCodeColors.Muted) }
    Text(stringResource(R.string.pair_title), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.SemiBold)
    Text(
      stringResource(R.string.pair_hint),
      style = MaterialTheme.typography.bodyLarge,
      color = PiCodeColors.Muted,
    )
    ScanDemo()
    Button(
      onClick = {
        scanError = null
        scanQr(context, onResult = { onPair(it) }, onFailure = { scanError = it })
      },
      enabled = !pairing,
      shape = RoundedCornerShape(10.dp),
      modifier = Modifier.fillMaxWidth(),
    ) { Text(stringResource(R.string.pair_scan)) }
    scanError?.let { Text(it, color = PiCodeColors.Danger, style = MaterialTheme.typography.bodySmall) }
    if (error != null) Text(localized(error), color = PiCodeColors.Danger, style = MaterialTheme.typography.bodyMedium)
    if (error != null && onAllow != null) {
      TextButton(onClick = onAllow) { Text(stringResource(R.string.action_allow), color = PiCodeColors.Accent) }
    }
    if (pairing) CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp, color = PiCodeColors.Accent)
    Spacer(Modifier.height(8.dp))
    Text(
      stringResource(R.string.pair_note),
      style = MaterialTheme.typography.bodySmall,
      color = PiCodeColors.Disabled,
    )
  }
}

/** Google's scanner runs in Play services: no CAMERA permission and no camera code in this app. */
private fun scanQr(context: Context, onResult: (String) -> Unit, onFailure: (String) -> Unit) {
  val options = GmsBarcodeScannerOptions.Builder().setBarcodeFormats(Barcode.FORMAT_QR_CODE).build()
  GmsBarcodeScanning.getClient(context, options)
    .startScan()
    .addOnSuccessListener { barcode ->
      val value = barcode.rawValue.orEmpty()
      if (value.startsWith("picode://pair")) onResult(value) else onFailure("That QR code is not a PiCode pairing code.")
    }
    .addOnCanceledListener { }
    .addOnFailureListener { onFailure("The scanner is not available on this device.") }
}
