package mihon.domain.savedsearch.interactor

import dev.zacsweers.metro.Inject
import mihon.domain.savedsearch.model.SavedFilter
import mihon.domain.savedsearch.repository.SavedSearchRepository

@Inject
class InsertSavedSearch(
    private val repository: SavedSearchRepository,
) {
    /**
     * @return the id of the new saved search, null when the name is taken.
     */
    suspend operator fun invoke(sourceId: Long, name: String, query: String?, filters: List<SavedFilter>): Long? {
        return repository.insert(sourceId, name, query, filters)
    }
}
