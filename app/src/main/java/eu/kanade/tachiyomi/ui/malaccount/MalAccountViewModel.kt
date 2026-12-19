package eu.kanade.tachiyomi.ui.malaccount

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesIntoMap
import dev.zacsweers.metro.Inject
import dev.zacsweers.metrox.viewmodel.ViewModelKey
import eu.kanade.tachiyomi.data.track.TrackerManager
import eu.kanade.tachiyomi.data.track.myanimelist.dto.MALUserAnimeListItem
import eu.kanade.tachiyomi.data.track.myanimelist.dto.MALUserMangaListItem
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import tachiyomi.domain.entries.anime.interactor.GetLibraryAnime
import tachiyomi.domain.entries.manga.interactor.GetLibraryManga
import tachiyomi.domain.track.anime.interactor.GetAnimeTracks
import tachiyomi.domain.track.manga.interactor.GetMangaTracks

enum class MalMediaType {
    ANIME,
    MANGA,
}

enum class MalSortOption {
    UPDATED,
    TITLE,
    SCORE,
    PROGRESS,
}

data class MalListEntry(
    val malId: Long,
    val title: String,
    val coverUrl: String,
    val status: String,
    val score: Int,
    val progress: Long,
    val total: Long,
    val isRepeating: Boolean,
    val mediaType: String,
    val meanScore: Double,
    val updatedAt: String,
    val localLibraryId: Long?,
)

data class MalMediaFeedState(
    val items: List<MalListEntry> = emptyList(),
    val isInitialLoading: Boolean = false,
    val isLoadingMore: Boolean = false,
    val hasLoadedOnce: Boolean = false,
    val error: String? = null,
)

data class MalAccountUiState(
    val isLoggedIn: Boolean = false,
    val username: String = "",
    val selectedMedia: MalMediaType = MalMediaType.ANIME,
    val selectedStatus: String? = null,
    val sortOption: MalSortOption = MalSortOption.UPDATED,
    val searchQuery: String? = null,
    val anime: MalMediaFeedState = MalMediaFeedState(),
    val manga: MalMediaFeedState = MalMediaFeedState(),
)

@Inject
@ViewModelKey
@ContributesIntoMap(AppScope::class)
class MalAccountViewModel(
    private val trackerManager: TrackerManager,
    getLibraryAnime: GetLibraryAnime,
    getLibraryManga: GetLibraryManga,
    private val getAnimeTracks: GetAnimeTracks,
    private val getMangaTracks: GetMangaTracks,
) : ViewModel() {

    private val mal = trackerManager.myAnimeList

    private val selectedMediaFlow = MutableStateFlow(MalMediaType.ANIME)
    private val selectedStatusFlow = MutableStateFlow<String?>(null)
    private val sortOptionFlow = MutableStateFlow(MalSortOption.UPDATED)
    private val searchQueryFlow = MutableStateFlow<String?>(null)
    private val animeFeedFlow = MutableStateFlow(MalMediaFeedState())
    private val mangaFeedFlow = MutableStateFlow(MalMediaFeedState())

    private val animeLibraryMap = getLibraryAnime.subscribe()
        .map { rows ->
            val libraryIds = rows.mapTo(HashSet()) { it.anime.id }
            getAnimeTracks.await()
                .asSequence()
                .filter { it.trackerId == mal.id && it.animeId in libraryIds }
                .associate { it.remoteId to it.animeId }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    private val mangaLibraryMap = getLibraryManga.subscribe()
        .map { rows ->
            val libraryIds = rows.mapTo(HashSet()) { it.manga.id }
            getMangaTracks.await()
                .asSequence()
                .filter { it.trackerId == mal.id && it.mangaId in libraryIds }
                .associate { it.remoteId to it.mangaId }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    val state: StateFlow<MalAccountUiState> = combine(
        mal.isLoggedInFlow.distinctUntilChanged(),
        selectedMediaFlow,
        selectedStatusFlow,
        sortOptionFlow,
        searchQueryFlow,
    ) { loggedIn, media, status, sort, query ->
        Tuple5(loggedIn, media, status, sort, query)
    }.combine(animeFeedFlow) { base, anime ->
        Pair(base, anime)
    }.combine(mangaFeedFlow) { (base, anime), manga ->
        Triple(base, anime, manga)
    }.combine(animeLibraryMap) { (base, anime, manga), animeMap ->
        Quad4(base, anime, manga, animeMap)
    }.combine(mangaLibraryMap) { quad, mangaMap ->
        val (loggedIn, media, status, sort, query) = quad.base
        val animeResolved = quad.anime.copy(
            items = quad.anime.items.map { item ->
                item.copy(localLibraryId = quad.animeMap[item.malId])
            },
        )
        val mangaResolved = quad.manga.copy(
            items = quad.manga.items.map { item ->
                item.copy(localLibraryId = mangaMap[item.malId])
            },
        )
        MalAccountUiState(
            isLoggedIn = loggedIn,
            username = mal.getDisplayUsername().ifBlank { mal.getUsername() },
            selectedMedia = media,
            selectedStatus = status,
            sortOption = sort,
            searchQuery = query,
            anime = animeResolved,
            manga = mangaResolved,
        )
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5_000),
        MalAccountUiState(isLoggedIn = mal.isLoggedIn),
    )

    private var animeLoadJob: Job? = null
    private var mangaLoadJob: Job? = null

    init {
        mal.isLoggedInFlow
            .distinctUntilChanged()
            .onEach { loggedIn ->
                if (loggedIn) {
                    loadAnimeList(force = true)
                    loadMangaList(force = true)
                } else {
                    animeLoadJob?.cancel()
                    mangaLoadJob?.cancel()
                    animeFeedFlow.value = MalMediaFeedState()
                    mangaFeedFlow.value = MalMediaFeedState()
                }
            }
            .launchIn(viewModelScope)
    }

    fun selectMedia(type: MalMediaType) {
        if (selectedMediaFlow.value == type) return
        selectedMediaFlow.value = type
        selectedStatusFlow.value = null
        if (mal.isLoggedIn) {
            when (type) {
                MalMediaType.ANIME -> if (!animeFeedFlow.value.hasLoadedOnce) loadAnimeList(force = false)
                MalMediaType.MANGA -> if (!mangaFeedFlow.value.hasLoadedOnce) loadMangaList(force = false)
            }
        }
    }

    fun selectStatus(status: String?) {
        selectedStatusFlow.value = status
    }

    fun selectSort(option: MalSortOption) {
        sortOptionFlow.value = option
    }

    fun updateSearchQuery(query: String?) {
        searchQueryFlow.value = query
    }

    fun refreshActive() {
        if (!mal.isLoggedIn) return
        when (selectedMediaFlow.value) {
            MalMediaType.ANIME -> loadAnimeList(force = true)
            MalMediaType.MANGA -> loadMangaList(force = true)
        }
    }

    private fun loadAnimeList(force: Boolean) {
        animeLoadJob = launchPagedFeed(
            existingJob = animeLoadJob,
            feed = animeFeedFlow,
            force = force,
            errorFallback = "Failed to load MAL anime list",
            fetchPage = { offset ->
                val page = mal.getUserAnimeListPage(offset = offset)
                page.data.map { it.toEntry() } to (!page.paging.next.isNullOrBlank() && page.data.isNotEmpty())
            },
        )
    }

    private fun loadMangaList(force: Boolean) {
        mangaLoadJob = launchPagedFeed(
            existingJob = mangaLoadJob,
            feed = mangaFeedFlow,
            force = force,
            errorFallback = "Failed to load MAL manga list",
            fetchPage = { offset ->
                val page = mal.getUserMangaListPage(offset = offset)
                page.data.map { it.toEntry() } to (!page.paging.next.isNullOrBlank() && page.data.isNotEmpty())
            },
        )
    }

    private fun launchPagedFeed(
        existingJob: Job?,
        feed: MutableStateFlow<MalMediaFeedState>,
        force: Boolean,
        errorFallback: String,
        fetchPage: suspend (offset: Int) -> Pair<List<MalListEntry>, Boolean>,
    ): Job? {
        if (!force && (feed.value.isInitialLoading || feed.value.isLoadingMore)) return existingJob
        existingJob?.cancel()
        return viewModelScope.launch {
            val existing = feed.value.items
            feed.value = MalMediaFeedState(
                items = existing,
                isInitialLoading = existing.isEmpty(),
                isLoadingMore = existing.isNotEmpty(),
                hasLoadedOnce = feed.value.hasLoadedOnce,
                error = null,
            )

            val accumulated = LinkedHashMap<Long, MalListEntry>()
            var offset = 0
            try {
                while (true) {
                    val (pageItems, hasNext) = fetchPage(offset)
                    pageItems.forEach { accumulated[it.malId] = it }
                    feed.value = MalMediaFeedState(
                        items = accumulated.values.toList(),
                        isInitialLoading = false,
                        isLoadingMore = hasNext,
                        hasLoadedOnce = true,
                        error = null,
                    )
                    if (!hasNext) break
                    offset += pageItems.size
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                feed.update { current ->
                    val fallbackItems = if (accumulated.isNotEmpty()) accumulated.values.toList() else current.items
                    current.copy(
                        items = fallbackItems,
                        isInitialLoading = false,
                        isLoadingMore = false,
                        error = e.message ?: errorFallback,
                    )
                }
            }
        }
    }
}

private data class Tuple5<A, B, C, D, E>(val a: A, val b: B, val c: C, val d: D, val e: E) {
    operator fun component1() = a
    operator fun component2() = b
    operator fun component3() = c
    operator fun component4() = d
    operator fun component5() = e
}

private data class Quad4<A, B, C, D>(val base: A, val anime: B, val manga: C, val animeMap: D)

private fun MALUserAnimeListItem.toEntry(): MalListEntry {
    val cover = node.covers?.large?.ifBlank { null } ?: node.covers?.medium.orEmpty()
    val st = listStatus
    return MalListEntry(
        malId = node.id,
        title = node.title,
        coverUrl = cover,
        status = st?.status.orEmpty(),
        score = st?.score ?: 0,
        progress = st?.numEpisodesWatched ?: 0L,
        total = node.numEpisodes,
        isRepeating = st?.isRewatching == true,
        mediaType = node.mediaType.replace('_', ' '),
        meanScore = node.mean,
        updatedAt = st?.updatedAt.orEmpty(),
        localLibraryId = null,
    )
}

private fun MALUserMangaListItem.toEntry(): MalListEntry {
    val cover = node.covers?.large?.ifBlank { null } ?: node.covers?.medium.orEmpty()
    val st = listStatus
    return MalListEntry(
        malId = node.id,
        title = node.title,
        coverUrl = cover,
        status = st?.status.orEmpty(),
        score = st?.score ?: 0,
        progress = st?.numChaptersRead ?: 0L,
        total = node.numChapters,
        isRepeating = st?.isRereading == true,
        mediaType = node.mediaType.replace('_', ' '),
        meanScore = node.mean,
        updatedAt = st?.updatedAt.orEmpty(),
        localLibraryId = null,
    )
}
