package dev.picode.mobile.connectors

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ConnectorRulesTest {
  private fun app(id: String, name: String, prefix: String? = null, state: ConnectorStatus = ConnectorStatus.Connected) =
    Connector(id, name, ConnectorKind.App, state, toolPrefixes = listOfNotNull(prefix))

  @Test
  fun pisOwnToolNamesSplitAtTheDoubleUnderscore() {
    assertEquals(ConnectorTool("Sentry", "search issues"), connectorTool("mcp__sentry__search_issues"))
    assertEquals(ConnectorTool("Atlassian rovo", "get jira issue"), connectorTool("mcp__atlassian_rovo__getJiraIssue"))
  }

  @Test
  fun theEditorsToolNamesSplitAtTheFirstWordWhenNothingElseIsKnown() {
    assertEquals(ConnectorTool("Sentry", "search issues"), connectorTool("mcp_sentry_search_issues"))
  }

  @Test
  fun aKnownPrefixDecidesWhereAServerNameWithUnderscoresEnds() {
    val known = listOf(app("g", "Google", "mcp_google_"), app("gc", "Google Calendar", "mcp_google_calend_"))
    assertEquals(ConnectorTool("Google Calendar", "list events"), connectorTool("mcp_google_calend_list_events", known))
  }

  @Test
  fun anAppWithSeveralServersKeepsItsNameForAllOfThem() {
    val known = listOf(Connector("google", "Google Workspace", ConnectorKind.App, ConnectorStatus.Connected, toolPrefixes = listOf("mcp__google_calendar__", "mcp__gmail__")))
    assertEquals(ConnectorTool("Google Workspace", "create event"), connectorTool("mcp__google_calendar__create_event", known))
    assertEquals(ConnectorTool("Google Workspace", "send"), connectorTool("mcp__gmail__send", known))
    assertEquals(ConnectorTool("Dropbox", "get file content"), connectorTool("mcp__dropbox__get_file_content", known))
  }

  @Test
  fun pisSpellingTakesTheNameThePcGave() {
    val known = listOf(app("google-calendar", "Google Calendar"), app("github", "GitHub"))
    assertEquals(ConnectorTool("Google Calendar", "list events"), connectorTool("mcp__google_calendar__list_events", known))
    assertEquals(ConnectorTool("GitHub", "get me"), connectorTool("mcp__github__get_me", known))
  }

  @Test
  fun otherToolsAndBrokenNamesAreLeftAlone() {
    for (name in listOf("bash", "read", "mcp", "mcp_", "mcp__", "mcp____x", "mcp__sentry__", "mcp__sentry", "mcp_sentry", "mcp_sentry_", "my_mcp_tool")) {
      assertNull(name, connectorTool(name))
    }
  }

  @Test
  fun connectedOnesComeFirstThenByName() {
    val items = listOf(app("z", "Zeta"), app("b", "beta", state = ConnectorStatus.SignedOut), app("a", "Alpha"), app("u", "Any", state = ConnectorStatus.Unavailable))
    assertEquals(listOf("a", "z", "b", "u"), sorted(items).map { it.id })
  }

  @Test
  fun onlyIssueConnectionsCanBePickedFrom() {
    val state = ConnectorsState(items = listOf(app("sentry", "Sentry"), Connector("jira", "Jira issues", ConnectorKind.Issues, ConnectorStatus.SignedOut), Connector("other", "Other", ConnectorKind.Issues, ConnectorStatus.Connected)))
    assertEquals(listOf(IssueSource.Jira), state.issueSources)
    assertEquals(emptyList<IssueSource>(), ConnectorsState().issueSources)
  }

  @Test
  fun theFilterLooksAtKeyTitleAndLabels() {
    val items = listOf(issue("PROJ-1", "Login fails", listOf("auth")), issue("PROJ-2", "Slow list"))
    assertEquals(listOf("PROJ-1"), matching(items, " LOGIN ").map { it.key })
    assertEquals(listOf("PROJ-1"), matching(items, "auth").map { it.key })
    assertEquals(listOf("PROJ-2"), matching(items, "proj-2").map { it.key })
    assertEquals(2, matching(items, "  ").size)
  }

  @Test
  fun pickingTwiceRemovesAndThreeIsTheLimit() {
    val three = (1..3).map { issue("P-$it", "t") }
    assertEquals(three, three.fold(emptyList<Issue>()) { all, i -> toggled(all, i) })
    assertEquals(listOf("P-1", "P-3"), toggled(three, three[1]).map { it.key })
    assertEquals(three, toggled(three, issue("P-4", "t")))
  }

  private fun issue(key: String, title: String, labels: List<String> = emptyList()) = Issue(IssueSource.Jira, key, title, "PROJ", null, labels, false)
}
