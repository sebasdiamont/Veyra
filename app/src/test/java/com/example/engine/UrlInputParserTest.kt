package com.example.engine

import com.sebasdiamont.veyra.core.engine.SearchEngineConfig
import com.sebasdiamont.veyra.core.engine.UrlInputParser
import com.sebasdiamont.veyra.core.engine.UrlParseResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UrlInputParserTest {

  private val parser = UrlInputParser()

  @Test
  fun `rejects blank input and control characters`() {
    assertTrue(parser.parse("") is UrlParseResult.Rejected)
    assertTrue(parser.parse("   \t\n  ") is UrlParseResult.Rejected)
    assertTrue(parser.parse("https://example.com\njavascript:alert(1)") is UrlParseResult.Rejected)
    assertTrue(parser.parse("https://example.com\u0000") is UrlParseResult.Rejected)
  }

  @Test
  fun `rejects dangerous and unsupported schemes`() {
    val dangerousInputs =
      listOf(
        "javascript:alert(1)",
        "JavaScript:void(0)",
        "vbscript:msgbox(1)",
        "data:text/html,<script>alert(1)</script>",
        "file:///etc/passwd",
        "blob:https://example.com/uuid",
        "content://com.android.contacts/contacts",
        "chrome://settings",
        "about:config",
        "ftp://example.com/file.txt",
        "intent://scan/#Intent;scheme=zxing;end",
      )

    dangerousInputs.forEach { input ->
      val result = parser.parse(input)
      assertTrue("Expected Rejected for '$input' but got $result", result is UrlParseResult.Rejected)
      assertFalse(
        "Expected isAllowedNavigationUri == false for '$input'",
        UrlInputParser.isAllowedNavigationUri(input),
      )
    }
  }

  @Test
  fun `prepends https for bare domains and preserves explicit http or https`() {
    assertEquals(
      UrlParseResult.LoadUrl("https://example.com"),
      parser.parse("example.com"),
    )
    assertEquals(
      UrlParseResult.LoadUrl("https://es.wikipedia.org/wiki/Veyra?lang=es"),
      parser.parse("  es.wikipedia.org/wiki/Veyra?lang=es  "),
    )
    assertEquals(
      UrlParseResult.LoadUrl("https://example.com:8443/api"),
      parser.parse("example.com:8443/api"),
    )
    assertEquals(
      UrlParseResult.LoadUrl("http://example.org/test"),
      parser.parse("HTTP://example.org/test"),
    )
    assertEquals(
      UrlParseResult.LoadUrl("https://mozilla.org"),
      parser.parse("HTTPS://mozilla.org"),
    )
    assertEquals(
      UrlParseResult.LoadUrl(UrlInputParser.ABOUT_BLANK),
      parser.parse("ABOUT:BLANK"),
    )
  }

  @Test
  fun `uses http for localhost and ipv4 addresses without scheme`() {
    assertEquals(
      UrlParseResult.LoadUrl("http://localhost"),
      parser.parse("localhost"),
    )
    assertEquals(
      UrlParseResult.LoadUrl("http://localhost:3000/home"),
      parser.parse("localhost:3000/home"),
    )
    assertEquals(
      UrlParseResult.LoadUrl("http://127.0.0.1:8080"),
      parser.parse("127.0.0.1:8080"),
    )
  }

  @Test
  fun `rejects malformed http urls and out-of-range ports`() {
    assertTrue(parser.parse("https://") is UrlParseResult.Rejected)
    assertTrue(parser.parse("http://") is UrlParseResult.Rejected)
    assertTrue(parser.parse("https://example.com:99999") is UrlParseResult.Rejected)
    assertTrue(parser.parse("https://example.com/with space") is UrlParseResult.Rejected)
  }

  @Test
  fun `builds search urls using default and custom configurable search engines`() {
    val defaultSearch = parser.parse("navegador android kotlin")
    assertEquals(
      UrlParseResult.Search(
        query = "navegador android kotlin",
        url = "https://www.google.com/search?q=navegador%20android%20kotlin",
      ),
      defaultSearch,
    )

    val singleWord = parser.parse("veyra")
    assertEquals(
      UrlParseResult.Search(
        query = "veyra",
        url = "https://www.google.com/search?q=veyra",
      ),
      singleWord,
    )

    val customParser =
      UrlInputParser(
        searchEngine =
          SearchEngineConfig(
            name = "Custom",
            searchUrlTemplate = "https://search.example.org/find?term={query}",
          )
      )
    assertEquals(
      UrlParseResult.Search(
        query = "a & b",
        url = "https://search.example.org/find?term=a%20%26%20b",
      ),
      customParser.parse("a & b"),
    )
  }

  @Test
  fun `isAllowedNavigationUri allows only http https and about blank`() {
    assertTrue(UrlInputParser.isAllowedNavigationUri("https://mozilla.org"))
    assertTrue(UrlInputParser.isAllowedNavigationUri("http://localhost:8080"))
    assertTrue(UrlInputParser.isAllowedNavigationUri("about:blank"))
    assertFalse(UrlInputParser.isAllowedNavigationUri(null))
    assertFalse(UrlInputParser.isAllowedNavigationUri(""))
    assertFalse(UrlInputParser.isAllowedNavigationUri("about:credits"))
  }

  @Test
  fun `extractSearchQuery and formatOmniboxDisplayText preserve search terms instead of collapsing to search path`() {
    assertEquals(
      "lector omnisciente cap 1",
      UrlInputParser.extractSearchQuery("https://www.google.com/search?q=lector+omnisciente+cap+1&ie=UTF-8"),
    )
    assertEquals(
      "lector omnisciente cap 1",
      UrlInputParser.formatOmniboxDisplayText("https://www.google.com/search?q=lector+omnisciente+cap+1&ie=UTF-8"),
    )
    assertEquals(
      "kotlin coroutines",
      UrlInputParser.formatOmniboxDisplayText("https://duckduckgo.com/?q=kotlin%20coroutines&ia=web"),
    )
    assertEquals(
      "geckoview android",
      UrlInputParser.formatOmniboxDisplayText("https://www.bing.com/search?q=geckoview+android"),
    )
    assertEquals(
      "privacy browser",
      UrlInputParser.formatOmniboxDisplayText("https://www.ecosia.org/search?q=privacy+browser"),
    )
    assertEquals(
      null,
      UrlInputParser.extractSearchQuery("https://developer.android.com/compose?hl=es"),
    )
    assertEquals(
      "developer.android.com/compose",
      UrlInputParser.formatOmniboxDisplayText("https://developer.android.com/compose?hl=es"),
    )
    assertEquals("", UrlInputParser.formatOmniboxDisplayText("about:blank"))
  }
}
