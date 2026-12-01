package eu.kanade.tachiyomi.ui.browse.source.browse

import eu.kanade.tachiyomi.source.model.Filter
import eu.kanade.tachiyomi.source.model.FilterList
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import org.junit.jupiter.api.Test

class FilterTreeTest {

    @Test
    fun `nodes have index path ids and groups hold their children`() {
        val tree = FilterTree(sourceFilters())

        tree.nodes.map { it.id } shouldContainExactly listOf("0", "1", "2", "3", "4", "5", "6")
        val genres = tree.nodes[1] as GroupNode
        genres.children.map { it.id } shouldContainExactly listOf("1/0", "1/1", "1/2")
        genres.children.map { it.parentId } shouldContainExactly listOf("1", "1", "1")
        (tree.nodes[5] as SortNode).optionIds shouldContainExactly listOf("5/0", "5/1", "5/2")
    }

    @Test
    fun `setting a value writes it through to the source's filter`() {
        val filters = sourceFilters()
        val tree = FilterTree(filters)

        tree.node<CheckBoxNode>("2").set(true)
        tree.node<TriStateNode>("1/1").set(Filter.TriState.STATE_EXCLUDE)

        (filters[2] as Filter.CheckBox).state shouldBe true
        ((filters[1] as Filter.Group<*>).state[1] as Filter.TriState).state shouldBe Filter.TriState.STATE_EXCLUDE
        tree.node<CheckBoxNode>("2").value shouldBe true
    }

    @Test
    fun `values set on the filters directly are read in`() {
        val filters = sourceFilters()
        val tree = FilterTree(filters)

        (filters[2] as Filter.CheckBox).state = true
        tree.readFilters()

        tree.node<CheckBoxNode>("2").value shouldBe true
    }

    @Test
    fun `the layout tells lists apart by their filters and options, not their values`() {
        val changedValues = sourceFilters().apply { (this[2] as Filter.CheckBox).state = true }

        FilterTree(changedValues).layout shouldBe FilterTree(sourceFilters()).layout
        FilterTree(FilterList(sourceFilters().drop(1))).layout shouldNotBe FilterTree(sourceFilters()).layout
    }

    private inline fun <reified T : FilterNode> FilterTree.node(id: String): T = findNode(nodes, id) as T

    private fun findNode(nodes: List<FilterNode>, id: String): FilterNode? = nodes.firstNotNullOfOrNull {
        if (it.id == id) it else (it as? GroupNode)?.let { group -> findNode(group.children, id) }
    }
}

internal class CheckBox(name: String) : Filter.CheckBox(name)
internal class TriState(name: String) : Filter.TriState(name)
internal class Text(name: String) : Filter.Text(name)
internal class Select(name: String, values: Array<String>) : Filter.Select<String>(name, values)
internal class Sort(name: String, values: Array<String>) : Filter.Sort(name, values)
internal class Group(name: String, filters: List<Filter<*>>) : Filter.Group<Filter<*>>(name, filters)

internal fun sourceFilters() = FilterList(
    Filter.Header("Tags"),
    Group("Genres", listOf(TriState("Action"), TriState("Romance"), TriState("Comédie"))),
    CheckBox("Completed"),
    Filter.Separator(),
    Select("Status", arrayOf("Any", "Ongoing", "Completed")),
    Sort("Order by", arrayOf("Latest", "Popular", "Alphabetical")),
    Text("Author"),
)
