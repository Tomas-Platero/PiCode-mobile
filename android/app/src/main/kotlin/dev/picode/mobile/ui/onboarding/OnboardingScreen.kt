package dev.picode.mobile.ui.onboarding

import androidx.compose.ui.res.stringResource
import android.content.ClipData
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.picode.mobile.R
import dev.picode.mobile.chat.PiMood
import dev.picode.mobile.demo.DemoSession
import dev.picode.mobile.demo.demoScript
import dev.picode.mobile.demo.parseDemoEvents
import dev.picode.mobile.net.LinkState
import dev.picode.mobile.ui.chat.ChatScreen
import dev.picode.mobile.ui.components.PiMark
import dev.picode.mobile.ui.theme.CodeTextStyle
import dev.picode.mobile.ui.theme.PiCodeColors
import kotlinx.coroutines.launch

private const val STEPS = 4
private const val BRIDGE_COMMAND = "node src/main.ts --pair"

/**
 * First-run guide: meet Pi, watch a real recorded run in the real chat UI (no PC needed), prepare the PC, pair.
 * Every step is skippable. Nothing is requested (camera, notifications) here: pairing asks when it needs to.
 */
@Composable
fun OnboardingScreen(onFinish: (pairNow: Boolean) -> Unit, modifier: Modifier = Modifier) {
  var step by rememberSaveable { mutableStateOf(0) }
  BackHandler(enabled = step > 0) { step -= 1 }

  Column(modifier.fillMaxSize().safeDrawingPadding()) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
      Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        repeat(STEPS) { i ->
          Spacer(Modifier.size(width = if (i == step) 22.dp else 8.dp, height = 8.dp).clip(CircleShape).background(if (i <= step) PiCodeColors.Accent else PiCodeColors.Selection))
        }
      }
      TextButton(onClick = { onFinish(false) }) { Text(stringResource(R.string.action_skip), color = PiCodeColors.Muted) }
    }
    when (step) {
      0 -> MeetPi(onShow = { step = 1 }, onHavePc = { step = 3 })
      1 -> Demo(onNext = { step = 2 })
      2 -> PreparePc(onBack = { step = 1 }, onNext = { step = 3 })
      else -> ReadyToPair(onPair = { onFinish(true) }, onBack = { step = 2 })
    }
  }
}

@Composable
private fun Centered(content: @Composable () -> Unit) {
  Column(
    Modifier.fillMaxSize().padding(horizontal = 32.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.Center,
  ) { content() }
}

@Composable
private fun MeetPi(onShow: () -> Unit, onHavePc: () -> Unit) {
  Centered {
    PiMark(size = 180.dp, mood = PiMood.Greeting)
    Spacer(Modifier.height(8.dp))
    Text(stringResource(R.string.onb_tap_robot), style = MaterialTheme.typography.labelMedium, color = PiCodeColors.Disabled)
    Spacer(Modifier.height(24.dp))
    Text(stringResource(R.string.onb_meet_title), style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.SemiBold)
    Spacer(Modifier.height(8.dp))
    Text(
      stringResource(R.string.onb_meet_body),
      style = MaterialTheme.typography.bodyLarge,
      color = PiCodeColors.Muted,
      textAlign = TextAlign.Center,
    )
    Spacer(Modifier.height(32.dp))
    Button(onClick = onShow, shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.onb_show_me)) }
    OutlinedButton(onClick = onHavePc, shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
      Text(stringResource(R.string.onb_already), color = PiCodeColors.Foreground)
    }
  }
}

@Composable
private fun Demo(onNext: () -> Unit) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val session = remember {
    val text = context.resources.openRawResource(R.raw.demo_run).bufferedReader().use { it.readText() }
    DemoSession(scope, demoScript(parseDemoEvents(text)))
  }
  val state by session.state.collectAsState()
  LaunchedEffect(session) { session.start() }
  DisposableEffect(session) { onDispose { session.stop() } }

  ChatScreen(
    title = stringResource(R.string.onb_demo_title),
    state = state,
    error = null,
    link = LinkState.Connected,
    authed = true,
    bridgeStopped = false,
    onNewSession = { session.start() },
    onSend = {},
    onAbort = session::stop,
    onApproval = { _, confirmed, _, _ -> session.respond(confirmed == true) },
    onBack = onNext,
    handlesBack = false,
    demoBar = {
      Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
          if (state.running) stringResource(R.string.onb_demo_running) else stringResource(R.string.onb_demo_done),
          style = MaterialTheme.typography.bodySmall,
          color = PiCodeColors.Muted,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedButton(onClick = { session.start() }, shape = RoundedCornerShape(10.dp)) { Text(stringResource(R.string.action_replay), color = PiCodeColors.Foreground) }
          Button(onClick = onNext, shape = RoundedCornerShape(10.dp), modifier = Modifier.weight(1f)) { Text(stringResource(R.string.action_next)) }
        }
      }
    },
  )
}

@Composable
private fun PreparePc(onBack: () -> Unit, onNext: () -> Unit) {
  val clipboard = LocalClipboard.current
  val scope = rememberCoroutineScope()
  var copied by remember { mutableStateOf(false) }
  Centered {
    PiMark(size = 110.dp, mood = PiMood.Working)
    Spacer(Modifier.height(16.dp))
    Text(stringResource(R.string.onb_prepare_title), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.SemiBold)
    Spacer(Modifier.height(8.dp))
    Text(
      stringResource(R.string.onb_prepare_body),
      style = MaterialTheme.typography.bodyMedium,
      color = PiCodeColors.Muted,
      textAlign = TextAlign.Center,
    )
    Spacer(Modifier.height(16.dp))
    Row(
      Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(PiCodeColors.Surface).border(1.dp, PiCodeColors.Border, RoundedCornerShape(10.dp)).padding(start = 14.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Text(BRIDGE_COMMAND, style = CodeTextStyle, color = PiCodeColors.Foreground, modifier = Modifier.weight(1f))
      TextButton(onClick = {
        scope.launch { clipboard.setClipEntry(ClipEntry(ClipData.newPlainText("command", BRIDGE_COMMAND))) }
        copied = true
      }) { Text(if (copied) stringResource(R.string.action_copied) else stringResource(R.string.action_copy), color = PiCodeColors.Accent) }
    }
    Spacer(Modifier.height(32.dp))
    Button(onClick = onNext, shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.action_next)) }
    TextButton(onClick = onBack) { Text(stringResource(R.string.action_back), color = PiCodeColors.Muted) }
  }
}

@Composable
private fun ReadyToPair(onPair: () -> Unit, onBack: () -> Unit) {
  Centered {
    PiMark(size = 140.dp, mood = PiMood.Greeting)
    Spacer(Modifier.height(16.dp))
    Text(stringResource(R.string.onb_ready_title), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.SemiBold)
    Spacer(Modifier.height(8.dp))
    Text(
      stringResource(R.string.onb_ready_body),
      style = MaterialTheme.typography.bodyMedium,
      color = PiCodeColors.Muted,
      textAlign = TextAlign.Center,
    )
    Spacer(Modifier.height(32.dp))
    Button(onClick = onPair, shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.onb_pair_my_pc)) }
    TextButton(onClick = onBack) { Text(stringResource(R.string.action_back), color = PiCodeColors.Muted) }
  }
}
