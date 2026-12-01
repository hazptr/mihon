package mihon.domain.savedsearch.interactor

import dev.zacsweers.metro.Inject
import mihon.domain.savedsearch.repository.SavedSearchRepository

@Inject
class ReorderSavedSearches(
    private val repository: SavedSearchRepository,
) {
    suspend operator fun invoke(ids: List<Long>) {
        repository.reorder(ids)
    }
}
