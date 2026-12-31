package dev.picode.mobile.share

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SharedContentTest {
  @Test
  fun onlyFilesAnotherAppHandsOverAreRead() {
    assertTrue(isShareable("content", "com.android.providers.media", "dev.picode.mobile"))
    // A file path, or our own provider, could be used to make the app send its private files.
    assertFalse(isShareable("file", "", "dev.picode.mobile"))
    assertFalse(isShareable("content", "dev.picode.mobile.files", "dev.picode.mobile"))
    assertFalse(isShareable("content", "0@dev.picode.mobile.files", "dev.picode.mobile"))
    assertFalse(isShareable(null, null, "dev.picode.mobile"))
  }

  @Test
  fun sharedTextGoesAfterWhatWasAlreadyWritten() {
    assertEquals("draft\n\nshared", draftWith("draft", "shared"))
    assertEquals("shared", draftWith("  ", "shared"))
    assertEquals("draft", draftWith("draft", ""))
  }
}
