package mihon.domain.savedsearch.interactor

import dev.zacsweers.metro.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import logcat.LogPriority
import mihon.domain.savedsearch.model.ListingOrder
import mihon.domain.savedsearch.model.SavedSearch
import mihon.domain.savedsearch.repository.SavedSearchRepository
import tachiyomi.core.common.util.system.logcat

@Inject
class GetSavedSearches(
    private val repository: SavedSearchRepository,
) {
    fun subscribe(sourceId: Long): Flow<List<SavedSearch>> = repository.getBySourceIdAsFlow(sourceId)

    fun subscribeListingOrder(sourceId: Long): Flow<ListingOrder> = repository.getListingOrderAsFlow(sourceId)

    suspend fun awaitDefault(sourceId: Long): SavedSearch? = repository.getDefault(sourceId)

    /**
     * The default saved searches by source id, or none when they can't be read.
     */
    suspend fun awaitDefaults(): Map<Long, SavedSearch> {
        return try {
            repository.getDefaults().associateBy { it.sourceId }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logcat(LogPriority.ERROR, e) { "Failed to get the default saved searches" }
            emptyMap()
        }
    }
}
