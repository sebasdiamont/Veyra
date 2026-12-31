package com.sebasdiamont.veyra.core.engine

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.provider.OpenableColumns
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.mozilla.geckoview.AllowOrDeny
import org.mozilla.geckoview.GeckoResult
import org.mozilla.geckoview.GeckoRuntime
import org.mozilla.geckoview.GeckoSession
import org.mozilla.geckoview.WebExtension
import org.mozilla.geckoview.WebExtensionController

data class BrowserExtensionInfo(
  val id: String,
  val name: String,
  val version: String,
  val description: String,
  val creatorName: String,
  val enabled: Boolean,
  val allowedInPrivateBrowsing: Boolean,
  val isBuiltIn: Boolean,
  val optionsPageUrl: String?,
  val openOptionsPageInTab: Boolean,
  val baseUrl: String?,
  val amoListingUrl: String?,
  val requiredPermissions: List<String>,
  val icon: Bitmap? = null,
  val hasAction: Boolean = false,
  val actionTitle: String? = null,
  val badgeText: String? = null,
)

data class PendingExtensionInstallPrompt(
  val extensionId: String,
  val name: String,
  val version: String,
  val permissions: List<String>,
  val origins: List<String>,
  val icon: Bitmap? = null,
  val onDecision: (allow: Boolean, allowInPrivate: Boolean) -> Unit,
)

data class ActiveExtensionPopup(
  val extensionId: String,
  val title: String,
  val session: GeckoSession,
)

/**
 * Manages real Mozilla [WebExtension] add-ons inside GeckoView: local `.xpi` sideloading, remote
 * `.xpi` installation, AddonManager lifecycle updates, permission prompts, toolbar browser/page
 * actions, extension option tabs, and live popup [GeckoSession] rendering.
 */
class GeckoWebExtensionManager(
  private val runtimeProvider: GeckoRuntimeProvider,
  private val onOpenExtensionTab: (url: String, makeActive: Boolean) -> Unit = { _, _ -> },
  private val onNavigateToTabSession: ((GeckoSession, Boolean) -> Unit)? = null,
) {
  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
  private val attachedRuntimes = java.util.Collections.synchronizedSet(mutableSetOf<GeckoRuntime>())
  private val extensionsById = ConcurrentHashMap<String, WebExtension>()
  private val iconsById = ConcurrentHashMap<String, Bitmap>()
  private val actionsById = ConcurrentHashMap<String, WebExtension.Action>()

  private val _extensions = MutableStateFlow<List<BrowserExtensionInfo>>(emptyList())
  val extensions: StateFlow<List<BrowserExtensionInfo>> = _extensions.asStateFlow()

  private val _pendingInstallPrompt = MutableStateFlow<PendingExtensionInstallPrompt?>(null)
  val pendingInstallPrompt: StateFlow<PendingExtensionInstallPrompt?> = _pendingInstallPrompt.asStateFlow()

  private val _activePopup = MutableStateFlow<ActiveExtensionPopup?>(null)
  val activePopup: StateFlow<ActiveExtensionPopup?> = _activePopup.asStateFlow()

  private val _isBusy = MutableStateFlow(false)
  val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

  private val _statusMessage = MutableStateFlow<String?>(null)
  val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

  init {
    runtimeProvider.addRuntimeReadyListener { runtime ->
      scope.launch { attachToRuntime(runtime) }
    }
  }

  fun attachToRuntimeIfReady() {
    runtimeProvider.currentRuntimeOrNull()?.let { runtime ->
      attachToRuntime(runtime)
    }
  }

  fun ensureRuntimeAndRefresh() {
    val runtime = runtimeProvider.getOrCreateRuntime()
    attachToRuntime(runtime)
    refreshExtensions()
  }

  private fun attachToRuntime(runtime: GeckoRuntime) {
    if (!attachedRuntimes.add(runtime)) return
    val controller = runtime.webExtensionController
    runCatching { controller.enableExtensionProcessSpawning() }

    controller.setPromptDelegate(
      object : WebExtensionController.PromptDelegate {
        override fun onInstallPromptRequest(
          extension: WebExtension,
          permissions: Array<out String>,
          origins: Array<out String>,
          dataCollectionPermissions: Array<out String>,
        ): GeckoResult<WebExtension.PermissionPromptResponse> {
          val result = GeckoResult<WebExtension.PermissionPromptResponse>()
          val allPerms =
            (permissions.toList() + dataCollectionPermissions.toList())
              .map { it.trim() }
              .filter { it.isNotEmpty() }
              .distinct()
          val originList = origins.toList().map { it.trim() }.filter { it.isNotEmpty() }
          val meta = extension.metaData
          val prompt =
            PendingExtensionInstallPrompt(
              extensionId = extension.id,
              name = meta?.name?.takeIf { it.isNotBlank() } ?: extension.id,
              version = meta?.version.orEmpty(),
              permissions = allPerms,
              origins = originList,
              icon = iconsById[extension.id],
              onDecision = { allow, allowPrivate ->
                result.complete(
                  WebExtension.PermissionPromptResponse(
                    allow,
                    allow && allowPrivate,
                    allow,
                  )
                )
              },
            )
          _pendingInstallPrompt.value = prompt
          meta?.icon?.getBitmap(96)?.accept(
            { bmp ->
              if (bmp != null && !bmp.isRecycled) {
                iconsById[extension.id] = bmp
                _pendingInstallPrompt.value =
                  _pendingInstallPrompt.value?.let { current ->
                    if (current.extensionId == extension.id) current.copy(icon = bmp) else current
                  }
              }
            },
            {},
          )
          return result
        }

        override fun onUpdatePrompt(
          extension: WebExtension,
          newPermissions: Array<out String>,
          newOrigins: Array<out String>,
          newDataCollectionPermissions: Array<out String>,
        ): GeckoResult<AllowOrDeny> = GeckoResult.fromValue(AllowOrDeny.ALLOW)

        override fun onOptionalPrompt(
          extension: WebExtension,
          permissions: Array<out String>,
          origins: Array<out String>,
          dataCollectionPermissions: Array<out String>,
        ): GeckoResult<AllowOrDeny> = GeckoResult.fromValue(AllowOrDeny.ALLOW)
      }
    )

    controller.setAddonManagerDelegate(
      object : WebExtensionController.AddonManagerDelegate {
        override fun onInstalled(extension: WebExtension) {
          bindExtensionDelegates(extension)
          _statusMessage.value =
            "Extensión instalada: ${extension.metaData?.name?.takeIf { it.isNotBlank() } ?: extension.id}"
          refreshExtensions()
        }

        override fun onUninstalled(extension: WebExtension) {
          extensionsById.remove(extension.id)
          actionsById.remove(extension.id)
          iconsById.remove(extension.id)
          if (_activePopup.value?.extensionId == extension.id) {
            dismissPopup()
          }
          refreshExtensions()
        }

        override fun onEnabled(extension: WebExtension) {
          bindExtensionDelegates(extension)
          refreshExtensions()
        }

        override fun onDisabled(extension: WebExtension) {
          bindExtensionDelegates(extension)
          refreshExtensions()
        }

        override fun onReady(extension: WebExtension) {
          bindExtensionDelegates(extension)
          publishExtensions()
        }

        override fun onInstallationFailed(
          extension: WebExtension?,
          exception: WebExtension.InstallException,
        ) {
          _isBusy.value = false
          _statusMessage.value =
            "No se pudo instalar la extensión (${exception.extensionName ?: exception.code})."
        }
      }
    )

    refreshExtensions()
  }

  fun refreshExtensions() {
    val runtime = runtimeProvider.currentRuntimeOrNull() ?: return
    attachToRuntime(runtime)
    runtime.webExtensionController.list().accept(
      { list ->
        val items = list.orEmpty().filterNot { it.isBuiltIn }
        extensionsById.clear()
        items.forEach { ext ->
          extensionsById[ext.id] = ext
          bindExtensionDelegates(ext)
          requestIconLoad(ext)
        }
        publishExtensions()
      },
      { err ->
        _statusMessage.value = err?.message ?: "No se pudieron listar las extensiones."
      },
    )
  }

  fun installFromUri(uriString: String) {
    val trimmed = uriString.trim()
    if (trimmed.isBlank()) {
      _statusMessage.value = "Introduce una dirección o archivo .xpi válido."
      return
    }
    if (!trimmed.startsWith("https://", ignoreCase = true) &&
      !trimmed.startsWith("http://", ignoreCase = true) &&
      !trimmed.startsWith("file://", ignoreCase = true)
    ) {
      _statusMessage.value = "Solo se admiten enlaces http(s) o archivos locales .xpi."
      return
    }
    val runtime = runtimeProvider.getOrCreateRuntime()
    attachToRuntime(runtime)
    _isBusy.value = true
    val method =
      if (trimmed.startsWith("file://", ignoreCase = true)) {
        WebExtensionController.INSTALLATION_METHOD_FROM_FILE
      } else {
        WebExtensionController.INSTALLATION_METHOD_MANAGER
      }
    runtime.webExtensionController.install(trimmed, method).accept(
      { ext ->
        _isBusy.value = false
        if (ext != null) {
          bindExtensionDelegates(ext)
          extensionsById[ext.id] = ext
          requestIconLoad(ext)
          publishExtensions()
          _statusMessage.value =
            "Extensión lista: ${ext.metaData?.name?.takeIf { it.isNotBlank() } ?: ext.id}"
        }
      },
      { err ->
        _isBusy.value = false
        _statusMessage.value =
          err?.message?.takeIf { it.isNotBlank() }
            ?: "Error al instalar la extensión. Asegúrate de que sea un paquete .xpi compatible."
      },
    )
  }

  /**
   * Copies a user-picked `.xpi` (or `.zip`) document from SAF `content://` storage into private
   * app storage and installs it cleanly into GeckoView via `INSTALLATION_METHOD_FROM_FILE`.
   */
  fun installFromLocalDocument(context: Context, uri: Uri) {
    val appContext = context.applicationContext
    _isBusy.value = true
    scope.launch {
      val preparedResult =
        withContext(Dispatchers.IO) {
          runCatching {
            val dir = File(appContext.filesDir, "extensions").apply { mkdirs() }
            val rawName = resolveDocumentDisplayName(appContext, uri) ?: "extension_${System.currentTimeMillis()}.xpi"
            val sanitizedName = rawName.replace(Regex("[^a-zA-Z0-9._-]"), "_")
            val finalName =
              if (sanitizedName.endsWith(".xpi", ignoreCase = true)) sanitizedName
              else "$sanitizedName.xpi"
            val destFile = File(dir, finalName)
            appContext.contentResolver.openInputStream(uri)?.use { input ->
              FileOutputStream(destFile).use { output -> input.copyTo(output) }
            } ?: error("No se pudo leer el archivo seleccionado.")
            if (destFile.length() < 22L) {
              destFile.delete()
              error("El archivo seleccionado está vacío o dañado.")
            }
            val magic = ByteArray(2)
            destFile.inputStream().use { it.read(magic) }
            if (magic[0] != 'P'.code.toByte() || magic[1] != 'K'.code.toByte()) {
              destFile.delete()
              error("El archivo debe ser un paquete .xpi válido (Mozilla WebExtension).")
            }
            Uri.fromFile(destFile).toString()
          }
        }
      preparedResult
        .onSuccess { fileUri -> installFromUri(fileUri) }
        .onFailure { err ->
          _isBusy.value = false
          _statusMessage.value = err.message ?: "No se pudo importar el archivo .xpi."
        }
    }
  }

  fun setEnabled(extensionId: String, enabled: Boolean) {
    val runtime = runtimeProvider.currentRuntimeOrNull() ?: return
    val ext = extensionsById[extensionId] ?: return
    val controller = runtime.webExtensionController
    val result =
      if (enabled) {
        controller.enable(ext, WebExtensionController.EnableSource.USER)
      } else {
        controller.disable(ext, WebExtensionController.EnableSource.USER)
      }
    result.accept(
      { updated ->
        if (updated != null) {
          extensionsById[updated.id] = updated
          bindExtensionDelegates(updated)
          publishExtensions()
        }
      },
      { err ->
        _statusMessage.value = err?.message ?: "No se pudo cambiar el estado de la extensión."
      },
    )
  }

  fun setAllowedInPrivate(extensionId: String, allowed: Boolean) {
    val runtime = runtimeProvider.currentRuntimeOrNull() ?: return
    val ext = extensionsById[extensionId] ?: return
    runtime.webExtensionController.setAllowedInPrivateBrowsing(ext, allowed).accept(
      { updated ->
        if (updated != null) {
          extensionsById[updated.id] = updated
          bindExtensionDelegates(updated)
          publishExtensions()
        }
      },
      { err ->
        _statusMessage.value = err?.message ?: "No se pudo actualizar el permiso en modo privado."
      },
    )
  }

  fun uninstall(extensionId: String) {
    val runtime = runtimeProvider.currentRuntimeOrNull() ?: return
    val ext = extensionsById[extensionId] ?: return
    runtime.webExtensionController.uninstall(ext).accept(
      {
        extensionsById.remove(extensionId)
        actionsById.remove(extensionId)
        iconsById.remove(extensionId)
        if (_activePopup.value?.extensionId == extensionId) {
          dismissPopup()
        }
        publishExtensions()
        _statusMessage.value = "Extensión desinstalada."
      },
      { err ->
        _statusMessage.value = err?.message ?: "No se pudo desinstalar la extensión."
      },
    )
  }

  fun updateAll() {
    val runtime = runtimeProvider.currentRuntimeOrNull() ?: return
    val all = extensionsById.values.toList()
    if (all.isEmpty()) {
      _statusMessage.value = "No hay extensiones para actualizar."
      return
    }
    _isBusy.value = true
    var remaining = all.size
    var updatedCount = 0
    all.forEach { ext ->
      runtime.webExtensionController.update(ext).accept(
        { next ->
          if (next != null) {
            extensionsById[next.id] = next
            bindExtensionDelegates(next)
            updatedCount += 1
          }
          remaining -= 1
          if (remaining <= 0) {
            _isBusy.value = false
            publishExtensions()
            _statusMessage.value =
              if (updatedCount > 0) "Comprobación completada ($updatedCount revisadas)."
              else "Extensiones al día."
          }
        },
        {
          remaining -= 1
          if (remaining <= 0) {
            _isBusy.value = false
            _statusMessage.value = "Comprobación de actualizaciones finalizada."
          }
        },
      )
    }
  }

  fun triggerAction(extensionId: String) {
    val action = actionsById[extensionId]
    if (action != null) {
      runCatching { action.click() }
      return
    }
    val ext = extensionsById[extensionId]
    val optionsUrl = ext?.metaData?.optionsPageUrl?.takeIf { it.isNotBlank() }
    if (optionsUrl != null) {
      onOpenExtensionTab(optionsUrl, true)
    } else {
      _statusMessage.value = "Esta extensión funciona en segundo plano sin ventana emergente."
    }
  }

  fun openOptionsPage(extensionId: String) {
    val ext = extensionsById[extensionId] ?: return
    val optionsUrl = ext.metaData?.optionsPageUrl?.takeIf { it.isNotBlank() }
    if (optionsUrl != null) {
      onOpenExtensionTab(optionsUrl, true)
    } else {
      _statusMessage.value = "Esta extensión no incluye página de opciones."
    }
  }

  fun answerInstallPrompt(allow: Boolean, allowInPrivate: Boolean) {
    val prompt = _pendingInstallPrompt.value ?: return
    _pendingInstallPrompt.value = null
    prompt.onDecision(allow, allowInPrivate)
  }

  fun dismissPopup() {
    val current = _activePopup.value ?: return
    _activePopup.value = null
    runCatching {
      if (current.session.isOpen) {
        current.session.close()
      }
    }
  }

  fun dismissStatusMessage() {
    _statusMessage.value = null
  }

  private fun bindExtensionDelegates(extension: WebExtension) {
    extension.setActionDelegate(
      object : WebExtension.ActionDelegate {
        override fun onBrowserAction(
          ext: WebExtension,
          session: GeckoSession?,
          action: WebExtension.Action,
        ) {
          actionsById[ext.id] = action
          publishExtensions()
        }

        override fun onPageAction(
          ext: WebExtension,
          session: GeckoSession?,
          action: WebExtension.Action,
        ) {
          actionsById[ext.id] = action
          publishExtensions()
        }

        override fun onOpenPopup(
          ext: WebExtension,
          action: WebExtension.Action,
        ): GeckoResult<GeckoSession> = openExtensionPopupSession(ext, action)

        override fun onTogglePopup(
          ext: WebExtension,
          action: WebExtension.Action,
        ): GeckoResult<GeckoSession> {
          if (_activePopup.value?.extensionId == ext.id) {
            dismissPopup()
            return GeckoResult.fromValue(null)
          }
          return openExtensionPopupSession(ext, action)
        }
      }
    )

    extension.setTabDelegate(
      object : WebExtension.TabDelegate {
        override fun onNewTab(
          ext: WebExtension,
          createTabDetails: WebExtension.CreateTabDetails,
        ): GeckoResult<GeckoSession> {
          val targetUrl = createTabDetails.url?.trim().orEmpty()
          val active = createTabDetails.active != false
          if (targetUrl.isNotEmpty()) {
            onOpenExtensionTab(targetUrl, active)
          }
          return GeckoResult.fromValue(null)
        }

        override fun onOpenOptionsPage(ext: WebExtension) {
          val optionsUrl = ext.metaData?.optionsPageUrl?.takeIf { it.isNotBlank() } ?: return
          onOpenExtensionTab(optionsUrl, true)
        }
      }
    )
  }

  private fun openExtensionPopupSession(
    ext: WebExtension,
    action: WebExtension.Action,
  ): GeckoResult<GeckoSession> {
    val runtime = runtimeProvider.currentRuntimeOrNull() ?: return GeckoResult.fromValue(null)
    dismissPopup()
    val popupSession = GeckoSession()
    popupSession.open(runtime)
    val title =
      action.title?.takeIf { it.isNotBlank() }
        ?: ext.metaData?.name?.takeIf { it.isNotBlank() }
        ?: ext.id
    _activePopup.value =
      ActiveExtensionPopup(
        extensionId = ext.id,
        title = title,
        session = popupSession,
      )
    return GeckoResult.fromValue(popupSession)
  }

  private fun requestIconLoad(extension: WebExtension) {
    val icon = extension.metaData?.icon ?: return
    if (iconsById.containsKey(extension.id)) return
    icon.getBitmap(96).accept(
      { bmp ->
        if (bmp != null && !bmp.isRecycled) {
          iconsById[extension.id] = bmp
          publishExtensions()
        }
      },
      {},
    )
  }

  private fun publishExtensions() {
    _extensions.value =
      extensionsById.values
        .map { ext ->
          val meta = ext.metaData
          val action = actionsById[ext.id]
          BrowserExtensionInfo(
            id = ext.id,
            name = meta?.name?.takeIf { it.isNotBlank() } ?: ext.id,
            version = meta?.version.orEmpty(),
            description = meta?.description.orEmpty(),
            creatorName = meta?.creatorName.orEmpty(),
            enabled = meta?.enabled ?: true,
            allowedInPrivateBrowsing = meta?.allowedInPrivateBrowsing ?: false,
            isBuiltIn = ext.isBuiltIn,
            optionsPageUrl = meta?.optionsPageUrl?.takeIf { it.isNotBlank() },
            openOptionsPageInTab = meta?.openOptionsPageInTab ?: true,
            baseUrl = meta?.baseUrl?.takeIf { it.isNotBlank() },
            amoListingUrl = meta?.amoListingUrl?.takeIf { it.isNotBlank() },
            requiredPermissions = meta?.requiredPermissions?.toList().orEmpty(),
            icon = iconsById[ext.id],
            hasAction = action != null,
            actionTitle = action?.title?.takeIf { it.isNotBlank() },
            badgeText = action?.badgeText?.takeIf { it.isNotBlank() },
          )
        }
        .sortedWith(compareByDescending<BrowserExtensionInfo> { it.enabled }.thenBy { it.name.lowercase() })
  }

  private fun resolveDocumentDisplayName(context: Context, uri: Uri): String? {
    runCatching {
      context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
        ?.use { cursor ->
          if (cursor.moveToFirst()) {
            val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (idx >= 0) return cursor.getString(idx)
          }
        }
    }
    return uri.lastPathSegment
  }

  companion object {
    const val MOZILLA_ADDONS_ANDROID_URL: String = "https://addons.mozilla.org/es/android/"
  }
}
