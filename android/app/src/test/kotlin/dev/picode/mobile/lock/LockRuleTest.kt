package dev.picode.mobile.lock

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LockRuleTest {
  @Test
  fun aFreshStartIsLocked() = assertTrue(shouldLock(enabled = true, hiddenAt = null, now = 5))

  @Test
  fun aShortTripToAnotherAppDoesNotLock() {
    assertFalse(shouldLock(enabled = true, hiddenAt = 1_000, now = 1_000 + LOCK_AFTER_MS - 1))
    assertTrue(shouldLock(enabled = true, hiddenAt = 1_000, now = 1_000 + LOCK_AFTER_MS))
  }

  @Test
  fun nothingLocksWhenItIsOff() = assertFalse(shouldLock(enabled = false, hiddenAt = null, now = 5))
}
