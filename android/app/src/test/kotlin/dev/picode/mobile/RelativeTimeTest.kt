package dev.picode.mobile

import dev.picode.mobile.ui.sessions.relativeTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RelativeTimeTest {
  private val now = 1_000_000_000_000L

  @Test fun unknownActivityShowsNothing() = assertNull(relativeTime(0, now))
  @Test fun underAMinuteIsJustNow() = assertEquals("just now", relativeTime(now - 20_000, now))
  @Test fun minutes() = assertEquals("5 min ago", relativeTime(now - 5 * 60_000, now))
  @Test fun hours() = assertEquals("3 h ago", relativeTime(now - 3 * 3_600_000, now))
  @Test fun days() = assertEquals("2 d ago", relativeTime(now - 2 * 86_400_000, now))
  @Test fun aClockSkewedFutureTimestampDoesNotGoNegative() = assertEquals("just now", relativeTime(now + 60_000, now))
}
