package com.vozreader.data.repository

import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class ImgurAlbumRepositoryTest {

    private lateinit var server: MockWebServer
    private lateinit var repository: DefaultImgurAlbumRepository

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        repository = DefaultImgurAlbumRepository(
            okHttpClient = OkHttpClient(),
            apiBaseUrl = server.url("/").toString().trimEnd('/'),
        )
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    @Test
    fun fetchesExpandsAndCachesImgurAlbumMedia() = runBlocking {
        val albumJson = """
            {
              "id": "XyZ1234",
              "title": "Bộ ảnh bàn phím",
              "media": [
                {
                  "id": "img1",
                  "type": "image",
                  "mime_type": "image/jpeg",
                  "url": "https://i.imgur.com/img1.jpg",
                  "metadata": { "title": "Góc nghiêng", "is_animated": false }
                },
                {
                  "id": "img2",
                  "type": "image",
                  "mime_type": "image/gif",
                  "url": "https://i.imgur.com/img2.gif",
                  "metadata": { "is_animated": true }
                }
              ]
            }
        """.trimIndent()
        server.enqueue(MockResponse().setResponseCode(200).setBody(albumJson))

        val first = repository.fetchAlbum("XyZ1234")
        assertNotNull(first)
        assertEquals("Bộ ảnh bàn phím", first!!.title)
        assertEquals(2, first.items.size)
        assertEquals("https://i.imgur.com/img1.jpg", first.items[0].imageUrl)
        assertTrue(first.items[1].isAnimated)

        val req = server.takeRequest()
        assertEquals("/post/v1/albums/XyZ1234?include=media", req.path)

        // Second call hits in-memory cache without another network request
        val second = repository.fetchAlbum("XyZ1234")
        assertEquals(first, second)
        assertEquals(1, server.requestCount)
    }

    @Test
    fun fallsBackSafelyToNullWhenImgurRateLimitsOrReturnsMalformedJson() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(429).setBody("Rate limited"))
        assertNull(repository.fetchAlbum("BlockedAlbum1"))

        server.enqueue(MockResponse().setResponseCode(200).setBody("<html>Not JSON</html>"))
        assertNull(repository.fetchAlbum("BrokenAlbum2"))
    }
}
