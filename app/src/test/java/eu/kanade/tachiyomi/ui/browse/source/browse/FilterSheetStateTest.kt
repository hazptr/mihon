package eu.kanade.tachiyomi.ui.browse.source.browse

import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test

class FilterSheetStateTest {

    @Test
    fun `a load is busy only while the user waits for it`() = runTest {
        val state = sheetState()

        val shown = async(start = CoroutineStart.UNDISPATCHED) { state.load() }
        state.busy shouldBe true
        shown.await()
        state.busy shouldBe false

        val quiet = async(start = CoroutineStart.UNDISPATCHED) { state.load(showBusy = false) }
        state.busy shouldBe false
        quiet.await()
    }

    @Test
    fun `a source failing to build its list gives no tree and keeps the shown one`() = runTest {
        var fail = false
        val state = FilterSheetState(StandardTestDispatcher(testScheduler)) {
            if (fail) error("broken") else sourceFilters()
        }
        val tree = state.load()!!
        state.show(tree, emptyList())

        fail = true
        state.load().shouldBeNull()
        state.tree shouldBe tree
        state.busy shouldBe false
    }

    private fun TestScope.sheetState() = FilterSheetState(StandardTestDispatcher(testScheduler)) { sourceFilters() }
}
