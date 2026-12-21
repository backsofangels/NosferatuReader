package com.nosferatu.launcher.ui

import com.nosferatu.launcher.data.EbookEntity
import org.junit.Assert.assertEquals
import org.junit.Test

class BookTitleTest {
    private fun book(title: String, author: String?) = EbookEntity(title = title, author = author, filePath = "/x.epub", lastModified = 0, format = "EPUB")

    @Test fun titleDropsAuthorPrefixAndYear() {
        assertEquals("Il nome della rosa", book("Eco Umberto - 1980 - Il nome della rosa", "Eco Umberto").displayTitle())
    }

    @Test fun titlePrefixMatchesAuthorInAnyOrder() {
        assertEquals("Il nome della rosa", book("Eco Umberto - 1980 - Il nome della rosa", "Umberto Eco").displayTitle())
    }

    @Test fun plainTitleIsKept() {
        assertEquals("Dune", book("Dune", "Frank Herbert").displayTitle())
    }

    @Test fun authorWithCommaIsReordered() {
        assertEquals("Umberto Eco", "Eco, Umberto".displayAuthor())
        assertEquals("Mary Shelley", "Mary Shelley".displayAuthor())
    }

    @Test fun firstWordMovesLast() {
        assertEquals("Umberto Eco", "Eco Umberto".firstWordLast())
        assertEquals("Howard Phillips Lovecraft", "Lovecraft Howard Phillips".firstWordLast())
        assertEquals("Madonna", "Madonna".firstWordLast())
    }
}
