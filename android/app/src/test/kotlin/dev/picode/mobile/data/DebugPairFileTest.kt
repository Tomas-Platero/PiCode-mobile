package dev.picode.mobile.data

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class DebugPairFileTest {
  @get:Rule val tmp = TemporaryFolder()

  private fun write(text: String) = File(tmp.root, DebugPairFile.NAME).writeText(text)

  @Test
  fun readsTheLinkAndDeletesTheFile() {
    write("  picode://pair?relay=h.dev&room=r&key=k&code=1\n")
    assertEquals("picode://pair?relay=h.dev&room=r&key=k&code=1", DebugPairFile.take(tmp.root))
    assertFalse(File(tmp.root, DebugPairFile.NAME).exists())
  }

  @Test
  fun nothingToTakeWhenThereIsNoFile() {
    assertNull(DebugPairFile.take(tmp.root))
  }

  @Test
  fun anEmptyFileIsDiscarded() {
    write("  \n")
    assertNull(DebugPairFile.take(tmp.root))
    assertFalse(File(tmp.root, DebugPairFile.NAME).exists())
  }

  @Test
  fun anOversizedFileIsDiscardedUnread() {
    write("x".repeat(DebugPairFile.MAX_BYTES + 1))
    assertNull(DebugPairFile.take(tmp.root))
    assertFalse(File(tmp.root, DebugPairFile.NAME).exists())
  }

  @Test
  fun theLinkIsTakenOnlyOnce() {
    write("picode://pair?x")
    DebugPairFile.take(tmp.root)
    assertNull(DebugPairFile.take(tmp.root))
  }
}
