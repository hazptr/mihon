package mihon.feature.migration.list.search

import eu.kanade.tachiyomi.source.Source
import eu.kanade.tachiyomi.source.model.SManga
import eu.kanade.tachiyomi.ui.browse.source.browse.applyDefaultFilters
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import mihon.domain.manga.model.toDomainManga
import mihon.domain.savedsearch.model.SavedSearch
import tachiyomi.domain.manga.model.Manga

class SmartSourceSearchEngine(extraSearchParams: String?) : BaseSmartSearchEngine<SManga>(extraSearchParams) {

    override fun getTitle(result: SManga) = result.title

    /**
     * @param default the source's default saved filters to search with, null for its own defaults.
     */
    suspend fun regularSearch(source: Source, title: String, default: SavedSearch? = null): Manga? {
        return regularSearch(makeSearchAction(source, default), title).let {
            it?.toDomainManga(source.id)
        }
    }

    /**
     * @param default the source's default saved filters to search with, null for its own defaults.
     */
    suspend fun deepSearch(source: Source, title: String, default: SavedSearch? = null): Manga? {
        return deepSearch(makeSearchAction(source, default), title).let {
            it?.toDomainManga(source.id)
        }
    }

    // Sources aren't main-safe: their default implementations block on the network
    private fun makeSearchAction(source: Source, default: SavedSearch?): SearchAction<SManga> = { query ->
        withContext(Dispatchers.IO) {
            val filters = source.getFilterList().also { applyDefaultFilters(it, default) }
            source.getSearchManga(1, query, filters).mangas
        }
    }
}
