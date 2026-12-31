package dev.picode.mobile

import dev.picode.mobile.nav.Section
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
  }

  @Test
  fun openingTheAppNormallyAsksForNothing() {
    assertNull(LaunchRequest.of("android.intent.action.MAIN", null))
    assertNull(LaunchRequest.of("dev.picode.mobile.OPEN", " "))
    assertNull(LaunchRequest.of(null, null))
  }
}
