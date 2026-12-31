package com.example.home

import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import com.sebasdiamont.veyra.core.data.preferences.BrowserPreferences
import com.sebasdiamont.veyra.core.data.preferences.BrowserShortcutId
import com.sebasdiamont.veyra.core.data.preferences.ToolbarLayoutEditor
import com.sebasdiamont.veyra.core.data.preferences.ToolbarZone
import com.sebasdiamont.veyra.core.designsystem.theme.VeyraTheme
import com.sebasdiamont.veyra.core.designsystem.theme.VeyraThemeMode
import com.sebasdiamont.veyra.core.engine.BrowserTabId
import com.sebasdiamont.veyra.core.engine.BrowserTabState
import com.sebasdiamont.veyra.feature.home.BrowserScreen
import com.sebasdiamont.veyra.feature.home.BrowserUiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ToolbarCustomizationAndGesturesTest {

  @get:Rule val composeTestRule = createAndroidComposeRule<ComponentActivity>()

  @Test
  fun `overflow menu opens edit mode with first-time visual tutorial, two-tap delete, and factory reset`() {
    var tutorialMarkedSeen = false
    var resetCalled = false

    composeTestRule.setContent {
      var prefs by remember { mutableStateOf(BrowserPreferences(hasSeenToolbarEditTutorial = false)) }
      val tab = BrowserTabState(id = BrowserTabId("t1"), url = "https://veyra.dev", title = "Veyra")
      val uiState =
        BrowserUiState(
          tabs = listOf(tab),
          activeTabId = tab.id,
          preferences = prefs,
        )

      VeyraTheme(themeMode = VeyraThemeMode.DARK) {
        BrowserScreen(
          uiState = uiState,
          resolveGeckoSession = { null },
          animationsEnabled = false,
          onEnsureActiveTab = {},
          onSubmitInput = { true },
          onGoBack = {},
          onGoForward = {},
          onReloadOrStop = {},
          onRetryCurrentTab = {},
          onSelectTab = {},
          onCloseTab = {},
          onToggleBookmarkCurrentPage = {},
          onOpenBookmark = {},
          onDeleteBookmark = {},
          onMoveShortcut = { item, from, to, idx ->
            prefs = ToolbarLayoutEditor.moveOrReorder(prefs, item, from, to, idx).preferences
          },
          onAddShortcut = { item, to, idx ->
            prefs = ToolbarLayoutEditor.addShortcut(prefs, item, to, idx).preferences
          },
          onRemoveShortcut = { item, from ->
            prefs = ToolbarLayoutEditor.removeShortcut(prefs, item, from).preferences
          },
          onReorderMenuShortcuts = { f, t ->
            prefs = ToolbarLayoutEditor.reorderMenu(prefs, f, t)
          },
          onResetToolbarToFactory = {
            resetCalled = true
            prefs = ToolbarLayoutEditor.resetToFactory(prefs)
          },
          onMarkToolbarTutorialSeen = {
            tutorialMarkedSeen = true
            prefs = prefs.copy(hasSeenToolbarEditTutorial = true)
          },
          onNavigateHome = {},
          onDismissInputError = {},
          onDismissNotice = {},
        )
      }
    }

    // 1. Open Chrome-style 3-dots overflow menu & verify Edit Pencil button exists
    composeTestRule.onNodeWithTag("browser_overflow_button").performClick()
    composeTestRule.onNodeWithTag("chrome_overflow_menu").assertIsDisplayed()
    composeTestRule.onNodeWithTag("menu_edit_layout_button").assertIsDisplayed().performClick()

    // 2. First-time visual tutorial automatically appears on first Edit Mode launch
    composeTestRule.onNodeWithTag("toolbar_edit_tutorial_overlay").assertIsDisplayed()
    composeTestRule.onNodeWithTag("edit_tutorial_skip_button").performClick()
    assertTrue(tutorialMarkedSeen)

    // 3. Edit mode workspace with shortcuts palette is active
    composeTestRule.onNodeWithTag("edit_mode_workspace").assertIsDisplayed()
    composeTestRule.onNodeWithTag("edit_shortcuts_grid").assertIsDisplayed()

    // 4. Two-tap deletion rule on HOME icon in top bar
    assertTrue(composeTestRule.onAllNodesWithTag("delete_badge_top_home").fetchSemanticsNodes().isEmpty())
    composeTestRule.onNodeWithTag("editable_item_top_home").performClick() // Tap 1: select
    assertTrue(composeTestRule.onAllNodesWithTag("delete_badge_top_home").fetchSemanticsNodes().isEmpty())
    composeTestRule.onNodeWithTag("editable_item_top_home").performClick() // Tap 2: reveal X
    composeTestRule.onNodeWithTag("delete_badge_top_home").assertIsDisplayed().performClick() // Remove!
    assertTrue(composeTestRule.onAllNodesWithTag("editable_item_top_home").fetchSemanticsNodes().isEmpty())

    // 5. Required OMNIBOX never shows delete badge even after 2 taps
    composeTestRule.onNodeWithTag("editable_item_top_omnibox").performClick()
    composeTestRule.onNodeWithTag("editable_item_top_omnibox").performClick()
    assertTrue(composeTestRule.onAllNodesWithTag("delete_badge_top_omnibox").fetchSemanticsNodes().isEmpty())

    // 6. Add an extra shortcut from center list to Bottom Bar & check menu editor tab
    composeTestRule.onNodeWithTag("edit_shortcuts_grid")
      .performScrollToNode(hasTestTag("palette_shortcut_share"))
    composeTestRule.onNodeWithTag("palette_shortcut_share").performClick()
    composeTestRule.onNodeWithTag("place_bottom_button").performClick()
    composeTestRule.onNodeWithTag("editable_item_bottom_share").assertIsDisplayed()

    composeTestRule.onNodeWithTag("edit_tab_menu_editor").performClick()
    composeTestRule.onNodeWithTag("edit_menu_order_list").assertIsDisplayed()

    // Essential SETTINGS item in Menu never arms delete badge and cannot be removed
    composeTestRule.onNodeWithTag("edit_menu_order_list")
      .performScrollToNode(hasTestTag("editable_menu_item_settings"))
    composeTestRule.onNodeWithTag("editable_menu_item_settings").performClick()
    composeTestRule.onNodeWithTag("editable_menu_item_settings").performClick()
    assertTrue(composeTestRule.onAllNodesWithTag("delete_badge_menu_settings").fetchSemanticsNodes().isEmpty())
    val settingsRemoveAttempt =
      ToolbarLayoutEditor.removeShortcut(
        BrowserPreferences(),
        BrowserShortcutId.SETTINGS,
        ToolbarZone.MENU,
      )
    assertFalse(settingsRemoveAttempt.preferences.menuItems.isEmpty())
    assertTrue(BrowserShortcutId.SETTINGS in settingsRemoveAttempt.preferences.menuItems)

    // Non-essential items can be added and removed in Menu editor
    composeTestRule.onNodeWithTag("edit_menu_order_list")
      .performScrollToNode(hasTestTag("menu_add_item_clear_site_data"))
    composeTestRule.onNodeWithTag("menu_add_item_clear_site_data").performClick()
    composeTestRule.onNodeWithTag("edit_menu_order_list")
      .performScrollToNode(hasTestTag("editable_menu_item_clear_site_data"))
    composeTestRule.onNodeWithTag("editable_menu_item_clear_site_data").assertIsDisplayed()

    // 7. Reset to factory restores HOME back to top bar and removes added SHARE from bottom bar
    composeTestRule.onNodeWithTag("edit_reset_factory_button").performClick()
    composeTestRule.onNodeWithTag("confirm_factory_reset_button").performClick()
    assertTrue(resetCalled)
    composeTestRule.onNodeWithTag("editable_item_top_home").assertIsDisplayed()
    assertFalse(composeTestRule.onAllNodesWithTag("editable_item_bottom_share").fetchSemanticsNodes().isNotEmpty())
  }

  @Test
  fun `system back navigates inside webpage history before returning to home`() {
    var goBackCalls = 0
    var navigateHomeCalls = 0
    val canGoBackState = mutableStateOf(true)

    composeTestRule.setContent {
      val canGoBack by canGoBackState
      val tab =
        BrowserTabState(
          id = BrowserTabId("t1"),
          url = "https://veyra.dev/article",
          title = "Article",
          canGoBack = canGoBack,
        )
      val uiState =
        BrowserUiState(
          tabs = listOf(tab),
          activeTabId = tab.id,
          preferences = BrowserPreferences(),
        )

      VeyraTheme(themeMode = VeyraThemeMode.DARK) {
        BrowserScreen(
          uiState = uiState,
          resolveGeckoSession = { null },
          animationsEnabled = false,
          onEnsureActiveTab = {},
          onSubmitInput = { true },
          onGoBack = { goBackCalls++ },
          onGoForward = {},
          onReloadOrStop = {},
          onRetryCurrentTab = {},
          onSelectTab = {},
          onCloseTab = {},
          onToggleBookmarkCurrentPage = {},
          onOpenBookmark = {},
          onDeleteBookmark = {},
          onNavigateHome = { navigateHomeCalls++ },
          onDismissInputError = {},
          onDismissNotice = {},
        )
      }
    }

    composeTestRule.runOnUiThread {
      composeTestRule.activity.onBackPressedDispatcher.onBackPressed()
    }
    composeTestRule.waitForIdle()
    assertEquals(1, goBackCalls)
    assertEquals(0, navigateHomeCalls)

    canGoBackState.value = false
    composeTestRule.waitForIdle()
    composeTestRule.runOnUiThread {
      composeTestRule.activity.onBackPressedDispatcher.onBackPressed()
    }
    composeTestRule.waitForIdle()
    assertEquals(1, goBackCalls)
    assertEquals(1, navigateHomeCalls)
  }
}
