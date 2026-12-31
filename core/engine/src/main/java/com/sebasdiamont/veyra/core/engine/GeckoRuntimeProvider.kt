package com.sebasdiamont.veyra.core.engine

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.mozilla.geckoview.GeckoRuntime
import org.mozilla.geckoview.GeckoRuntimeSettings

/**
 * Process-scoped owner for Mozilla's [GeckoRuntime].
 *
 * GeckoView allows only one [GeckoRuntime] instance per Android process. Creation is intentionally
 * deferred until a browsing session requests it, keeping cold start fast during the skeleton phase.
 */
class GeckoRuntimeProvider(
  context: Context,
  private val config: BrowserEngineConfig = BrowserEngineConfig(),
) {
  private val appContext: Context = context.applicationContext
  private val lock = Any()

  @Volatile private var runtimeInstance: GeckoRuntime? = null

  private val _state = MutableStateFlow<BrowserEngineState>(BrowserEngineState.NotInitialized)
  val state: StateFlow<BrowserEngineState> = _state.asStateFlow()

  val engineVersion: String = BrowserEngineConfig.ARTIFACT_COORDINATE.substringAfterLast(':')

  /**
   * Returns the active [GeckoRuntime] or creates it on demand using real Mozilla GeckoView APIs.
   * Must be invoked from a context where launching the Gecko process is appropriate.
   */
  fun getOrCreateRuntime(): GeckoRuntime {
    runtimeInstance?.let { return it }
    return synchronized(lock) {
      runtimeInstance?.let { return@synchronized it }
      _state.value = BrowserEngineState.Initializing
      try {
        val settings =
          GeckoRuntimeSettings.Builder()
            .javaScriptEnabled(config.javaScriptEnabled)
            .consoleOutput(config.consoleOutputEnabled)
            .remoteDebuggingEnabled(config.remoteDebuggingEnabled)
            .build()
        val created = GeckoRuntime.create(appContext, settings)
        runtimeInstance = created
        _state.value = BrowserEngineState.Ready
        created
      } catch (t: Throwable) {
        _state.value = BrowserEngineState.Failed(t.message ?: "Error al inicializar GeckoView")
        throw t
      }
    }
  }

  fun currentRuntimeOrNull(): GeckoRuntime? = runtimeInstance
}
