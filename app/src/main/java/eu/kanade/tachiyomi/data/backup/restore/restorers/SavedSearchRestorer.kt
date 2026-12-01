package eu.kanade.tachiyomi.data.backup.restore.restorers

import dev.zacsweers.metro.Inject
import eu.kanade.tachiyomi.data.backup.models.BackupListingOrder
import eu.kanade.tachiyomi.data.backup.models.BackupSavedSearch
import mihon.domain.savedsearch.model.ListingOrder
import mihon.domain.savedsearch.model.StoredSavedSearch
import mihon.domain.savedsearch.repository.SavedSearchRepository

@Inject
class SavedSearchRestorer(
    private val savedSearchRepository: SavedSearchRepository,
) {

    suspend operator fun invoke(
        backupSavedSearches: List<BackupSavedSearch>,
        backupListingOrders: List<BackupListingOrder>,
    ) {
        savedSearchRepository.insertAllIfAbsent(
            backupSavedSearches.sortedBy { it.sortOrder }.map {
                StoredSavedSearch(
                    sourceId = it.sourceId,
                    name = it.name,
                    query = it.query,
                    filters = it.filters,
                    isDefault = it.isDefault,
                    sortOrder = it.sortOrder,
                    hidden = it.hidden,
                )
            },
            backupListingOrders.associate { it.sourceId to ListingOrder(it.popular, it.latest) },
        )
    }
}
