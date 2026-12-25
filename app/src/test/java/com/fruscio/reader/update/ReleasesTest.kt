package com.fruscio.reader.update

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReleasesTest {
    @Test fun newerOnlyWhenTheNumbersAreBigger() {
        assertTrue(Releases.isNewer("v1.1.3", "1.1.1"))
        assertTrue(Releases.isNewer("v1.10.0", "1.9.9"))
        assertTrue(Releases.isNewer("v1.0.0", "0.1.0-alpha-3"))
        assertFalse(Releases.isNewer("v1.1.3", "1.1.3"))
        assertFalse(Releases.isNewer("v1.1", "1.1.0"))
        assertFalse(Releases.isNewer("v1.0.0", "1.1.0"))
        assertFalse(Releases.isNewer("nightly", "1.0.0"))
    }
}
