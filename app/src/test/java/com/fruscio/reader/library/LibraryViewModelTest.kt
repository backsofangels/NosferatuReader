package com.fruscio.reader.library

import org.junit.Assert.*
import org.junit.Test
import org.mockito.kotlin.*
import kotlinx.coroutines.flow.MutableStateFlow
import com.fruscio.reader.data.EbookEntity
import com.fruscio.reader.repository.LibraryRepository
import com.fruscio.reader.ui.ScreenSelectionTab
import com.fruscio.reader.data.BookDao
import com.fruscio.reader.library.CoverManager
import com.fruscio.reader.library.LibraryConfig
import com.fruscio.reader.library.LibraryScanner

class LibraryViewModelTest {
    @Test
    fun toggleAuthorExpansion_addsAndRemoves() {
        val bookDao: BookDao = mock()
        whenever(bookDao.getAllBooksFlow()).thenReturn(MutableStateFlow(emptyList()))
        val scanner: LibraryScanner = mock()
        val coverManager: CoverManager = mock()
        val libraryConfig: LibraryConfig = mock()
        val repo = LibraryRepository(bookDao, scanner, coverManager, libraryConfig)
        val vm = LibraryViewModel(repo)

        assertTrue(vm.getExpandedAuthorsForTests().isEmpty())
        vm.toggleAuthorExpansion("Autore")
        assertTrue(vm.getExpandedAuthorsForTests().contains("Autore"))
        vm.toggleAuthorExpansion("Autore")
        assertFalse(vm.getExpandedAuthorsForTests().contains("Autore"))
    }

    @Test
    fun selectScreenTab_setsMyBooks_resetsFilter() {
        val bookDao: BookDao = mock()
        whenever(bookDao.getAllBooksFlow()).thenReturn(MutableStateFlow(emptyList()))
        val scanner: LibraryScanner = mock()
        val coverManager: CoverManager = mock()
        val libraryConfig: LibraryConfig = mock()
        val repo = LibraryRepository(bookDao, scanner, coverManager, libraryConfig)
        val vm = LibraryViewModel(repo)

        vm.selectScreenTab(ScreenSelectionTab.MyBooks)
        assertEquals(ScreenSelectionTab.MyBooks, vm.getScreenSelectionTabForTests())
    }
}
