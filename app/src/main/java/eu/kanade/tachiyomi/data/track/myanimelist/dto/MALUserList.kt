package eu.kanade.tachiyomi.data.track.myanimelist.dto

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class MALUserAnimeListResult(
    val data: List<MALUserAnimeListItem> = emptyList(),
    val paging: MALSearchPaging = MALSearchPaging(next = null),
)

@Serializable
data class MALUserAnimeListItem(
    val node: MALUserAnimeNode,
    @SerialName("list_status")
    val listStatus: MALUserAnimeStatus? = null,
)

@Serializable
data class MALUserAnimeNode(
    val id: Long,
    val title: String,
    @SerialName("num_episodes")
    val numEpisodes: Long = 0,
    val mean: Double = -1.0,
    @SerialName("main_picture")
    val covers: MALAnimeCovers? = null,
    val status: String = "",
    @SerialName("media_type")
    val mediaType: String = "",
    @SerialName("start_date")
    val startDate: String? = null,
)

@Serializable
data class MALUserAnimeStatus(
    val status: String = "",
    val score: Int = 0,
    @SerialName("num_episodes_watched")
    val numEpisodesWatched: Long = 0,
    @SerialName("is_rewatching")
    val isRewatching: Boolean = false,
    @SerialName("updated_at")
    val updatedAt: String? = null,
)

@Serializable
data class MALUserMangaListResult(
    val data: List<MALUserMangaListItem> = emptyList(),
    val paging: MALSearchPaging = MALSearchPaging(next = null),
)

@Serializable
data class MALUserMangaListItem(
    val node: MALUserMangaNode,
    @SerialName("list_status")
    val listStatus: MALUserMangaStatus? = null,
)

@Serializable
data class MALUserMangaNode(
    val id: Long,
    val title: String,
    @SerialName("num_chapters")
    val numChapters: Long = 0,
    val mean: Double = -1.0,
    @SerialName("main_picture")
    val covers: MALMangaCovers? = null,
    val status: String = "",
    @SerialName("media_type")
    val mediaType: String = "",
    @SerialName("start_date")
    val startDate: String? = null,
)

@Serializable
data class MALUserMangaStatus(
    val status: String = "",
    val score: Int = 0,
    @SerialName("num_chapters_read")
    val numChaptersRead: Long = 0,
    @SerialName("is_rereading")
    val isRereading: Boolean = false,
    @SerialName("updated_at")
    val updatedAt: String? = null,
)
