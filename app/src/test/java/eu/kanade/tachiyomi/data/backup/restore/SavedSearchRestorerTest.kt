package eu.kanade.tachiyomi.data.backup.restore

import eu.kanade.tachiyomi.data.backup.create.creators.SavedSearchesBackupCreator
import eu.kanade.tachiyomi.data.backup.models.BackupSavedSearch
import eu.kanade.tachiyomi.data.backup.restore.restorers.SavedSearchRestorer
import eu.kanade.tachiyomi.ui.browse.source.browse.BrowseListing
import eu.kanade.tachiyomi.ui.browse.source.browse.browseListings
import io.kotest.matchers.collections.shouldContainExactly
import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import mihon.domain.savedsearch.model.ListingOrder
import mihon.domain.savedsearch.model.SavedSearch
import mihon.domain.savedsearch.model.StoredSavedSearch
import mihon.domain.savedsearch.repository.SavedSearchRepository
import org.junit.jupiter.api.Test

class SavedSearchRestorerTest {

    @Test
    fun `saved searches are inserted in their backed up order, keeping whether they are hidden`() = runTest {
        val inserted = mutableListOf<StoredSavedSearch>()
        val repository = mockk<SavedSearchRepository> {
            coEvery { insertAllIfAbsent(any(), any()) } coAnswers { inserted += firstArg<List<StoredSavedSearch>>() }
        }

        SavedSearchRestorer(repository)(
            listOf(
                backup("Third", sortOrder = 2),
                backup("First", sortOrder = 0, hidden = true),
                backup("Second", sortOrder = 1),
            ),
            emptyList(),
        )

        inserted.map { it.name } shouldContainExactly listOf("First", "Second", "Third")
        inserted.map { it.hidden } shouldContainExactly listOf(true, false, false)
    }

    @Test
    fun `Popular and Latest keep their places among the saved searches through a backup`() = runTest {
        val stored = listOf(stored("Action", 3), stored("Romance", 10), stored("Comedy", 12))
        val order = ListingOrder(popular = 11, latest = -1)
        val source = mockk<SavedSearchRepository> {
            coEvery { getAllStored() } coAnswers { stored }
            coEvery { getAllListingOrders() } coAnswers { mapOf(SOURCE_ID to order) }
        }
        var restored = emptyList<StoredSavedSearch>()
        var restoredOrders = emptyMap<Long, ListingOrder>()
        val target = mockk<SavedSearchRepository> {
            coEvery { insertAllIfAbsent(any(), any()) } coAnswers {
                restored = firstArg()
                restoredOrders = secondArg()
            }
        }

        val (searches, listingOrders) = SavedSearchesBackupCreator(source)()
        SavedSearchRestorer(target)(searches, listingOrders)

        listingsOf(restored, restoredOrders.getValue(SOURCE_ID)) shouldContainExactly listingsOf(stored, order)
    }

    private fun listingsOf(stored: List<StoredSavedSearch>, order: ListingOrder): List<Any> {
        val savedSearches = stored.sortedBy { it.sortOrder }.mapIndexed { id, it ->
            SavedSearch(id.toLong(), SOURCE_ID, it.name, it.query, emptyList(), it.isDefault, it.hidden, it.sortOrder)
        }
        return browseListings(savedSearches, order, supportsLatest = true)
            .map { (it as? BrowseListing.Saved)?.savedSearch?.name ?: it }
    }

    private fun stored(name: String, sortOrder: Long) = StoredSavedSearch(
        sourceId = SOURCE_ID,
        name = name,
        query = null,
        filters = "[]",
        isDefault = false,
        sortOrder = sortOrder,
        hidden = false,
    )

    private fun backup(name: String, sortOrder: Long, hidden: Boolean = false) = BackupSavedSearch(
        sourceId = SOURCE_ID,
        name = name,
        filters = "[]",
        sortOrder = sortOrder,
        hidden = hidden,
    )

    companion object {
        private const val SOURCE_ID = 1L
    }
}
