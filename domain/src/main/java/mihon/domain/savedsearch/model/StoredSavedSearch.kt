package mihon.domain.savedsearch.model

/**
 * A saved search with its filters as stored, so a backup keeps searches this version can't read.
 */
data class StoredSavedSearch(
    val sourceId: Long,
    val name: String,
    val query: String?,
    val filters: String,
    val isDefault: Boolean,
    val sortOrder: Long,
    val hidden: Boolean,
)
