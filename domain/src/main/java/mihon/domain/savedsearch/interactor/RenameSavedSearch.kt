package mihon.domain.savedsearch.interactor

import dev.zacsweers.metro.Inject
import mihon.domain.savedsearch.repository.SavedSearchRepository

@Inject
class RenameSavedSearch(
    private val repository: SavedSearchRepository,
) {
    /**
     * @return false when the name is taken.
     */
    suspend operator fun invoke(id: Long, name: String): Boolean {
        return repository.rename(id, name)
    }
}
