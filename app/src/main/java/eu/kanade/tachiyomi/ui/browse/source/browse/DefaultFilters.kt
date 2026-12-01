package eu.kanade.tachiyomi.ui.browse.source.browse

import eu.kanade.tachiyomi.source.model.FilterList
import mihon.domain.savedsearch.model.SavedFilters
import mihon.domain.savedsearch.model.SavedSearch

/**
 * Sets [filters], a fresh list from the source, to [default]'s filters only if each of them fits.
 *
 * @return whether [default] has filters and they were set, narrowing the search [filters] go into.
 */
fun applyDefaultFilters(filters: FilterList, default: SavedSearch?): Boolean {
    if (default == null || default.filters.isEmpty()) return false
    return SavedFilters.restoreFully(default.filters, SavedFilters.index(filters))
}
