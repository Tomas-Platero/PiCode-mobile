package dev.picode.mobile.ui.pair

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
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
import androidx.compose.material3.OutlinedButton
import androidx.compose.ui.platform.LocalContext
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.codescanner.GmsBarcodeScannerOptions
import com.google.mlkit.vision.codescanner.GmsBarcodeScanning
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import dev.picode.mobile.ui.theme.CodeTextStyle
import dev.picode.mobile.ui.theme.PiCodeColors

@Composable
fun PairScreen(
  pairing: Boolean,
  error: String?,
  onPair: (String) -> Unit,
  onBack: () -> Unit,
  modifier: Modifier = Modifier,
) {
  var link by rememberSaveable { mutableStateOf("") }
  val context = LocalContext.current
  var scanError by rememberSaveable { mutableStateOf<String?>(null) }

  Column(
    modifier = modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()).padding(24.dp),
    verticalArrangement = Arrangement.spacedBy(16.dp),
  ) {
    TextButton(onClick = onBack) { Text("‹ Back", color = PiCodeColors.Muted) }
    Text("Pair with your PC", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.SemiBold)
    Button(
      onClick = {
        scanError = null
        scanQr(context, onResult = { onPair(it) }, onFailure = { scanError = it })
      },
      enabled = !pairing,
      shape = RoundedCornerShape(10.dp),
      modifier = Modifier.fillMaxWidth(),
    ) { Text("Scan QR code") }
    scanError?.let { Text(it, color = PiCodeColors.Danger, style = MaterialTheme.typography.bodySmall) }
    Text(
      "No camera? On your PC, start the bridge with a pairing code and paste the picode:// link it prints.",
      style = MaterialTheme.typography.bodyMedium,
      color = PiCodeColors.Muted,
    )
    Text(
      "node src/main.ts --pair",
      style = CodeTextStyle,
      color = PiCodeColors.Foreground,
      modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
    )
    OutlinedTextField(
      value = link,
      onValueChange = { link = it },
      label = { Text("Pairing link") },
      placeholder = { Text("picode://pair?host=…") },
      textStyle = CodeTextStyle,
      minLines = 3,
      enabled = !pairing,
      isError = error != null,
      modifier = Modifier.fillMaxWidth(),
      shape = RoundedCornerShape(10.dp),
    )
    if (error != null) Text(error, color = PiCodeColors.Danger, style = MaterialTheme.typography.bodyMedium)
    Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
      Button(onClick = { onPair(link) }, enabled = !pairing && link.isNotBlank(), shape = RoundedCornerShape(10.dp)) {
        Text("Connect")
      }
      if (pairing) CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp, color = PiCodeColors.Accent)
    }
    Spacer(Modifier.height(8.dp))
    Text(
      "The link carries a one-time code (valid for 2 minutes) and the fingerprint of your PC's certificate, which this phone will trust exclusively.",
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
    .addOnFailureListener { onFailure("The scanner is not available on this device. Paste the link instead.") }
}
