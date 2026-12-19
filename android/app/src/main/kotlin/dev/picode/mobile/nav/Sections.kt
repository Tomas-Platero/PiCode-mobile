package dev.picode.mobile.nav

import dev.picode.mobile.UiState

/** The places the bottom bar leads to. Adding one here (plus its icon and screen) is all a new section needs. */
enum class Section(val label: String) {
  Sessions("Sessions"),
  Artifacts("Artifacts"),
  Performance("Performance"),
  Memory("Memory"),
}

val UiState.section: Section
  get() = when {
    showPerformance -> Section.Performance
    showMemory -> Section.Memory
    showArtifacts -> Section.Artifacts
    else -> Section.Sessions
  }

/** The bar belongs to the main screens: it steps aside inside a chat, the folder picker and full-screen file views. */
val UiState.showsBottomBar: Boolean
  get() = bridge != null && currentSession == null && !pickingFolder && !(showArtifacts && artifacts.showViewer) && !(showMemory && memory.showDetail)
