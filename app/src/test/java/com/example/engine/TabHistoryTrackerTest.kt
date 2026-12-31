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

  @Test
  fun `subpage flow from search to webtoon series and episode walks back step by step`() {
    val tracker = TabHistoryTracker()
    val wattpadSearch = "https://www.google.com/search?q=wattpad"
    val webtoonSearch = "https://www.google.com/search?q=webtoon"
    val webtoonHome = "https://m.webtoons.com/es/"
    val series = "https://m.webtoons.com/es/fantasy/lector-omnisciente/list"
    val ep0 = "https://m.webtoons.com/es/fantasy/lector-omnisciente/ep-0/viewer"
    val ep0Comments = "$ep0#comments"

    // Simulate onPageStart calling recordNavigation BEFORE updating url, followed by duplicate onLocationChange.
    tracker.recordNavigation(wattpadSearch, webtoonSearch)
    tracker.recordNavigation(webtoonSearch, webtoonSearch)

    tracker.recordNavigation(webtoonSearch, webtoonHome)
    tracker.recordNavigation(webtoonHome, webtoonHome)

    tracker.recordNavigation(webtoonHome, series)
    tracker.recordNavigation(series, series)

    tracker.recordNavigation(series, ep0)
    tracker.recordNavigation(ep0, ep0)

    // SPA hash navigation
    tracker.recordNavigation(ep0, ep0Comments)
    assertEquals(
      listOf(wattpadSearch, webtoonSearch, webtoonHome, series, ep0),
      tracker.backStackSnapshot(),
    )

    // Even if GeckoView reports canGoBack=false mid-flow, Back walks every single subpage first.
    assertEquals(TabHistoryTracker.GoBackPlan.LoadFallback(ep0), tracker.planGoBack(ep0Comments))
    tracker.onNavigationCommitted(ep0)
    tracker.onPageLoadFinished()

    assertEquals(TabHistoryTracker.GoBackPlan.LoadFallback(series), tracker.planGoBack(ep0))
    tracker.onNavigationCommitted(series)
    tracker.onPageLoadFinished()

    assertEquals(TabHistoryTracker.GoBackPlan.LoadFallback(webtoonHome), tracker.planGoBack(series))
    tracker.onNavigationCommitted(webtoonHome)
    tracker.onPageLoadFinished()

    assertEquals(TabHistoryTracker.GoBackPlan.LoadFallback(webtoonSearch), tracker.planGoBack(webtoonHome))
    tracker.onNavigationCommitted(webtoonSearch)
    tracker.onPageLoadFinished()

    assertEquals(TabHistoryTracker.GoBackPlan.LoadFallback(wattpadSearch), tracker.planGoBack(webtoonSearch))
    tracker.onNavigationCommitted(wattpadSearch)
    tracker.onPageLoadFinished()

    assertFalse(tracker.effectiveCanGoBack())
    assertTrue(tracker.backStackSnapshot().isEmpty())
  }

  @Test
  fun `onPageLoadFinished clears stale pending fallback guard so next click is recorded`() {
    val tracker = TabHistoryTracker()
    val pageA = "https://m.webtoons.com/es/"
    val pageB = "https://m.webtoons.com/es/fantasy/lector-omnisciente/list"
    val pageC = "https://m.webtoons.com/es/drama/otra-serie/list"

    tracker.recordNavigation(pageA, pageB)
    assertEquals(TabHistoryTracker.GoBackPlan.LoadFallback(pageA), tracker.planGoBack(pageB))
    // Fallback loadUri already set url to pageA, so onLocationChange arrives with prev == next.
    tracker.recordNavigation(pageA, pageA)
    assertFalse(tracker.hasPendingNavigation())
    tracker.onPageLoadFinished()

    // Clicking a different series from pageA MUST still push pageA onto backStack.
    tracker.recordNavigation(pageA, pageC)
    assertEquals(listOf(pageA), tracker.backStackSnapshot())
  }

  @Test
  fun `history list sync merges native subpages without wiping earlier search prefix`() {
    val tracker = TabHistoryTracker()
    val wattpadSearch = "https://www.google.com/search?q=wattpad"
    val webtoonSearch = "https://www.google.com/search?q=webtoon"
    val webtoonHome = "https://m.webtoons.com/es/"
    val series = "https://m.webtoons.com/es/fantasy/lector-omnisciente/list"
    val ep0 = "https://m.webtoons.com/es/fantasy/lector-omnisciente/ep-0/viewer"

    tracker.recordNavigation(wattpadSearch, webtoonSearch)
    tracker.recordNavigation(webtoonSearch, webtoonHome)
    tracker.recordNavigation(webtoonHome, series)
    tracker.recordNavigation(series, ep0)

    // GeckoView only reports the webtoon slice (e.g., after a root replace or partial restore).
    tracker.onGeckoHistoryChanged(
      currentIndex = 2,
      size = 3,
      entries = listOf(webtoonHome, series, ep0),
    )

    assertEquals(
      listOf(wattpadSearch, webtoonSearch, webtoonHome, series),
      tracker.backStackSnapshot(),
    )

    // Transient canGoBack=false flicker after pressing Back must NOT wipe remaining subpages.
    assertEquals(TabHistoryTracker.GoBackPlan.UseNative, tracker.planGoBack(ep0))
    tracker.onGeckoCanGoBackChanged(false)
    assertEquals(
      listOf(wattpadSearch, webtoonSearch, webtoonHome),
      tracker.backStackSnapshot(),
    )
    assertTrue(tracker.effectiveCanGoBack())
  }

  @Test
  fun `wattpad 15 subpages and subdomains step back one by one even when gecko history omits intermediate routes`() {
    val tracker = TabHistoryTracker()
    val searchUrl = "https://www.google.com/search?q=wattpad"
    val wattpadRedirectOrigin = "https://wattpad.com/"
    val wattpadHome = "https://www.wattpad.com/"
    val wattpadEsSubdomain = "https://es.wattpad.com/stories/romance"
    val books = (1..15).map { idx -> "https://www.wattpad.com/story/$idx-libro-$idx" }

    // Search -> HTTP 301 redirect wattpad.com -> www.wattpad.com (redirect origin must NOT trap Back)
    tracker.recordNavigation(searchUrl, wattpadRedirectOrigin)
    tracker.recordRedirect(wattpadRedirectOrigin, wattpadHome)
    tracker.recordNavigation(wattpadHome, wattpadEsSubdomain)

    var prev = wattpadEsSubdomain
    books.forEach { bookUrl ->
      tracker.recordNavigation(prev, bookUrl)
      prev = bookUrl
    }

    // GeckoView reports a collapsed history list omitting the 14 intermediate SPA/replaceState books.
    tracker.onGeckoHistoryChanged(
      currentIndex = 2,
      size = 3,
      entries = listOf(wattpadHome, wattpadEsSubdomain, books.last()),
    )

    // Back stack must still retain search + home + subdomain + all 14 prior books!
    assertEquals(17, tracker.backStackSnapshot().size)
    assertTrue(tracker.effectiveCanGoBack())

    // Pressing Back must walk from book 15 -> 14 -> ... -> 1 -> es.wattpad.com -> www.wattpad.com -> search,
    // NEVER jumping straight out to main domain via UseNative or looping when fallback loadUri emits history updates.
    var currentUrl = books.last()
    for (expectedIdx in 13 downTo 0) {
      val expectedTarget = books[expectedIdx]
      val plan = tracker.planGoBack(currentUrl)
      assertEquals(TabHistoryTracker.GoBackPlan.LoadFallback(expectedTarget), plan)
      // Simulate fallback loadUri appending target to Gecko's native history list.
      tracker.recordNavigation(expectedTarget, expectedTarget)
      tracker.onGeckoHistoryChanged(
        currentIndex = 3,
        size = 4,
        entries = listOf(wattpadHome, wattpadEsSubdomain, books.last(), expectedTarget),
      )
      tracker.onPageLoadFinished()
      assertTrue(tracker.effectiveCanGoBack())
      currentUrl = expectedTarget
    }

    assertEquals(
      TabHistoryTracker.GoBackPlan.LoadFallback(wattpadEsSubdomain),
      tracker.planGoBack(currentUrl),
    )
    tracker.onPageLoadFinished()
    assertEquals(
      TabHistoryTracker.GoBackPlan.LoadFallback(wattpadHome),
      tracker.planGoBack(wattpadEsSubdomain),
    )
    tracker.onPageLoadFinished()
    assertEquals(
      TabHistoryTracker.GoBackPlan.LoadFallback(searchUrl),
      tracker.planGoBack(wattpadHome),
    )
    tracker.onPageLoadFinished()

    // Now at root search: even though Gecko's native list still has appended entries, effectiveCanGoBack MUST be false.
    tracker.onGeckoHistoryChanged(
      currentIndex = 4,
      size = 5,
      entries = listOf(wattpadHome, wattpadEsSubdomain, books.last(), wattpadHome, searchUrl),
    )
    assertFalse(tracker.effectiveCanGoBack())
    assertEquals(TabHistoryTracker.GoBackPlan.None, tracker.planGoBack(searchUrl))
  }

  @Test
  fun `native goBack to partial gecko root index preserves earlier site prefix and walks all sites`() {
    val tracker = TabHistoryTracker()
    val wattpadHome = "https://www.wattpad.com/"
    val wattpadBook = "https://www.wattpad.com/story/1"
    val webtoonHome = "https://www.webtoons.com/es/"
    val webtoonEp = "https://www.webtoons.com/es/action/serie/ep-1"

    tracker.recordNavigation(wattpadHome, wattpadBook)
    tracker.recordNavigation(wattpadBook, webtoonHome)
    tracker.recordNavigation(webtoonHome, webtoonEp)

    // Gecko only contains [webtoonHome, webtoonEp] in its current native HistoryList.
    tracker.onGeckoHistoryChanged(
      currentIndex = 1,
      size = 2,
      entries = listOf(webtoonHome, webtoonEp),
    )

    assertEquals(TabHistoryTracker.GoBackPlan.UseNative, tracker.planGoBack(webtoonEp))
    tracker.recordNavigation(webtoonEp, webtoonHome)
    tracker.onGeckoHistoryChanged(
      currentIndex = 0,
      size = 2,
      entries = listOf(webtoonHome, webtoonEp),
    )

    // Earlier Wattpad subpages MUST still be intact and reachable!
    assertEquals(listOf(wattpadHome, wattpadBook), tracker.backStackSnapshot())
    assertTrue(tracker.effectiveCanGoBack())
    assertEquals(TabHistoryTracker.GoBackPlan.LoadFallback(wattpadBook), tracker.planGoBack(webtoonHome))
    tracker.onPageLoadFinished()
    assertEquals(TabHistoryTracker.GoBackPlan.LoadFallback(wattpadHome), tracker.planGoBack(wattpadBook))
    tracker.onPageLoadFinished()
    assertFalse(tracker.effectiveCanGoBack())
  }
}
