package mihon.domain.savedsearch.interactor

import dev.zacsweers.metro.Inject
import mihon.domain.savedsearch.model.SavedSearch
import mihon.domain.savedsearch.repository.SavedSearchRepository

@Inject
class UndoDeleteSavedSearch(
    private val repository: SavedSearchRepository,
) {
    /**
     * @param alternativeName the name for the given attempt, counting from 1, when the saved search's own is taken.
     */
    suspend operator fun invoke(savedSearch: SavedSearch, alternativeName: (attempt: Int) -> String) {
        repository.undelete(savedSearch, alternativeName)
    }
}
