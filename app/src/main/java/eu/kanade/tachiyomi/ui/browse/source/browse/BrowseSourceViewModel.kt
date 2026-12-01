package eu.kanade.tachiyomi.ui.browse.source.browse

import android.content.res.Configuration
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.cachedIn
import androidx.paging.filter
import androidx.paging.map
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Assisted
import dev.zacsweers.metro.AssistedFactory
import dev.zacsweers.metro.AssistedInject
import dev.zacsweers.metro.ContributesIntoMap
import dev.zacsweers.metrox.viewmodel.ManualViewModelAssistedFactory
import dev.zacsweers.metrox.viewmodel.ManualViewModelAssistedFactoryKey
import eu.kanade.core.preference.asState
import eu.kanade.domain.manga.interactor.UpdateManga
import eu.kanade.domain.source.interactor.GetIncognitoState
import eu.kanade.domain.source.service.SourcePreferences
import eu.kanade.domain.track.interactor.AddTracks
import eu.kanade.tachiyomi.data.cache.CoverCache
import eu.kanade.tachiyomi.source.Source
import eu.kanade.tachiyomi.source.model.FilterList
import eu.kanade.tachiyomi.util.removeCovers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.WhileSubscribed
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import logcat.LogPriority
import mihon.core.metro.AppCoroutineScope
import mihon.domain.savedsearch.interactor.DeleteSavedSearch
import mihon.domain.savedsearch.interactor.GetSavedSearches
import mihon.domain.savedsearch.interactor.InsertSavedSearch
import mihon.domain.savedsearch.interactor.RenameSavedSearch
import mihon.domain.savedsearch.interactor.ReorderSavedSearches
import mihon.domain.savedsearch.interactor.SetDefaultSavedSearch
import mihon.domain.savedsearch.interactor.SetSavedSearchHidden
import mihon.domain.savedsearch.interactor.UndoDeleteSavedSearch
import mihon.domain.savedsearch.interactor.UpdateSavedSearch
import mihon.domain.savedsearch.model.ListingOrder
import mihon.domain.savedsearch.model.SavedFilter
import mihon.domain.savedsearch.model.SavedFilters
import mihon.domain.savedsearch.model.SavedSearch
import tachiyomi.core.common.preference.CheckboxState
import tachiyomi.core.common.preference.mapAsCheckboxState
import tachiyomi.core.common.util.system.logcat
import tachiyomi.domain.category.interactor.GetCategories
import tachiyomi.domain.category.interactor.SetMangaCategories
import tachiyomi.domain.category.model.Category
import tachiyomi.domain.chapter.interactor.SetMangaDefaultChapterFlags
import tachiyomi.domain.library.service.LibraryPreferences
import tachiyomi.domain.manga.interactor.GetDuplicateLibraryManga
import tachiyomi.domain.manga.interactor.GetManga
import tachiyomi.domain.manga.model.Manga
import tachiyomi.domain.manga.model.MangaUpdate
import tachiyomi.domain.manga.model.MangaWithChapterCount
import tachiyomi.domain.source.interactor.GetRemoteManga
import tachiyomi.domain.source.model.StubSource
import tachiyomi.domain.source.service.SourceManager
import kotlin.time.Clock
import kotlin.time.Duration.Companion.seconds
import eu.kanade.tachiyomi.source.model.Filter as SourceModelFilter

@AssistedInject
class BrowseSourceViewModel(
    @Assisted private val sourceId: Long,
    @Assisted listingQuery: String?,
    @AppCoroutineScope private val appScope: CoroutineScope,
    private val sourceManager: SourceManager,
    sourcePreferences: SourcePreferences,
    private val libraryPreferences: LibraryPreferences,
    private val coverCache: CoverCache,
    private val getRemoteManga: GetRemoteManga,
    private val getDuplicateLibraryManga: GetDuplicateLibraryManga,
    private val getCategories: GetCategories,
    private val setMangaCategories: SetMangaCategories,
    private val setMangaDefaultChapterFlags: SetMangaDefaultChapterFlags,
    private val getManga: GetManga,
    private val updateManga: UpdateManga,
    private val addTracks: AddTracks,
    private val getSavedSearches: GetSavedSearches,
    private val insertSavedSearch: InsertSavedSearch,
    private val updateSavedSearch: UpdateSavedSearch,
    private val renameSavedSearch: RenameSavedSearch,
    private val setDefaultSavedSearch: SetDefaultSavedSearch,
    private val deleteSavedSearch: DeleteSavedSearch,
    private val undoDeleteSavedSearch: UndoDeleteSavedSearch,
    private val reorderSavedSearches: ReorderSavedSearches,
    private val setSavedSearchHidden: SetSavedSearchHidden,
    getIncognitoState: GetIncognitoState,
) : ViewModel() {

    val state: StateFlow<BrowseSourceViewModel.State>
        field = MutableStateFlow<BrowseSourceViewModel.State>(State(Listing.valueOf(listingQuery)))

    @AssistedFactory
    @ManualViewModelAssistedFactoryKey
    @ContributesIntoMap(AppScope::class)
    interface Factory : ManualViewModelAssistedFactory {
        fun create(sourceId: Long, listingQuery: String?): BrowseSourceViewModel
    }

    var displayMode by sourcePreferences.sourceDisplayMode.asState(viewModelScope)

    private val loadedSource = viewModelScope.async(Dispatchers.IO) { sourceManager.getOrStub(sourceId) }

    val filterSheet = FilterSheetState(Dispatchers.IO) { loadedSource.await().getFilterList() }

    private var filterJob: Job? = null

    private val writeMutex = Mutex()

    private val _events = Channel<Event>(Channel.UNLIMITED)
    val events = _events.receiveAsFlow()

    init {
        launchFilters {
            val source = loadedSource.await()
            val listing = state.value.listing
            // Opening the source on Popular starts from its default filters, as does a search it opens with
            val default = if (listing != Listing.Latest && source !is StubSource) awaitDefault() else null
            val loaded = filterSheet.loadDefault(default, showBusy = false)
            if (loaded == null) _events.send(Event.FiltersNotLoaded)
            val tree = loaded?.first
            val restored = loaded?.second == true
            val search = listing as? Listing.Search
            state.update {
                val withSource = it.copy(source = source)
                when {
                    tree == null -> withSource
                    search != null -> withSource.searching(SearchContent(search.query, tree.saved()), tree)
                    restored -> withSource.searching(SearchContent(default!!.query, tree.saved()), tree, default.id)
                    else -> withSource
                }
            }
            tree?.let(::showFilters)
            if (default != null && tree != null) recordRestore(default.id, restored)
            if (default != null && !restored) {
                val retry = if (search != null) DefaultRetry.Search(search.query) else DefaultRetry.Open
                _events.send(Event.DefaultNotApplied(default, retry))
            }
        }
        viewModelScope.launch {
            val source = loadedSource.await()
            if (!getIncognitoState.await(source.id)) {
                sourcePreferences.lastUsedSource.set(source.id)
            }
        }
        viewModelScope.launch {
            getSavedSearches.subscribe(sourceId).collect { savedSearches ->
                state.update { it.copy(savedSearches = savedSearches) }
                filterSheet.onSavedSearchesChanged(savedSearches)
            }
        }
        viewModelScope.launch {
            getSavedSearches.subscribeListingOrder(sourceId).collect { order ->
                state.update { it.copy(listingOrder = order) }
            }
        }
    }

    /**
     * Flow of Pager flow tied to [State.listing]
     */
    private val hideInLibraryItems = sourcePreferences.hideInLibraryItems.get()
    val mangaPagerFlowFlow = state.map { it.source to it.listing }
        .filter { (source, _) -> source != null }
        .map { (_, listing) -> listing }
        .distinctUntilChanged()
        .map { listing ->
            Pager(PagingConfig(pageSize = 25)) {
                getRemoteManga(sourceId, listing.query ?: "", listing.filters)
            }.flow.map { pagingData ->
                pagingData.map { manga ->
                    getManga.subscribe(manga.url, manga.source)
                        .map { it ?: manga }
                        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5.seconds), manga)
                }
                    .filter { !hideInLibraryItems || !it.value.favorite }
            }
                .cachedIn(viewModelScope)
        }
        .stateIn(viewModelScope, SharingStarted.Lazily, emptyFlow())

    fun getColumnsPreference(orientation: Int): GridCells {
        val isLandscape = orientation == Configuration.ORIENTATION_LANDSCAPE
        val columns = if (isLandscape) {
            libraryPreferences.landscapeColumns
        } else {
            libraryPreferences.portraitColumns
        }.get()
        return if (columns == 0) GridCells.Adaptive(128.dp) else GridCells.Fixed(columns)
    }

    /**
     * Runs [block], which gets filter lists from the source, in place of any such work still running.
     */
    private fun launchFilters(block: suspend () -> Unit) {
        filterJob?.cancel()
        filterJob = viewModelScope.launch { block() }
    }

    /**
     * A fresh list from the source, or null after telling the user it failed.
     */
    private suspend fun loadFilters(showBusy: Boolean = true): FilterTree? {
        val tree = filterSheet.load(showBusy)
        if (tree == null) _events.send(Event.FiltersNotLoaded)
        return tree
    }

    private fun showFilters(tree: FilterTree) {
        filterSheet.show(tree, state.value.applied?.filters.orEmpty())
    }

    /**
     * Searches with [query] and the filters of [tree], which the sheet then shows.
     *
     * @param savedId the saved filters searched with, if the search is theirs exactly.
     * @param withinId the saved filters the search was started from, which later searches stay within.
     */
    private fun searchWith(query: String?, tree: FilterTree, savedId: Long? = null, withinId: Long? = savedId) {
        val content = SearchContent(query, tree.saved())
        state.update { it.searching(content, tree, savedId, withinId) }
        showFilters(tree)
    }

    private fun State.searching(
        content: SearchContent,
        tree: FilterTree,
        savedId: Long? = null,
        withinId: Long? = savedId,
    ) = copy(
        listing = Listing.Search(content.query, tree.filters),
        toolbarQuery = content.query,
        applied = content,
        appliedSavedId = savedId,
        withinSavedId = withinId,
        loadedQuery = null,
    )

    /**
     * Puts the source's defaults into the sheet.
     */
    fun resetFilters() {
        launchFilters { loadFilters()?.let(::showFilters) }
    }

    /**
     * Searches with [savedSearch].
     */
    fun applySavedFilters(savedSearch: SavedSearch) {
        if (filterSheet.busy) return
        launchFilters {
            val tree = loadFilters() ?: return@launchFilters
            val unmatched = tree.restore(savedSearch.filters)
            recordRestore(savedSearch.id, unmatched == 0)
            searchWith(savedSearch.query, tree, savedSearch.id)
            if (unmatched > 0) _events.send(Event.FiltersNotFound(savedSearch, unmatched))
        }
    }

    fun setListing(listing: Listing) {
        state.update {
            it.copy(listing = listing, toolbarQuery = null, applied = null, appliedSavedId = null, withinSavedId = null)
        }
        resetFilters()
    }

    /**
     * Searches with [query], or the current query when null, within the saved filters the current search was started
     * from, else with the current search's filters, else from the source's default saved filters.
     */
    fun search(query: String? = null) {
        val listing = state.value.listing
        val newQuery = query ?: (listing as? Listing.Search)?.query
        val within = state.value.withinSavedSearch
        when {
            within != null -> launchFilters {
                val tree = loadFilters() ?: return@launchFilters
                recordRestore(within.id, tree.restore(within.filters) == 0)
                val content = SearchContent(newQuery, tree.saved())
                searchWith(newQuery, tree, savedId = within.id.takeIf { content.matches(within) }, withinId = within.id)
            }
            listing is Listing.Search -> searchWithCurrentFilters(listing, newQuery)
            else -> searchWithDefault(newQuery)
        }
    }

    private fun searchWithCurrentFilters(listing: Listing.Search, query: String?) {
        val tree = filterSheet.tree
        // The sheet changes the filters of a search it ran in place, so the search now runs with its values
        if (tree != null && tree.filters === listing.filters) {
            searchWith(query, tree)
        } else {
            state.update {
                it.copy(
                    listing = listing.copy(query = query),
                    toolbarQuery = query,
                    applied = SearchContent(query, it.applied?.filters.orEmpty()),
                    appliedSavedId = null,
                )
            }
        }
    }

    fun searchGenre(genreName: String) {
        launchFilters {
            val default = awaitDefault()
            val (tree, restored) = loadDefault(default) ?: return@launchFilters
            val genreExists = selectGenre(tree.filters, genreName)
            tree.readFilters()
            searchWith(if (genreExists) null else genreName, tree)
            if (default != null && !restored) {
                _events.send(Event.DefaultNotApplied(default, DefaultRetry.Genre(genreName)))
            }
        }
    }

    private fun selectGenre(filters: FilterList, genreName: String): Boolean {
        for (sourceFilter in filters) {
            if (sourceFilter is SourceModelFilter.Group<*>) {
                for (filter in sourceFilter.state) {
                    if (filter is SourceModelFilter<*> && filter.name.equals(genreName, true)) {
                        when (filter) {
                            is SourceModelFilter.TriState -> filter.state = 1
                            is SourceModelFilter.CheckBox -> filter.state = true
                            else -> {}
                        }
                        return true
                    }
                }
            } else if (sourceFilter is SourceModelFilter.Select<*>) {
                val index = sourceFilter.values.filterIsInstance<String>()
                    .indexOfFirst { it.equals(genreName, true) }

                if (index != -1) {
                    sourceFilter.state = index
                    return true
                }
            }
        }
        return false
    }

    /**
     * Searches with the sheet's filters.
     */
    fun applySheetFilters() {
        val tree = filterSheet.tree ?: return
        val query = state.value.sheetQuery
        searchWith(query, tree, filterSheet.selected?.id?.takeIf { !filterSheet.isModified(query) })
    }

    /**
     * Searches with [savedSearch], the source's default, only if it can be applied whole.
     */
    fun applyDefaultFilters(savedSearch: SavedSearch) {
        launchFilters {
            val (tree, restored) = loadDefault(savedSearch) ?: return@launchFilters
            if (!restored) {
                _events.send(Event.DefaultNotApplied(savedSearch, DefaultRetry.Open))
                return@launchFilters
            }
            searchWith(savedSearch.query, tree, savedSearch.id)
        }
    }

    /**
     * Searches with [query] and the source's default filters, or its own defaults when the default doesn't apply.
     */
    fun searchWithDefault(query: String?) {
        launchFilters {
            val default = awaitDefault()
            val (tree, restored) = loadDefault(default) ?: return@launchFilters
            searchWith(query, tree)
            if (default != null && !restored) _events.send(Event.DefaultNotApplied(default, DefaultRetry.Search(query)))
        }
    }

    private suspend fun awaitDefault(): SavedSearch? {
        return try {
            getSavedSearches.awaitDefault(sourceId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logcat(LogPriority.ERROR, e) { "Failed to get the default saved filters" }
            null
        }
    }

    private suspend fun loadDefault(default: SavedSearch?): Pair<FilterTree, Boolean>? {
        val loaded = filterSheet.loadDefault(default)
        if (loaded == null) _events.send(Event.FiltersNotLoaded)
        if (loaded != null && default != null) recordRestore(default.id, loaded.second)
        return loaded
    }

    private fun recordRestore(id: Long, complete: Boolean) {
        state.update { it.withRestore(id, complete) }
    }

    /**
     * Opens the sheet on the current search's own filters to refine them, or on the source's defaults to make new ones
     * when the current search comes from saved filters or there's none.
     */
    fun openFilters() {
        val current = state.value
        if (current.listing !is Listing.Search || current.activeSavedSearch != null) {
            openNewFilter()
            return
        }
        val wasEditing = filterSheet.selected != null
        filterSheet.select(null)
        state.update { it.copy(loadedQuery = null) }
        if (!wasEditing) {
            openFilterSheet()
            return
        }
        // The sheet still holds the saved filters it last edited
        launchFilters {
            val tree = loadFilters() ?: return@launchFilters
            tree.restore(current.applied?.filters.orEmpty())
            showFilters(tree)
            setDialog(Dialog.Filter)
        }
    }

    private fun openNewFilter() {
        launchFilters {
            val tree = loadFilters() ?: return@launchFilters
            filterSheet.select(null)
            state.update { it.copy(loadedQuery = null) }
            showFilters(tree)
            setDialog(Dialog.Filter)
        }
    }

    /**
     * Opens the sheet on [savedSearch], to change it.
     */
    fun openEditFilter(savedSearch: SavedSearch) {
        setDialog(null)
        launchFilters {
            val tree = loadFilters() ?: return@launchFilters
            val unmatched = tree.restore(savedSearch.filters)
            recordRestore(savedSearch.id, unmatched == 0)
            filterSheet.select(savedSearch)
            state.update { it.copy(loadedQuery = LoadedQuery(savedSearch.query)) }
            showFilters(tree)
            setDialog(Dialog.Filter)
            if (unmatched > 0) _events.send(Event.FiltersNotFound(savedSearch, unmatched))
        }
    }

    /**
     * Saves the sheet, and [name], into the saved filters being edited. When those are what is shown, the listing is
     * searched again with what was saved.
     */
    fun saveToSelected(name: String, onResult: (SaveResult) -> Unit) {
        val selected = filterSheet.selected ?: return
        val tree = filterSheet.tree ?: return
        val content = SearchContent(state.value.sheetQuery, tree.saved())
        launchWrite(
            failure = Event.SaveFailed,
            write = { updateSavedSearch(selected.id, name, content.query, content.filters) },
            onWritten = { saved ->
                if (saved) {
                    recordRestore(selected.id, complete = true)
                    rerunIfShown(selected.id, content, tree)
                    _events.trySend(Event.Saved(name))
                }
                onResult(if (saved) SaveResult.Saved else SaveResult.NameTaken)
            },
            onFailed = { onResult(SaveResult.Failed) },
        )
    }

    /**
     * Searches again with the saved filters [id], just saved as [content], when the current search is theirs or was
     * started from them, else takes them as what is shown if it is.
     */
    private fun rerunIfShown(id: Long, content: SearchContent, tree: FilterTree) {
        val current = state.value
        when (id) {
            current.appliedSavedId -> searchWith(content.query, tree, id)
            current.withinSavedId -> {
                val query = (current.listing as? Listing.Search)?.query
                val exact = SearchContent(query, content.filters).query == content.query
                searchWith(query, tree, savedId = id.takeIf { exact }, withinId = id)
            }
            else -> {
                markAppliedIfShown(tree, id)
                return
            }
        }
        // The sheet goes on editing them
        state.update { it.copy(loadedQuery = current.loadedQuery) }
    }

    /**
     * Saves the sheet as new saved filters named [name], which the sheet then edits.
     */
    fun saveAsNew(name: String, onResult: (SaveResult) -> Unit) {
        insert(nameFor = { name.takeIf { _ -> it == 1 } }, onSaved = {}, onResult = onResult)
    }

    /**
     * Saves a copy of the saved filters being edited, with the sheet's values, which the sheet then edits.
     *
     * @param nameFor the copy's name for the given attempt, counting from 1, trying the next while one is taken.
     */
    fun duplicateSelected(nameFor: (attempt: Int) -> String, onResult: (SaveResult) -> Unit) {
        val original = filterSheet.selected ?: return
        insert(nameFor = nameFor, onSaved = { _events.trySend(Event.Duplicated(original.name)) }, onResult = onResult)
    }

    /**
     * @param nameFor the name for the given attempt, counting from 1, null when there's no other to try.
     */
    private fun insert(nameFor: (attempt: Int) -> String?, onSaved: () -> Unit, onResult: (SaveResult) -> Unit) {
        val tree = filterSheet.tree ?: return
        val content = SearchContent(state.value.sheetQuery, tree.saved())
        launchWrite(
            failure = Event.SaveFailed,
            write = {
                generateSequence(1) { it + 1 }
                    .map { nameFor(it) }
                    .takeWhile { it != null }
                    .firstNotNullOfOrNull { name ->
                        insertSavedSearch(sourceId, name!!, content.query, content.filters)?.let { it to name }
                    }
            },
            onWritten = { inserted ->
                if (inserted != null) {
                    val (id, name) = inserted
                    recordRestore(id, complete = true)
                    filterSheet.select(
                        SavedSearch(id, sourceId, name, content.query, content.filters, isDefault = false),
                    )
                    state.update { it.copy(loadedQuery = LoadedQuery(content.query)) }
                    markAppliedIfShown(tree, id)
                    onSaved()
                }
                onResult(if (inserted != null) SaveResult.Saved else SaveResult.NameTaken)
            },
            onFailed = { onResult(SaveResult.Failed) },
        )
    }

    fun renameSavedFilters(savedSearch: SavedSearch, name: String, onResult: (SaveResult) -> Unit) {
        launchWrite(
            failure = Event.UpdateFailed,
            write = { renameSavedSearch(savedSearch.id, name) },
            onWritten = { renamed -> onResult(if (renamed) SaveResult.Saved else SaveResult.NameTaken) },
            onFailed = { onResult(SaveResult.Failed) },
        )
    }

    fun setDefaultFilters(savedSearch: SavedSearch?) {
        launchWrite(Event.UpdateFailed, write = { setDefaultSavedSearch(sourceId, savedSearch?.id) })
    }

    /**
     * Puts Popular, Latest and the saved filters in the order of [listings].
     */
    fun reorderListings(listings: List<BrowseListing>) {
        val (sortOrders, listingOrder) = listingOrders(listings, state.value.listingOrder)
        launchWrite(Event.UpdateFailed, write = { reorderSavedSearches(sourceId, sortOrders, listingOrder) })
    }

    fun setSavedFiltersHidden(savedSearch: SavedSearch, hidden: Boolean) {
        launchWrite(Event.UpdateFailed, write = { setSavedSearchHidden(savedSearch.id, hidden) })
    }

    fun deleteSavedFilters(savedSearch: SavedSearch) {
        val before = state.value
        state.update {
            it.copy(
                appliedSavedId = it.appliedSavedId.takeIf { id -> id != savedSearch.id },
                withinSavedId = it.withinSavedId.takeIf { id -> id != savedSearch.id },
            )
        }
        launchWrite(
            failure = Event.UpdateFailed,
            write = { deleteSavedSearch(savedSearch.id) },
            onWritten = {
                _events.trySend(
                    Event.Deleted(
                        savedSearch = savedSearch,
                        wasApplied = before.appliedSavedId == savedSearch.id,
                        wasWithin = before.withinSavedId == savedSearch.id,
                        listing = before.listing,
                    ),
                )
            },
        )
    }

    /**
     * Puts back the saved filters [deleted], and what was shown with them as long as nothing else has been since.
     *
     * @param alternativeName their name for the given attempt, counting from 1, when their own was taken meanwhile.
     */
    fun undoDelete(deleted: Event.Deleted, alternativeName: (attempt: Int) -> String) {
        launchWrite(
            failure = Event.UpdateFailed,
            write = { undoDeleteSavedSearch(deleted.savedSearch, alternativeName) },
            onWritten = {
                state.update {
                    if (it.listing !== deleted.listing) return@update it
                    val id = deleted.savedSearch.id
                    it.copy(
                        appliedSavedId = if (deleted.wasApplied) id else it.appliedSavedId,
                        withinSavedId = if (deleted.wasWithin) id else it.withinSavedId,
                    )
                }
            },
        )
    }

    /**
     * Takes the saved filters [id] as what is shown, when the sheet's filters, now saved into them, are.
     */
    private fun markAppliedIfShown(tree: FilterTree, id: Long) {
        if (!tree.isUnapplied && !state.value.filterAlwaysChanges) {
            state.update { it.copy(appliedSavedId = id, withinSavedId = id) }
        }
    }

    /**
     * Runs [write] after the writes before it, so they reach the database in the order the user made them.
     */
    private fun <T> launchWrite(
        failure: Event,
        write: suspend () -> T,
        onWritten: (T) -> Unit = {},
        onFailed: () -> Unit = {},
    ) {
        viewModelScope.launch {
            try {
                onWritten(writeMutex.withLock { withContext(Dispatchers.IO) { write() } })
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                logcat(LogPriority.ERROR, e) { "Failed to change saved filters" }
                _events.send(failure)
                onFailed()
            }
        }
    }

    /**
     * Adds or removes a manga from the library.
     *
     * @param manga the manga to update.
     */
    fun changeMangaFavorite(manga: Manga) {
        appScope.launch {
            val update = if (manga.favorite) {
                manga.removeCovers(coverCache)
                MangaUpdate(manga.id) { favoriteAt = null }
            } else {
                setMangaDefaultChapterFlags.await(manga)
                addTracks.bindEnhancedTrackers(manga, sourceManager.getOrStub(manga.source))
                MangaUpdate(manga.id) { favoriteAt = Clock.System.now() }
            }

            updateManga.await(update)
        }
    }

    fun addFavorite(manga: Manga) {
        viewModelScope.launch {
            val categories = getCategories()
            val defaultCategoryId = libraryPreferences.defaultCategory.get()
            val defaultCategory = categories.find { it.id == defaultCategoryId.toLong() }

            when {
                // Default category set
                defaultCategory != null -> {
                    moveMangaToCategories(manga, defaultCategory)

                    changeMangaFavorite(manga)
                }

                // Automatic 'Default' or no categories
                defaultCategoryId == 0 || categories.isEmpty() -> {
                    moveMangaToCategories(manga)

                    changeMangaFavorite(manga)
                }

                // Choose a category
                else -> {
                    val preselectedIds = getCategories.await(manga.id).map { it.id }
                    setDialog(
                        Dialog.ChangeMangaCategory(
                            manga,
                            categories.mapAsCheckboxState { it.id in preselectedIds },
                        ),
                    )
                }
            }
        }
    }

    /**
     * Get user categories.
     *
     * @return List of categories, not including the default category
     */
    suspend fun getCategories(): List<Category> {
        return getCategories.subscribe()
            .firstOrNull()
            ?.filterNot { it.isSystemCategory }
            .orEmpty()
    }

    suspend fun getDuplicateLibraryManga(manga: Manga): List<MangaWithChapterCount> {
        return getDuplicateLibraryManga.invoke(manga)
    }

    private fun moveMangaToCategories(manga: Manga, vararg categories: Category) {
        moveMangaToCategories(manga, categories.filter { it.id != 0L }.map { it.id })
    }

    fun moveMangaToCategories(manga: Manga, categoryIds: List<Long>) {
        viewModelScope.launch(Dispatchers.IO) {
            setMangaCategories.await(
                mangaId = manga.id,
                categoryIds = categoryIds.toList(),
            )
        }
    }

    fun openFilterSheet() {
        setDialog(Dialog.Filter)
        // A load already running brings a fresh list anyway
        if (filterJob?.isActive == true) return
        launchFilters {
            val tree = loadFilters(showBusy = false) ?: return@launchFilters
            // Keeps what the user set, now on a list that may have gained the filters the source fetched since
            filterSheet.tree?.let { tree.restore(it.saved()) }
            showFilters(tree)
        }
    }

    fun setDialog(dialog: Dialog?) {
        state.update { it.copy(dialog = dialog) }
    }

    fun showMigrateDialog(currentMangaId: Long, target: Manga) {
        viewModelScope.launch {
            val current = getManga.await(currentMangaId) ?: return@launch
            setDialog(Dialog.Migrate(target = target, current = current))
        }
    }

    fun setToolbarQuery(query: String?) {
        state.update { it.copy(toolbarQuery = query) }
    }

    sealed class Listing(open val query: String?, open val filters: FilterList) {
        data object Popular : Listing(query = GetRemoteManga.QUERY_POPULAR, filters = FilterList())
        data object Latest : Listing(query = GetRemoteManga.QUERY_LATEST, filters = FilterList())
        data class Search(
            override val query: String?,
            override val filters: FilterList,
        ) : Listing(query = query, filters = filters)

        companion object {
            fun valueOf(query: String?): Listing {
                return when (query) {
                    GetRemoteManga.QUERY_POPULAR -> Popular
                    GetRemoteManga.QUERY_LATEST -> Latest
                    else -> Search(query = query, filters = FilterList()) // filters are filled in later
                }
            }
        }
    }

    /**
     * A query, null when blank, and filters that differ from the source's defaults.
     */
    @Immutable
    class SearchContent(query: String?, val filters: List<SavedFilter>) {
        val query = query?.takeIf { it.isNotBlank() }

        fun matches(savedSearch: SavedSearch): Boolean {
            return query == savedSearch.query?.takeIf { it.isNotBlank() } &&
                SavedFilters.sameValues(filters, savedSearch.filters)
        }
    }

    enum class SaveResult { Saved, NameTaken, Failed }

    /**
     * The query of the saved filters being edited in the sheet, which filtering searches with.
     */
    @Immutable
    data class LoadedQuery(val query: String?)

    /**
     * A search that couldn't start from the source's default saved filters.
     */
    sealed interface DefaultRetry {
        /**
         * The default's own search, opening the source.
         */
        data object Open : DefaultRetry
        data class Search(val query: String?) : DefaultRetry
        data class Genre(val name: String) : DefaultRetry
    }

    sealed interface Event {
        /**
         * @property retry what to try again with [savedSearch]'s filters.
         */
        data class DefaultNotApplied(val savedSearch: SavedSearch, val retry: DefaultRetry) : Event
        data class FiltersNotFound(val savedSearch: SavedSearch, val count: Int) : Event
        data class Saved(val name: String) : Event
        data class Duplicated(val name: String) : Event

        /**
         * @property wasApplied whether the current search was [savedSearch]'s.
         * @property wasWithin whether the current search was started from [savedSearch].
         * @property listing the listing shown when [savedSearch] was deleted.
         */
        data class Deleted(
            val savedSearch: SavedSearch,
            val wasApplied: Boolean,
            val wasWithin: Boolean,
            val listing: Listing,
        ) : Event
        data object FiltersNotLoaded : Event
        data object SaveFailed : Event
        data object UpdateFailed : Event
    }

    sealed interface Dialog {
        data object Filter : Dialog
        data object ManageSavedFilters : Dialog
        data class RemoveManga(val manga: Manga) : Dialog
        data class AddDuplicateManga(val manga: Manga, val duplicates: List<MangaWithChapterCount>) : Dialog
        data class ChangeMangaCategory(
            val manga: Manga,
            val initialSelection: List<CheckboxState.State<Category>>,
        ) : Dialog
        data class Migrate(val target: Manga, val current: Manga) : Dialog
    }

    /**
     * @property applied what the current search ran with, null on Popular and Latest.
     * @property appliedSavedId the saved filters the current search ran with exactly.
     * @property withinSavedId the saved filters the current search was started from, which searches with another query
     * stay within.
     * @property partlyRestoredIds the saved filters whose last restore left some of their filters out.
     */
    @Immutable
    data class State(
        val listing: Listing,
        val source: Source? = null,
        val toolbarQuery: String? = null,
        val dialog: Dialog? = null,
        val applied: SearchContent? = null,
        val appliedSavedId: Long? = null,
        val withinSavedId: Long? = null,
        val loadedQuery: LoadedQuery? = null,
        val partlyRestoredIds: Set<Long> = emptySet(),
        val savedSearches: List<SavedSearch> = emptyList(),
        val listingOrder: ListingOrder = ListingOrder.DEFAULT,
    ) {
        val isUserQuery get() = listing is Listing.Search && !listing.query.isNullOrEmpty()

        /**
         * The query the sheet's filters are applied with.
         */
        val sheetQuery: String?
            get() = if (loadedQuery != null) loadedQuery.query else (listing as? Listing.Search)?.query

        /**
         * Whether filtering changes what is shown whatever the sheet's filters are.
         */
        val filterAlwaysChanges: Boolean
            get() = listing !is Listing.Search || sheetQuery?.takeIf { it.isNotBlank() } != applied?.query

        /**
         * Takes in a restore of the saved filters [id], which leaves them marked as partly restored unless [complete].
         */
        fun withRestore(id: Long, complete: Boolean) = copy(
            partlyRestoredIds = if (complete) partlyRestoredIds - id else partlyRestoredIds + id,
        )

        val withinSavedSearch: SavedSearch?
            get() = withinSavedId?.let { id -> savedSearches.find { it.id == id } }

        /**
         * The saved filters searched with, or for a search started otherwise, the saved filters matching it.
         */
        val activeSavedSearch: SavedSearch?
            get() = if (appliedSavedId != null) {
                savedSearches.find { it.id == appliedSavedId }
            } else {
                applied?.let { applied -> savedSearches.find { applied.matches(it) } }
            }

        /**
         * Popular, Latest and the saved filters in the user's order.
         */
        val listings: List<BrowseListing>
            get() = browseListings(savedSearches, listingOrder, source?.supportsLatest == true)

        /**
         * The listings with a chip: all but hidden saved filters, unless they are active.
         */
        val chipListings: List<BrowseListing>
            get() {
                val active = activeSavedSearch
                return listings.filter {
                    it !is BrowseListing.Saved || !it.savedSearch.hidden ||
                        it.savedSearch.id == active?.id
                }
            }
    }
}
