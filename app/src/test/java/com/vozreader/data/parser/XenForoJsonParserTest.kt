package com.vozreader.data.parser

import com.vozreader.domain.error.VozException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class XenForoJsonParserTest {

    private val parser = XenForoJsonParser()

    @Test
    fun parsesOkResponseWithHtmlVisitorCountsAndRedirect() {
        val raw = """
            {
              "status": "ok",
              "message": "Your message has been posted.",
              "redirect": "https://voz.vn/t/demo.12345/post-999",
              "html": {
                "content": "<article>New post</article>",
                "title": "Demo Thread"
              },
              "visitor": {
                "alerts_unread": "1,024",
                "conversations_unread": 3
              }
            }
        """.trimIndent()

        val response = parser.parseOrThrow(raw, statusCode = 200)
        assertTrue(response.isOk)
        assertEquals("ok", response.status)
        assertEquals("Your message has been posted.", response.message)
        assertEquals("https://voz.vn/t/demo.12345/post-999", response.redirect)
        assertEquals("<article>New post</article>", response.html?.content)
        assertEquals("Demo Thread", response.html?.title)
        assertEquals(1024, response.visitor?.alertsUnread)
        assertEquals(3, response.visitor?.conversationsUnread)
    }

    @Test
    fun parsesErrorArrayAndObjectAndThrowsForumError() {
        val arrayErrorJson = """
            {
              "status": "error",
              "errors": ["<b>Security error occurred.</b> Please refresh the page."]
            }
        """.trimIndent()

        val parsed = parser.parse(arrayErrorJson)
        assertFalse(parsed.isOk)
        assertEquals(listOf("Security error occurred. Please refresh the page."), parsed.errors)

        try {
            parser.parseOrThrow(arrayErrorJson, statusCode = 400)
            fail("Expected ForumError")
        } catch (e: VozException.ForumError) {
            assertEquals(400, e.statusCode)
            assertEquals("Security error occurred. Please refresh the page.", e.errors.first())
        }

        val objectErrorJson = """
            {
              "status": "error",
              "errors": {
                "title": "Please enter a valid title.",
                "message": "Please enter a valid message."
              }
            }
        """.trimIndent()
        val parsedObj = parser.parse(objectErrorJson)
        assertEquals(2, parsedObj.errors.size)
        assertTrue(parsedObj.errors.contains("Please enter a valid title."))
    }

    @Test
    fun parsesQuoteAndReactionFields() {
        val raw = """
            {
              "status": "ok",
              "quote": "[QUOTE=\"mech_lover, post: 50021\"]Xin chào[/QUOTE]",
              "reactionId": 1
            }
        """.trimIndent()

        val response = parser.parseOrThrow(raw)
        assertEquals("[QUOTE=\"mech_lover, post: 50021\"]Xin chào[/QUOTE]", response.quote)
        assertEquals(true, response.reacted)
    }

    @Test
    fun throwsParseErrorOnMalformedJson() {
        try {
            parser.parse("<html>Not JSON</html>")
            fail("Expected ParseError")
        } catch (_: VozException.ParseError) {
            // Expected
        }
    }
}
