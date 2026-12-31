package com.sebasdiamont.veyra.core.engine

/**
 * Pure Kotlin navigation history tracker decoupled from Android/GeckoView.
 *
 * Maintains a fallback URL stack alongside GeckoView's async [onGeckoHistoryChanged] state so that:
 * - Every subpage, query, hash, and SPA (`pushState`/`replaceState`) hop is preserved in order.
 * - Native `goBack()`/`goForward()` stays aligned with the fallback stack instead of leaving
 *   phantom entries or wiping earlier hops during transient redirects.
 * - Fallback `loadUri()` clears its pending guard once the load finishes so subsequent clicks are
 *   never silently dropped.
 */
class TabHistoryTracker(
  private val maxEntries: Int = DEFAULT_MAX_ENTRIES,
) {
  enum class PendingDirection { BACK, FORWARD }

  sealed interface GoBackPlan {
    data object UseNative : GoBackPlan
    data class LoadFallback(val targetUrl: String) : GoBackPlan
    data object None : GoBackPlan
  }

  sealed interface GoForwardPlan {
    data object UseNative : GoForwardPlan
    data class LoadFallback(val targetUrl: String) : GoForwardPlan
    data object None : GoForwardPlan
  }

  private val backStack = ArrayDeque<String>()
  private val forwardStack = ArrayDeque<String>()
  private val nativeBackUrls = ArrayList<String>()
  private val nativeForwardUrls = ArrayList<String>()
  private var geckoCanGoBack: Boolean = false
  private var geckoCanGoForward: Boolean = false
  private var pendingDirection: PendingDirection? = null
  private var pendingTargetUrl: String? = null
  private var sawNativeHistoryEntries: Boolean = false
  private var fallbackHistoryDiverged: Boolean = false

  fun effectiveCanGoBack(): Boolean =
    if (fallbackHistoryDiverged) backStack.isNotEmpty()
    else geckoCanGoBack || backStack.isNotEmpty()

  fun effectiveCanGoForward(): Boolean =
    if (fallbackHistoryDiverged) forwardStack.isNotEmpty()
    else geckoCanGoForward || forwardStack.isNotEmpty()

  fun backStackSnapshot(): List<String> = backStack.toList()

  fun forwardStackSnapshot(): List<String> = forwardStack.toList()

  fun hasPendingNavigation(): Boolean = pendingDirection != null

  /**
   * Synchronizes with GeckoView's `HistoryDelegate.onHistoryStateChange`.
   *
   * When [entries] is provided, GeckoView's real ordered history list is merged with any earlier
   * fallback-only prefix and trailing SPA/`replaceState` suffix entries so subpages and subdomains
   * are never collapsed away. Once fallback `loadUri()` navigation diverges from GeckoView's native
   * list, only native metadata is updated so fallback history cannot loop or leak stale pages.
   */
  fun onGeckoHistoryChanged(
    currentIndex: Int,
    size: Int,
    entries: List<String> = emptyList(),
  ) {
    val canGoBack = currentIndex > 0
    val canGoForward = currentIndex < size - 1
    geckoCanGoBack = canGoBack
    geckoCanGoForward = canGoForward

    if (entries.isNotEmpty()) {
      sawNativeHistoryEntries = true
      val normalized = entries.map { it.trim() }
      val clampedIdx = currentIndex.coerceIn(0, normalized.lastIndex)
      val nativeBack = normalized.subList(0, clampedIdx).filter(::isValidUrl)
      val nativeForward =
        normalized.subList(clampedIdx + 1, normalized.size).filter(::isValidUrl).asReversed()

      nativeBackUrls.clear()
      nativeBackUrls.addAll(nativeBack)
      nativeForwardUrls.clear()
      nativeForwardUrls.addAll(nativeForward)

      if (fallbackHistoryDiverged) {
        if (!canGoBack && pendingDirection == PendingDirection.BACK && pendingTargetUrl == null) {
          pendingDirection = null
        } else if (!canGoForward && pendingDirection == PendingDirection.FORWARD && pendingTargetUrl == null) {
          pendingDirection = null
        }
        return
      }

      // Preserve any earlier fallback-only entries that preceded GeckoView's first history item
      // (e.g., after a partial session restore or when a site replaced the root entry) AND any
      // trailing SPA/replaceState/subpage entries recorded after GeckoView's last native entry.
      val currentBackList = backStack.toList()
      val firstNativeAnchor = nativeBack.firstOrNull() ?: normalized[clampedIdx].takeIf(::isValidUrl)
      val anchorIdx =
        if (firstNativeAnchor != null) findPrefixAnchorIndex(currentBackList, nativeBack, firstNativeAnchor)
        else -1
      val preservedPrefix =
        when {
          firstNativeAnchor == null -> emptyList()
          pendingDirection == null ->
            if (anchorIdx > 0) currentBackList.subList(0, anchorIdx) else emptyList()
          pendingDirection == PendingDirection.BACK && pendingTargetUrl == null && !canGoBack ->
            // After planGoBack(UseNative) popped firstNativeAnchor, remaining backStack items
            // before firstNativeAnchor are earlier prefix pages that must NOT be discarded.
            if (anchorIdx >= 0) currentBackList.subList(0, anchorIdx) else currentBackList
          else -> emptyList()
        }

      val lastNativeAnchor = nativeBack.lastOrNull()
      val preservedSuffix =
        if (pendingDirection == null && lastNativeAnchor != null) {
          val lastIdx = currentBackList.indexOfLast { it == lastNativeAnchor }
          if (lastIdx in 0 until currentBackList.lastIndex) {
            currentBackList.subList(lastIdx + 1, currentBackList.size)
          } else {
            emptyList()
          }
        } else {
          emptyList()
        }

      if (nativeBack.isNotEmpty() || (!canGoBack && pendingDirection == PendingDirection.BACK && pendingTargetUrl == null)) {
        val mergedBack = ArrayList<String>(preservedPrefix.size + nativeBack.size + preservedSuffix.size)
        for (url in preservedPrefix) {
          if (mergedBack.lastOrNull() != url) mergedBack.add(url)
        }
        for (url in nativeBack) {
          if (mergedBack.lastOrNull() != url) mergedBack.add(url)
        }
        for (url in preservedSuffix) {
          if (mergedBack.lastOrNull() != url) mergedBack.add(url)
        }
        backStack.clear()
        for (url in mergedBack.takeLast(maxEntries)) {
          backStack.addLast(url)
        }
      }

      forwardStack.clear()
      for (url in nativeForward.takeLast(maxEntries)) {
        forwardStack.addLast(url)
      }

      if (!canGoBack && pendingDirection == PendingDirection.BACK && pendingTargetUrl == null) {
        pendingDirection = null
      } else if (!canGoForward && pendingDirection == PendingDirection.FORWARD && pendingTargetUrl == null) {
        pendingDirection = null
      }
      return
    }

    if (fallbackHistoryDiverged) {
      if (!canGoBack && pendingDirection == PendingDirection.BACK && pendingTargetUrl == null) {
        pendingDirection = null
      } else if (!canGoForward && pendingDirection == PendingDirection.FORWARD && pendingTargetUrl == null) {
        pendingDirection = null
      }
      return
    }

    // Legacy / flag-only path (no HistoryList URLs supplied): only clear stale native entries when
    // GeckoView confirms we are back at root index 0 after a native goBack and no un-synced deeper
    // fallback subpages remain.
    if (!canGoBack && pendingDirection == PendingDirection.BACK && pendingTargetUrl == null) {
      if (!sawNativeHistoryEntries || backStack.size <= 1) {
        backStack.clear()
      }
      pendingDirection = null
    } else if (!canGoForward && pendingDirection == PendingDirection.FORWARD && pendingTargetUrl == null) {
      forwardStack.clear()
      pendingDirection = null
    }
  }

  fun onGeckoCanGoBackChanged(canGoBack: Boolean) {
    geckoCanGoBack = canGoBack
    // Avoid wiping recorded subpages if GeckoView briefly flickers canGoBack=false during an async
    // SPA/redirect transition; only clear when at most the single root entry remains.
    if (!fallbackHistoryDiverged && !canGoBack && pendingDirection == PendingDirection.BACK && pendingTargetUrl == null) {
      if (!sawNativeHistoryEntries || backStack.size <= 1) {
        backStack.clear()
      }
      pendingDirection = null
    }
  }

  fun onGeckoCanGoForwardChanged(canGoForward: Boolean) {
    geckoCanGoForward = canGoForward
    if (!fallbackHistoryDiverged && !canGoForward && pendingDirection == PendingDirection.FORWARD && pendingTargetUrl == null) {
      if (forwardStack.size <= 1) {
        forwardStack.clear()
      }
      pendingDirection = null
    }
  }

  /**
   * Records a navigation hop from [previousUrl] to [nextUrl].
   * Call this BEFORE updating the controller's stored current URL so `onPageStart` and
   * `onLocationChange` never silently skip pushing [previousUrl].
   */
  fun recordNavigation(previousUrl: String, nextUrl: String) {
    val prev = previousUrl.trim()
    val next = nextUrl.trim()
    if (!isValidUrl(next)) return

    if (prev == next) {
      // If fallback loadUri already set the controller URL to pendingTargetUrl, consume the guard
      // when the corresponding onLocationChange/onPageStart confirms arrival.
      if (pendingTargetUrl != null && next == pendingTargetUrl) {
        pendingDirection = null
        pendingTargetUrl = null
      }
      return
    }

    // Consume one pending native/fallback history navigation without pushing a loop onto backStack.
    if (pendingDirection != null) {
      pendingDirection = null
      pendingTargetUrl = null
      return
    }

    if (isValidUrl(prev)) {
      if (backStack.lastOrNull() != prev) {
        backStack.addLast(prev)
        while (backStack.size > maxEntries) {
          backStack.removeFirst()
        }
      }
      if (forwardStack.lastOrNull() == next) {
        forwardStack.removeLast()
      } else {
        forwardStack.clear()
      }
    }
  }

  /**
   * Records an HTTP redirect (301/302/etc.) from [previousUrl] to [nextUrl] without pushing the
   * transient bounce URL [previousUrl] onto [backStack], preventing redirect back-button traps.
   */
  fun recordRedirect(previousUrl: String, nextUrl: String) {
    val next = nextUrl.trim()
    if (!isValidUrl(next)) return
    if (pendingDirection != null) {
      pendingDirection = null
      pendingTargetUrl = null
    }
  }

  /**
   * Notifies the tracker that a location commit arrived for [url], clearing a matching pending
   * fallback guard so the next user-initiated navigation is recorded normally.
   */
  fun onNavigationCommitted(url: String) {
    val committed = url.trim()
    if (committed.isEmpty()) return
    if (pendingTargetUrl != null && committed == pendingTargetUrl) {
      pendingDirection = null
      pendingTargetUrl = null
    }
  }

  /** Clears any lingering pending back/forward guard once a page load finishes or fails. */
  fun onPageLoadFinished() {
    pendingDirection = null
    pendingTargetUrl = null
  }

  fun planGoBack(currentUrl: String): GoBackPlan {
    val current = currentUrl.trim()
    val canUseNative =
      !fallbackHistoryDiverged &&
        geckoCanGoBack &&
        (!sawNativeHistoryEntries || backStack.isEmpty() || nativeBackUrls.lastOrNull() == backStack.lastOrNull())
    if (canUseNative) {
      val popped = backStack.removeLastOrNull()
      if (isValidUrl(current) && current != popped && forwardStack.lastOrNull() != current) {
        forwardStack.addLast(current)
        while (forwardStack.size > maxEntries) {
          forwardStack.removeFirst()
        }
      }
      pendingDirection = PendingDirection.BACK
      pendingTargetUrl = null
      return GoBackPlan.UseNative
    }
    if (backStack.isNotEmpty()) {
      fallbackHistoryDiverged = true
      val targetUrl = backStack.removeLast()
      if (isValidUrl(current) && current != targetUrl && forwardStack.lastOrNull() != current) {
        forwardStack.addLast(current)
        while (forwardStack.size > maxEntries) {
          forwardStack.removeFirst()
        }
      }
      pendingDirection = PendingDirection.BACK
      pendingTargetUrl = targetUrl
      return GoBackPlan.LoadFallback(targetUrl)
    }
    return GoBackPlan.None
  }

  fun planGoForward(currentUrl: String): GoForwardPlan {
    val current = currentUrl.trim()
    val canUseNative =
      !fallbackHistoryDiverged &&
        geckoCanGoForward &&
        (!sawNativeHistoryEntries || forwardStack.isEmpty() || nativeForwardUrls.lastOrNull() == forwardStack.lastOrNull())
    if (canUseNative) {
      val popped = forwardStack.removeLastOrNull()
      if (isValidUrl(current) && current != popped && backStack.lastOrNull() != current) {
        backStack.addLast(current)
        while (backStack.size > maxEntries) {
          backStack.removeFirst()
        }
      }
      pendingDirection = PendingDirection.FORWARD
      pendingTargetUrl = null
      return GoForwardPlan.UseNative
    }
    if (forwardStack.isNotEmpty()) {
      fallbackHistoryDiverged = true
      val targetUrl = forwardStack.removeLast()
      if (isValidUrl(current) && current != targetUrl && backStack.lastOrNull() != current) {
        backStack.addLast(current)
        while (backStack.size > maxEntries) {
          backStack.removeFirst()
        }
      }
      pendingDirection = PendingDirection.FORWARD
      pendingTargetUrl = targetUrl
      return GoForwardPlan.LoadFallback(targetUrl)
    }
    return GoForwardPlan.None
  }

  fun clear() {
    geckoCanGoBack = false
    geckoCanGoForward = false
    pendingDirection = null
    pendingTargetUrl = null
    sawNativeHistoryEntries = false
    fallbackHistoryDiverged = false
    nativeBackUrls.clear()
    nativeForwardUrls.clear()
    backStack.clear()
    forwardStack.clear()
  }

  private fun findPrefixAnchorIndex(
    currentBackList: List<String>,
    nativeBack: List<String>,
    firstNativeAnchor: String,
  ): Int {
    if (nativeBack.size > 1 && currentBackList.size >= nativeBack.size) {
      val maxStart = currentBackList.size - nativeBack.size
      for (start in maxStart downTo 0) {
        if (currentBackList[start] == firstNativeAnchor &&
          containsInOrder(currentBackList, start, nativeBack)
        ) {
          return start
        }
      }
    }
    return currentBackList.indexOfLast { it == firstNativeAnchor }
  }

  private fun containsInOrder(
    haystack: List<String>,
    startIndex: Int,
    needle: List<String>,
  ): Boolean {
    var hayIdx = startIndex
    for (target in needle) {
      while (hayIdx < haystack.size && haystack[hayIdx] != target) {
        hayIdx++
      }
      if (hayIdx >= haystack.size) return false
      hayIdx++
    }
    return true
  }

  private fun isValidUrl(url: String): Boolean =
    url.isNotEmpty() && !url.equals(UrlInputParser.ABOUT_BLANK, ignoreCase = true)

  companion object {
    const val DEFAULT_MAX_ENTRIES = 60
  }
}
