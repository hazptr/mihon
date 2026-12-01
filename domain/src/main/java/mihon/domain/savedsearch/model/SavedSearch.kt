package mihon.domain.savedsearch.model

data class SavedSearch(
    val id: Long,
    val sourceId: Long,
    val name: String,
    val query: String?,
    val filters: List<SavedFilter>,
    val isDefault: Boolean,
    /**
     * Whether the browse screen leaves out its chip.
     */
    val hidden: Boolean = false,
    val sortOrder: Long = 0,
)
