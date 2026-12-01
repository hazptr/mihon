package eu.kanade.tachiyomi.ui.browse.source.browse

import eu.kanade.tachiyomi.source.model.FilterList
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test

class FilterRowsTest {

    private val tree = FilterTree(sourceFilters())

    private fun keys(expanded: Set<String> = emptySet(), tree: FilterTree = this.tree): List<String> {
        return filterRows(tree.nodes) { it in expanded }.map { it.key }
    }

    @Test
    fun `collapsed groups and sorts show only their heading`() {
        keys() shouldContainExactly listOf("0", "1", "2", "3", "4", "5", "6")
    }

    @Test
    fun `expanded groups and sorts show their rows after the heading`() {
        keys(expanded = setOf("1", "5")) shouldContainExactly
            listOf("0", "1", "1/0", "1/1", "1/2", "2", "3", "4", "5", "5/0", "5/1", "5/2", "6")
    }

    @Test
    fun `nested groups show their rows only when every group above is expanded`() {
        val nested = FilterTree(FilterList(Group("Outer", listOf(Group("Inner", listOf(CheckBox("Deep")))))))
        keys(expanded = setOf("0/0"), tree = nested) shouldContainExactly listOf("0")
        keys(expanded = setOf("0", "0/0"), tree = nested) shouldContainExactly listOf("0", "0/0", "0/0/0")
    }

    @Test
    fun `rows know the group or sort holding them`() {
        filterRows(tree.nodes) { true }
            .associate { it.key to it.parentId }
            .filterKeys { it in setOf("1", "1/0", "5/2") } shouldBe mapOf("1" to null, "1/0" to "1", "5/2" to "5")
    }

    @Test
    fun `headings tell how many rows they hold`() {
        filterRows(tree.nodes) { false }
            .filterIsInstance<FilterRow.Heading>()
            .map { it.size } shouldContainExactly listOf(3, 3)
    }
}
