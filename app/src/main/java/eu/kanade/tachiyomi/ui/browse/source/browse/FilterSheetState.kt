package eu.kanade.tachiyomi.ui.browse.source.browse

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import eu.kanade.tachiyomi.source.model.FilterList
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import logcat.LogPriority
import mihon.domain.savedsearch.model.SavedFilter
import tachiyomi.core.common.util.system.logcat

/**
 * The source filter sheet's filters, and the only way to get new filters from the source.
 *
 * @param loadDispatcher where the source builds its lists.
 */
@Stable
class FilterSheetState(
    private val loadDispatcher: CoroutineDispatcher,
    private val getFilterList: suspend () -> FilterList,
) {
    /**
     * The filters the sheet shows, null until a list is loaded.
     */
    var tree by mutableStateOf<FilterTree?>(null)
        private set

    /**
     * Whether a load the user is waiting for is running.
     */
    var busy by mutableStateOf(false)
        private set

    private val mutex = Mutex()
    private var busyLoads = 0

    /**
     * A fresh list from the source, or null when the source failed to build one.
     *
     * @param showBusy whether the user waits for it, so the sheet shows it's busy.
     */
    suspend fun load(showBusy: Boolean = true): FilterTree? {
        if (showBusy) {
            busyLoads++
            busy = true
        }
        return try {
            // Cancelling a load doesn't stop the source building its list, so the next waits for it
            mutex.withLock { withContext(loadDispatcher) { FilterTree(getFilterList()) } }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logcat(LogPriority.ERROR, e) { "Failed to get the source's filters" }
            null
        } finally {
            if (showBusy) busy = --busyLoads > 0
        }
    }

    /**
     * Shows [tree], compared with [applied], what the browse screen shows.
     */
    fun show(tree: FilterTree, applied: List<SavedFilter>) {
        tree.setApplied(applied)
        this.tree = tree
    }
}
