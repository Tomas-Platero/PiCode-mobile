package dev.picode.mobile.ui.folders

import dev.picode.mobile.i18n.localized
import dev.picode.mobile.R
import androidx.compose.ui.res.stringResource
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.picode.mobile.protocol.FolderListing
import dev.picode.mobile.ui.theme.CodeTextStyle
import dev.picode.mobile.ui.theme.PiCodeColors

/**
 * Pick where the agent works. The bridge only ever lists folders inside the allowlist you set on your PC,
 * so there is nothing here to get wrong: roots first, then their sub-folders.
 */
@Composable
fun FolderPickerScreen(
  listing: FolderListing?,
  error: String?,
  onBrowse: (path: String?) -> Unit,
  onStart: (path: String) -> Unit,
  onCancel: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val atRoots = listing?.path == null
  val back = { if (atRoots) onCancel() else onBrowse(listing?.parent) }
  BackHandler(onBack = back)

  Column(modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = 20.dp, vertical = 12.dp)) {
    Row(verticalAlignment = Alignment.CenterVertically) {
      TextButton(onClick = back) { Text("‹", color = PiCodeColors.Muted, style = MaterialTheme.typography.titleLarge) }
      Text(stringResource(R.string.folder_choose), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
    }
    Text(
      listing?.path ?: stringResource(R.string.folder_allowed),
      style = CodeTextStyle,
      color = PiCodeColors.Muted,
      maxLines = 2,
      overflow = TextOverflow.Ellipsis,
      modifier = Modifier.padding(start = 12.dp, bottom = 8.dp),
    )
    if (error != null) Text(localized(error), color = PiCodeColors.Danger, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(horizontal = 12.dp))

    Box(Modifier.weight(1f).fillMaxWidth()) {
      when {
        listing == null -> CircularProgressIndicator(Modifier.align(Alignment.Center), color = PiCodeColors.Accent)
        listing.folders.isEmpty() ->
          Text(stringResource(R.string.folder_empty), color = PiCodeColors.Muted, modifier = Modifier.align(Alignment.Center))
        else ->
          LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(listing.folders, key = { it.path }) { folder ->
              val shape = RoundedCornerShape(12.dp)
              Row(
                Modifier.fillMaxWidth().clip(shape).background(PiCodeColors.Surface).border(1.dp, PiCodeColors.Border, shape)
                  .clickable { onBrowse(folder.path) }.padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Text(folder.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                Text("›", color = PiCodeColors.Muted)
              }
            }
          }
      }
    }

    val path = listing?.path
    Button(onClick = { path?.let(onStart) }, enabled = path != null, shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth()) {
      Text(if (path == null) stringResource(R.string.folder_pick) else stringResource(R.string.folder_start))
    }
  }
}
