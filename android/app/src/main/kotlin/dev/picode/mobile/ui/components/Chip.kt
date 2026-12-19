package dev.picode.mobile.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.picode.mobile.ui.theme.PiCodeColors

/** A pill the person can tap to pick a filter; the active one is filled. */
@Composable
fun Chip(label: String, active: Boolean, onClick: () -> Unit) {
  val shape = RoundedCornerShape(50)
  Text(
    label,
    color = if (active) androidx.compose.ui.graphics.Color.White else PiCodeColors.Muted,
    style = MaterialTheme.typography.labelLarge,
    maxLines = 1,
    overflow = TextOverflow.Ellipsis,
    modifier = Modifier.clip(shape).background(if (active) PiCodeColors.Primary else PiCodeColors.Surface)
      .border(1.dp, if (active) PiCodeColors.Primary else PiCodeColors.Border, shape)
      .clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 7.dp),
  )
}
