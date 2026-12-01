package eu.kanade.tachiyomi.ui.browse.source.browse

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import eu.kanade.tachiyomi.source.model.Filter
import eu.kanade.tachiyomi.source.model.FilterList

/**
 * The filters of one [FilterList] as the sheet shows them. The tree is built once per list and never changes; each
 * value lives in snapshot state and is written through to the source's [Filter].
 */
@Stable
class FilterTree(val filters: FilterList) {

    val nodes: List<FilterNode>

    private val valueNodes = ArrayList<ValueNode<*>>()

    /**
     * Changes whenever the filters or their options do, for state kept per layout.
     */
    val layout: Int

    init {
        var layout = 0
        fun build(filters: List<*>, parentId: String?): List<FilterNode> {
            return filters.mapIndexedNotNull { position, filter ->
                if (filter !is Filter<*>) return@mapIndexedNotNull null
                val id = if (parentId == null) "$position" else "$parentId/$position"
                val node = when (filter) {
                    is Filter.Header -> HeaderNode(id, parentId, filter.name)
                    is Filter.Separator -> SeparatorNode(id, parentId)
                    is Filter.Group<*> -> GroupNode(id, parentId, filter.name, build(filter.state, id))
                    is Filter.CheckBox -> CheckBoxNode(id, parentId, filter)
                    is Filter.TriState -> TriStateNode(id, parentId, filter)
                    is Filter.Text -> TextNode(id, parentId, filter)
                    is Filter.Select<*> -> SelectNode(id, parentId, filter)
                    is Filter.Sort -> SortNode(id, parentId, filter)
                }
                layout = 31 * (31 * layout + id.hashCode()) + filter.name.hashCode()
                when (node) {
                    is SelectNode -> layout = 31 * layout + node.options.hashCode()
                    is SortNode -> layout = 31 * layout + node.options.hashCode()
                    else -> {}
                }
                if (node is ValueNode<*>) valueNodes += node
                node
            }
        }
        nodes = build(filters, null)
        this.layout = layout
    }

    /**
     * Takes in values set on [filters] directly.
     */
    fun readFilters() {
        valueNodes.forEach { it.read() }
    }
}

/**
 * A row of the filter sheet, or a group or sort of rows.
 *
 * @property id the index path of the filter, e.g. `3/12` for the 13th filter of the 4th one's group.
 * @property parentId the id of the group holding the filter.
 */
@Stable
sealed class FilterNode(val id: String, val parentId: String?, val name: String)

class HeaderNode(id: String, parentId: String?, name: String) : FilterNode(id, parentId, name)

class SeparatorNode(id: String, parentId: String?) : FilterNode(id, parentId, "")

class GroupNode(id: String, parentId: String?, name: String, val children: List<FilterNode>) :
    FilterNode(id, parentId, name)

sealed class ValueNode<T>(
    id: String,
    parentId: String?,
    private val filter: Filter<T>,
) : FilterNode(id, parentId, filter.name) {

    private var state by mutableStateOf(filter.state)

    val value: T get() = state

    fun set(value: T) {
        filter.state = value
        state = value
    }

    internal fun read() {
        state = filter.state
    }
}

class CheckBoxNode internal constructor(id: String, parentId: String?, filter: Filter.CheckBox) :
    ValueNode<Boolean>(id, parentId, filter)

class TriStateNode internal constructor(id: String, parentId: String?, filter: Filter.TriState) :
    ValueNode<Int>(id, parentId, filter)

class TextNode internal constructor(id: String, parentId: String?, filter: Filter.Text) :
    ValueNode<String>(id, parentId, filter)

class SelectNode internal constructor(id: String, parentId: String?, filter: Filter.Select<*>) :
    ValueNode<Int>(id, parentId, filter) {
    val values: Array<*> = filter.values
    val options: List<String> = values.map { it.toString() }
}

class SortNode internal constructor(id: String, parentId: String?, filter: Filter.Sort) :
    ValueNode<Filter.Sort.Selection?>(id, parentId, filter) {
    val options: List<String> = filter.values.asList()
    internal val optionIds = options.indices.map { "$id/$it" }
}
