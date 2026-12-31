package com.sebasdiamont.veyra.core.engine

import java.net.HttpURLConnection
import java.net.URL
import java.nio.charset.Charset
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

sealed interface ReaderBlock {
  data class Heading(val text: String, val level: Int = 2) : ReaderBlock

  data class Paragraph(val text: String) : ReaderBlock

  data class Quote(val text: String) : ReaderBlock

  data class Bullet(val text: String) : ReaderBlock
}

data class ReaderArticle(
  val url: String,
  val title: String,
  val byline: String? = null,
  val blocks: List<ReaderBlock>,
)

/**
 * Extracts readable article structure from HTTP(S) HTML pages for Veyra's native Compose Reader
 * Mode. Strips scripts, styles, navigation, ads/asides, and footers.
 */
class ArticleExtractor(
  private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) {
  suspend fun fetchAndExtract(url: String): Result<ReaderArticle> =
    withContext(ioDispatcher) {
      if (!UrlInputParser.isAllowedNavigationUri(url) || url == UrlInputParser.ABOUT_BLANK) {
        return@withContext Result.failure(
          IllegalArgumentException("El modo lector solo funciona con páginas http o https.")
        )
      }
      var connection: HttpURLConnection? = null
      try {
        connection =
          (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 10_000
            readTimeout = 12_000
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", "Mozilla/5.0 (Android) Veyra/1.0 Reader")
          }
        val code = connection.responseCode
        if (code !in 200..299) {
          return@withContext Result.failure(IllegalStateException("Error HTTP $code al obtener el artículo."))
        }
        val contentType = connection.contentType.orEmpty()
        if (contentType.isNotBlank() && !contentType.contains("html", ignoreCase = true)) {
          return@withContext Result.failure(IllegalStateException("Esta página no es un artículo HTML compatible."))
        }
        val charsetName =
          Regex("charset=([^;\\s]+)", RegexOption.IGNORE_CASE)
            .find(contentType)
            ?.groupValues
            ?.getOrNull(1)
            ?.trim('"', '\'')
        val charset = runCatching { charsetName?.let { Charset.forName(it) } }.getOrNull() ?: Charsets.UTF_8
        val html = connection.inputStream.bufferedReader(charset).use { reader ->
          val sb = StringBuilder()
          val buf = CharArray(8192)
          while (sb.length < MAX_HTML_CHARS) {
            val read = reader.read(buf)
            if (read == -1) break
            sb.append(buf, 0, read)
          }
          sb.toString()
        }
        val article = extractFromHtml(url = url, html = html)
        if (article.blocks.isEmpty()) {
          Result.failure(IllegalStateException("No se encontró suficiente contenido legible en esta página."))
        } else {
          Result.success(article)
        }
      } catch (e: Exception) {
        Result.failure(e)
      } finally {
        runCatching { connection?.disconnect() }
      }
    }

  fun extractFromHtml(url: String, html: String): ReaderArticle {
    val cleaned =
      html
        .replace(COMMENT_REGEX, " ")
        .replace(NOISE_CONTAINER_REGEX, " ")

    val title =
      decodeEntities(
        TITLE_REGEX.find(cleaned)?.groupValues?.getOrNull(1)?.let { stripTags(it) }.orEmpty()
      )
        .trim()
        .ifBlank { UrlInputParser.extractDomain(url).ifBlank { url } }

    val mainRegion =
      ARTICLE_REGEX.find(cleaned)?.groupValues?.getOrNull(1)
        ?: MAIN_REGEX.find(cleaned)?.groupValues?.getOrNull(1)
        ?: BODY_REGEX.find(cleaned)?.groupValues?.getOrNull(1)
        ?: cleaned

    val blocks = mutableListOf<ReaderBlock>()
    BLOCK_REGEX.findAll(mainRegion).forEach { match ->
      val tag = match.groupValues[1].lowercase()
      val inner = decodeEntities(stripTags(match.groupValues[2])).replace(MULTI_SPACE_REGEX, " ").trim()
      if (inner.length < 3) return@forEach
      when {
        tag in setOf("h1", "h2", "h3", "h4") -> {
          if (inner.lowercase() != title.lowercase()) {
            blocks.add(ReaderBlock.Heading(text = inner, level = tag.drop(1).toIntOrNull() ?: 2))
          }
        }
        tag == "blockquote" && inner.length >= 16 -> blocks.add(ReaderBlock.Quote(inner))
        tag == "li" && inner.length >= 12 -> blocks.add(ReaderBlock.Bullet(inner))
        tag == "p" && inner.length >= 24 -> blocks.add(ReaderBlock.Paragraph(inner))
      }
    }

    return ReaderArticle(
      url = url,
      title = title,
      blocks = blocks,
    )
  }

  private fun stripTags(raw: String): String = raw.replace(TAG_REGEX, " ")

  private fun decodeEntities(input: String): String =
    input
      .replace("&nbsp;", " ")
      .replace("&amp;", "&")
      .replace("&lt;", "<")
      .replace("&gt;", ">")
      .replace("&quot;", "\"")
      .replace("&#39;", "'")
      .replace("&apos;", "'")
      .replace("&mdash;", "—")
      .replace("&ndash;", "–")
      .replace("&hellip;", "…")
      .replace(NUMERIC_ENTITY_REGEX) { match ->
        val num = match.groupValues[1].toIntOrNull()
        if (num != null && num in 32..0x10FFFF) {
          runCatching { String(Character.toChars(num)) }.getOrDefault("")
        } else {
          ""
        }
      }

  companion object {
    private const val MAX_HTML_CHARS = 512_000
    private val COMMENT_REGEX = Regex("<!--[\\s\\S]*?-->")
    private val NOISE_CONTAINER_REGEX =
      Regex("<(script|style|noscript|svg|nav|footer|header|aside|form)[^>]*>[\\s\\S]*?</\\1>", RegexOption.IGNORE_CASE)
    private val TITLE_REGEX = Regex("<title[^>]*>([\\s\\S]*?)</title>", RegexOption.IGNORE_CASE)
    private val ARTICLE_REGEX = Regex("<article[^>]*>([\\s\\S]*?)</article>", RegexOption.IGNORE_CASE)
    private val MAIN_REGEX = Regex("<main[^>]*>([\\s\\S]*?)</main>", RegexOption.IGNORE_CASE)
    private val BODY_REGEX = Regex("<body[^>]*>([\\s\\S]*?)</body>", RegexOption.IGNORE_CASE)
    private val BLOCK_REGEX = Regex("<(h[1-4]|p|blockquote|li)[^>]*>([\\s\\S]*?)</\\1>", RegexOption.IGNORE_CASE)
    private val TAG_REGEX = Regex("<[^>]+>")
    private val MULTI_SPACE_REGEX = Regex("\\s+")
    private val NUMERIC_ENTITY_REGEX = Regex("&#([0-9]+);")
  }
}
