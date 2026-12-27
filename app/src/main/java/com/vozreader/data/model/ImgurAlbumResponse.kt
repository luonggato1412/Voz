package com.vozreader.data.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class ImgurAlbumApiResponse(
    val id: String? = null,
    val title: String? = null,
    val description: String? = null,
    val media: List<ImgurMediaDto> = emptyList(),
)

@Serializable
data class ImgurMediaDto(
    val id: String? = null,
    val type: String? = null,
    @SerialName("mime_type")
    val mimeType: String? = null,
    val url: String? = null,
    val link: String? = null,
    val name: String? = null,
    val metadata: ImgurMediaMetadataDto? = null,
)

@Serializable
data class ImgurMediaMetadataDto(
    val title: String? = null,
    val description: String? = null,
    @SerialName("is_animated")
    val isAnimated: Boolean = false,
)

data class ImgurMediaItem(
    val id: String,
    val imageUrl: String,
    val title: String? = null,
    val isAnimated: Boolean = false,
)

data class ImgurAlbumResult(
    val albumId: String,
    val title: String? = null,
    val items: List<ImgurMediaItem>,
)
