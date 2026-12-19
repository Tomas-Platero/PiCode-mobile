package dev.picode.mobile.protocol

import dev.picode.mobile.artifacts.ArtifactKind
import java.util.Base64
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ArtifactMessagesTest {
  private val id = "0123456789abcdef01234567"

  @Test
  fun theListIsParsedItemByItem() {
    val m = parseServerMessage(
      """{"type":"artifacts","project":null,"items":[
        {"id":"$id","name":"chart.png","kind":"image","size":2048,"createdAt":1700000000000,"sessionTitle":"Sales","project":"D:\\work\\demo-app"},
        {"id":"bad"},
        {"id":"$id","name":"x","kind":"weird","size":1,"createdAt":5,"sessionTitle":"","project":""}]}""",
    ) as ServerMessage.Artifacts
    assertEquals(null, m.project)
    assertEquals(2, m.items.size)
    assertEquals(ArtifactKind.Image, m.items[0].kind)
    assertEquals("Sales", m.items[0].sessionTitle)
    assertEquals(ArtifactKind.Other, m.items[1].kind)
  }

  @Test
  fun anOpenedFileIsDecodedFromBase64() {
    val bytes = byteArrayOf(0, 1, 2, -1, 120)
    val m = parseServerMessage(
      """{"type":"artifact","id":"$id","name":"a.bin","mime":"application/octet-stream","size":5,"data":"${Base64.getEncoder().encodeToString(bytes)}"}""",
    ) as ServerMessage.ArtifactOpened
    assertEquals(id, m.file.id)
    assertEquals("application/octet-stream", m.file.mime)
    assertArrayEquals(bytes, m.file.data)
  }

  @Test
  fun aFileWithBrokenDataBecomesAnErrorNotACrash() {
    val m = parseServerMessage("""{"type":"artifact","id":"$id","name":"a","mime":"text/plain","size":1,"data":"@@@"}""")
    assertTrue(m is ServerMessage.Error)
  }

  @Test
  fun theFileNeverPrintsItsBytes() {
    val m = parseServerMessage("""{"type":"artifact","id":"$id","name":"a","mime":"text/plain","size":3,"data":"c2VjcmV0"}""") as ServerMessage.ArtifactOpened
    assertTrue("secret" !in m.toString())
  }

  @Test
  fun theRequestsCarryOnlyIdsAndKnownProjects() {
    assertEquals("""{"type":"list_artifacts"}""", ClientMessages.listArtifacts())
    assertEquals("""{"type":"list_artifacts","project":"D:\\work\\x"}""", ClientMessages.listArtifacts("D:\\work\\x"))
    assertEquals("""{"type":"get_artifact","id":"$id"}""", ClientMessages.getArtifact(id))
  }

  @Test
  fun aMalformedListIsNotAMessage() {
    assertNull(parseServerMessage("""{"type":"artifacts","items":"nope"}"""))
  }
}
