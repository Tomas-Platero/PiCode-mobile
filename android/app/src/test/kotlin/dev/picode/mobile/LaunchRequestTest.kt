package dev.picode.mobile

import dev.picode.mobile.nav.Section
import dev.picode.mobile.protocol.HistoryItem
import dev.picode.mobile.protocol.SessionInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LaunchRequestTest {
  @Test
  fun eachEntryPointLeadsToItsPlace() {
    assertEquals(LaunchRequest.OpenSession("a"), LaunchRequest.of("dev.picode.mobile.OPEN", "a"))
    assertEquals(LaunchRequest.NewSession, LaunchRequest.of("dev.picode.mobile.NEW_SESSION", null))
    assertEquals(LaunchRequest.Show(Section.Artifacts), LaunchRequest.of("dev.picode.mobile.ARTIFACTS", null))
    assertEquals(LaunchRequest.Show(Section.Performance), LaunchRequest.of("dev.picode.mobile.PERFORMANCE", null))
    assertEquals(LaunchRequest.Show(Section.Memory), LaunchRequest.of("dev.picode.mobile.MEMORY", null))
    assertEquals(LaunchRequest.Show(Section.Sessions), LaunchRequest.of("dev.picode.mobile.SESSIONS", null))
  }

  @Test
  fun aChatCanBeAskedForWithTheConversationItWrites() {
    assertEquals(LaunchRequest.OpenSession("a", "file"), LaunchRequest.of("dev.picode.mobile.OPEN", "a", "file"))
    assertEquals(LaunchRequest.OpenSession("a"), LaunchRequest.of("dev.picode.mobile.OPEN", "a", " "))
  }

  @Test
  fun aChatThatIsNoLongerRunningReopensItsStoredConversation() {
    val live = SessionInfo("a", "/p", null, 1, 0, exited = false)
    val item = HistoryItem("file", "/p", "Title", 1)
    val asked = LaunchRequest.OpenSession("a", "file")
    assertEquals(ChatTarget.Live("a"), UiState(sessions = listOf(live), history = listOf(item)).targetOf(asked))
    assertEquals(ChatTarget.Live("b"), UiState(sessions = listOf(live.copy(sessionId = "b")), history = listOf(item), transcripts = mapOf("b" to "file")).targetOf(asked))
    assertEquals(ChatTarget.Stored(item), UiState(history = listOf(item)).targetOf(asked))
    assertEquals(ChatTarget.Stored(item), UiState(sessions = listOf(live.copy(exited = true)), history = listOf(item)).targetOf(asked))
    assertNull(UiState(history = listOf(item)).targetOf(LaunchRequest.OpenSession("a")))
  }

  @Test
  fun openingTheAppNormallyAsksForNothing() {
    assertNull(LaunchRequest.of("android.intent.action.MAIN", null))
    assertNull(LaunchRequest.of("dev.picode.mobile.OPEN", " "))
    assertNull(LaunchRequest.of(null, null))
  }

  @Test
  fun editingAWidgetOpensTheLookOfTheWidgets() =
    assertEquals(LaunchRequest.WidgetLook, LaunchRequest.of("android.appwidget.action.APPWIDGET_CONFIGURE", null))

  @Test
  fun onlyTheLookOfTheWidgetsOpensWithoutThePc() {
    assertEquals(true, LaunchRequest.WidgetLook.worksOffline)
    assertEquals(false, LaunchRequest.NewSession.worksOffline)
    assertEquals(false, LaunchRequest.OpenSession("a").worksOffline)
  }
}
