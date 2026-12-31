package com.sebasdiamont.veyra.feature.home

import com.sebasdiamont.veyra.core.data.local.BookmarkEntity
import com.sebasdiamont.veyra.core.data.local.BookmarkFolderEntity
import com.sebasdiamont.veyra.core.data.local.DownloadRecordEntity
import com.sebasdiamont.veyra.core.data.local.DownloadStatus
import com.sebasdiamont.veyra.core.data.local.HistoryEntryEntity
import com.sebasdiamont.veyra.core.data.local.ReadingListItemEntity
import com.sebasdiamont.veyra.core.data.local.SitePermissionRecordEntity
import com.sebasdiamont.veyra.core.data.preferences.BrowserPreferences
import com.sebasdiamont.veyra.core.engine.ActiveExtensionPopup
import com.sebasdiamont.veyra.core.engine.BrowserExtensionInfo
import com.sebasdiamont.veyra.core.engine.BrowserTabId
import com.sebasdiamont.veyra.core.engine.BrowserTabState
import com.sebasdiamont.veyra.core.engine.ClosedTabSnapshot
import com.sebasdiamont.veyra.core.engine.IncomingDownload
import com.sebasdiamont.veyra.core.engine.PageContextMenuTarget
import com.sebasdiamont.veyra.core.engine.PendingExtensionInstallPrompt
import com.sebasdiamont.veyra.core.engine.PendingPermissionPrompt
import com.sebasdiamont.veyra.core.engine.PendingWebPrompt
import com.sebasdiamont.veyra.core.engine.ReaderArticle
import com.sebasdiamont.veyra.core.engine.TabGroup
import com.sebasdiamont.veyra.core.engine.TextSelectionTarget
import com.sebasdiamont.veyra.core.engine.TranslationLanguageOption

enum class OmniboxSuggestionKind {
  SEARCH,
  URL,
  BOOKMARK,
  HISTORY,
}

data class OmniboxSuggestion(
  val id: String,
  val title: String,
  val subtitle: String,
  val targetInput: String,
  val kind: OmniboxSuggestionKind,
)

enum class BookmarkSortOrder(val label: String) {
  RECENT("Recientes"),
  NAME("Nombre"),
  MOST_USED("Más usados"),
}

enum class HistoryDateFilter(val label: String) {
  ALL("Todo"),
  TODAY("Hoy"),
  LAST_7_DAYS("7 días"),
  LAST_30_DAYS("30 días"),
}

enum class ClearDataRange(val label: String, val durationMillis: Long?) {
  LAST_HOUR("Última hora", 60L * 60L * 1000L),
  LAST_24_HOURS("Últimas 24 h", 24L * 60L * 60L * 1000L),
  LAST_7_DAYS("Últimos 7 días", 7L * 24L * 60L * 60L * 1000L),
  ALL_TIME("Todo el historial", null),
}

data class ReaderUiState(
  val isOpen: Boolean = false,
  val isLoading: Boolean = false,
  val article: ReaderArticle? = null,
  val errorMessage: String? = null,
)

data class DuplicateDownloadPrompt(
  val incoming: IncomingDownload,
  val existingFileName: String,
)

data class BrowserContextMenuState(
  val tabId: BrowserTabId,
  val target: PageContextMenuTarget,
)

data class BrowserTextSelectionState(
  val tabId: BrowserTabId,
  val target: TextSelectionTarget,
)

data class BrowserTabsUiSlice(
  val tabs: List<BrowserTabState> = emptyList(),
  val activeTabId: BrowserTabId? = null,
  val groups: List<TabGroup> = emptyList(),
  val recentlyClosedTabs: List<ClosedTabSnapshot> = emptyList(),
  val hasPreviousTabInStack: Boolean = false,
  val thumbnailsVersion: Long = 0L,
) {
  val activeTab: BrowserTabState?
    get() = activeTabId?.let { id -> tabs.firstOrNull { it.id == id } }

  val tabCount: Int
    get() = tabs.size

  val privateTabCount: Int
    get() = tabs.count { it.isPrivate }
}

data class BrowserLibraryUiSlice(
  val activeOwnerUid: String? = null,
  val bookmarks: List<BookmarkEntity> = emptyList(),
  val bookmarkFolders: List<BookmarkFolderEntity> = emptyList(),
  val readingList: List<ReadingListItemEntity> = emptyList(),
  val history: List<HistoryEntryEntity> = emptyList(),
)

data class BrowserExtensionsUiSlice(
  val extensions: List<BrowserExtensionInfo> = emptyList(),
  val pendingExtensionInstallPrompt: PendingExtensionInstallPrompt? = null,
  val activeExtensionPopup: ActiveExtensionPopup? = null,
  val extensionsBusy: Boolean = false,
)

data class BrowserOverlaysUiSlice(
  val suggestions: List<OmniboxSuggestion> = emptyList(),
  val readerState: ReaderUiState = ReaderUiState(),
  val duplicateDownloadPrompt: DuplicateDownloadPrompt? = null,
  val contextMenuState: BrowserContextMenuState? = null,
  val textSelectionState: BrowserTextSelectionState? = null,
  val pendingPermissionPrompt: PendingPermissionPrompt? = null,
  val pendingWebPrompt: PendingWebPrompt? = null,
  val isPageFullScreen: Boolean = false,
  val inputErrorMessage: String? = null,
  val noticeMessage: String? = null,
)

data class BrowserUiState(
  val tabs: List<BrowserTabState> = emptyList(),
  val activeTabId: BrowserTabId? = null,
  val groups: List<TabGroup> = emptyList(),
  val recentlyClosedTabs: List<ClosedTabSnapshot> = emptyList(),
  val hasPreviousTabInStack: Boolean = false,
  val thumbnailsVersion: Long = 0L,
  val activeOwnerUid: String? = null,
  val bookmarks: List<BookmarkEntity> = emptyList(),
  val bookmarkFolders: List<BookmarkFolderEntity> = emptyList(),
  val readingList: List<ReadingListItemEntity> = emptyList(),
  val history: List<HistoryEntryEntity> = emptyList(),
  val downloads: List<DownloadRecordEntity> = emptyList(),
  val sitePermissions: List<SitePermissionRecordEntity> = emptyList(),
  val preferences: BrowserPreferences = BrowserPreferences(),
  val suggestions: List<OmniboxSuggestion> = emptyList(),
  val translationLanguages: List<TranslationLanguageOption> = emptyList(),
  val extensions: List<BrowserExtensionInfo> = emptyList(),
  val pendingExtensionInstallPrompt: PendingExtensionInstallPrompt? = null,
  val activeExtensionPopup: ActiveExtensionPopup? = null,
  val extensionsBusy: Boolean = false,
  val readerState: ReaderUiState = ReaderUiState(),
  val duplicateDownloadPrompt: DuplicateDownloadPrompt? = null,
  val contextMenuState: BrowserContextMenuState? = null,
  val textSelectionState: BrowserTextSelectionState? = null,
  val pendingPermissionPrompt: PendingPermissionPrompt? = null,
  val pendingWebPrompt: PendingWebPrompt? = null,
  val isPageFullScreen: Boolean = false,
  val inputErrorMessage: String? = null,
  val noticeMessage: String? = null,
) {
  val activeTab: BrowserTabState?
    get() = activeTabId?.let { id -> tabs.firstOrNull { it.id == id } }

  val tabCount: Int
    get() = tabs.size

  val privateTabCount: Int
    get() = tabs.count { it.isPrivate }

  val normalTabCount: Int
    get() = tabs.count { !it.isPrivate }

  val canGoBackActiveTab: Boolean
    get() {
      val tab = activeTab ?: return false
      if (tab.canGoBack) return true
      val openerId = tab.openerTabId
      if (openerId != null && tabs.any { it.id == openerId }) return true
      return hasPreviousTabInStack
    }

  val activeDownloadsCount: Int
    get() =
      downloads.count {
        it.status == DownloadStatus.WAITING || it.status == DownloadStatus.DOWNLOADING
      }

  val canBookmarkCurrentPage: Boolean
    get() {
      val url = activeTab?.url?.trim().orEmpty()
      return url.startsWith("http://", ignoreCase = true) ||
        url.startsWith("https://", ignoreCase = true)
    }

  val isCurrentPageBookmarked: Boolean
    get() {
      val url = activeTab?.url?.trim().orEmpty()
      if (url.isEmpty()) return false
      return bookmarks.any { it.url.equals(url, ignoreCase = false) }
    }

  val isCurrentPageInReadingList: Boolean
    get() {
      val url = activeTab?.url?.trim().orEmpty()
      if (url.isEmpty()) return false
      return readingList.any { it.url.equals(url, ignoreCase = false) }
    }
}

fun formatBytes(bytes: Long): String {
  if (bytes <= 0L) return "0 B"
  val kb = bytes / 1024.0
  val mb = kb / 1024.0
  val gb = mb / 1024.0
  return when {
    gb >= 1.0 -> String.format("%.2f GB", gb)
    mb >= 1.0 -> String.format("%.1f MB", mb)
    kb >= 1.0 -> String.format("%.0f KB", kb)
    else -> "$bytes B"
  }
}

fun formatSpeed(bytesPerSec: Long): String =
  if (bytesPerSec <= 0L) "Calculando…" else "${formatBytes(bytesPerSec)}/s"
