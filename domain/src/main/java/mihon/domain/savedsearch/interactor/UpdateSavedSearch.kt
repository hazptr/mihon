package mihon.domain.savedsearch.interactor

import dev.zacsweers.metro.Inject
import mihon.domain.savedsearch.model.SavedFilter
import mihon.domain.savedsearch.repository.SavedSearchRepository

@Inject
class UpdateSavedSearch(
    private val repository: SavedSearchRepository,
) {
    /**
     * @return false when the name is taken.
     */
    suspend operator fun invoke(id: Long, name: String, query: String?, filters: List<SavedFilter>): Boolean {
        return repository.update(id, name, query, filters)
    }
}
