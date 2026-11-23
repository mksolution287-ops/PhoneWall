package com.lumora.wallpapers.data.remote

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class SearchResponseDto(
    val data: List<WallpaperDto> = emptyList(),
    val meta: MetaDto? = null,
)

/** `meta.query` and `meta.per_page` change type between responses, so they are not mapped. */
@Serializable
data class MetaDto(
    @SerialName("current_page") val currentPage: Int = 1,
    @SerialName("last_page") val lastPage: Int = 1,
    val total: Int = 0,
    val seed: String? = null,
)

@Serializable
data class WallpaperResponseDto(val data: WallpaperDto)

@Serializable
data class TagResponseDto(val data: TagDto)

@Serializable
data class WallpaperDto(
    val id: String,
    val url: String = "",
    @SerialName("short_url") val shortUrl: String = "",
    val views: Int = 0,
    val favorites: Int = 0,
    val source: String = "",
    val purity: String = "",
    val category: String = "",
    @SerialName("dimension_x") val width: Int = 0,
    @SerialName("dimension_y") val height: Int = 0,
    val resolution: String = "",
    val ratio: String = "",
    @SerialName("file_size") val fileSize: Long = 0,
    @SerialName("file_type") val fileType: String = "",
    @SerialName("created_at") val createdAt: String = "",
    val colors: List<String> = emptyList(),
    val path: String,
    val thumbs: ThumbsDto = ThumbsDto(),
    val uploader: UploaderDto? = null,
    val tags: List<TagDto> = emptyList(),
)

@Serializable
data class ThumbsDto(
    val large: String = "",
    val original: String = "",
    val small: String = "",
)

@Serializable
data class UploaderDto(
    val username: String = "",
    val group: String = "",
    val avatar: Map<String, String> = emptyMap(),
)

@Serializable
data class TagDto(
    val id: Long,
    val name: String,
    val alias: String? = null,
    @SerialName("category_id") val categoryId: Long? = null,
    val category: String? = null,
    val purity: String? = null,
)
