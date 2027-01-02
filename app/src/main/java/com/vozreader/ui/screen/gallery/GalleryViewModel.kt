package com.vozreader.ui.screen.gallery

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class GalleryUiState(
    val items: List<GalleryImageItem> = emptyList(),
    val initialIndex: Int = 0,
    val currentIndex: Int = 0,
    val isSaving: Boolean = false,
    val batchSaveCurrent: Int = 0,
    val batchSaveTotal: Int = 0,
    val statusMessage: String? = null,
) {
    val currentItem: GalleryImageItem?
        get() = items.getOrNull(currentIndex) ?: items.firstOrNull()

    val isBatchSaving: Boolean
        get() = isSaving && batchSaveTotal > 1
}

@HiltViewModel
class GalleryViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val imageSaver: ImageSaver,
    gallerySessionStore: GallerySessionStore,
) : ViewModel() {

    private val sessionId: String = savedStateHandle.get<String>("sessionId").orEmpty()
    private val fallbackUrl: String = savedStateHandle.get<String>("url").orEmpty()
    private val fallbackTitle: String = savedStateHandle.get<String>("title").orEmpty()

    private val _uiState: MutableStateFlow<GalleryUiState>

    init {
        val session = sessionId.takeIf { it.isNotBlank() }?.let { gallerySessionStore.getSession(it) }
        val resolvedItems: List<GalleryImageItem>
        val resolvedInitialIndex: Int

        if (session != null && session.items.isNotEmpty()) {
            resolvedItems = session.items
            resolvedInitialIndex = session.initialIndex.coerceIn(0, session.items.lastIndex)
        } else if (fallbackUrl.isNotBlank()) {
            resolvedItems = listOf(
                GalleryImageItem(
                    url = fallbackUrl,
                    title = fallbackTitle.takeIf { it.isNotBlank() },
                ),
            )
            resolvedInitialIndex = 0
        } else {
            resolvedItems = emptyList()
            resolvedInitialIndex = 0
        }

        _uiState = MutableStateFlow(
            GalleryUiState(
                items = resolvedItems,
                initialIndex = resolvedInitialIndex,
                currentIndex = resolvedInitialIndex,
            ),
        )
    }

    val uiState: StateFlow<GalleryUiState> = _uiState.asStateFlow()

    fun onPageChanged(index: Int) {
        _uiState.update { state ->
            if (state.items.isEmpty()) {
                state
            } else {
                val safeIndex = index.coerceIn(0, state.items.lastIndex)
                if (safeIndex == state.currentIndex) state else state.copy(currentIndex = safeIndex)
            }
        }
    }

    fun saveCurrentImage() {
        val state = _uiState.value
        val item = state.currentItem ?: return
        if (item.url.isBlank() || state.isSaving) return

        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isSaving = true,
                    batchSaveCurrent = 0,
                    batchSaveTotal = 1,
                    statusMessage = null,
                )
            }
            val result = imageSaver.saveToGallery(
                imageUrl = item.url,
                suggestedName = item.title?.takeIf { it.isNotBlank() },
            )
            _uiState.update { current ->
                result.fold(
                    onSuccess = { fileName ->
                        current.copy(
                            isSaving = false,
                            batchSaveCurrent = 0,
                            batchSaveTotal = 0,
                            statusMessage = "Đã lưu ảnh vào Pictures/VozReader/$fileName",
                        )
                    },
                    onFailure = { error ->
                        current.copy(
                            isSaving = false,
                            batchSaveCurrent = 0,
                            batchSaveTotal = 0,
                            statusMessage = "Lưu ảnh thất bại: ${error.message}",
                        )
                    },
                )
            }
        }
    }

    fun saveAllImages() {
        val state = _uiState.value
        val allItems = state.items.filter { it.url.isNotBlank() }
        if (allItems.isEmpty() || state.isSaving) return
        if (allItems.size == 1) {
            saveCurrentImage()
            return
        }

        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isSaving = true,
                    batchSaveCurrent = 0,
                    batchSaveTotal = allItems.size,
                    statusMessage = null,
                )
            }
            var savedCount = 0
            allItems.forEachIndexed { idx, item ->
                _uiState.update { it.copy(batchSaveCurrent = idx + 1) }
                val res = imageSaver.saveToGallery(
                    imageUrl = item.url,
                    suggestedName = item.title?.takeIf { it.isNotBlank() } ?: "voz_${idx + 1}",
                )
                if (res.isSuccess) {
                    savedCount++
                }
            }
            val summary = if (savedCount == allItems.size) {
                "Đã lưu $savedCount/${allItems.size} ảnh vào Pictures/VozReader."
            } else {
                "Đã lưu $savedCount/${allItems.size} ảnh (một số ảnh không tải được)."
            }
            _uiState.update {
                it.copy(
                    isSaving = false,
                    batchSaveCurrent = 0,
                    batchSaveTotal = 0,
                    statusMessage = summary,
                )
            }
        }
    }

    fun consumeStatusMessage() {
        _uiState.update { it.copy(statusMessage = null) }
    }
}
