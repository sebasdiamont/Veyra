package com.sebasdiamont.veyra.core.engine

import java.net.URI
import java.util.Locale

/**
 * Pure Kotlin URL vs. search classifier and scheme guard shared by the omnibox and GeckoView's
 * [org.mozilla.geckoview.GeckoSession.NavigationDelegate.onLoadRequest].
 */
class UrlInputParser(
  private val searchEngine: SearchEngineConfig = SearchEngineConfig.DEFAULT,
) {
  /** Classifies user input into a safe URL load, a search query, or an explicit rejection. */
  fun parse(rawInput: String): UrlParseResult {
    val trimmed = rawInput.trim()
    if (trimmed.isEmpty()) {
      return UrlParseResult.Rejected(
        rawInput = rawInput,
        reason = "Introduce una dirección web o una búsqueda.",
      )
    }

    if (CONTROL_CHAR_REGEX.containsMatchIn(trimmed)) {
      return UrlParseResult.Rejected(
        rawInput = rawInput,
        reason = "La dirección contiene caracteres no válidos.",
      )
    }

    val lower = trimmed.lowercase(Locale.ROOT)
    if (lower == ABOUT_BLANK) {
      return UrlParseResult.LoadUrl(ABOUT_BLANK)
    }

    // Reject explicit schemes outside http/https (e.g., javascript:, data:, file:, intent:).
    val schemeMatch = SCHEME_PREFIX_REGEX.find(trimmed)
    if (schemeMatch != null) {
      val scheme = schemeMatch.groupValues[1].lowercase(Locale.ROOT)
      return when (scheme) {
        "http",
        "https" -> validateHttpUrl(rawInput = trimmed, candidate = normalizeScheme(trimmed, scheme))
        else -> {
          if (looksLikeHostWithPort(trimmed)) {
            val defaultScheme = if (isLocalHostOrIpv4(trimmed)) "http" else "https"
            validateHttpUrl(rawInput = trimmed, candidate = "$defaultScheme://$trimmed")
          } else {
            UrlParseResult.Rejected(
              rawInput = rawInput,
              reason = "El esquema '$scheme:' no está permitido por seguridad.",
            )
          }
        }
      }
    }

    // Inputs with spaces are treated as search queries.
    if (WHITESPACE_REGEX.containsMatchIn(trimmed)) {
      return UrlParseResult.Search(query = trimmed, url = searchEngine.buildSearchUrl(trimmed))
    }

    // Bare localhost, IPv4, or domain-like inputs without an explicit scheme.
    if (looksLikeLocalHostOrIp(trimmed)) {
      return validateHttpUrl(rawInput = trimmed, candidate = "http://$trimmed")
    }

    if (looksLikeDomain(trimmed)) {
      return validateHttpUrl(rawInput = trimmed, candidate = "https://$trimmed")
    }

    return UrlParseResult.Search(query = trimmed, url = searchEngine.buildSearchUrl(trimmed))
  }

  private fun validateHttpUrl(rawInput: String, candidate: String): UrlParseResult {
    if (WHITESPACE_REGEX.containsMatchIn(candidate)) {
      return UrlParseResult.Rejected(
        rawInput = rawInput,
        reason = "La dirección web no puede contener espacios.",
      )
    }
    return try {
      val uri = URI(candidate)
      val scheme = uri.scheme?.lowercase(Locale.ROOT)
      val host = uri.host
      if (scheme !in ALLOWED_WEB_SCHEMES || host.isNullOrBlank()) {
        UrlParseResult.Rejected(
          rawInput = rawInput,
          reason = "La dirección web no es válida.",
        )
      } else {
        if (uri.port != -1 && uri.port !in 1..65535) {
          UrlParseResult.Rejected(
            rawInput = rawInput,
            reason = "El puerto de la dirección web no es válido.",
          )
        } else {
          UrlParseResult.LoadUrl(uri.toASCIIString())
        }
      }
    } catch (_: Exception) {
      UrlParseResult.Rejected(
        rawInput = rawInput,
        reason = "La dirección web tiene un formato inválido.",
      )
    }
  }

  private fun normalizeScheme(input: String, scheme: String): String {
    val afterColon = input.substringAfter(':', "")
    return "$scheme:$afterColon"
  }

  private fun looksLikeHostWithPort(input: String): Boolean {
    val match = HOST_WITH_PORT_REGEX.matchEntire(input) ?: return false
    val host = match.groupValues[1]
    val port = match.groupValues[2].toIntOrNull() ?: return false
    if (port !in 1..65535) return false
    return host.equals("localhost", ignoreCase = true) || isValidIpv4(host) || looksLikeDomain(host)
  }

  private fun isLocalHostOrIpv4(input: String): Boolean {
    val host = input.substringBefore('/').substringBefore('?').substringBefore('#').substringBefore(':')
    return host.equals("localhost", ignoreCase = true) || isValidIpv4(host)
  }

  private fun looksLikeLocalHostOrIp(input: String): Boolean {
    val authority = input.substringBefore('/').substringBefore('?').substringBefore('#')
    val host = authority.substringBefore(':')
    val portText = authority.substringAfter(':', "")
    if (portText.isNotEmpty()) {
      val port = portText.toIntOrNull() ?: return false
      if (port !in 1..65535) return false
    }
    return host.equals("localhost", ignoreCase = true) || isValidIpv4(host)
  }

  private fun isValidIpv4(host: String): Boolean {
    val parts = host.split('.')
    if (parts.size != 4) return false
    return parts.all { part ->
      part.isNotEmpty() && part.all(Char::isDigit) && (part.toIntOrNull() ?: -1) in 0..255
    }
  }

  private fun looksLikeDomain(input: String): Boolean {
    val authority = input.substringBefore('/').substringBefore('?').substringBefore('#')
    val host = authority.substringBefore(':')
    val portText = authority.substringAfter(':', "")
    if (portText.isNotEmpty()) {
      val port = portText.toIntOrNull() ?: return false
      if (port !in 1..65535) return false
    }
    if (host.startsWith('.') || host.endsWith('.') || host.contains("..")) return false
    val labels = host.split('.')
    if (labels.size < 2) return false
    val tld = labels.last()
    if (tld.length < 2 || !tld.all(Char::isLetter)) return false
    return labels.all { label ->
      label.isNotEmpty() &&
        !label.startsWith('-') &&
        !label.endsWith('-') &&
        label.all { it.isLetterOrDigit() || it == '-' }
    }
  }

  companion object {
    const val ABOUT_BLANK: String = "about:blank"

    private val ALLOWED_WEB_SCHEMES = setOf("http", "https")
    private val EXTERNAL_APP_SCHEMES = setOf("mailto", "tel", "sms", "geo", "market")
    private val SCHEME_PREFIX_REGEX = Regex("^([a-zA-Z][a-zA-Z0-9+.-]*):")
    private val HOST_WITH_PORT_REGEX = Regex("^([^/\\s?#]+):([0-9]{1,5})(?:[/?#].*)?$")
    private val WHITESPACE_REGEX = Regex("\\s")
    private val CONTROL_CHAR_REGEX = Regex("[\\u0000-\\u001F\\u007F]")

    /**
     * Checks whether a navigation URI emitted by GeckoView is safe to load. Allows only
     * `https://`, `http://`, and `about:blank`.
     */
    fun isAllowedNavigationUri(uri: String?): Boolean {
      if (uri.isNullOrBlank()) return false
      val trimmed = uri.trim()
      if (CONTROL_CHAR_REGEX.containsMatchIn(trimmed)) return false
      if (trimmed.equals(ABOUT_BLANK, ignoreCase = true)) return true
      val schemeMatch = SCHEME_PREFIX_REGEX.find(trimmed) ?: return false
      val scheme = schemeMatch.groupValues[1].lowercase(Locale.ROOT)
      return scheme in ALLOWED_WEB_SCHEMES
    }

    /**
     * Identifies safe external app schemes (`mailto:`, `tel:`, `sms:`, `geo:`, `market:`) that
     * can be handed to Android's native app chooser while still rejecting `javascript:`, `data:`,
     * `file:`, and `intent:`.
     */
    fun isExternalAppScheme(uri: String?): Boolean {
      if (uri.isNullOrBlank()) return false
      val trimmed = uri.trim()
      if (CONTROL_CHAR_REGEX.containsMatchIn(trimmed)) return false
      val schemeMatch = SCHEME_PREFIX_REGEX.find(trimmed) ?: return false
      val scheme = schemeMatch.groupValues[1].lowercase(Locale.ROOT)
      return scheme in EXTERNAL_APP_SCHEMES
    }

    /** Identifies safe internal iframe URIs such as `about:blank` and `about:srcdoc`. */
    fun isSubframeSafeInternalUri(uri: String?): Boolean {
      if (uri.isNullOrBlank()) return false
      val trimmed = uri.trim()
      if (CONTROL_CHAR_REGEX.containsMatchIn(trimmed)) return false
      return trimmed.equals(ABOUT_BLANK, ignoreCase = true) ||
        trimmed.equals(ABOUT_SRCDOC, ignoreCase = true)
    }

    /**
     * Extracts a safe `http`/`https` `S.browser_fallback_url` from an `intent:` URI, returning
     * `null` for missing or unsafe fallback values.
     */
    fun extractIntentFallbackUrl(uri: String?): String? {
      if (uri.isNullOrBlank() || !uri.trim().startsWith("intent:", ignoreCase = true)) return null
      val fallbackToken =
        uri.split(';')
          .firstOrNull { it.startsWith("S.browser_fallback_url=", ignoreCase = true) }
          ?.substringAfter('=')
          ?.trim()
          ?: return null
      val decoded =
        runCatching {
          java.net.URLDecoder.decode(fallbackToken, java.nio.charset.StandardCharsets.UTF_8.name())
        }.getOrNull() ?: return null
      val lower = decoded.lowercase(Locale.ROOT)
      return if (
        (lower.startsWith("https://") || lower.startsWith("http://")) &&
          !CONTROL_CHAR_REGEX.containsMatchIn(decoded)
      ) {
        decoded
      } else {
        null
      }
    }

    /** Returns true for well-known first-party identity endpoints used by sign-in popups. */
    fun isTrustedAuthHost(url: String?): Boolean {
      val host = extractDomain(url)
      if (host.isBlank()) return false
      return TRUSTED_AUTH_HOSTS.any { authHost ->
        host == authHost || host.endsWith(".$authHost")
      }
    }

    /** Returns true when both URLs share the same normalized host or subdomain relationship. */
    fun isSameSiteOrSubdomain(urlA: String?, urlB: String?): Boolean {
      val hostA = extractDomain(urlA)
      val hostB = extractDomain(urlB)
      if (hostA.isBlank() || hostB.isBlank()) return false
      return hostA == hostB || hostA.endsWith(".$hostB") || hostB.endsWith(".$hostA")
    }

    /** Extracts a clean display domain (without `www.`) from an HTTP(S) URL. */
    fun extractDomain(url: String?): String {
      if (url.isNullOrBlank() || url.equals(ABOUT_BLANK, ignoreCase = true)) return ""
      return runCatching {
        URI(url.trim()).host?.removePrefix("www.")?.lowercase(Locale.ROOT).orEmpty()
      }.getOrDefault("")
    }

    /**
     * Extracts the decoded search query string when [url] represents a web search engine result
     * page (e.g., Google, DuckDuckGo, Bing, Ecosia, Brave, Yahoo, Startpage, Yandex, or `/search`),
     * or returns `null` for regular pages.
     */
    fun extractSearchQuery(url: String?): String? {
      if (url.isNullOrBlank()) return null
      val trimmed = url.trim()
      if (trimmed.equals(ABOUT_BLANK, ignoreCase = true)) return null
      return runCatching {
        val uri = URI(trimmed)
        val scheme = uri.scheme?.lowercase(Locale.ROOT)
        if (scheme != "http" && scheme != "https") return@runCatching null
        val host = uri.host?.removePrefix("www.")?.lowercase(Locale.ROOT).orEmpty()
        val path = uri.rawPath.orEmpty().lowercase(Locale.ROOT)
        val rawQuery = uri.rawQuery ?: return@runCatching null

        val candidateParamKeys: List<String> =
          when {
            host == "google.com" || host.startsWith("google.") || host.contains(".google.") ->
              if (path.startsWith("/search") || path == "/") listOf("q") else emptyList()
            host == "duckduckgo.com" || host.endsWith(".duckduckgo.com") ->
              if (path.isEmpty() || path == "/" || path.startsWith("/html") || path.startsWith("/lite")) {
                listOf("q")
              } else {
                emptyList()
              }
            host == "bing.com" || host.endsWith(".bing.com") ->
              if (path.startsWith("/search")) listOf("q") else emptyList()
            host == "ecosia.org" || host.endsWith(".ecosia.org") ->
              if (path.startsWith("/search")) listOf("q") else emptyList()
            host == "search.brave.com" ->
              if (path.startsWith("/search")) listOf("q") else emptyList()
            host == "search.yahoo.com" || host.endsWith(".search.yahoo.com") ->
              if (path.startsWith("/search")) listOf("p", "q") else emptyList()
            host == "startpage.com" || host.endsWith(".startpage.com") ->
              if (path.startsWith("/sp/search") || path.startsWith("/do/search")) {
                listOf("query", "q")
              } else {
                emptyList()
              }
            host == "yandex.com" || host == "yandex.ru" || host.startsWith("yandex.") ->
              if (path.startsWith("/search")) listOf("text", "q") else emptyList()
            path.endsWith("/search") || path.startsWith("/search/") ->
              listOf("q", "query", "term", "search_query")
            else -> emptyList()
          }

        if (candidateParamKeys.isEmpty()) return@runCatching null

        val params =
          rawQuery.split('&').mapNotNull { pair ->
            if (pair.isEmpty()) return@mapNotNull null
            val eqIdx = pair.indexOf('=')
            val rawKey = if (eqIdx >= 0) pair.substring(0, eqIdx) else pair
            val rawVal = if (eqIdx >= 0) pair.substring(eqIdx + 1) else ""
            val decodedKey =
              java.net.URLDecoder.decode(rawKey, java.nio.charset.StandardCharsets.UTF_8.name())
                .lowercase(Locale.ROOT)
            val decodedVal =
              java.net.URLDecoder.decode(rawVal, java.nio.charset.StandardCharsets.UTF_8.name())
            decodedKey to decodedVal
          }

        for (key in candidateParamKeys) {
          val match = params.firstOrNull { it.first == key }?.second?.trim()
          if (!match.isNullOrBlank()) return@runCatching match
        }
        null
      }.getOrNull()
    }

    /**
     * Formats [rawUrl] for display in the collapsed omnibox: returns the human-readable search
     * term for search result pages so queries are never collapsed to `google.com/search`, and
     * returns `domain/path` (without scheme or `www.`) for regular web pages.
     */
    fun formatOmniboxDisplayText(rawUrl: String): String {
      val trimmed = rawUrl.trim()
      if (trimmed.isBlank() || trimmed.equals(ABOUT_BLANK, ignoreCase = true)) return ""
      extractSearchQuery(trimmed)?.let { query ->
        return query
      }
      val parsed = runCatching { URI(trimmed) }.getOrNull()
      val host = parsed?.host?.removePrefix("www.")?.takeIf { it.isNotBlank() }
      if (host != null) {
        val path = parsed.rawPath?.takeIf { it.isNotBlank() && it != "/" }.orEmpty()
        return "$host$path"
      }
      return trimmed.removePrefix("https://").removePrefix("http://")
    }

    const val ABOUT_SRCDOC: String = "about:srcdoc"
    private val TRUSTED_AUTH_HOSTS =
      setOf(
        "accounts.google.com",
        "oauth.googleusercontent.com",
        "login.microsoftonline.com",
        "login.live.com",
        "appleid.apple.com",
        "github.com",
      )
  }
}
