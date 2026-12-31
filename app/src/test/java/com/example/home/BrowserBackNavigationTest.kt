package com.example.home

import com.sebasdiamont.veyra.feature.home.BrowserBackAction
import com.sebasdiamont.veyra.feature.home.BrowserBackSnapshot
import com.sebasdiamont.veyra.feature.home.resolveBrowserBackAction
import org.junit.Assert.assertEquals
import org.junit.Test

class BrowserBackNavigationTest {

  @Test
  fun `overlays and modals always close before navigating back or going home`() {
    assertEquals(
      BrowserBackAction.DISMISS_TUTORIAL,
      resolveBrowserBackAction(
        BrowserBackSnapshot(
          showTutorial = true,
          isEditMode = true,
          showTabsSheet = true,
          canGoBackInTabOrStack = true,
        )
      ),
    )
    assertEquals(
      BrowserBackAction.DISMISS_OVERFLOW_MENU,
      resolveBrowserBackAction(
        BrowserBackSnapshot(
          showOverflowMenu = true,
          showTabsSheet = true,
          isReaderOpen = true,
          canGoBackInTabOrStack = true,
        )
      ),
    )
    assertEquals(
      BrowserBackAction.DISMISS_TABS_SHEET,
      resolveBrowserBackAction(
        BrowserBackSnapshot(
          showTabsSheet = true,
          isReaderOpen = true,
          canGoBackInTabOrStack = true,
        )
      ),
    )
    assertEquals(
      BrowserBackAction.DISMISS_TRANSLATION_BAR,
      resolveBrowserBackAction(
        BrowserBackSnapshot(
          showTranslationBar = true,
          isReaderOpen = true,
          showFindBar = true,
          canGoBackInTabOrStack = true,
        )
      ),
    )
    assertEquals(
      BrowserBackAction.CLOSE_READER,
      resolveBrowserBackAction(
        BrowserBackSnapshot(
          isReaderOpen = true,
          showFindBar = true,
          canGoBackInTabOrStack = true,
        )
      ),
    )
    assertEquals(
      BrowserBackAction.CLOSE_FIND_BAR,
      resolveBrowserBackAction(
        BrowserBackSnapshot(
          showFindBar = true,
          isOmniboxFocused = true,
          canGoBackInTabOrStack = true,
        )
      ),
    )
    assertEquals(
      BrowserBackAction.UNFOCUS_OMNIBOX,
      resolveBrowserBackAction(
        BrowserBackSnapshot(
          isOmniboxFocused = true,
          canGoBackInTabOrStack = true,
        )
      ),
    )
  }

  @Test
  fun `web prompts and fullscreen respect strict back priority order`() {
    assertEquals(
      BrowserBackAction.DISMISS_WEB_PROMPT,
      resolveBrowserBackAction(
        BrowserBackSnapshot(
          hasWebPrompt = true,
          hasContextMenu = true,
          isFullScreen = true,
          canGoBackInTabOrStack = true,
        )
      ),
    )
    assertEquals(
      BrowserBackAction.DISMISS_SECURITY_DIALOG,
      resolveBrowserBackAction(
        BrowserBackSnapshot(
          showSecurityDialog = true,
          isFullScreen = true,
          canGoBackInTabOrStack = true,
        )
      ),
    )
    assertEquals(
      BrowserBackAction.EXIT_FULLSCREEN,
      resolveBrowserBackAction(
        BrowserBackSnapshot(
          isFullScreen = true,
          showTranslationBar = true,
          isReaderOpen = true,
          showFindBar = true,
          isOmniboxFocused = true,
          canGoBackInTabOrStack = true,
        )
      ),
    )
  }

  @Test
  fun `navigates home only when no overlays and no tab or stack history remain`() {
    assertEquals(
      BrowserBackAction.GO_BACK_IN_TAB_OR_STACK,
      resolveBrowserBackAction(BrowserBackSnapshot(canGoBackInTabOrStack = true)),
    )
    assertEquals(
      BrowserBackAction.NAVIGATE_HOME,
      resolveBrowserBackAction(BrowserBackSnapshot(canGoBackInTabOrStack = false)),
    )
  }
}
