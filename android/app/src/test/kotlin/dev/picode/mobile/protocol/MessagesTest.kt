package dev.picode.mobile.protocol

import dev.picode.mobile.tasks.TaskKind
import dev.picode.mobile.tasks.TaskState
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MessagesTest {
  @Test
  fun parsesMobileSettingsAndRequestsThem() {
    val parsed = parseServerMessage(
      """{"type":"mobile_settings","settings":{"defaultModel":"omni/deepseek/deepseek-v4-flash","defaultThinking":"high","defaultPlan":true,"voiceEnabled":false,"voiceLanguage":"es","voiceInterim":false}}""",
    ) as ServerMessage.MobileSettings
    assertEquals(MobileSettings("omni/deepseek/deepseek-v4-flash", "high", true, false, "es", false), parsed.settings)
    assertTrue(parsed.settings.hasSessionDefaults)

    val older = parseServerMessage("""{"type":"mobile_settings","settings":{"defaultPlan":false}}""") as ServerMessage.MobileSettings
    assertEquals(MobileSettings(defaultPlan = false, voiceEnabled = true, voiceInterim = true), older.settings)
    assertFalse(older.settings.hasSessionDefaults)

    val request = Json.parseToJsonElement(ClientMessages.getMobileSettings()).jsonObject
    assertEquals("get_mobile_settings", request["type"]?.jsonPrimitive?.content)
  }

  @Test
  fun parsesHello() {
    assertEquals(ServerMessage.Hello(1), parseServerMessage("""{"type":"hello","protocol":1}"""))
  }

  @Test
  fun parsesTasksOfASessionAndRequestsThem() {
    val parsed = parseServerMessage(
      """{"type":"tasks","sessionId":"s1","running":[{"id":"a","kind":"job","state":"running","title":"Tarea","activity":"sleep 30","startedAt":100}],"finished":[{"id":"b","kind":"agent","state":"done","title":"Revisor","endedAt":200}]}""",
    ) as ServerMessage.Tasks
    assertEquals("s1", parsed.sessionId)
    assertEquals(1, parsed.running.size)
    assertEquals(TaskKind.Job, parsed.running[0].kind)
    assertEquals(TaskState.Running, parsed.running[0].state)
    assertEquals("sleep 30", parsed.running[0].activity)
    assertEquals(100L, parsed.running[0].startedAt)
    assertEquals(TaskState.Done, parsed.finished[0].state)
    assertEquals(200L, parsed.finished[0].endedAt)
    assertNull(parseServerMessage("""{"type":"tasks","running":[]}"""))
    val request = Json.parseToJsonElement(ClientMessages.getTasks("s1")).jsonObject
    assertEquals("get_tasks", request["type"]?.jsonPrimitive?.content)
    assertEquals("s1", request["sessionId"]?.jsonPrimitive?.content)
  }

  @Test
  fun parsesATaskDetailAndRequestsIt() {
    val parsed = parseServerMessage(
      """{"type":"task_detail","sessionId":"s1","taskId":"job-1","available":true,"content":"line one\nline two\n"}""",
    ) as ServerMessage.TaskDetail
    assertEquals("s1", parsed.sessionId)
    assertEquals("job-1", parsed.taskId)
    assertEquals(true, parsed.available)
    assertEquals("line one\nline two\n", parsed.content)
    val gone = parseServerMessage("""{"type":"task_detail","sessionId":"s1","taskId":"job-1","available":false}""") as ServerMessage.TaskDetail
    assertEquals(false, gone.available)
    assertEquals("", gone.content)
    assertNull(parseServerMessage("""{"type":"task_detail","taskId":"job-1","available":true}"""))
    assertNull(parseServerMessage("""{"type":"task_detail","sessionId":"s1","available":true}"""))
    val request = Json.parseToJsonElement(ClientMessages.getTaskDetail("s1", "job-1")).jsonObject
    assertEquals("get_task_detail", request["type"]?.jsonPrimitive?.content)
    assertEquals("s1", request["sessionId"]?.jsonPrimitive?.content)
    assertEquals("job-1", request["taskId"]?.jsonPrimitive?.content)
  }

  @Test
  fun parsesAnEventAndKeepsThePiRecordIntact() {
    val message = parseServerMessage(
      """{"type":"event","sessionId":"s1","seq":7,"event":{"type":"message_update","assistantMessageEvent":{"type":"text_delta","delta":"hi"}}}""",
    ) as ServerMessage.Event
    assertEquals("s1", message.sessionId)
    assertEquals(7L, message.seq)
    assertEquals("message_update", message.event["type"]?.jsonPrimitive?.content)
  }

  @Test
  fun sessionOwnerIsParsedWhenPresentAndAbsentOnOlderBridges() {
    val sessions = parseServerMessage(
      """{"type":"sessions","sessions":[
        {"sessionId":"a","cwd":"C:/p","createdAt":1,"lastSeq":0,"exited":false,"owner":"editor"},
        {"sessionId":"b","cwd":"C:/p","createdAt":1,"lastSeq":0,"exited":false,"owner":"phone"},
        {"sessionId":"c","cwd":"C:/p","createdAt":1,"lastSeq":0,"exited":false}
      ]}""",
    ) as ServerMessage.Sessions
    assertEquals(listOf(SessionOwner.Editor, SessionOwner.Phone, null), sessions.sessions.map { it.owner })
  }

  @Test
  fun anUnknownOwnerValueIsIgnoredLikeAnAbsentOne() {
    val sessions = parseServerMessage(
      """{"type":"sessions","sessions":[{"sessionId":"a","cwd":"C:/p","createdAt":1,"lastSeq":0,"exited":false,"owner":"future"}]}""",
    ) as ServerMessage.Sessions
    assertNull(sessions.sessions.single().owner)
  }

  @Test
  fun attachCarriesAnOptionalOwner() {
    val editor = parseServerMessage("""{"type":"attached","sessionId":"a","lastSeq":9,"oldestSeq":2,"gap":false,"owner":"editor"}""")
    assertEquals(ServerMessage.Attached("a", 9, 2, false, SessionOwner.Editor), editor)
    val older = parseServerMessage("""{"type":"attached","sessionId":"a","lastSeq":9,"oldestSeq":2,"gap":false}""")
    assertEquals(ServerMessage.Attached("a", 9, 2, false), older)
  }

  @Test
  fun parsesSessionsAndAttached() {
    val sessions = parseServerMessage(
      """{"type":"sessions","sessions":[{"sessionId":"a","cwd":"C:\\p","name":null,"createdAt":5,"lastSeq":3,"exited":false}]}""",
    ) as ServerMessage.Sessions
    assertEquals(SessionInfo("a", "C:\\p", null, 5, 3, false), sessions.sessions.single())

    val attached = parseServerMessage("""{"type":"attached","sessionId":"a","lastSeq":9,"oldestSeq":2,"gap":true}""")
    assertEquals(ServerMessage.Attached("a", 9, 2, true), attached)
  }

  @Test
  fun parsesErrorsWithAndWithoutId() {
    assertEquals(ServerMessage.Error("c1", "nope"), parseServerMessage("""{"type":"error","id":"c1","message":"nope"}"""))
    assertEquals(ServerMessage.Error(null, "nope"), parseServerMessage("""{"type":"error","message":"nope"}"""))
  }

  @Test
  fun unknownTypesAreSurfacedNotDropped() {
    assertEquals(ServerMessage.Unknown("from_the_future"), parseServerMessage("""{"type":"from_the_future"}"""))
  }

  @Test
  fun invalidOrIncompleteFramesReturnNull() {
    assertNull(parseServerMessage("not json"))
    assertNull(parseServerMessage("[]"))
    assertNull(parseServerMessage("""{"nope":1}"""))
    assertNull(parseServerMessage("""{"type":"event","sessionId":"s1"}"""))
    assertNull(parseServerMessage("""{"type":"paired","deviceId":"d"}"""))
  }

  @Test
  fun theDeviceTokenNeverAppearsInToString() {
    val paired = parseServerMessage("""{"type":"paired","deviceId":"d1","token":"SECRETTOKEN"}""")
    assertTrue(paired is ServerMessage.Paired)
    assertFalse(paired.toString().contains("SECRETTOKEN"))
  }

  @Test
  fun buildsFramesTheBridgeAccepts() {
    val pair = Json.parseToJsonElement(ClientMessages.pair("CODE", "Pixel")).jsonObject
    assertEquals("pair", pair["type"]?.jsonPrimitive?.content)
    assertEquals("Pixel", pair["deviceName"]?.jsonPrimitive?.content)

    val prompt = Json.parseToJsonElement(ClientMessages.prompt("s1", "hello \"world\"\n", id = "c1")).jsonObject
    assertEquals("command", prompt["type"]?.jsonPrimitive?.content)
    assertEquals("c1", prompt["id"]?.jsonPrimitive?.content)
    val command = prompt["command"]!!.jsonObject
    assertEquals("prompt", command["type"]?.jsonPrimitive?.content)
    assertEquals("hello \"world\"\n", command["message"]?.jsonPrimitive?.content) // escaping survives the round trip

    val ui = Json.parseToJsonElement(ClientMessages.uiResponse("s1", "ui1", confirmed = true)).jsonObject
    val response = ui["response"]!!.jsonObject
    assertEquals("ui1", response["id"]?.jsonPrimitive?.content)
    assertEquals(JsonPrimitive(true), response["confirmed"])
    assertFalse(response.containsKey("value"))
  }

  @Test
  fun parsesSessionUpdatesWithRunningStateAndActivity() {
    val update = parseServerMessage(
      """{"type":"session_updated","session":{"sessionId":"a","cwd":"C:\\p","name":"n","createdAt":1,"lastSeq":4,"exited":false,"running":true,"lastActivity":99}}""",
    ) as ServerMessage.SessionUpdated
    assertTrue(update.session.running)
    assertEquals(99L, update.session.lastActivity)
  }

  @Test
  fun sessionsFromAnOlderBridgeDefaultToIdle() {
    val sessions = parseServerMessage(
      """{"type":"sessions","sessions":[{"sessionId":"a","cwd":"/p","createdAt":1,"lastSeq":0,"exited":false}]}""",
    ) as ServerMessage.Sessions
    assertFalse(sessions.sessions.single().running)
    assertEquals(0L, sessions.sessions.single().lastActivity)
  }

  @Test
  fun parsesServerClosing() {
    assertEquals(ServerMessage.ServerClosing, parseServerMessage("""{"type":"server_closing"}"""))
  }

  @Test
  fun foldersAndHistoryMessagesAreParsed() {
    val folders = parseServerMessage("""{"type":"folders","path":"C:/work","parent":null,"folders":[{"path":"C:/work/a","name":"a"}]}""")
    assertEquals(ServerMessage.Folders(FolderListing("C:/work", null, listOf(FolderEntry("C:/work/a", "a")))), folders)
    val top = parseServerMessage("""{"type":"folders","path":null,"parent":null,"folders":[]}""") as ServerMessage.Folders
    assertEquals(null, top.listing.path)

    val history = parseServerMessage("""{"type":"history","items":[{"id":"abc-12345","cwd":"C:/work","title":"Fix it","modified":5}]}""")
    assertEquals(ServerMessage.History(listOf(HistoryItem("abc-12345", "C:/work", "Fix it", 5))), history)
  }

  @Test
  fun aFractionalModifiedTimeStillCountsAsATime() {
    val history = parseServerMessage("""{"type":"history","items":[{"id":"abc-12345","cwd":"C:/w","title":"t","modified":1797618216282.185}]}""") as ServerMessage.History
    assertEquals(1797618216282L, history.items.single().modified)
  }

  @Test
  fun newClientFramesCarryTheirFields() {
    assertEquals("""{"type":"list_folders"}""", ClientMessages.listFolders())
    assertEquals("""{"type":"list_folders","path":"C:/work"}""", ClientMessages.listFolders("C:/work"))
    assertEquals("""{"type":"list_history"}""", ClientMessages.listHistory())
    assertEquals("""{"type":"create_session","resumeId":"abc-12345"}""", ClientMessages.createSession(resumeId = "abc-12345"))
  }

  @Test
  fun hostActionResultIsParsedAndTheRequestIsASingleClosedAction() {
    val result = parseServerMessage("""{"type":"host_action_result","action":"open_providers","handled":true}""")
    assertEquals(ServerMessage.HostActionResult("open_providers", true), result)
    assertEquals("""{"type":"host_action","action":"open_providers"}""", ClientMessages.openProviders())
  }

  @Test
  fun planModeIsParsedAndOlderBridgesDefaultToOff() {
    val sessions = parseServerMessage(
      """{"type":"sessions","sessions":[
        {"sessionId":"a","cwd":"/p","createdAt":1,"lastSeq":0,"exited":false,"planMode":true},
        {"sessionId":"b","cwd":"/p","createdAt":1,"lastSeq":0,"exited":false}
      ]}""",
    ) as ServerMessage.Sessions
    assertTrue(sessions.sessions[0].planMode)
    assertFalse(sessions.sessions[1].planMode)
    val updated = parseServerMessage(
      """{"type":"session_updated","session":{"sessionId":"a","cwd":"/p","createdAt":1,"lastSeq":0,"exited":false,"planMode":true}}""",
    ) as ServerMessage.SessionUpdated
    assertTrue(updated.session.planMode)
  }

  @Test
  fun promptCarriesImagesAndAttachmentsOnlyWhenPresent() {
    val plain = Json.parseToJsonElement(ClientMessages.prompt("s1", "hi")).jsonObject["command"]!!.jsonObject
    assertFalse(plain.containsKey("images"))
    assertFalse(plain.containsKey("attachments"))

    val command = Json.parseToJsonElement(
      ClientMessages.prompt(
        "s1",
        "",
        images = listOf(PromptImage("AAAA", "image/png")),
        attachments = listOf(PromptFile("a.pdf", "application/pdf", "BBBB")),
      ),
    ).jsonObject["command"]!!.jsonObject
    assertEquals("prompt", command["type"]?.jsonPrimitive?.content)
    assertEquals("", command["message"]?.jsonPrimitive?.content)
    val image = command["images"]!!.jsonArray.single().jsonObject
    assertEquals("image", image["type"]?.jsonPrimitive?.content)
    assertEquals("AAAA", image["data"]?.jsonPrimitive?.content)
    assertEquals("image/png", image["mimeType"]?.jsonPrimitive?.content)
    val file = command["attachments"]!!.jsonArray.single().jsonObject
    assertEquals("a.pdf", file["name"]?.jsonPrimitive?.content)
    assertEquals("application/pdf", file["mime"]?.jsonPrimitive?.content)
    assertEquals("BBBB", file["data"]?.jsonPrimitive?.content)

    val steer = Json.parseToJsonElement(ClientMessages.steer("s1", "go")).jsonObject["command"]!!.jsonObject
    assertEquals("steer", steer["type"]?.jsonPrimitive?.content)
    val followUp = Json.parseToJsonElement(ClientMessages.followUp("s1", "later")).jsonObject["command"]!!.jsonObject
    assertEquals("follow_up", followUp["type"]?.jsonPrimitive?.content)
  }

  @Test
  fun planEnhanceAndScheduleCommandsCarryTheirFields() {
    val plan = Json.parseToJsonElement(ClientMessages.planMode("s1", true, id = "plan:s1")).jsonObject
    assertEquals("plan:s1", plan["id"]?.jsonPrimitive?.content)
    val planCommand = plan["command"]!!.jsonObject
    assertEquals("plan_mode", planCommand["type"]?.jsonPrimitive?.content)
    assertEquals(JsonPrimitive(true), planCommand["on"])

    val enhance = Json.parseToJsonElement(ClientMessages.enhance("s1", "make it short", id = "enhance:s1")).jsonObject["command"]!!.jsonObject
    assertEquals("enhance", enhance["type"]?.jsonPrimitive?.content)
    assertEquals("make it short", enhance["draft"]?.jsonPrimitive?.content)

    val schedule = Json.parseToJsonElement(ClientMessages.scheduleMessage("s1", "ping", 1700000000000, id = "schedule:add:s1")).jsonObject["command"]!!.jsonObject
    assertEquals("schedule_message", schedule["type"]?.jsonPrimitive?.content)
    assertEquals("ping", schedule["message"]?.jsonPrimitive?.content)
    assertEquals(1700000000000L, schedule["at"]?.jsonPrimitive?.content?.toLong())

    val list = Json.parseToJsonElement(ClientMessages.listScheduled("s1", id = "schedule:list:s1")).jsonObject["command"]!!.jsonObject
    assertEquals("list_scheduled", list["type"]?.jsonPrimitive?.content)
    val cancel = Json.parseToJsonElement(ClientMessages.cancelScheduled("s1", "item-1", id = "schedule:cancel:s1")).jsonObject["command"]!!.jsonObject
    assertEquals("cancel_scheduled", cancel["type"]?.jsonPrimitive?.content)
    assertEquals("item-1", cancel["id"]?.jsonPrimitive?.content)
  }

  @Test
  fun workspacesAreParsedAndCreateSessionCanTargetOne() {
    val frame = Json.parseToJsonElement(ClientMessages.createSession(workspaceId = "ws:1")).jsonObject
    assertEquals("create_session", frame["type"]?.jsonPrimitive?.content)
    assertEquals("ws:1", frame["workspaceId"]?.jsonPrimitive?.content)
    assertEquals("list_workspaces", Json.parseToJsonElement(ClientMessages.listWorkspaces()).jsonObject["type"]?.jsonPrimitive?.content)

    val parsed = parseServerMessage(
      """{"type":"workspaces","current":"w1","workspaces":[{"id":"w1","name":"Área","kind":"workspace","folders":["C:\\a","C:\\b"],"cwd":"C:\\a","current":true},{"id":"p1","name":"App","kind":"project","folders":["C:\\app"],"cwd":"C:\\app","current":false}]}""",
    ) as ServerMessage.Workspaces
    assertEquals("w1", parsed.current)
    assertEquals(listOf("w1", "p1"), parsed.workspaces.map { it.id })
    assertEquals(listOf("C:\\a", "C:\\b"), parsed.workspaces[0].folders)
    assertEquals("workspace", parsed.workspaces[0].kind)
    assertEquals(true, parsed.workspaces[0].current)
    assertEquals("C:\\app", parsed.workspaces[1].cwd)
  }

  @Test
  fun transcribeFramesCarryBase64AudioAndParseTranscripts() {
    val frame = Json.parseToJsonElement(ClientMessages.transcribe("transcribe:1", byteArrayOf(1, 2, 3))).jsonObject
    assertEquals("transcribe", frame["type"]?.jsonPrimitive?.content)
    assertEquals("transcribe:1", frame["id"]?.jsonPrimitive?.content)
    assertEquals("audio/wav", frame["mime"]?.jsonPrimitive?.content)
    assertEquals("AQID", frame["audio"]?.jsonPrimitive?.content)
    assertNull(frame["interim"])
    val sketch = Json.parseToJsonElement(ClientMessages.transcribe("transcribe:interim:1", byteArrayOf(1), interim = true)).jsonObject
    assertEquals(JsonPrimitive(true), sketch["interim"])

    assertEquals(
      ServerMessage.Transcript("transcribe:1", "¿Qué tal?", "es"),
      parseServerMessage("""{"type":"transcript","id":"transcribe:1","text":"¿Qué tal?","language":"es"}"""),
    )
    assertEquals(
      ServerMessage.Transcript("transcribe:1", "Hi", null),
      parseServerMessage("""{"type":"transcript","id":"transcribe:1","text":"Hi"}"""),
    )
  }

  @Test
  fun aPromptSentWhileTheAgentWorksSaysWhenItShouldArrive() {
    fun behavior(busy: WhileBusy?) =
      Json.parseToJsonElement(ClientMessages.prompt("s1", "hi", whileBusy = busy)).jsonObject["command"]!!.jsonObject["streamingBehavior"]?.jsonPrimitive?.content
    assertEquals(null, behavior(null))
    assertEquals("steer", behavior(WhileBusy.Now))
    assertEquals("followUp", behavior(WhileBusy.Later))
  }
}
