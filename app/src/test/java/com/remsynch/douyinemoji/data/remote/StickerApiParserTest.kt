package com.remsynch.douyinemoji.data.remote

import com.remsynch.douyinemoji.core.error.DouyinApiException
import com.remsynch.douyinemoji.core.error.LoginRequiredException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StickerApiParserTest {
    private val parser = StickerApiParser()

    @Test
    fun `parses page cursor and preserves string precision`() {
        val page = parser.parseFavoritesPage("""{"ok":true,"pages":[{"resources":[]}],"hasMore":true,"nextCursor":"9007199254740993"}""")
        assertEquals(true, page.hasMore)
        assertEquals("9007199254740993", page.nextCursor)
        assertTrue(page.stickers.isEmpty())
    }

    @Test
    fun `prefers animated origin asset and falls back to static`() {
        val raw = """
            {
              "ok": true,
              "pages": [
                {
                  "resources": [
                    {
                      "stickers": [
                        {
                          "id_str": "animated-1",
                          "animate_url": {
                            "url_list": [
                              "https://p3-im-emoticon-sign.byteimg.com/thumb.webp",
                              "https://p3-im-emoticon-sign.byteimg.com/origin/a.webp"
                            ]
                          },
                          "static_url": {
                            "url_list": ["https://p26-im-emoticon-sign.byteimg.com/static.webp"]
                          }
                        },
                        {
                          "id_str": "static-1",
                          "static_url": {
                            "url_list": ["https://p26-im-emoticon-sign.byteimg.com/static-only.webp"]
                          }
                        }
                      ]
                    }
                  ]
                }
              ]
            }
        """.trimIndent()

        val stickers = parser.parseFavorites(raw)

        assertEquals(2, stickers.size)
        val animated = stickers[0]
        assertEquals("animated-1", animated.id)
        assertTrue(animated.animated)
        assertEquals("https://p3-im-emoticon-sign.byteimg.com/origin/a.webp", animated.url)

        val static = stickers[1]
        assertEquals("static-1", static.id)
        assertFalse(static.animated)
        assertEquals("https://p26-im-emoticon-sign.byteimg.com/static-only.webp", static.url)
    }

    @Test
    fun `deduplicates by id and generates a stable id when missing`() {
        val raw = """
            {
              "ok": true,
              "pages": [
                {
                  "resources": [
                    {
                      "stickers": [
                        {"id_str": "same", "static_url": {"url_list": ["https://cdn.example.com/a.webp"]}},
                        {"id_str": "same", "static_url": {"url_list": ["https://cdn.example.com/a.webp"]}},
                        {"static_url": {"url_list": ["https://cdn.example.com/b.webp"]}}
                      ]
                    }
                  ]
                }
              ]
            }
        """.trimIndent()

        val first = parser.parseFavorites(raw)
        val second = parser.parseFavorites(raw)

        assertEquals(2, first.size)
        assertEquals(first.map { it.id }, second.map { it.id })
        assertTrue(first[1].id.startsWith("url_"))
    }

    @Test
    fun `skips stickers without an https url`() {
        val raw = """
            {"ok":true,"pages":[{"resources":[{"stickers":[
              {"id_str":"bad","static_url":{"url_list":["http://insecure.example.com/a.webp"]}},
              {"id_str":"ok","static_url":{"url_list":["https://cdn.example.com/ok.webp"]}}
            ]}]}]}
        """.trimIndent()

        val stickers = parser.parseFavorites(raw)

        assertEquals(listOf("ok"), stickers.map { it.id })
    }

    @Test
    fun `maps login_required to LoginRequiredException`() {
        val raw = """{"ok":false,"error":"login_required"}"""
        var thrown = false
        try {
            parser.parseFavorites(raw)
        } catch (_: LoginRequiredException) {
            thrown = true
        }
        assertTrue(thrown)
    }

    @Test
    fun `maps 403 to a user-readable api exception`() {
        val raw = """{"ok":false,"error":"http_403","httpStatus":403}"""
        var error: DouyinApiException? = null
        try {
            parser.parseFavorites(raw)
        } catch (e: DouyinApiException) {
            error = e
        }
        assertEquals("risk_control", error?.code)
        assertTrue(error?.message.orEmpty().contains("403"))
    }

    @Test
    fun `parses login state`() {
        assertTrue(parser.parseLogin("""{"ok":true,"loggedIn":true,"statusCode":0}"""))
        assertFalse(parser.parseLogin("""{"ok":true,"loggedIn":false,"statusCode":8}"""))
    }
}
