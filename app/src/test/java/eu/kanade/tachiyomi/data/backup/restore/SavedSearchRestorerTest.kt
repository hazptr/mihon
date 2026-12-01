package eu.kanade.tachiyomi.data.backup.restore

import eu.kanade.tachiyomi.data.backup.models.BackupSavedSearch
import eu.kanade.tachiyomi.data.backup.restore.restorers.SavedSearchRestorer
import io.kotest.matchers.collections.shouldContainExactly
import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import mihon.domain.savedsearch.model.StoredSavedSearch
import mihon.domain.savedsearch.repository.SavedSearchRepository
import org.junit.jupiter.api.Test

class SavedSearchRestorerTest {

    @Test
    fun `saved searches are inserted in their backed up order, keeping whether they are hidden`() = runTest {
        val inserted = mutableListOf<StoredSavedSearch>()
        val repository = mockk<SavedSearchRepository> {
            coEvery { insertAllIfAbsent(any()) } coAnswers { inserted += firstArg<List<StoredSavedSearch>>() }
        }

        SavedSearchRestorer(repository)(
            listOf(
                backup("Third", sortOrder = 2),
                backup("First", sortOrder = 0, hidden = true),
                backup("Second", sortOrder = 1),
            ),
        )

        inserted.map { it.name } shouldContainExactly listOf("First", "Second", "Third")
        inserted.map { it.hidden } shouldContainExactly listOf(true, false, false)
    }

    private fun backup(name: String, sortOrder: Long, hidden: Boolean = false) = BackupSavedSearch(
        sourceId = 1L,
        name = name,
        filters = "[]",
        sortOrder = sortOrder,
        hidden = hidden,
    )
}
