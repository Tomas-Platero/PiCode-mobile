package dev.picode.mobile.ui.home

import dev.picode.mobile.R
import androidx.compose.ui.res.stringResource
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.picode.mobile.ui.components.PiMark

/** Landing screen: the animated mark, a line about what the app is, and the pairing entry point. */
@Composable
fun HomeScreen(onPairClick: () -> Unit, modifier: Modifier = Modifier) {
  // The editor's `rise-in`: content fades in while sliding up 10 px.
  val rise = remember { Animatable(0f) }
  LaunchedEffect(Unit) { rise.animateTo(1f, tween(450, delayMillis = 150, easing = FastOutSlowInEasing)) }

  Column(
    modifier =
      modifier
        .fillMaxSize()
        .safeDrawingPadding()
        .padding(horizontal = 32.dp)
        .graphicsLayer {
          alpha = rise.value
          translationY = (1f - rise.value) * 10.dp.toPx()
        },
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.Center,
  ) {
    PiMark()
    Spacer(Modifier.height(24.dp))
    Text("PiCode", style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.SemiBold)
    Spacer(Modifier.height(8.dp))
    Text(
      stringResource(R.string.home_tagline),
      style = MaterialTheme.typography.bodyLarge,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
      textAlign = TextAlign.Center,
    )
    Spacer(Modifier.height(32.dp))
    Button(onClick = onPairClick, shape = RoundedCornerShape(10.dp)) { Text(stringResource(R.string.home_pair)) }
  }
}
