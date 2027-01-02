package com.vozreader.ui.screen.gallery

import com.vozreader.data.model.ImgurAlbumResult
import com.vozreader.data.model.ImgurMediaItem
import com.vozreader.domain.model.BbCodeBlock
import com.vozreader.domain.model.Post
import com.vozreader.domain.model.PostAuthor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class GallerySessionStoreTest {

    private fun samplePost(
        id: Long,
        number: Int,
        username: String,
        blocks: List<BbCodeBlock>,
        attachments: List<BbCodeBlock.ImageBlock> = emptyList(),
    ): Post = Post(
        id = id,
        numberInThread = number,
        author = PostAuthor(userId = id, username = username),
        contentBlocks = blocks,
        attachments = attachments,
    )

    @Test
    fun extractFromPosts_collectsOrderedUniqueImagesIncludingNestedAttachmentsAndImgur() {
        val album = ImgurAlbumResult(
            albumId = "abc123",
            title = "Chuyến đi Đà Lạt",
            items = listOf(
                ImgurMediaItem(id = "m1", imageUrl = "https://i.imgur.com/one.jpg", title = "Ảnh 1"),
                ImgurMediaItem(id = "m2", imageUrl = "https://i.imgur.com/two.jpg", title = "Ảnh 2"),
            ),
        )
        val posts = listOf(
            samplePost(
                id = 1L,
                number = 1,
                username = "Alice",
                blocks = listOf(
                    BbCodeBlock.ImageBlock(url = "https://voz.vn/a.jpg", alt = "Mở đầu"),
                    BbCodeBlock.QuoteBlock(
                        author = "Bob",
                        blocks = listOf(
                            BbCodeBlock.ImageBlock(url = "https://voz.vn/quoted.jpg", alt = "Trong quote"),
                            // Duplicate URL should be skipped
                            BbCodeBlock.ImageBlock(url = "https://voz.vn/a.jpg", alt = "Trùng"),
                        ),
                    ),
                ),
                attachments = listOf(
                    BbCodeBlock.ImageBlock(
                        url = "https://voz.vn/attachments/attach1.jpg",
                        alt = "Đính kèm 1",
                        isAttachment = true,
                    ),
                ),
            ),
            samplePost(
                id = 2L,
                number = 2,
                username = "Charlie",
                blocks = listOf(
                    BbCodeBlock.SpoilerBlock(
                        title = "Ảnh lớn",
                        blocks = listOf(
                            BbCodeBlock.ImgurEmbedBlock(
                                url = "https://imgur.com/a/abc123",
                                albumId = "abc123",
                                isAlbum = true,
                            ),
                        ),
                    ),
                    BbCodeBlock.ListBlock(
                        ordered = false,
                        items = listOf(
                            listOf(BbCodeBlock.ImageBlock(url = "https://voz.vn/list.png", alt = null)),
                        ),
                    ),
                ),
            ),
        )

        val extracted = ThreadImageExtractor.extractFromPosts(posts) { albumId ->
            if (albumId == "abc123") album else null
        }

        assertEquals(
            listOf(
                "https://voz.vn/a.jpg",
                "https://voz.vn/quoted.jpg",
                "https://voz.vn/attachments/attach1.jpg",
                "https://i.imgur.com/one.jpg",
                "https://i.imgur.com/two.jpg",
                "https://voz.vn/list.png",
            ),
            extracted.map { it.url },
        )
        assertEquals("Alice • #1", extracted[0].subtitle)
        assertEquals("Mở đầu", extracted[0].title)
        assertEquals("Charlie • #2 • Chuyến đi Đà Lạt", extracted[3].subtitle)
        assertEquals("Ảnh 1", extracted[3].title)
    }

    @Test
    fun createSession_selectsTappedIndexAndFallsBackIfMissing() {
        val store = GallerySessionStore()
        val items = listOf(
            GalleryImageItem(url = "https://img/1.jpg", title = "One"),
            GalleryImageItem(url = "https://img/2.jpg", title = "Two"),
            GalleryImageItem(url = "https://img/3.jpg", title = "Three"),
        )

        val session = store.createSession(items = items, selectedUrl = "https://img/2.jpg")
        assertEquals(1, session.initialIndex)
        assertEquals(3, session.items.size)
        assertNotNull(store.getSession(session.id))

        val extraSession = store.createSession(
            items = items,
            selectedUrl = "https://img/extra.jpg",
            selectedTitle = "Extra",
        )
        assertEquals(3, extraSession.initialIndex)
        assertEquals(4, extraSession.items.size)
        assertEquals("Extra", extraSession.items.last().title)
    }

    @Test
    fun createSession_evictsOldestSessionsBeyondCap() {
        val store = GallerySessionStore()
        val createdIds = (1..8).map { i ->
            store.createSession(
                items = listOf(GalleryImageItem(url = "https://img/$i.jpg")),
                selectedUrl = "https://img/$i.jpg",
            ).id
        }

        assertNull(store.getSession(createdIds[0]))
        assertNull(store.getSession(createdIds[1]))
        assertNotNull(store.getSession(createdIds.last()))
    }
}
