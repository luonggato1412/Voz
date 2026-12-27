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
    val imageUrl: String = "",
    val title: String = "Xem ảnh",
    val isSaving: Boolean = false,
    val statusMessage: String? = null,
)

@HiltViewModel
class GalleryViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val imageSaver: ImageSaver,
) : ViewModel() {

    private val imageUrl: String = savedStateHandle.get<String>("url").orEmpty()
    private val title: String = savedStateHandle.get<String>("title").orEmpty()

    private val _uiState = MutableStateFlow(
        GalleryUiState(
            imageUrl = imageUrl,
            title = title.ifBlank { "Xem ảnh" },
        ),
    )
    val uiState: StateFlow<GalleryUiState> = _uiState.asStateFlow()

    fun saveImage() {
        val targetUrl = _uiState.value.imageUrl
        if (targetUrl.isBlank() || _uiState.value.isSaving) return

        viewModelScope.launch {
            _uiState.update { it.copy(isSaving = true, statusMessage = null) }
            val result = imageSaver.saveToGallery(
                imageUrl = targetUrl,
                suggestedName = title.takeIf { it.isNotBlank() },
            )
            _uiState.update { state ->
                result.fold(
                    onSuccess = { fileName ->
                        state.copy(
                            isSaving = false,
                            statusMessage = "Đã lưu ảnh vào Pictures/VozReader/$fileName",
                        )
                    },
                    onFailure = { error ->
                        state.copy(
                            isSaving = false,
                            statusMessage = "Lưu ảnh thất bại: ${error.message}",
                        )
                    },
                )
            }
        }
    }

    fun consumeStatusMessage() {
        _uiState.update { it.copy(statusMessage = null) }
    }
}
