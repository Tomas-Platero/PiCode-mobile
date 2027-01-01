package dev.picode.mobile.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.picode.mobile.R
import dev.picode.mobile.ui.theme.PiCodeColors

/** The one-line search box that filters a list as the person types. */
@Composable
fun SearchField(query: String, hint: String, onQuery: (String) -> Unit) {
  val shape = RoundedCornerShape(12.dp)
  BasicTextField(
    value = query,
    onValueChange = onQuery,
    singleLine = true,
    textStyle = MaterialTheme.typography.bodyMedium.copy(color = PiCodeColors.Foreground),
    cursorBrush = SolidColor(PiCodeColors.Primary),
    modifier = Modifier.padding(top = 10.dp).fillMaxWidth().height(40.dp).clip(shape)
      .background(PiCodeColors.Surface).border(1.dp, PiCodeColors.Border, shape).padding(horizontal = 12.dp),
    decorationBox = { inner ->
      Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        PiIcon(PiGlyph.Search, PiCodeColors.Muted, 16.dp)
        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
          if (query.isEmpty()) {
            Text(hint, color = PiCodeColors.Muted, style = MaterialTheme.typography.bodyMedium)
          }
          inner()
        }
        if (query.isNotEmpty()) {
          val clear = stringResource(R.string.action_clear)
          Box(Modifier.size(24.dp).clip(CircleShape).clickable(onClickLabel = clear) { onQuery("") }.semantics { contentDescription = clear }, contentAlignment = Alignment.Center) {
            PiIcon(PiGlyph.Close, PiCodeColors.Muted, 13.dp)
          }
        }
      }
    },
  )
}
