package mihon.domain.savedsearch.repository

import kotlinx.coroutines.flow.Flow
import mihon.domain.savedsearch.model.ListingOrder
import mihon.domain.savedsearch.model.SavedFilter
import mihon.domain.savedsearch.model.SavedSearch
import mihon.domain.savedsearch.model.StoredSavedSearch
import mihon.domain.savedsearch.model.undeleted

interface SavedSearchRepository {
    /**
     * The source's saved searches in their order, without those whose filters can't be read.
     */
    fun getBySourceIdAsFlow(sourceId: Long): Flow<List<SavedSearch>>

    /**
     * The source's default saved search, null when it has none or its filters can't be read.
     */
    suspend fun getDefault(sourceId: Long): SavedSearch?

    /**
     * The default saved searches of every source.
     */
    suspend fun getDefaults(): List<SavedSearch>

    suspend fun getAllStored(): List<StoredSavedSearch>

    /**
     * Saves the search after the source's others, and after its Popular and Latest.
     *
     * @return its id, or null without saving when the source has a saved search whose name differs at most in the case
     * of ASCII letters.
     */
    suspend fun insert(sourceId: Long, name: String, query: String?, filters: List<SavedFilter>): Long?

    /**
     * Gives the saved search [id] the name, query and filters.
     *
     * @return false without saving when another of the source's saved searches has the name, compared as in [insert].
     */
    suspend fun update(id: Long, name: String, query: String?, filters: List<SavedFilter>): Boolean

    /**
     * Inserts the searches whose source doesn't already have one with the same name, compared as in [insert], after
     * the source's others, keeping their sort orders apart. One marked default stays default only if its source has no
     * default yet. A source with neither saved searches nor a listing order takes its order from [listingOrders], by
     * source id.
     */
    suspend fun insertAllIfAbsent(searches: List<StoredSavedSearch>, listingOrders: Map<Long, ListingOrder>)

    /**
     * Makes the saved search [id] the source's default, or leaves the source without one when [id] is null.
     */
    suspend fun setDefault(sourceId: Long, id: Long?)

    /**
     * Where the source's Popular and Latest go among its saved searches.
     */
    fun getListingOrderAsFlow(sourceId: Long): Flow<ListingOrder>

    /**
     * The listing orders of the sources that have one, by source id.
     */
    suspend fun getAllListingOrders(): Map<Long, ListingOrder>

    /**
     * Gives the source's saved searches the sort orders in [sortOrders], by id, and puts Popular and Latest at
     * [listingOrder].
     */
    suspend fun reorder(sourceId: Long, sortOrders: Map<Long, Long>, listingOrder: ListingOrder)

    suspend fun setHidden(id: Long, hidden: Boolean)

    /**
     * @return false without renaming when another of the source's saved searches has the name, compared as in [insert].
     */
    suspend fun rename(id: Long, name: String): Boolean

    suspend fun delete(id: Long)

    /**
     * Puts back the deleted [savedSearch] with its id and place, as [undeleted] lets it come back.
     */
    suspend fun undelete(savedSearch: SavedSearch, alternativeName: (attempt: Int) -> String)
}
