package com.sebasdiamont.veyra.core.data.preferences

data class ToolbarEditResult(
  val preferences: BrowserPreferences,
  val errorMessage: String? = null,
)

object ToolbarLayoutEditor {

  fun moveOrReorder(
    prefs: BrowserPreferences,
    item: BrowserShortcutId,
    fromZone: ToolbarZone,
    toZone: ToolbarZone,
    targetIndex: Int? = null,
  ): ToolbarEditResult {
    if (toZone == ToolbarZone.MENU && !item.allowsMenu) {
      return ToolbarEditResult(prefs, "${item.label} solo puede colocarse en una barra.")
    }

    if (fromZone == toZone) {
      return when (fromZone) {
        ToolbarZone.TOP -> {
          val updated = moveInsideList(prefs.topBarItems, item, targetIndex)
          ToolbarEditResult(syncLayoutFlag(prefs.copy(topBarItems = updated)))
        }
        ToolbarZone.BOTTOM -> {
          val updated = moveInsideList(prefs.bottomBarItems, item, targetIndex)
          ToolbarEditResult(syncLayoutFlag(prefs.copy(bottomBarItems = updated)))
        }
        ToolbarZone.MENU -> {
          val updated = moveInsideList(prefs.menuItems, item, targetIndex)
          ToolbarEditResult(prefs.copy(menuItems = updated))
        }
      }
    }

    if (toZone == ToolbarZone.TOP || toZone == ToolbarZone.BOTTOM) {
      val destList = if (toZone == ToolbarZone.TOP) prefs.topBarItems else prefs.bottomBarItems
      if (item !in destList && isBarFull(destList, addingOmnibox = item == BrowserShortcutId.OMNIBOX)) {
        return ToolbarEditResult(prefs, "Límite alcanzado en ${toZone.label.lowercase()}.")
      }
    }

    var top = prefs.topBarItems
    var bottom = prefs.bottomBarItems
    var menu = prefs.menuItems

    when (fromZone) {
      ToolbarZone.TOP -> top = top.filterNot { it == item }
      ToolbarZone.BOTTOM -> bottom = bottom.filterNot { it == item }
      ToolbarZone.MENU -> menu = menu.filterNot { it == item }
    }

    when (toZone) {
      ToolbarZone.TOP -> top = insertAt(top.filterNot { it == item }, item, targetIndex)
      ToolbarZone.BOTTOM -> bottom = insertAt(bottom.filterNot { it == item }, item, targetIndex)
      ToolbarZone.MENU -> menu = insertAt(menu.filterNot { it == item }, item, targetIndex)
    }

    return ToolbarEditResult(
      syncLayoutFlag(
        prefs.copy(
          topBarItems = top,
          bottomBarItems = bottom,
          menuItems = menu,
        )
      )
    )
  }

  fun addShortcut(
    prefs: BrowserPreferences,
    item: BrowserShortcutId,
    toZone: ToolbarZone,
    targetIndex: Int? = null,
  ): ToolbarEditResult {
    if (toZone == ToolbarZone.MENU && !item.allowsMenu) {
      return ToolbarEditResult(prefs, "${item.label} solo puede colocarse en la barra superior o inferior.")
    }
    return when (toZone) {
      ToolbarZone.TOP -> {
        if (item in prefs.topBarItems) {
          return ToolbarEditResult(prefs, "${item.shortLabel} ya está en la barra superior.")
        }
        if (isBarFull(prefs.topBarItems, addingOmnibox = item == BrowserShortcutId.OMNIBOX)) {
          return ToolbarEditResult(prefs, "La barra superior alcanzó su límite de elementos.")
        }
        // Structural items exist in only one bar; normal icons can also move cleanly if already in bottom
        val nextBottom =
          if (item.isStructural) prefs.bottomBarItems.filterNot { it == item }
          else prefs.bottomBarItems
        val nextTop = insertAt(prefs.topBarItems, item, targetIndex)
        ToolbarEditResult(syncLayoutFlag(prefs.copy(topBarItems = nextTop, bottomBarItems = nextBottom)))
      }
      ToolbarZone.BOTTOM -> {
        if (item in prefs.bottomBarItems) {
          return ToolbarEditResult(prefs, "${item.shortLabel} ya está en la barra inferior.")
        }
        if (isBarFull(prefs.bottomBarItems, addingOmnibox = item == BrowserShortcutId.OMNIBOX)) {
          return ToolbarEditResult(prefs, "La barra inferior alcanzó su límite de elementos.")
        }
        val nextTop =
          if (item.isStructural) prefs.topBarItems.filterNot { it == item }
          else prefs.topBarItems
        val nextBottom = insertAt(prefs.bottomBarItems, item, targetIndex)
        ToolbarEditResult(syncLayoutFlag(prefs.copy(topBarItems = nextTop, bottomBarItems = nextBottom)))
      }
      ToolbarZone.MENU -> {
        if (item in prefs.menuItems) {
          return ToolbarEditResult(prefs, "${item.shortLabel} ya está en el menú (⋮).")
        }
        val nextMenu = insertAt(prefs.menuItems, item, targetIndex)
        ToolbarEditResult(prefs.copy(menuItems = nextMenu))
      }
    }
  }

  fun removeShortcut(
    prefs: BrowserPreferences,
    item: BrowserShortcutId,
    fromZone: ToolbarZone,
  ): ToolbarEditResult {
    if (fromZone != ToolbarZone.MENU && item.isRequired) {
      return ToolbarEditResult(prefs, "${item.label} es obligatorio y no se puede eliminar.")
    }
    if (fromZone == ToolbarZone.MENU && item.isEssentialInMenu) {
      return ToolbarEditResult(prefs, "${item.label} es esencial en el menú y no se puede eliminar.")
    }
    return when (fromZone) {
      ToolbarZone.TOP ->
        ToolbarEditResult(syncLayoutFlag(prefs.copy(topBarItems = prefs.topBarItems.filterNot { it == item })))
      ToolbarZone.BOTTOM ->
        ToolbarEditResult(syncLayoutFlag(prefs.copy(bottomBarItems = prefs.bottomBarItems.filterNot { it == item })))
      ToolbarZone.MENU ->
        ToolbarEditResult(prefs.copy(menuItems = prefs.menuItems.filterNot { it == item }))
    }
  }

  fun reorderMenu(
    prefs: BrowserPreferences,
    fromIndex: Int,
    toIndex: Int,
  ): BrowserPreferences {
    val list = prefs.menuItems.toMutableList()
    if (fromIndex !in list.indices || toIndex !in list.indices || fromIndex == toIndex) return prefs
    val moved = list.removeAt(fromIndex)
    list.add(toIndex, moved)
    return prefs.copy(menuItems = list)
  }

  fun applyLayoutPreset(
    prefs: BrowserPreferences,
    mode: ToolbarLayoutMode,
  ): BrowserPreferences =
    when (mode) {
      ToolbarLayoutMode.TOP_AND_BOTTOM ->
        prefs.copy(
          toolbarLayout = mode,
          topBarItems =
            buildList {
              if (prefs.showBarHomeButton) add(BrowserShortcutId.HOME)
              add(BrowserShortcutId.OMNIBOX)
              if (prefs.showBarExtensionsButton) add(BrowserShortcutId.EXTENSIONS)
              add(BrowserShortcutId.OVERFLOW_MENU)
            },
          bottomBarItems =
            buildList {
              add(BrowserShortcutId.BACK)
              if (prefs.showBarForwardButton) add(BrowserShortcutId.FORWARD)
              add(BrowserShortcutId.RELOAD_STOP)
              if (prefs.showBarBookmarksButton) add(BrowserShortcutId.BOOKMARKS)
              add(BrowserShortcutId.TABS)
            },
        )
      ToolbarLayoutMode.BOTTOM_UNIFIED ->
        prefs.copy(
          toolbarLayout = mode,
          topBarItems = emptyList(),
          bottomBarItems =
            buildList {
              add(BrowserShortcutId.BACK)
              add(BrowserShortcutId.OMNIBOX)
              if (prefs.showBarExtensionsButton) add(BrowserShortcutId.EXTENSIONS)
              add(BrowserShortcutId.TABS)
              add(BrowserShortcutId.OVERFLOW_MENU)
            },
        )
      ToolbarLayoutMode.TOP_ONLY ->
        prefs.copy(
          toolbarLayout = mode,
          topBarItems =
            buildList {
              add(BrowserShortcutId.BACK)
              add(BrowserShortcutId.OMNIBOX)
              if (prefs.showBarExtensionsButton) add(BrowserShortcutId.EXTENSIONS)
              add(BrowserShortcutId.TABS)
              add(BrowserShortcutId.OVERFLOW_MENU)
            },
          bottomBarItems = emptyList(),
        )
    }

  fun resetToFactory(prefs: BrowserPreferences): BrowserPreferences =
    prefs.copy(
      toolbarLayout = ToolbarLayoutMode.TOP_AND_BOTTOM,
      autoHideToolbar = false,
      swipeBottomBarSwitchTabs = true,
      omniboxSwipeSwitchTabs = true,
      omniboxSwipeDownOpensTabs = true,
      showBarHomeButton = true,
      showBarForwardButton = true,
      showBarBookmarksButton = true,
      showBarExtensionsButton = true,
      topBarItems = BrowserShortcutId.DEFAULT_TOP_BAR,
      bottomBarItems = BrowserShortcutId.DEFAULT_BOTTOM_BAR,
      menuItems = BrowserShortcutId.DEFAULT_MENU_ITEMS,
      tabGridColumns = 2,
      showTabSearchBar = true,
      tabSwitcherControlsBottom = false,
    )

  private fun isBarFull(bar: List<BrowserShortcutId>, addingOmnibox: Boolean): Boolean {
    val hasOmnibox = addingOmnibox || BrowserShortcutId.OMNIBOX in bar
    val limit =
      if (hasOmnibox) BrowserShortcutId.MAX_BAR_ICONS_WITH_OMNIBOX
      else BrowserShortcutId.MAX_BAR_ICONS_WITHOUT_OMNIBOX
    return bar.size >= limit
  }

  private fun insertAt(
    list: List<BrowserShortcutId>,
    item: BrowserShortcutId,
    targetIndex: Int?,
  ): List<BrowserShortcutId> {
    val mutable = list.toMutableList()
    val idx = (targetIndex ?: mutable.size).coerceIn(0, mutable.size)
    mutable.add(idx, item)
    return mutable
  }

  private fun moveInsideList(
    list: List<BrowserShortcutId>,
    item: BrowserShortcutId,
    targetIndex: Int?,
  ): List<BrowserShortcutId> {
    val currentIndex = list.indexOf(item)
    if (currentIndex == -1) return insertAt(list, item, targetIndex)
    val mutable = list.toMutableList()
    mutable.removeAt(currentIndex)
    val rawTarget = targetIndex ?: mutable.size
    val adjusted = if (rawTarget > currentIndex) rawTarget - 1 else rawTarget
    mutable.add(adjusted.coerceIn(0, mutable.size), item)
    return mutable
  }

  private fun syncLayoutFlag(prefs: BrowserPreferences): BrowserPreferences {
    val mode =
      when {
        prefs.topBarItems.isEmpty() -> ToolbarLayoutMode.BOTTOM_UNIFIED
        prefs.bottomBarItems.isEmpty() -> ToolbarLayoutMode.TOP_ONLY
        else -> ToolbarLayoutMode.TOP_AND_BOTTOM
      }
    val allBarItems = prefs.topBarItems + prefs.bottomBarItems
    return prefs.copy(
      toolbarLayout = mode,
      showBarHomeButton = BrowserShortcutId.HOME in allBarItems,
      showBarForwardButton = BrowserShortcutId.FORWARD in allBarItems,
      showBarBookmarksButton = BrowserShortcutId.BOOKMARKS in allBarItems,
      showBarExtensionsButton = BrowserShortcutId.EXTENSIONS in allBarItems,
    )
  }
}
