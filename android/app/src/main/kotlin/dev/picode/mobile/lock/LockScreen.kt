package dev.picode.mobile.lock

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import dev.picode.mobile.R
import dev.picode.mobile.ui.components.PiMark
import dev.picode.mobile.ui.theme.PiCodeColors

/** Takes the place of the whole app until the phone's owner is confirmed. */
@Composable
fun LockScreen(onUnlocked: () -> Unit) {
  val unlock = rememberUnlock(onUnlocked)
  // Asked once each time it comes into view; after a refusal the button asks again.
  LifecycleEventEffect(Lifecycle.Event.ON_START) { unlock() }
  Column(
    Modifier.fillMaxSize().safeDrawingPadding().padding(24.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(20.dp, Alignment.CenterVertically),
  ) {
    PiMark(size = 88.dp, waveOnStart = false)
    Text(
      stringResource(R.string.lock_title),
      color = PiCodeColors.Foreground,
      style = MaterialTheme.typography.titleLarge,
      fontWeight = FontWeight.SemiBold,
      textAlign = TextAlign.Center,
    )
    Button(
      onClick = unlock,
      shape = RoundedCornerShape(12.dp),
      colors = ButtonDefaults.buttonColors(containerColor = PiCodeColors.Primary, contentColor = Color.White),
    ) { Text(stringResource(R.string.lock_unlock)) }
  }
}
