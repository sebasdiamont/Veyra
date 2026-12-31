package com.sebasdiamont.veyra.feature.home

/**
 * Immutable snapshot of active overlays and navigation capability used to decide
 * what a Back press should do, decoupled from Android's `OnBackPressedDispatcher`.
 */
data class BrowserBackSnapshot(
  val showTutorial: Boolean = false,
  val isEditMode: Boolean = false,
  val hasWebPrompt: Boolean = false,
  val hasContextMenu: Boolean = false,
  val hasTextSelection: Boolean = false,
  val hasPermissionPrompt: Boolean = false,
  val hasDuplicateDownloadPrompt: Boolean = false,
  val hasExtensionInstallPrompt: Boolean = false,
  val hasExtensionPopup: Boolean = false,
  val showOverflowMenu: Boolean = false,
  val showTabsSheet: Boolean = false,
  val showBookmarksSheet: Boolean = false,
  val showExtensionsSheet: Boolean = false,
  val showSecurityDialog: Boolean = false,
  val isFullScreen: Boolean = false,
  val showTranslationBar: Boolean = false,
  val isReaderOpen: Boolean = false,
  val showFindBar: Boolean = false,
  val isOmniboxFocused: Boolean = false,
  val canGoBackInTabOrStack: Boolean = false,
)

enum class BrowserBackAction {
  DISMISS_TUTORIAL,
  EXIT_EDIT_MODE,
  DISMISS_WEB_PROMPT,
  DISMISS_CONTEXT_MENU,
  DISMISS_TEXT_SELECTION,
  DISMISS_PERMISSION_PROMPT,
  DISMISS_DUPLICATE_DOWNLOAD,
  DISMISS_EXTENSION_PROMPT,
  DISMISS_EXTENSION_POPUP,
  DISMISS_OVERFLOW_MENU,
  DISMISS_TABS_SHEET,
  DISMISS_BOOKMARKS_SHEET,
  DISMISS_EXTENSIONS_SHEET,
  DISMISS_SECURITY_DIALOG,
  EXIT_FULLSCREEN,
  DISMISS_TRANSLATION_BAR,
  CLOSE_READER,
  CLOSE_FIND_BAR,
  UNFOCUS_OMNIBOX,
  GO_BACK_IN_TAB_OR_STACK,
  NAVIGATE_HOME,
}

/**
 * Single strict priority resolver shared by system Back handling and tests:
 * overlays/modals -> fullscreen -> translation bar -> reader -> find bar -> omnibox -> page/tab stack -> home.
 */
fun resolveBrowserBackAction(snapshot: BrowserBackSnapshot): BrowserBackAction =
  when {
    snapshot.showTutorial -> BrowserBackAction.DISMISS_TUTORIAL
    snapshot.isEditMode -> BrowserBackAction.EXIT_EDIT_MODE
    snapshot.hasWebPrompt -> BrowserBackAction.DISMISS_WEB_PROMPT
    snapshot.hasContextMenu -> BrowserBackAction.DISMISS_CONTEXT_MENU
    snapshot.hasTextSelection -> BrowserBackAction.DISMISS_TEXT_SELECTION
    snapshot.hasPermissionPrompt -> BrowserBackAction.DISMISS_PERMISSION_PROMPT
    snapshot.hasDuplicateDownloadPrompt -> BrowserBackAction.DISMISS_DUPLICATE_DOWNLOAD
    snapshot.hasExtensionInstallPrompt -> BrowserBackAction.DISMISS_EXTENSION_PROMPT
    snapshot.hasExtensionPopup -> BrowserBackAction.DISMISS_EXTENSION_POPUP
    snapshot.showOverflowMenu -> BrowserBackAction.DISMISS_OVERFLOW_MENU
    snapshot.showTabsSheet -> BrowserBackAction.DISMISS_TABS_SHEET
    snapshot.showBookmarksSheet -> BrowserBackAction.DISMISS_BOOKMARKS_SHEET
    snapshot.showExtensionsSheet -> BrowserBackAction.DISMISS_EXTENSIONS_SHEET
    snapshot.showSecurityDialog -> BrowserBackAction.DISMISS_SECURITY_DIALOG
    snapshot.isFullScreen -> BrowserBackAction.EXIT_FULLSCREEN
    snapshot.showTranslationBar -> BrowserBackAction.DISMISS_TRANSLATION_BAR
    snapshot.isReaderOpen -> BrowserBackAction.CLOSE_READER
    snapshot.showFindBar -> BrowserBackAction.CLOSE_FIND_BAR
    snapshot.isOmniboxFocused -> BrowserBackAction.UNFOCUS_OMNIBOX
    snapshot.canGoBackInTabOrStack -> BrowserBackAction.GO_BACK_IN_TAB_OR_STACK
    else -> BrowserBackAction.NAVIGATE_HOME
  }
