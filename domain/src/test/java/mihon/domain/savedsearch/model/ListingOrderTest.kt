package mihon.domain.savedsearch.model

import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test

class ListingOrderTest {

    @Test
    fun `renumbering keeps each source's order and numbers it from 0`() {
        val (searches, orders) = renumbered(
            listOf(stored(1L, "B", 7), stored(1L, "A", 3), stored(2L, "C", 40)),
            mapOf(1L to ListingOrder(popular = 5, latest = 7)),
        )

        searches.filter {
            it.sourceId == 1L
        }.sortedBy { it.sortOrder }.map { it.name to it.sortOrder } shouldContainExactly
            listOf("A" to 0L, "B" to 3L)
        orders shouldBe mapOf(1L to ListingOrder(popular = 1, latest = 2))
        searches.single { it.sourceId == 2L }.sortOrder shouldBe 0
    }

    @Test
    fun `restored entries go after what the source lists`() {
        restoreOffset(emptyList(), null) shouldBe 0
        restoreOffset(emptyList(), ListingOrder.DEFAULT) shouldBe 0
        restoreOffset(listOf(0, 4), null) shouldBe 5
        restoreOffset(listOf(0, 1), ListingOrder(popular = 6, latest = 2)) shouldBe 7
    }

    private fun stored(sourceId: Long, name: String, sortOrder: Long) = StoredSavedSearch(
        sourceId = sourceId,
        name = name,
        query = null,
        filters = "[]",
        isDefault = false,
        sortOrder = sortOrder,
        hidden = false,
    )
}
