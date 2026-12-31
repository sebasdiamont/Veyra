package com.sebasdiamont.veyra.core.engine

/**
 * Pure Kotlin navigation history tracker decoupled from Android/GeckoView.
 *
 * Maintains a fallback URL stack alongside GeckoView's async [onGeckoHistoryChanged] flags so that:
 * - SPA transitions (`pushState`/`replaceState`) never wipe back history.
 * - Native `goBack()` keeps the fallback stack aligned instead of leaving phantom entries.
 * - Fallback `loadUri()` guards against async redirects pushing the target back onto the stack.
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
  private var geckoCanGoBack: Boolean = false
  private var geckoCanGoForward: Boolean = false
  private var pendingDirection: PendingDirection? = null
  private var pendingTargetUrl: String? = null

  fun effectiveCanGoBack(): Boolean = geckoCanGoBack || backStack.isNotEmpty()

  fun effectiveCanGoForward(): Boolean = geckoCanGoForward || forwardStack.isNotEmpty()

  fun backStackSnapshot(): List<String> = backStack.toList()

  fun forwardStackSnapshot(): List<String> = forwardStack.toList()

  fun onGeckoHistoryChanged(currentIndex: Int, size: Int) {
    val canGoBack = currentIndex > 0
    val canGoForward = currentIndex < size - 1
    geckoCanGoBack = canGoBack
    geckoCanGoForward = canGoForward
    // If GeckoView confirmed we are back at index 0 right after a native goBack, clear any stale
    // fallback entries so Back does not reload the root page instead of returning to tabBackStack/Home.
    if (!canGoBack && pendingDirection == PendingDirection.BACK && pendingTargetUrl == null) {
      backStack.clear()
      pendingDirection = null
    } else if (!canGoForward && pendingDirection == PendingDirection.FORWARD && pendingTargetUrl == null) {
      forwardStack.clear()
      pendingDirection = null
    }
  }

  fun onGeckoCanGoBackChanged(canGoBack: Boolean) {
    geckoCanGoBack = canGoBack
    if (!canGoBack && pendingDirection == PendingDirection.BACK && pendingTargetUrl == null) {
      backStack.clear()
      pendingDirection = null
    }
  }

  fun onGeckoCanGoForwardChanged(canGoForward: Boolean) {
    geckoCanGoForward = canGoForward
    if (!canGoForward && pendingDirection == PendingDirection.FORWARD && pendingTargetUrl == null) {
      forwardStack.clear()
      pendingDirection = null
    }
  }

  fun recordNavigation(previousUrl: String, nextUrl: String) {
    val prev = previousUrl.trim()
    val next = nextUrl.trim()
    if (next.isEmpty() || next.equals(UrlInputParser.ABOUT_BLANK, ignoreCase = true)) return
    if (prev == next) return

    // Consume one pending native/fallback history navigation without pushing a loop onto backStack.
    if (pendingDirection != null) {
      pendingDirection = null
      pendingTargetUrl = null
      return
    }

    if (prev.isNotEmpty() && !prev.equals(UrlInputParser.ABOUT_BLANK, ignoreCase = true)) {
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

  fun planGoBack(currentUrl: String): GoBackPlan {
    val current = currentUrl.trim()
    if (geckoCanGoBack) {
      // Pop the previous entry from the fallback stack to stay aligned with GeckoView.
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
    if (geckoCanGoForward) {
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
    backStack.clear()
    forwardStack.clear()
  }

  private fun isValidUrl(url: String): Boolean =
    url.isNotEmpty() && !url.equals(UrlInputParser.ABOUT_BLANK, ignoreCase = true)

  companion object {
    const val DEFAULT_MAX_ENTRIES = 60
  }
}
