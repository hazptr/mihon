package mihon.domain.savedsearch.interactor

import dev.zacsweers.metro.Inject
import mihon.domain.savedsearch.repository.SavedSearchRepository

@Inject
class SetSavedSearchHidden(
    private val repository: SavedSearchRepository,
) {
    suspend operator fun invoke(id: Long, hidden: Boolean) {
        repository.setHidden(id, hidden)
    }
}
