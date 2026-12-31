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

    /** Extracts a clean display domain (without `www.`) from an HTTP(S) URL. */
    fun extractDomain(url: String?): String {
      if (url.isNullOrBlank() || url.equals(ABOUT_BLANK, ignoreCase = true)) return ""
      return runCatching {
        URI(url.trim()).host?.removePrefix("www.")?.lowercase(Locale.ROOT).orEmpty()
      }.getOrDefault("")
    }
  }
}
