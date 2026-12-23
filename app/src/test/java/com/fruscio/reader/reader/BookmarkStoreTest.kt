package com.fruscio.reader.reader

import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class BookmarkStoreTest {
    @Test
    fun booksDoNotShareBookmarks() {
        val store = BookmarkStore(ApplicationProvider.getApplicationContext())
        val mark = Bookmark("{locator}", "001.jpg", 0.5, null, 1L)
        store.addBookmarkForBookKey("a.cbz", mark)
        assertEquals(0, store.listBookmarksForBookKey("b.cbz").size)

        store.addBookmarkForBookKey("b.cbz", mark)
        store.removeBookmarkForBookKey("b.cbz", mark.locatorJson)
        assertEquals(1, store.listBookmarksForBookKey("a.cbz").size)
        assertEquals(0, store.listBookmarksForBookKey("b.cbz").size)

        store.addBookmarkForBookKey("b.cbz", mark)
        store.removeAllForBookKey("a.cbz")
        assertEquals(0, store.listBookmarksForBookKey("a.cbz").size)
        assertEquals(1, store.listBookmarksForBookKey("b.cbz").size)
    }
}
