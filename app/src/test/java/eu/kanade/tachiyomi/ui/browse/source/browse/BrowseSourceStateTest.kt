package eu.kanade.tachiyomi.ui.browse.source.browse

import eu.kanade.tachiyomi.source.model.FilterList
import eu.kanade.tachiyomi.ui.browse.source.browse.BrowseSourceViewModel.Listing
import eu.kanade.tachiyomi.ui.browse.source.browse.BrowseSourceViewModel.SearchContent
import eu.kanade.tachiyomi.ui.browse.source.browse.BrowseSourceViewModel.State
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test

class BrowseSourceStateTest {

    private fun searched(query: String?) = State(
        listing = Listing.Search(query, FilterList()),
        applied = SearchContent(query, emptyList()),
    )

    @Test
    fun `filtering always changes what Popular shows, a search only with another query`() {
        State(Listing.Popular).filterAlwaysChanges shouldBe true
        searched("magic").filterAlwaysChanges shouldBe false
        searched("magic").copy(listing = Listing.Search("magic!", FilterList())).filterAlwaysChanges shouldBe true
    }
}
