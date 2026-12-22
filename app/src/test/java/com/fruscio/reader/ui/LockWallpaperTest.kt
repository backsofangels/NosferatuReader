package com.fruscio.reader.ui

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test

class LockWallpaperTest {
    @Test
    fun `sets a new cover and never clears a wallpaper it did not set`() {
        assertEquals(LockAction.SET, lockAction(true, null, "a"))
        assertEquals(LockAction.SET, lockAction(true, "a", "b"))
        assertEquals(LockAction.NONE, lockAction(true, "a", "a"))
        assertEquals(LockAction.NONE, lockAction(true, "a", null))
        assertEquals(LockAction.CLEAR, lockAction(false, "a", "a"))
        assertEquals(LockAction.NONE, lockAction(false, null, "a"))
    }

    @Test
    fun `a book cover fills the screen, an odd shape is fitted`() {
        assertArrayEquals(floatArrayOf(0f, 0f, 800f, 1280f), coverBounds(500, 767, 800, 1280), 0.1f)
        assertArrayEquals(floatArrayOf(0f, 240f, 800f, 1040f), coverBounds(600, 600, 800, 1280), 0.1f)
    }
}
