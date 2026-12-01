package eu.kanade.tachiyomi.data.backup.create.creators

import dev.zacsweers.metro.Inject
import eu.kanade.tachiyomi.data.backup.models.BackupListingOrder
import eu.kanade.tachiyomi.data.backup.models.BackupSavedSearch
import eu.kanade.tachiyomi.data.backup.models.backupSavedSearchMapper
import mihon.domain.savedsearch.model.renumbered
import mihon.domain.savedsearch.repository.SavedSearchRepository

@Inject
class SavedSearchesBackupCreator(
    private val savedSearchRepository: SavedSearchRepository,
) {

    /**
     * The saved searches and listing orders, with each source's numbered from 0.
     */
    suspend operator fun invoke(): Pair<List<BackupSavedSearch>, List<BackupListingOrder>> {
        val (searches, listingOrders) = renumbered(
            savedSearchRepository.getAllStored(),
            savedSearchRepository.getAllListingOrders(),
        )
        return searches.map(backupSavedSearchMapper) to
            listingOrders.map { (sourceId, order) -> BackupListingOrder(sourceId, order.popular, order.latest) }
    }
}
