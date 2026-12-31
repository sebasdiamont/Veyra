package com.sebasdiamont.veyra.core.engine

/** Immutable configuration used when creating Veyra's [org.mozilla.geckoview.GeckoRuntime]. */
data class BrowserEngineConfig(
  val javaScriptEnabled: Boolean = true,
  val consoleOutputEnabled: Boolean = false,
  val remoteDebuggingEnabled: Boolean = false,
) {
  companion object {
    const val ENGINE_NAME: String = "Mozilla GeckoView"
    const val ARTIFACT_COORDINATE: String = "org.mozilla.geckoview:geckoview:162.0.20261214154921"
    const val MIN_REQUIRED_API: Int = 26
  }
}

/** Explicit lifecycle state of the GeckoView runtime without simulating readiness. */
sealed interface BrowserEngineState {
  data object NotInitialized : BrowserEngineState

  data object Initializing : BrowserEngineState

  data object Ready : BrowserEngineState

  data class Failed(val reason: String) : BrowserEngineState
}
