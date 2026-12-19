package dev.picode.mobile

import dev.picode.mobile.i18n.Ago
import dev.picode.mobile.i18n.agoOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RelativeTimeTest {
  private val now = 1_000_000_000_000L

  @Test fun unknownActivityShowsNothing() = assertNull(agoOf(0, now))
  @Test fun underAMinuteIsJustNow() = assertEquals(Ago.JustNow, agoOf(now - 20_000, now))
  @Test fun minutes() = assertEquals(Ago.Minutes(5), agoOf(now - 5 * 60_000, now))
  @Test fun hours() = assertEquals(Ago.Hours(3), agoOf(now - 3 * 3_600_000, now))
  @Test fun days() = assertEquals(Ago.Days(2), agoOf(now - 2 * 86_400_000, now))
  @Test fun aClockSkewedFutureTimestampDoesNotGoNegative() = assertEquals(Ago.JustNow, agoOf(now + 60_000, now))
}
