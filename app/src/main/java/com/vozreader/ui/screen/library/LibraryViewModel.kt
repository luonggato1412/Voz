package com.vozreader.ui.screen.library

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.vozreader.data.local.db.BookmarkEntity
import com.vozreader.data.local.db.HistoryEntity
import com.vozreader.data.repository.UserDataRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class LibraryUiState(
    val bookmarks: List<BookmarkEntity> = emptyList(),
    val history: List<HistoryEntity> = emptyList(),
)

@HiltViewModel
class LibraryViewModel @Inject constructor(
    private val userDataRepository: UserDataRepository,
) : ViewModel() {

    val uiState: StateFlow<LibraryUiState> = combine(
        userDataRepository.bookmarks,
        userDataRepository.history,
    ) { bookmarks, history ->
        LibraryUiState(bookmarks = bookmarks, history = history)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = LibraryUiState(),
    )

    fun removeBookmark(threadId: Long) {
        viewModelScope.launch { userDataRepository.removeBookmark(threadId) }
    }

    fun removeHistory(threadId: Long) {
        viewModelScope.launch { userDataRepository.removeHistory(threadId) }
    }

    fun clearAllHistory() {
        viewModelScope.launch { userDataRepository.clearHistory() }
    }
}
