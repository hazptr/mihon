package mihon.data.savedsearch.repository

import app.cash.sqldelight.async.coroutines.awaitAsList
import app.cash.sqldelight.async.coroutines.awaitAsOne
import app.cash.sqldelight.async.coroutines.awaitAsOneOrNull
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import logcat.LogPriority
import mihon.domain.savedsearch.model.ListingOrder
import mihon.domain.savedsearch.model.SavedFilter
import mihon.domain.savedsearch.model.SavedFilters
import mihon.domain.savedsearch.model.SavedSearch
import mihon.domain.savedsearch.model.StoredSavedSearch
import mihon.domain.savedsearch.model.restoreOffset
import mihon.domain.savedsearch.model.undeleted
import mihon.domain.savedsearch.repository.SavedSearchRepository
import tachiyomi.core.common.util.system.logcat
import tachiyomi.data.Database
import tachiyomi.data.subscribeToList
import tachiyomi.data.subscribeToOneOrNull

@Inject
@SingleIn(AppScope::class)
@ContributesBinding(AppScope::class)
class SavedSearchRepositoryImpl(
    private val database: Database,
) : SavedSearchRepository {

    override fun getBySourceIdAsFlow(sourceId: Long): Flow<List<SavedSearch>> {
        return database.saved_searchQueries.getBySourceId(sourceId, ::Row)
            .subscribeToList()
            .map { rows -> rows.mapNotNull { it.decodeOrNull() } }
    }

    override suspend fun getDefault(sourceId: Long): SavedSearch? {
        return database.saved_searchQueries.getDefault(sourceId, ::Row).awaitAsOneOrNull()?.decodeOrNull()
    }

    override suspend fun getDefaults(): List<SavedSearch> {
        return database.saved_searchQueries.getDefaults(::Row).awaitAsList().mapNotNull { it.decodeOrNull() }
    }

    override suspend fun getAllStored(): List<StoredSavedSearch> {
        return database.saved_searchQueries
            .getAll { sourceId, name, query, filters, isDefault, sortOrder, hidden ->
                StoredSavedSearch(sourceId, name, query, filters, isDefault, sortOrder, hidden)
            }
            .awaitAsList()
    }

    override suspend fun insert(sourceId: Long, name: String, query: String?, filters: List<SavedFilter>): Long? {
        return database.transactionWithResult {
            if (database.saved_searchQueries.nameExists(sourceId, name).awaitAsOne()) return@transactionWithResult null
            database.saved_searchQueries.insert(
                sourceId = sourceId,
                name = name,
                query = query,
                filters = SavedFilters.encode(filters),
            )
            database.saved_searchQueries.lastInsertedId().awaitAsOne()
        }
    }

    override suspend fun update(id: Long, name: String, query: String?, filters: List<SavedFilter>): Boolean {
        return database.transactionWithResult {
            if (database.saved_searchQueries.nameTakenByOther(name, id).awaitAsOne()) return@transactionWithResult false
            database.saved_searchQueries.update(
                name = name,
                query = query,
                filters = SavedFilters.encode(filters),
                id = id,
            )
            true
        }
    }

    override suspend fun insertAllIfAbsent(searches: List<StoredSavedSearch>, listingOrders: Map<Long, ListingOrder>) {
        database.transaction {
            val bySource = searches.groupBy { it.sourceId }
            (bySource.keys + listingOrders.keys).forEach { sourceId ->
                val sortOrders = database.saved_searchQueries.sortOrdersBySourceId(sourceId).awaitAsList()
                val listingOrder = database.listing_orderQueries.getBySourceId(sourceId, ::ListingOrder)
                    .awaitAsOneOrNull()
                val offset = restoreOffset(sortOrders, listingOrder)
                bySource[sourceId].orEmpty().forEach {
                    database.saved_searchQueries.insertIfAbsent(
                        sourceId = it.sourceId,
                        name = it.name,
                        query = it.query,
                        filters = it.filters,
                        isDefault = it.isDefault && !database.saved_searchQueries.hasDefault(it.sourceId).awaitAsOne(),
                        hidden = it.hidden,
                        sortOrder = offset + it.sortOrder,
                    )
                }
                val restoredOrder = listingOrders[sourceId]
                if (restoredOrder != null && listingOrder == null && sortOrders.isEmpty()) {
                    database.listing_orderQueries.upsert(sourceId, restoredOrder.popular, restoredOrder.latest)
                }
            }
        }
    }

    override suspend fun setDefault(sourceId: Long, id: Long?) {
        database.transaction {
            database.saved_searchQueries.clearDefault(sourceId)
            if (id != null) database.saved_searchQueries.setDefault(id)
        }
    }

    override fun getListingOrderAsFlow(sourceId: Long): Flow<ListingOrder> {
        return database.listing_orderQueries.getBySourceId(sourceId, ::ListingOrder)
            .subscribeToOneOrNull()
            .map { it ?: ListingOrder.DEFAULT }
    }

    override suspend fun getAllListingOrders(): Map<Long, ListingOrder> {
        return database.listing_orderQueries
            .getAll { sourceId, popular, latest -> sourceId to ListingOrder(popular, latest) }
            .awaitAsList()
            .toMap()
    }

    override suspend fun reorder(sourceId: Long, sortOrders: Map<Long, Long>, listingOrder: ListingOrder) {
        database.transaction {
            sortOrders.forEach { (id, sortOrder) -> database.saved_searchQueries.setSortOrder(sortOrder, id) }
            database.listing_orderQueries.upsert(sourceId, listingOrder.popular, listingOrder.latest)
        }
    }

    override suspend fun setHidden(id: Long, hidden: Boolean) {
        database.saved_searchQueries.setHidden(hidden = hidden, id = id)
    }

    override suspend fun rename(id: Long, name: String): Boolean {
        return database.transactionWithResult {
            if (database.saved_searchQueries.nameTakenByOther(name, id).awaitAsOne()) return@transactionWithResult false
            database.saved_searchQueries.rename(name = name, id = id)
            true
        }
    }

    override suspend fun delete(id: Long) {
        database.saved_searchQueries.delete(id)
    }

    override suspend fun undelete(savedSearch: SavedSearch, alternativeName: (attempt: Int) -> String) {
        database.transaction {
            val queries = database.saved_searchQueries
            val restored = savedSearch.undeleted(
                takenNames = queries.namesBySourceId(savedSearch.sourceId).awaitAsList(),
                hasDefault = queries.hasDefault(savedSearch.sourceId).awaitAsOne(),
                alternativeName = alternativeName,
            )
            queries.insertWithId(
                id = restored.id,
                sourceId = restored.sourceId,
                name = restored.name,
                query = restored.query,
                filters = SavedFilters.encode(restored.filters),
                isDefault = restored.isDefault,
                hidden = restored.hidden,
                sortOrder = restored.sortOrder,
            )
        }
    }

    private class Row(
        val id: Long,
        val sourceId: Long,
        val name: String,
        val query: String?,
        val filters: String,
        val isDefault: Boolean,
        val hidden: Boolean,
        val sortOrder: Long,
    ) {
        fun decodeOrNull(): SavedSearch? {
            return try {
                SavedSearch(id, sourceId, name, query, SavedFilters.decode(filters), isDefault, hidden, sortOrder)
            } catch (e: IllegalArgumentException) {
                logcat(LogPriority.WARN, e) { "Skipping saved search $id, its filters can't be read" }
                null
            }
        }
    }
}
