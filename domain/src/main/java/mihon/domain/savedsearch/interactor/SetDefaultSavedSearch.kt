package mihon.domain.savedsearch.interactor

import dev.zacsweers.metro.Inject
import mihon.domain.savedsearch.repository.SavedSearchRepository

@Inject
class SetDefaultSavedSearch(
    private val repository: SavedSearchRepository,
) {
    suspend operator fun invoke(sourceId: Long, id: Long?) {
        repository.setDefault(sourceId, id)
    }
}
