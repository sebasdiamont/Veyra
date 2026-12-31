package com.sebasdiamont.veyra.core.engine

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.mozilla.geckoview.ContentBlocking
import org.mozilla.geckoview.GeckoResult
import org.mozilla.geckoview.GeckoRuntime
import org.mozilla.geckoview.GeckoRuntimeSettings
import org.mozilla.geckoview.GeckoSession.PermissionDelegate.ContentPermission
import org.mozilla.geckoview.StorageController
import org.mozilla.geckoview.TranslationsController

/**
 * Process-scoped owner for Mozilla's [GeckoRuntime].
 *
 * GeckoView allows only one [GeckoRuntime] instance per Android process. Exposes real
 * [ContentBlocking], [StorageController], and [TranslationsController] controls compatible with
 * `org.mozilla.geckoview:geckoview:162.0.20261214154921`.
 */
class GeckoRuntimeProvider(
  context: Context,
  private val config: BrowserEngineConfig = BrowserEngineConfig(),
) {
  private val appContext: Context = context.applicationContext
  private val lock = Any()

  @Volatile private var runtimeInstance: GeckoRuntime? = null
  @Volatile private var pendingTrackingMode: TrackingProtectionMode = TrackingProtectionMode.STANDARD

  private val _state = MutableStateFlow<BrowserEngineState>(BrowserEngineState.NotInitialized)
  val state: StateFlow<BrowserEngineState> = _state.asStateFlow()

  private val runtimeReadyListeners = mutableListOf<(GeckoRuntime) -> Unit>()

  val engineVersion: String = BrowserEngineConfig.ARTIFACT_COORDINATE.substringAfterLast(':')

  fun addRuntimeReadyListener(listener: (GeckoRuntime) -> Unit) {
    val existing =
      synchronized(lock) {
        runtimeReadyListeners.add(listener)
        runtimeInstance
      }
    if (existing != null) {
      listener(existing)
    }
  }

  fun getOrCreateRuntime(): GeckoRuntime {
    runtimeInstance?.let { return it }
    val created =
      synchronized(lock) {
        runtimeInstance?.let { return@synchronized it }
        _state.value = BrowserEngineState.Initializing
        try {
          val contentBlocking = buildContentBlockingSettings(pendingTrackingMode)
          val settings =
            GeckoRuntimeSettings.Builder()
              .javaScriptEnabled(config.javaScriptEnabled)
              .consoleOutput(config.consoleOutputEnabled)
              .remoteDebuggingEnabled(config.remoteDebuggingEnabled)
              .globalPrivacyControlEnabled(true)
              .contentBlocking(contentBlocking)
              .translationsOfferPopup(false)
              // Fenix / Brave / Chrome-grade runtime optimizations verified against GeckoView 162.0:
              .lowMemoryDetection(true)
              .extensionsProcessEnabled(true)
              .extensionsWebAPIEnabled(true)
              .aboutConfigEnabled(false)
              .glMsaaLevel(0)
              .preferredColorScheme(pendingColorScheme)
              .build()
          val runtime = GeckoRuntime.create(appContext, settings)
          runtimeInstance = runtime
          _state.value = BrowserEngineState.Ready
          runtime
        } catch (t: Throwable) {
          _state.value = BrowserEngineState.Failed(t.message ?: "Error al inicializar GeckoView")
          throw t
        }
      }
    val listeners = synchronized(lock) { runtimeReadyListeners.toList() }
    listeners.forEach { it(created) }
    return created
  }

  @Volatile private var pendingColorScheme: Int = GeckoRuntimeSettings.COLOR_SCHEME_SYSTEM

  /** Synchronizes CSS `prefers-color-scheme` with Veyra's theme mode (Safari/Chrome/Firefox parity). */
  fun applyPreferredColorScheme(themeModeKey: String) {
    val scheme =
      when (themeModeKey) {
        "LIGHT" -> GeckoRuntimeSettings.COLOR_SCHEME_LIGHT
        "DARK" -> GeckoRuntimeSettings.COLOR_SCHEME_DARK
        else -> GeckoRuntimeSettings.COLOR_SCHEME_SYSTEM
      }
    pendingColorScheme = scheme
    runtimeInstance?.settings?.setPreferredColorScheme(scheme)
  }

  fun currentRuntimeOrNull(): GeckoRuntime? = runtimeInstance

  /** Updates real GeckoView Enhanced Tracking Protection (`STANDARD`, `STRICT`, or `OFF`). */
  fun applyTrackingProtection(mode: TrackingProtectionMode) {
    pendingTrackingMode = mode
    val runtime = runtimeInstance ?: return
    val cb = runtime.settings.contentBlocking
    when (mode) {
      TrackingProtectionMode.OFF -> {
        cb.setEnhancedTrackingProtectionLevel(ContentBlocking.EtpLevel.NONE)
        cb.setAntiTracking(ContentBlocking.AntiTracking.NONE)
        cb.setCookieBehavior(ContentBlocking.CookieBehavior.ACCEPT_ALL)
        cb.setCookiePurging(false)
      }
      TrackingProtectionMode.STANDARD -> {
        cb.setEnhancedTrackingProtectionLevel(ContentBlocking.EtpLevel.DEFAULT)
        cb.setAntiTracking(ContentBlocking.AntiTracking.DEFAULT)
        cb.setCookieBehavior(ContentBlocking.CookieBehavior.ACCEPT_FIRST_PARTY_AND_ISOLATE_OTHERS)
        cb.setCookieBehaviorPrivateMode(ContentBlocking.CookieBehavior.ACCEPT_FIRST_PARTY_AND_ISOLATE_OTHERS)
        cb.setStrictSocialTrackingProtection(false)
        cb.setCookiePurging(true)
      }
      TrackingProtectionMode.STRICT -> {
        cb.setEnhancedTrackingProtectionLevel(ContentBlocking.EtpLevel.STRICT)
        cb.setAntiTracking(ContentBlocking.AntiTracking.STRICT)
        cb.setCookieBehavior(ContentBlocking.CookieBehavior.ACCEPT_FIRST_PARTY_AND_ISOLATE_OTHERS)
        cb.setCookieBehaviorPrivateMode(ContentBlocking.CookieBehavior.ACCEPT_FIRST_PARTY_AND_ISOLATE_OTHERS)
        cb.setStrictSocialTrackingProtection(true)
        cb.setCookiePurging(true)
        cb.setQueryParameterStrippingEnabled(true)
        cb.setQueryParameterStrippingPrivateBrowsingEnabled(true)
      }
    }
  }

  /** Clears real GeckoView cookies, caches, site data, and/or permissions when runtime is active. */
  fun clearBrowsingData(
    selection: BrowsingDataSelection,
    onComplete: (Result<Unit>) -> Unit = {},
  ) {
    val runtime = runtimeInstance
    if (runtime == null) {
      onComplete(Result.success(Unit))
      return
    }
    var flags = 0L
    if (selection.cookies) flags = flags or StorageController.ClearFlags.COOKIES
    if (selection.cache) flags = flags or StorageController.ClearFlags.ALL_CACHES
    if (selection.siteData) {
      flags = flags or StorageController.ClearFlags.SITE_DATA or StorageController.ClearFlags.DOM_STORAGES
    }
    if (selection.permissions) {
      flags = flags or StorageController.ClearFlags.PERMISSIONS or StorageController.ClearFlags.SITE_SETTINGS
    }
    if (flags == 0L) {
      onComplete(Result.success(Unit))
      return
    }
    runtime.storageController.clearData(flags).accept(
      { onComplete(Result.success(Unit)) },
      { err -> onComplete(Result.failure(err ?: IllegalStateException("No se pudieron limpiar los datos."))) },
    )
  }

  fun clearDataForHost(host: String, selection: BrowsingDataSelection, onComplete: (Result<Unit>) -> Unit = {}) {
    val runtime = runtimeInstance
    if (runtime == null || host.isBlank()) {
      onComplete(Result.success(Unit))
      return
    }
    var flags = 0L
    if (selection.cookies) flags = flags or StorageController.ClearFlags.COOKIES
    if (selection.cache) flags = flags or StorageController.ClearFlags.ALL_CACHES
    if (selection.siteData) flags = flags or StorageController.ClearFlags.SITE_DATA
    if (selection.permissions) flags = flags or StorageController.ClearFlags.PERMISSIONS
    if (flags == 0L) {
      onComplete(Result.success(Unit))
      return
    }
    runtime.storageController.clearDataFromHost(host, flags).accept(
      { onComplete(Result.success(Unit)) },
      { err -> onComplete(Result.failure(err ?: IllegalStateException("Error al limpiar datos del sitio."))) },
    )
  }

  fun clearPrivateSessionContext(contextId: String) {
    runtimeInstance?.storageController?.clearDataForSessionContext(contextId)
  }

  fun getAllSitePermissions(
    onResult: (List<ContentPermission>) -> Unit,
  ) {
    val runtime = runtimeInstance
    if (runtime == null) {
      onResult(emptyList())
      return
    }
    runtime.storageController.allPermissions.accept(
      { list -> onResult(list.orEmpty()) },
      { onResult(emptyList()) },
    )
  }

  fun updateSitePermission(permission: ContentPermission, value: Int) {
    runtimeInstance?.storageController?.setPermission(permission, value)
  }

  fun listSupportedTranslationLanguages(
    onResult: (List<TranslationLanguageOption>) -> Unit,
  ) {
    if (runtimeInstance == null) {
      onResult(defaultTranslationLanguages())
      return
    }
    try {
      TranslationsController.RuntimeTranslation.listSupportedLanguages().accept(
        { support ->
          val langs =
            support?.toLanguages
              ?.mapNotNull { lang ->
                val code = lang.code
                if (code.isBlank()) return@mapNotNull null
                TranslationLanguageOption(
                  code = code,
                  displayName = lang.localizedDisplayName?.takeIf { it.isNotBlank() } ?: code.uppercase(),
                )
              }
              ?.sortedBy { it.displayName }
              .orEmpty()
          onResult(if (langs.isEmpty()) defaultTranslationLanguages() else langs)
        },
        { onResult(defaultTranslationLanguages()) },
      )
    } catch (_: Throwable) {
      onResult(defaultTranslationLanguages())
    }
  }

  private fun buildContentBlockingSettings(mode: TrackingProtectionMode): ContentBlocking.Settings {
    val builder = ContentBlocking.Settings.Builder()
    when (mode) {
      TrackingProtectionMode.OFF -> {
        builder.enhancedTrackingProtectionLevel(ContentBlocking.EtpLevel.NONE)
        builder.antiTracking(ContentBlocking.AntiTracking.NONE)
        builder.cookieBehavior(ContentBlocking.CookieBehavior.ACCEPT_ALL)
        builder.cookiePurging(false)
      }
      TrackingProtectionMode.STANDARD -> {
        builder.enhancedTrackingProtectionLevel(ContentBlocking.EtpLevel.DEFAULT)
        builder.antiTracking(ContentBlocking.AntiTracking.DEFAULT)
        builder.cookieBehavior(ContentBlocking.CookieBehavior.ACCEPT_FIRST_PARTY_AND_ISOLATE_OTHERS)
        builder.cookieBehaviorPrivateMode(ContentBlocking.CookieBehavior.ACCEPT_FIRST_PARTY_AND_ISOLATE_OTHERS)
        builder.cookiePurging(true)
      }
      TrackingProtectionMode.STRICT -> {
        builder.enhancedTrackingProtectionLevel(ContentBlocking.EtpLevel.STRICT)
        builder.antiTracking(ContentBlocking.AntiTracking.STRICT)
        builder.cookieBehavior(ContentBlocking.CookieBehavior.ACCEPT_FIRST_PARTY_AND_ISOLATE_OTHERS)
        builder.cookieBehaviorPrivateMode(ContentBlocking.CookieBehavior.ACCEPT_FIRST_PARTY_AND_ISOLATE_OTHERS)
        builder.strictSocialTrackingProtection(true)
        builder.cookiePurging(true)
        builder.queryParameterStrippingEnabled(true)
        builder.queryParameterStrippingPrivateBrowsingEnabled(true)
      }
    }
    return builder.build()
  }

  companion object {
    fun defaultTranslationLanguages(): List<TranslationLanguageOption> =
      listOf(
        TranslationLanguageOption("es", "Español"),
        TranslationLanguageOption("en", "Inglés"),
        TranslationLanguageOption("pt", "Portugués"),
        TranslationLanguageOption("fr", "Francés"),
        TranslationLanguageOption("de", "Alemán"),
        TranslationLanguageOption("it", "Italiano"),
        TranslationLanguageOption("ja", "Japonés"),
        TranslationLanguageOption("zh", "Chino"),
        TranslationLanguageOption("ko", "Coreano"),
        TranslationLanguageOption("ru", "Ruso"),
        TranslationLanguageOption("ar", "Árabe"),
        TranslationLanguageOption("hi", "Hindi"),
        TranslationLanguageOption("nl", "Neerlandés"),
        TranslationLanguageOption("pl", "Polaco"),
        TranslationLanguageOption("tr", "Turco"),
      )
  }
}
