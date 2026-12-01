package mihon.domain.savedsearch.interactor

import dev.zacsweers.metro.Inject
import mihon.domain.savedsearch.model.ListingOrder
import mihon.domain.savedsearch.repository.SavedSearchRepository

@Inject
class ReorderSavedSearches(
    private val repository: SavedSearchRepository,
) {
    /**
     * Gives the source's saved searches the sort orders in [sortOrders], by id, and puts Popular and Latest at
     * [listingOrder].
     */
    suspend operator fun invoke(sourceId: Long, sortOrders: Map<Long, Long>, listingOrder: ListingOrder) {
        repository.reorder(sourceId, sortOrders, listingOrder)
    }
}
