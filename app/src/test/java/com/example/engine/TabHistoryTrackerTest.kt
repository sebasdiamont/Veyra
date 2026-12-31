package com.example.engine

import com.sebasdiamont.veyra.core.engine.TabHistoryTracker
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TabHistoryTrackerTest {

  @Test
  fun `native goBack pops fallback stack and clears stale entries at root index`() {
    val tracker = TabHistoryTracker()
    tracker.recordNavigation("https://www.google.com/search?q=wattpad", "https://www.wattpad.com/")
    tracker.onGeckoHistoryChanged(currentIndex = 1, size = 2)
    tracker.recordNavigation("https://www.wattpad.com/", "https://www.wattpad.com/story/1")
    tracker.onGeckoHistoryChanged(currentIndex = 2, size = 3)

    assertTrue(tracker.effectiveCanGoBack())
    assertEquals(
      TabHistoryTracker.GoBackPlan.UseNative,
      tracker.planGoBack("https://www.wattpad.com/story/1"),
    )
    tracker.recordNavigation("https://www.wattpad.com/story/1", "https://www.wattpad.com/")
    tracker.onGeckoHistoryChanged(currentIndex = 1, size = 3)
    assertEquals(listOf("https://www.google.com/search?q=wattpad"), tracker.backStackSnapshot())
    assertTrue(tracker.effectiveCanGoBack())

    assertEquals(
      TabHistoryTracker.GoBackPlan.UseNative,
      tracker.planGoBack("https://www.wattpad.com/"),
    )
    tracker.recordNavigation("https://www.wattpad.com/", "https://www.google.com/search?q=wattpad")
    tracker.onGeckoHistoryChanged(currentIndex = 0, size = 3)

    assertFalse(tracker.effectiveCanGoBack())
    assertTrue(tracker.backStackSnapshot().isEmpty())
    assertTrue(tracker.effectiveCanGoForward())
  }

  @Test
  fun `fallback goBack guards against async redirect loop and preserves subsequent navigation`() {
    val tracker = TabHistoryTracker()
    // Simulate SPA/session-restore where GeckoView reports canGoBack=false.
    tracker.recordNavigation("http://wattpad.com", "https://www.wattpad.com/story/1")
    tracker.recordNavigation("https://www.wattpad.com/story/1", "https://www.wattpad.com/story/1/ch2")
    assertTrue(tracker.effectiveCanGoBack())

    val plan1 = tracker.planGoBack("https://www.wattpad.com/story/1/ch2")
    assertEquals(TabHistoryTracker.GoBackPlan.LoadFallback("https://www.wattpad.com/story/1"), plan1)

    // Async canonical redirect arrives after loadUri(recordHistory = false); must NOT push back onto stack.
    tracker.recordNavigation("https://www.wattpad.com/story/1", "https://www.wattpad.com/story/1/")
    assertEquals(listOf("http://wattpad.com"), tracker.backStackSnapshot())

    val plan2 = tracker.planGoBack("https://www.wattpad.com/story/1/")
    assertEquals(TabHistoryTracker.GoBackPlan.LoadFallback("http://wattpad.com"), plan2)
    tracker.recordNavigation("http://wattpad.com", "https://www.wattpad.com/home")

    assertFalse(tracker.effectiveCanGoBack())
    assertEquals(TabHistoryTracker.GoBackPlan.None, tracker.planGoBack("https://www.wattpad.com/home"))

    // Subsequent real navigation is recorded normally again.
    tracker.recordNavigation("https://www.wattpad.com/home", "https://www.wattpad.com/story/99")
    assertTrue(tracker.effectiveCanGoBack())
    assertEquals(listOf("https://www.wattpad.com/home"), tracker.backStackSnapshot())
  }
}
