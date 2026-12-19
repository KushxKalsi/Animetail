package eu.kanade.tachiyomi.ui.malaccount

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material.icons.outlined.OpenInBrowser
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.SwapVert
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.zacsweers.metrox.viewmodel.metroViewModel
import eu.kanade.presentation.components.AppBarTitle
import eu.kanade.presentation.components.SearchToolbar
import eu.kanade.presentation.entries.components.ItemCover
import eu.kanade.tachiyomi.data.track.myanimelist.MyAnimeListApi
import eu.kanade.tachiyomi.util.system.openInBrowser
import mihon.core.navigation.AnimeRoute
import mihon.core.navigation.GlobalAnimeSearchRoute
import mihon.core.navigation.GlobalMangaSearchRoute
import mihon.core.navigation.LocalNavigator
import mihon.core.navigation.MangaRoute
import mihon.core.navigation.WebViewRoute
import mihon.icons.materialsymbols.MaterialSymbols
import mihon.icons.materialsymbols.rounded.Check
import mihon.icons.materialsymbols.rounded.Refresh
import tachiyomi.i18n.tail.TLMR
import tachiyomi.presentation.core.components.material.PullRefresh
import tachiyomi.presentation.core.components.material.Scaffold
import tachiyomi.presentation.core.components.material.TabText
import tachiyomi.presentation.core.components.material.padding
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.screens.EmptyScreen
import tachiyomi.presentation.core.screens.EmptyScreenAction
import tachiyomi.presentation.core.screens.LoadingScreen

@Composable
fun MalAccountScreen() {
    val navigator = LocalNavigator.current
    val context = LocalContext.current
    val viewModel = metroViewModel<MalAccountViewModel>()
    val state by viewModel.state.collectAsStateWithLifecycle()
    var showSortMenu by remember { mutableStateOf(false) }

    val activeFeed = when (state.selectedMedia) {
        MalMediaType.ANIME -> state.anime
        MalMediaType.MANGA -> state.manga
    }

    val statusFilters = remember(state.selectedMedia, activeFeed.items) {
        buildStatusFilters(state.selectedMedia, activeFeed.items)
    }

    val filteredItems = remember(
        activeFeed.items,
        state.selectedStatus,
        state.searchQuery,
        state.sortOption,
    ) {
        filterAndSortMalItems(
            items = activeFeed.items,
            selectedStatus = state.selectedStatus,
            searchQuery = state.searchQuery,
            sortOption = state.sortOption,
        )
    }

    Scaffold(
        topBar = { scrollBehavior ->
            SearchToolbar(
                searchQuery = state.searchQuery,
                onChangeSearchQuery = viewModel::updateSearchQuery,
                navigateUp = navigator::pop,
                searchEnabled = state.isLoggedIn,
                titleContent = {
                    val subtitle = buildHeaderSubtitle(state, activeFeed)
                    AppBarTitle(
                        title = stringResource(TLMR.strings.label_mal_account),
                        subtitle = subtitle,
                    )
                },
                actions = {
                    if (state.isLoggedIn) {
                        Box {
                            IconButton(onClick = { showSortMenu = true }) {
                                Icon(
                                    imageVector = Icons.Outlined.SwapVert,
                                    contentDescription = stringResource(TLMR.strings.mal_sort_updated),
                                )
                            }
                            DropdownMenu(
                                expanded = showSortMenu,
                                onDismissRequest = { showSortMenu = false },
                            ) {
                                MalSortOption.entries.forEach { option ->
                                    DropdownMenuItem(
                                        text = { Text(stringResource(option.labelRes())) },
                                        trailingIcon = {
                                            if (state.sortOption == option) {
                                                Icon(
                                                    imageVector = MaterialSymbols.Rounded.Check,
                                                    contentDescription = null,
                                                )
                                            }
                                        },
                                        onClick = {
                                            viewModel.selectSort(option)
                                            showSortMenu = false
                                        },
                                    )
                                }
                            }
                        }

                        IconButton(onClick = viewModel::refreshActive) {
                            Icon(
                                imageVector = MaterialSymbols.Rounded.Refresh,
                                contentDescription = stringResource(TLMR.strings.mal_retry),
                            )
                        }
                    }
                },
                scrollBehavior = scrollBehavior,
            )
        },
    ) { contentPadding ->
        if (!state.isLoggedIn) {
            EmptyScreen(
                stringRes = TLMR.strings.mal_login_required,
                modifier = Modifier.padding(contentPadding),
                actions = listOf(
                    EmptyScreenAction(
                        stringRes = TLMR.strings.mal_login_action,
                        icon = Icons.Outlined.AccountCircle,
                        onClick = {
                            context.openInBrowser(MyAnimeListApi.authUrl(), forceDefaultBrowser = true)
                        },
                    ),
                ),
            )
            return@Scaffold
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(contentPadding),
        ) {
            PrimaryTabRow(selectedTabIndex = state.selectedMedia.ordinal) {
                Tab(
                    selected = state.selectedMedia == MalMediaType.ANIME,
                    onClick = { viewModel.selectMedia(MalMediaType.ANIME) },
                    text = {
                        TabText(
                            text = stringResource(TLMR.strings.mal_tab_anime),
                            badgeCount = state.anime.items.size.takeIf { it > 0 },
                        )
                    },
                )
                Tab(
                    selected = state.selectedMedia == MalMediaType.MANGA,
                    onClick = { viewModel.selectMedia(MalMediaType.MANGA) },
                    text = {
                        TabText(
                            text = stringResource(TLMR.strings.mal_tab_manga),
                            badgeCount = state.manga.items.size.takeIf { it > 0 },
                        )
                    },
                )
            }

            if (activeFeed.isInitialLoading || activeFeed.isLoadingMore) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }

            if (statusFilters.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(
                            horizontal = MaterialTheme.padding.medium,
                            vertical = MaterialTheme.padding.small,
                        ),
                    horizontalArrangement = Arrangement.spacedBy(MaterialTheme.padding.small),
                ) {
                    statusFilters.forEach { (statusKey, count) ->
                        FilterChip(
                            selected = state.selectedStatus == statusKey,
                            onClick = { viewModel.selectStatus(statusKey) },
                            label = {
                                val label = statusLabel(statusKey)
                                Text("$label ($count)")
                            },
                        )
                    }
                }
            }

            val errorMsg = activeFeed.error
            if (!errorMsg.isNullOrBlank() && activeFeed.items.isNotEmpty()) {
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(
                                horizontal = MaterialTheme.padding.medium,
                                vertical = MaterialTheme.padding.extraSmall,
                            ),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = errorMsg,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.weight(1f),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        TextButton(onClick = viewModel::refreshActive) {
                            Text(stringResource(TLMR.strings.mal_retry))
                        }
                    }
                }
            }

            when {
                activeFeed.isInitialLoading && activeFeed.items.isEmpty() -> {
                    LoadingScreen(Modifier.fillMaxSize())
                }

                !errorMsg.isNullOrBlank() && activeFeed.items.isEmpty() -> {
                    EmptyScreen(
                        message = errorMsg,
                        modifier = Modifier.fillMaxSize(),
                        actions = listOf(
                            EmptyScreenAction(
                                stringRes = TLMR.strings.mal_retry,
                                icon = MaterialSymbols.Rounded.Refresh,
                                onClick = viewModel::refreshActive,
                            ),
                        ),
                    )
                }

                filteredItems.isEmpty() -> {
                    EmptyScreen(
                        stringRes = TLMR.strings.mal_empty_list,
                        modifier = Modifier.fillMaxSize(),
                    )
                }

                else -> {
                    PullRefresh(
                        refreshing = activeFeed.isLoadingMore && activeFeed.items.isNotEmpty(),
                        enabled = true,
                        onRefresh = viewModel::refreshActive,
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(bottom = MaterialTheme.padding.medium),
                        ) {
                            items(
                                items = filteredItems,
                                key = { "${state.selectedMedia.name}-${it.malId}" },
                            ) { entry ->
                                MalAccountEntryRow(
                                    entry = entry,
                                    mediaType = state.selectedMedia,
                                    onPrimaryClick = {
                                        val localId = entry.localLibraryId
                                        if (localId != null) {
                                            navigator.push(
                                                when (state.selectedMedia) {
                                                    MalMediaType.ANIME -> AnimeRoute(localId)
                                                    MalMediaType.MANGA -> MangaRoute(localId)
                                                },
                                            )
                                        } else {
                                            navigator.push(
                                                when (state.selectedMedia) {
                                                    MalMediaType.ANIME -> GlobalAnimeSearchRoute(entry.title)
                                                    MalMediaType.MANGA -> GlobalMangaSearchRoute(entry.title)
                                                },
                                            )
                                        }
                                    },
                                    onSearchExtensionsClick = {
                                        navigator.push(
                                            when (state.selectedMedia) {
                                                MalMediaType.ANIME -> GlobalAnimeSearchRoute(entry.title)
                                                MalMediaType.MANGA -> GlobalMangaSearchRoute(entry.title)
                                            },
                                        )
                                    },
                                    onOpenWebClick = {
                                        val path = when (state.selectedMedia) {
                                            MalMediaType.ANIME -> "anime"
                                            MalMediaType.MANGA -> "manga"
                                        }
                                        navigator.push(
                                            WebViewRoute(
                                                url = "https://myanimelist.net/$path/${entry.malId}",
                                                initialTitle = entry.title,
                                            ),
                                        )
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MalAccountEntryRow(
    entry: MalListEntry,
    mediaType: MalMediaType,
    onPrimaryClick: () -> Unit,
    onSearchExtensionsClick: () -> Unit,
    onOpenWebClick: () -> Unit,
) {
    val unitLabel = when (mediaType) {
        MalMediaType.ANIME -> "ep"
        MalMediaType.MANGA -> "ch"
    }
    val totalStr = if (entry.total > 0) entry.total.toString() else "?"
    val statusText = statusLabel(entry.status.ifBlank { null })
    val scorePart = if (entry.score > 0) " • ★ ${entry.score}/10" else ""
    val repeatPart = if (entry.isRepeating) {
        if (mediaType == MalMediaType.ANIME) " • Rewatching" else " • Rereading"
    } else {
        ""
    }
    val typePart = if (entry.mediaType.isNotBlank()) " • ${entry.mediaType.uppercase()}" else ""

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onPrimaryClick)
            .padding(
                horizontal = MaterialTheme.padding.medium,
                vertical = MaterialTheme.padding.small,
            ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ItemCover.Book(
            data = entry.coverUrl.ifBlank { null },
            modifier = Modifier.height(78.dp),
            onClick = onPrimaryClick,
        )

        Spacer(modifier = Modifier.width(MaterialTheme.padding.medium))

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Text(
                text = entry.title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )

            Text(
                text = "$statusText$repeatPart$typePart",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )

            Text(
                text = "${entry.progress} / $totalStr $unitLabel$scorePart",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )

            if (entry.localLibraryId != null) {
                Surface(
                    shape = MaterialTheme.shapes.extraSmall,
                    color = MaterialTheme.colorScheme.secondaryContainer,
                ) {
                    Text(
                        text = stringResource(TLMR.strings.mal_in_library),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                    )
                }
            }
        }

        IconButton(
            onClick = onSearchExtensionsClick,
            modifier = Modifier.size(36.dp),
        ) {
            Icon(
                imageVector = Icons.Outlined.Search,
                contentDescription = stringResource(TLMR.strings.mal_search_extensions),
                modifier = Modifier.size(20.dp),
            )
        }

        IconButton(
            onClick = onOpenWebClick,
            modifier = Modifier.size(36.dp),
        ) {
            Icon(
                imageVector = Icons.Outlined.OpenInBrowser,
                contentDescription = stringResource(TLMR.strings.mal_open_web),
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

@Composable
private fun buildHeaderSubtitle(
    state: MalAccountUiState,
    activeFeed: MalMediaFeedState,
): String? {
    if (!state.isLoggedIn) return null
    val userPrefix = if (state.username.isNotBlank()) "@${state.username} · " else ""
    return when {
        activeFeed.isLoadingMore -> userPrefix + stringResource(TLMR.strings.mal_loading_more, activeFeed.items.size)
        activeFeed.hasLoadedOnce -> userPrefix + stringResource(TLMR.strings.mal_total_loaded, activeFeed.items.size)
        else -> state.username.takeIf { it.isNotBlank() }?.let { "@$it" }
    }
}

@Composable
private fun statusLabel(statusKey: String?): String = when (statusKey) {
    null -> stringResource(TLMR.strings.mal_status_all)
    "watching" -> stringResource(TLMR.strings.mal_status_watching)
    "reading" -> stringResource(TLMR.strings.mal_status_reading)
    "completed" -> stringResource(TLMR.strings.mal_status_completed)
    "on_hold" -> stringResource(TLMR.strings.mal_status_on_hold)
    "dropped" -> stringResource(TLMR.strings.mal_status_dropped)
    "plan_to_watch" -> stringResource(TLMR.strings.mal_status_plan_to_watch)
    "plan_to_read" -> stringResource(TLMR.strings.mal_status_plan_to_read)
    else -> statusKey.replace('_', ' ')
}

private fun MalSortOption.labelRes() = when (this) {
    MalSortOption.UPDATED -> TLMR.strings.mal_sort_updated
    MalSortOption.TITLE -> TLMR.strings.mal_sort_title
    MalSortOption.SCORE -> TLMR.strings.mal_sort_score
    MalSortOption.PROGRESS -> TLMR.strings.mal_sort_progress
}

private fun buildStatusFilters(
    mediaType: MalMediaType,
    items: List<MalListEntry>,
): List<Pair<String?, Int>> {
    if (items.isEmpty()) return emptyList()
    val counts = items.groupingBy { it.status }.eachCount()
    val orderedStatuses = when (mediaType) {
        MalMediaType.ANIME -> listOf("watching", "completed", "on_hold", "dropped", "plan_to_watch")
        MalMediaType.MANGA -> listOf("reading", "completed", "on_hold", "dropped", "plan_to_read")
    }
    return buildList {
        add(null to items.size)
        orderedStatuses.forEach { key ->
            add(key to (counts[key] ?: 0))
        }
    }
}

private fun filterAndSortMalItems(
    items: List<MalListEntry>,
    selectedStatus: String?,
    searchQuery: String?,
    sortOption: MalSortOption,
): List<MalListEntry> {
    val q = searchQuery?.trim().orEmpty()
    val filtered = items.asSequence()
        .filter { selectedStatus == null || it.status == selectedStatus }
        .filter { q.isBlank() || it.title.contains(q, ignoreCase = true) }
        .toList()

    return when (sortOption) {
        MalSortOption.UPDATED -> filtered.sortedByDescending { it.updatedAt }

        MalSortOption.TITLE -> filtered.sortedBy { it.title.lowercase() }

        MalSortOption.SCORE -> filtered.sortedWith(
            compareByDescending<MalListEntry> { it.score }
                .thenByDescending { it.meanScore }
                .thenBy { it.title.lowercase() },
        )

        MalSortOption.PROGRESS -> filtered.sortedWith(
            compareByDescending<MalListEntry> { it.progress }
                .thenBy { it.title.lowercase() },
        )
    }
}
