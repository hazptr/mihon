package eu.kanade.tachiyomi.ui.browse.source.browse

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.navigation3.runtime.result.ResultEffect
import dev.zacsweers.metrox.viewmodel.assistedMetroViewModel
import eu.kanade.presentation.browse.BrowseSourceContent
import eu.kanade.presentation.browse.MissingSourceScreen
import eu.kanade.presentation.browse.components.BrowseSourceChip
import eu.kanade.presentation.browse.components.BrowseSourceIconChip
import eu.kanade.presentation.browse.components.BrowseSourceToolbar
import eu.kanade.presentation.browse.components.RemoveMangaDialog
import eu.kanade.presentation.category.components.ChangeCategoryDialog
import eu.kanade.presentation.manga.DuplicateMangaDialog
import eu.kanade.tachiyomi.source.online.HttpSource
import eu.kanade.tachiyomi.ui.browse.source.browse.BrowseSourceViewModel.DefaultRetry
import eu.kanade.tachiyomi.ui.browse.source.browse.BrowseSourceViewModel.Event
import eu.kanade.tachiyomi.ui.browse.source.browse.BrowseSourceViewModel.Listing
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import mihon.core.navigation.CategoryRoute
import mihon.core.navigation.LocalAssistUrl
import mihon.core.navigation.LocalNavigator
import mihon.core.navigation.MangaRoute
import mihon.core.navigation.SourcePreferencesRoute
import mihon.core.navigation.WebViewRoute
import mihon.domain.savedsearch.model.SavedSearch
import mihon.feature.migration.dialog.MigrateMangaDialog
import mihon.icons.materialsymbols.MaterialSymbols
import mihon.icons.materialsymbols.rounded.FilterList
import mihon.presentation.core.util.collectAsLazyPagingItems
import tachiyomi.core.common.Constants
import tachiyomi.core.common.i18n.pluralStringResource
import tachiyomi.core.common.i18n.stringResource
import tachiyomi.domain.source.model.StubSource
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.components.material.Scaffold
import tachiyomi.presentation.core.components.material.padding
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.screens.LoadingScreen
import tachiyomi.source.local.LocalSource

@Composable
fun BrowseSourceScreen(
    sourceId: Long,
    listingQuery: String?,
) {
    val viewModel =
        assistedMetroViewModel<BrowseSourceViewModel, BrowseSourceViewModel.Factory> {
            create(sourceId = sourceId, listingQuery = listingQuery)
        }
    val state by viewModel.state.collectAsState()

    val navigator = LocalNavigator.current
    val setAssistUrl = LocalAssistUrl.current
    val navigateUp: () -> Unit = {
        when {
            !state.isUserQuery && state.toolbarQuery != null -> viewModel.setToolbarQuery(null)
            else -> navigator.pop()
        }
    }

    val source = state.source
    if (source == null) {
        LoadingScreen()
        return
    }

    if (source is StubSource) {
        MissingSourceScreen(
            source = source,
            navigateUp = navigateUp,
        )
        return
    }

    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val uriHandler = LocalUriHandler.current
    val snackbarHostState = remember { SnackbarHostState() }
    // The open sheet's, as the screen's own are behind it
    val sheetSnackbarHost = remember { mutableStateOf<SnackbarHostState?>(null) }

    val onHelpClick = { uriHandler.openUri(LocalSource.HELP_URL) }
    val onWebViewClick = f@{
        val httpSource = source as? HttpSource ?: return@f
        navigator.push(
            WebViewRoute(
                url = httpSource.getHomeUrl(),
                initialTitle = httpSource.name,
                sourceId = httpSource.id,
            ),
        )
    }

    LaunchedEffect(source) {
        setAssistUrl((source as? HttpSource)?.getHomeUrl())
    }

    LaunchedEffect(viewModel) {
        // Shown in the open sheet, and again on the screen if the sheet closes before the snackbar is done
        suspend fun showSnackbar(
            message: String,
            actionLabel: String? = null,
            duration: SnackbarDuration = SnackbarDuration.Short,
        ): SnackbarResult {
            val sheetHost = sheetSnackbarHost.value
                ?: return snackbarHostState.showSnackbar(message, actionLabel, duration = duration)
            val result = sheetHost.showSnackbar(message, actionLabel, duration = duration)
            return if (result == SnackbarResult.Dismissed && sheetSnackbarHost.value !== sheetHost) {
                snackbarHostState.showSnackbar(message, actionLabel, duration = duration)
            } else {
                result
            }
        }

        viewModel.events.collect { event ->
            when (event) {
                is Event.DefaultNotApplied -> {
                    val result = showSnackbar(
                        message = context.stringResource(
                            MR.strings.savedFilters_defaultNotApplied,
                            event.savedSearch.name,
                        ),
                        actionLabel = context.stringResource(MR.strings.action_retry),
                        duration = SnackbarDuration.Long,
                    )
                    if (result == SnackbarResult.ActionPerformed) {
                        when (val retry = event.retry) {
                            DefaultRetry.Open -> viewModel.applyDefaultFilters(event.savedSearch)
                            is DefaultRetry.Search -> viewModel.searchWithDefault(retry.query)
                            is DefaultRetry.Genre -> viewModel.searchGenre(retry.name)
                        }
                    }
                }
                is Event.FiltersNotFound -> showSnackbar(
                    context.pluralStringResource(
                        MR.plurals.savedFilters_filtersNotFound,
                        event.count,
                        event.count,
                        event.savedSearch.name,
                    ),
                )
                is Event.Saved -> showSnackbar(context.stringResource(MR.strings.savedFilters_saved, event.name))
                is Event.Duplicated -> showSnackbar(
                    context.stringResource(MR.strings.savedFilters_duplicated, event.name),
                )
                is Event.Deleted -> {
                    val name = event.savedSearch.name
                    val result = showSnackbar(
                        message = context.stringResource(MR.strings.savedFilters_deleted, name),
                        actionLabel = context.stringResource(MR.strings.action_undo),
                        duration = SnackbarDuration.Long,
                    )
                    if (result == SnackbarResult.ActionPerformed) {
                        viewModel.undoDelete(event) { attempt ->
                            if (attempt == 1) {
                                context.stringResource(MR.strings.savedFilters_restoredName, name)
                            } else {
                                context.stringResource(MR.strings.savedFilters_restoredNameNumbered, name, attempt)
                            }
                        }
                    }
                }
                Event.FiltersNotLoaded -> showSnackbar(context.stringResource(MR.strings.sourceFilterSheet_notLoaded))
                Event.SaveFailed -> showSnackbar(context.stringResource(MR.strings.savedFilters_saveFailed))
                Event.UpdateFailed -> showSnackbar(context.stringResource(MR.strings.savedFilters_updateFailed))
            }
        }
    }

    Scaffold(
        topBar = {
            Column(
                modifier = Modifier
                    .background(MaterialTheme.colorScheme.surface)
                    .pointerInput(Unit) {},
            ) {
                BrowseSourceToolbar(
                    searchQuery = state.toolbarQuery,
                    onSearchQueryChange = viewModel::setToolbarQuery,
                    source = source,
                    displayMode = viewModel.displayMode,
                    onDisplayModeChange = { viewModel.displayMode = it },
                    navigateUp = navigateUp,
                    onWebViewClick = onWebViewClick,
                    onHelpClick = onHelpClick,
                    onSettingsClick = { navigator.push(SourcePreferencesRoute(sourceId)) },
                    onSearch = viewModel::search,
                    onSavedFiltersClick = if (viewModel.filterSheet.tree?.nodes?.isNotEmpty() == true) {
                        { viewModel.setDialog(BrowseSourceViewModel.Dialog.ManageSavedFilters) }
                    } else {
                        null
                    },
                )

                BrowseSourceChips(
                    listing = state.listing,
                    listings = state.chipListings,
                    active = state.activeSavedSearch,
                    partlyRestoredIds = state.partlyRestoredIds,
                    showFilter = viewModel.filterSheet.tree?.nodes?.isNotEmpty() == true,
                    onListingClick = viewModel::setListing,
                    onSavedSearchClick = viewModel::applySavedFilters,
                    onSavedSearchLongClick = viewModel::openEditFilter,
                    onFilterClick = viewModel::openFilters,
                )

                HorizontalDivider()
            }
        },
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
    ) { paddingValues ->
        BrowseSourceContent(
            source = source,
            mangaList = viewModel.mangaPagerFlowFlow.collectAsLazyPagingItems(),
            columns = viewModel.getColumnsPreference(LocalConfiguration.current.orientation),
            displayMode = viewModel.displayMode,
            snackbarHostState = snackbarHostState,
            contentPadding = paddingValues,
            onWebViewClick = onWebViewClick,
            onHelpClick = { uriHandler.openUri(Constants.URL_HELP) },
            onLocalSourceHelpClick = onHelpClick,
            onMangaClick = { navigator.push(MangaRoute(it.id, true)) },
            onMangaLongClick = { manga ->
                scope.launch(Dispatchers.IO) {
                    val duplicates = viewModel.getDuplicateLibraryManga(manga)
                    when {
                        manga.favorite -> viewModel.setDialog(BrowseSourceViewModel.Dialog.RemoveManga(manga))
                        duplicates.isNotEmpty() -> viewModel.setDialog(
                            BrowseSourceViewModel.Dialog.AddDuplicateManga(manga, duplicates),
                        )
                        else -> viewModel.addFavorite(manga)
                    }
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                }
            },
        )
    }

    val onDismissRequest = { viewModel.setDialog(null) }
    when (val dialog = state.dialog) {
        is BrowseSourceViewModel.Dialog.Filter -> {
            SourceFilterDialog(
                state = viewModel.filterSheet,
                filterAlwaysChanges = state.filterAlwaysChanges,
                onDismissRequest = onDismissRequest,
                onReset = viewModel::resetFilters,
                onFilter = viewModel::applySheetFilters,
                savedFilters = SavedFiltersUi(
                    savedSearches = state.savedSearches,
                    sheetQuery = state.sheetQuery,
                    onSaveToSelected = viewModel::saveToSelected,
                    onSaveAsNew = viewModel::saveAsNew,
                    onDuplicate = viewModel::duplicateSelected,
                ),
                snackbarHostState = rememberSheetSnackbarHost(sheetSnackbarHost),
            )
        }
        is BrowseSourceViewModel.Dialog.ManageSavedFilters -> {
            SavedFiltersSheet(
                listings = state.listings,
                savedSearches = state.savedSearches,
                partlyRestoredIds = state.partlyRestoredIds,
                onDismissRequest = onDismissRequest,
                onReorder = viewModel::reorderListings,
                onEdit = viewModel::openEditFilter,
                onSetHidden = viewModel::setSavedFiltersHidden,
                onSetDefault = viewModel::setDefaultFilters,
                onRename = viewModel::renameSavedFilters,
                onDelete = viewModel::deleteSavedFilters,
                snackbarHostState = rememberSheetSnackbarHost(sheetSnackbarHost),
            )
        }
        is BrowseSourceViewModel.Dialog.AddDuplicateManga -> {
            DuplicateMangaDialog(
                duplicates = dialog.duplicates,
                onDismissRequest = onDismissRequest,
                onConfirm = { viewModel.addFavorite(dialog.manga) },
                onOpenManga = { navigator.push(MangaRoute(it.id)) },
                onMigrate = { viewModel.setDialog(BrowseSourceViewModel.Dialog.Migrate(dialog.manga, it)) },
            )
        }

        is BrowseSourceViewModel.Dialog.Migrate -> {
            MigrateMangaDialog(
                current = dialog.current,
                target = dialog.target,
                // Initiated from the context of [dialog.target] so we show [dialog.current].
                onClickTitle = { navigator.push(MangaRoute(dialog.current.id)) },
                onDismissRequest = onDismissRequest,
            )
        }
        is BrowseSourceViewModel.Dialog.RemoveManga -> {
            RemoveMangaDialog(
                onDismissRequest = onDismissRequest,
                onConfirm = {
                    viewModel.changeMangaFavorite(dialog.manga)
                },
                mangaToRemove = dialog.manga,
            )
        }
        is BrowseSourceViewModel.Dialog.ChangeMangaCategory -> {
            ChangeCategoryDialog(
                initialSelection = dialog.initialSelection,
                onDismissRequest = onDismissRequest,
                onEditCategories = { navigator.push(CategoryRoute) },
                onConfirm = { include, _ ->
                    viewModel.changeMangaFavorite(dialog.manga)
                    viewModel.moveMangaToCategories(dialog.manga, include)
                },
            )
        }
        else -> {}
    }

    ResultEffect<BrowseSearchEvent> {
        if (it.genre) viewModel.searchGenre(it.query) else viewModel.search(it.query)
    }
}

data class BrowseSearchEvent(val query: String, val genre: Boolean = false)

/**
 * A snackbar host for a sheet, set as [current] while the sheet is open. Closing the sheet dismisses its snackbar.
 */
@Composable
private fun rememberSheetSnackbarHost(current: MutableState<SnackbarHostState?>): SnackbarHostState {
    val host = remember { SnackbarHostState() }
    DisposableEffect(host) {
        current.value = host
        onDispose {
            if (current.value === host) current.value = null
            host.currentSnackbarData?.dismiss()
        }
    }
    return host
}

/**
 * What the screen lists: scrolling listing chips, faded at the edges they scroll past, then the Filter button.
 */
@Composable
private fun BrowseSourceChips(
    listing: Listing,
    listings: List<BrowseListing>,
    active: SavedSearch?,
    partlyRestoredIds: Set<Long>,
    showFilter: Boolean,
    onListingClick: (Listing) -> Unit,
    onSavedSearchClick: (SavedSearch) -> Unit,
    onSavedSearchLongClick: (SavedSearch) -> Unit,
    onFilterClick: () -> Unit,
) {
    val listState = rememberLazyListState()
    val background = MaterialTheme.colorScheme.surface
    val density = LocalDensity.current
    val edgePadding = MaterialTheme.padding.small
    val selectedIndex = listings.indexOfFirst { it.isSelected(listing, active) }.takeIf { it >= 0 }
    LaunchedEffect(selectedIndex, listings) {
        val index = selectedIndex ?: return@LaunchedEffect
        // Waits for the chips to be laid out, then scrolls only as far as brings the selected one clear of the fades
        val layout = snapshotFlow { listState.layoutInfo }.first { it.totalItemsCount == listings.size }
        val fade = with(density) { FADE_WIDTH.toPx() }
        val item = layout.visibleItemsInfo.find { it.index == index }
        if (item == null) {
            listState.animateScrollToItem(index)
            return@LaunchedEffect
        }
        val start = item.offset - layout.viewportStartOffset - fade
        val end = item.offset + item.size - (layout.viewportEndOffset - fade)
        when {
            start < 0 && listState.canScrollBackward -> listState.animateScrollBy(start)
            end > 0 && listState.canScrollForward -> listState.animateScrollBy(end)
        }
    }
    Row(
        modifier = Modifier.padding(end = edgePadding, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        LazyRow(
            state = listState,
            modifier = Modifier
                .weight(1f)
                .drawWithContent {
                    drawContent()
                    val width = FADE_WIDTH.toPx()
                    if (listState.canScrollBackward) {
                        drawRect(
                            brush = Brush.horizontalGradient(
                                colors = listOf(background, Color.Transparent),
                                startX = 0f,
                                endX = width,
                            ),
                            size = Size(width, size.height),
                        )
                    }
                    if (listState.canScrollForward) {
                        drawRect(
                            brush = Brush.horizontalGradient(
                                colors = listOf(Color.Transparent, background),
                                startX = size.width - width,
                                endX = size.width,
                            ),
                            topLeft = Offset(size.width - width, 0f),
                        )
                    }
                },
            contentPadding = PaddingValues(horizontal = edgePadding),
            horizontalArrangement = Arrangement.spacedBy(MaterialTheme.padding.small),
        ) {
            items(
                items = listings,
                key = {
                    when (it) {
                        is BrowseListing.Saved -> it.savedSearch.id
                        else -> it.toString()
                    }
                },
            ) { item ->
                val savedSearch = (item as? BrowseListing.Saved)?.savedSearch
                BrowseSourceChip(
                    selected = item.isSelected(listing, active),
                    onClick = {
                        when (item) {
                            BrowseListing.Popular -> onListingClick(Listing.Popular)
                            BrowseListing.Latest -> onListingClick(Listing.Latest)
                            is BrowseListing.Saved -> onSavedSearchClick(item.savedSearch)
                        }
                    },
                    icon = item.icon,
                    label = item.label,
                    maxLabelWidth = if (savedSearch != null) 160.dp else Dp.Unspecified,
                    onLongClick = savedSearch?.let { { onSavedSearchLongClick(it) } },
                    onLongClickLabel = stringResource(MR.strings.savedFilters_editFilter),
                    stateDescription = stringResource(MR.strings.label_default).takeIf {
                        savedSearch?.isDefault == true
                    },
                    warning = stringResource(MR.strings.savedFilters_partlyApplied).takeIf {
                        savedSearch != null && savedSearch.id in partlyRestoredIds
                    },
                )
            }
        }
        if (showFilter) {
            val adjusting = listing is Listing.Search && active == null
            BrowseSourceIconChip(
                selected = adjusting,
                onClick = onFilterClick,
                icon = MaterialSymbols.Rounded.FilterList,
                contentDescription = stringResource(MR.strings.action_filter),
                onClickLabel = stringResource(
                    if (adjusting) MR.strings.savedFilters_adjustFilters else MR.strings.savedFilters_newFilter,
                ),
            )
        }
    }
}
private fun BrowseListing.isSelected(listing: Listing, active: SavedSearch?): Boolean = when (this) {
    BrowseListing.Popular -> listing == Listing.Popular
    BrowseListing.Latest -> listing == Listing.Latest
    is BrowseListing.Saved -> savedSearch.id == active?.id
}

private val FADE_WIDTH = 24.dp
