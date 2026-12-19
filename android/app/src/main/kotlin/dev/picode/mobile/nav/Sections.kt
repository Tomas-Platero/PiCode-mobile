package dev.picode.mobile.nav

import dev.picode.mobile.R
import androidx.annotation.StringRes
import dev.picode.mobile.UiState

/** The places the bottom bar leads to. Adding one here (plus its icon and screen) is all a new section needs. */
enum class Section(@StringRes val label: Int) {
  Sessions(R.string.nav_sessions),
  Artifacts(R.string.nav_artifacts),
  Performance(R.string.nav_performance),
  Memory(R.string.nav_memory),
  Settings(R.string.nav_settings),
}

val UiState.section: Section
  get() = when {
    showSettings -> Section.Settings
    showPerformance -> Section.Performance
    showMemory -> Section.Memory
    showArtifacts -> Section.Artifacts
    else -> Section.Sessions
  }

/** The bar belongs to the main screens: it steps aside inside a chat, the folder picker and full-screen file views. */
val UiState.showsBottomBar: Boolean
  get() = bridge != null && currentSession == null && !pickingFolder && !showPair && !(showArtifacts && artifacts.showViewer) && !(showMemory && memory.showDetail)
