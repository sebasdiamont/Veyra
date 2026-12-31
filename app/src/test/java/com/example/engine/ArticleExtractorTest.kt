package com.example.engine

import com.sebasdiamont.veyra.core.engine.ArticleExtractor
import com.sebasdiamont.veyra.core.engine.ReaderBlock
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ArticleExtractorTest {
  @Test
  fun `extractFromHtml strips navigation scripts and styles while preserving readable blocks`() {
    val html =
      """
      <!doctype html>
      <html>
        <head>
          <title>Guía de Veyra &amp; GeckoView</title>
          <style>.ads { display: block; }</style>
          <script>window.trackEvent('pageview');</script>
        </head>
        <body>
          <header><nav><a href="/">Inicio</a><p>Texto de navegación que no debe salir en el modo lector.</p></nav></header>
          <article>
            <h1>Guía de Veyra &amp; GeckoView</h1>
            <h2>Por qué importa la privacidad</h2>
            <p>Veyra utiliza GeckoView para ofrecer un control granular sobre rastreadores y cookies.</p>
            <blockquote>La privacidad es un derecho básico en la web moderna.</blockquote>
            <ul>
              <li>Aislamiento estricto por cuenta</li>
              <li>Pestañas privadas separadas</li>
            </ul>
          </article>
          <footer><p>Pie de página con texto irrelevante para el artículo principal.</p></footer>
        </body>
      </html>
      """.trimIndent()

    val article = ArticleExtractor().extractFromHtml("https://veyra.dev/guide", html)
    assertEquals("Guía de Veyra & GeckoView", article.title)
    assertTrue(article.blocks.any { it is ReaderBlock.Heading && it.text.contains("privacidad") })
    assertTrue(article.blocks.any { it is ReaderBlock.Paragraph && it.text.contains("GeckoView") })
    assertTrue(article.blocks.any { it is ReaderBlock.Quote })
    assertTrue(article.blocks.any { it is ReaderBlock.Bullet && it.text.contains("Aislamiento") })
    val allText = article.blocks.toString()
    assertFalse(allText.contains("navegación"))
    assertFalse(allText.contains("trackEvent"))
    assertFalse(allText.contains("Pie de página"))
  }
}
