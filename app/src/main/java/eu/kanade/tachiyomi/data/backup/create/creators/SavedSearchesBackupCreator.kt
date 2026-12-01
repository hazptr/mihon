package eu.kanade.tachiyomi.data.backup.create.creators

import dev.zacsweers.metro.Inject
import eu.kanade.tachiyomi.data.backup.models.BackupSavedSearch
import eu.kanade.tachiyomi.data.backup.models.backupSavedSearchMapper
import mihon.domain.savedsearch.repository.SavedSearchRepository

@Inject
class SavedSearchesBackupCreator(
    private val savedSearchRepository: SavedSearchRepository,
) {

    suspend operator fun invoke(): List<BackupSavedSearch> {
        return savedSearchRepository.getAllStored()
            .map(backupSavedSearchMapper)
    }
}
