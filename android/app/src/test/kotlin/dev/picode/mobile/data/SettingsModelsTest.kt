package dev.picode.mobile.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsModelsTest {
  @Test
  fun themeModeParsesStoredValuesAndDefaultsToDark() {
    assertEquals(ThemeMode.Dark, ThemeMode.parse(null))
    assertEquals(ThemeMode.Dark, ThemeMode.parse("nonsense"))
    assertEquals(ThemeMode.Dark, ThemeMode.parse("dark"))
    assertEquals(ThemeMode.Light, ThemeMode.parse("light"))
    assertEquals(ThemeMode.System, ThemeMode.parse("system"))
  }

  @Test
  fun themeModeResolvesAgainstTheSystemDarkMode() {
    assertTrue(ThemeMode.Dark.resolveDark(systemDark = false))
    assertFalse(ThemeMode.Light.resolveDark(systemDark = true))
    assertTrue(ThemeMode.System.resolveDark(systemDark = true))
    assertFalse(ThemeMode.System.resolveDark(systemDark = false))
  }

  @Test
  fun sessionStyleParsesStoredValuesAndDefaultsToCards() {
    assertEquals(SessionStyle.Cards, SessionStyle.parse(null))
    assertEquals(SessionStyle.Cards, SessionStyle.parse("nonsense"))
    assertEquals(SessionStyle.Cards, SessionStyle.parse("cards"))
    assertEquals(SessionStyle.List, SessionStyle.parse("list"))
  }
}
