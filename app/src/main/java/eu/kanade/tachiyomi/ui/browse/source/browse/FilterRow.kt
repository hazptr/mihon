package eu.kanade.tachiyomi.ui.browse.source.browse

import androidx.compose.runtime.Immutable

/**
 * A row of the filter sheet's list.
 */
@Immutable
sealed interface FilterRow {
    val key: String

    /**
     * The id of the group or sort holding the row.
     */
    val parentId: String?

    /**
     * A filter shown as one row: a header, separator, check box, tri-state, text or select.
     */
    data class Item(val node: FilterNode) : FilterRow {
        override val key get() = node.id
        override val parentId get() = node.parentId
    }

    /**
     * The heading of a group or sort, followed by its rows when [expanded].
     *
     * @property size how many rows the group or sort holds.
     */
    data class Heading(val node: FilterNode, val expanded: Boolean, val size: Int) : FilterRow {
        override val key get() = node.id
        override val parentId get() = node.parentId
    }

    data class SortOption(val node: SortNode, val index: Int) : FilterRow {
        override val key get() = node.optionIds[index]
        override val parentId get() = node.id
    }
}

/**
 * The rows for [nodes], with the rows of a group or sort after its heading while it is expanded.
 *
 * @param isExpanded whether the group or sort [id] is expanded.
 */
fun filterRows(nodes: List<FilterNode>, isExpanded: (id: String) -> Boolean): List<FilterRow> {
    val rows = ArrayList<FilterRow>()
    fun add(nodes: List<FilterNode>) {
        for (node in nodes) {
            when (node) {
                is SortNode -> {
                    val expanded = isExpanded(node.id)
                    rows += FilterRow.Heading(node, expanded, node.options.size)
                    if (expanded) node.options.indices.mapTo(rows) { FilterRow.SortOption(node, it) }
                }
                is GroupNode -> {
                    val expanded = isExpanded(node.id)
                    rows += FilterRow.Heading(node, expanded, node.children.size)
                    if (expanded) add(node.children)
                }
                else -> rows += FilterRow.Item(node)
            }
        }
    }
    add(nodes)
    return rows
}
