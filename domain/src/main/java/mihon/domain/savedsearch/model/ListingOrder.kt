package mihon.domain.savedsearch.model

/**
 * Where a source's Popular and Latest go among its saved searches, in the order space of their [SavedSearch.sortOrder].
 */
data class ListingOrder(val popular: Long, val latest: Long) {
    companion object {
        /**
         * Popular and Latest before every saved search.
         */
        val DEFAULT = ListingOrder(popular = -2, latest = -1)
    }
}

/**
 * [searches] and [orders] with each source's saved searches numbered 0, 1, 2… in their order, along with Popular and
 * Latest for a source in [orders], which go ahead of saved searches they tie with.
 */
fun renumbered(
    searches: List<StoredSavedSearch>,
    orders: Map<Long, ListingOrder>,
): Pair<List<StoredSavedSearch>, Map<Long, ListingOrder>> {
    val bySource = searches.groupBy { it.sourceId }
    val renumberedSearches = mutableListOf<StoredSavedSearch>()
    val renumberedOrders = mutableMapOf<Long, ListingOrder>()
    (bySource.keys + orders.keys).forEach { sourceId ->
        val order = orders[sourceId]
        val positions = buildList {
            if (order != null) {
                add(Triple(order.popular, 0, POPULAR))
                add(Triple(order.latest, 1, LATEST))
            }
            bySource[sourceId].orEmpty().forEach { add(Triple(it.sortOrder, 2, it)) }
        }
            .sortedWith(compareBy({ it.first }, { it.second }))
            .map { it.third }
        positions.forEachIndexed { index, entry ->
            if (entry is StoredSavedSearch) renumberedSearches += entry.copy(sortOrder = index.toLong())
        }
        if (order != null) {
            renumberedOrders[sourceId] = ListingOrder(
                popular = positions.indexOf(POPULAR).toLong(),
                latest = positions.indexOf(LATEST).toLong(),
            )
        }
    }
    return renumberedSearches to renumberedOrders
}

/**
 * The position restored saved searches of a source are numbered from: after its [sortOrders] and [listingOrder].
 */
fun restoreOffset(sortOrders: List<Long>, listingOrder: ListingOrder?): Long {
    val positions = sortOrders + listOfNotNull(listingOrder?.popular, listingOrder?.latest)
    return positions.maxOrNull()?.plus(1)?.coerceAtLeast(0) ?: 0
}

private val POPULAR = Any()
private val LATEST = Any()
