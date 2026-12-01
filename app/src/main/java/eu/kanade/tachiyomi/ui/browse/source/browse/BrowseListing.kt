package eu.kanade.tachiyomi.ui.browse.source.browse

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.vector.ImageVector
import mihon.domain.savedsearch.model.SavedSearch
import mihon.icons.materialsymbols.MaterialSymbols
import mihon.icons.materialsymbols.rounded.Bookmark
import mihon.icons.materialsymbols.rounded.Verified
import mihon.icons.materialsymbols.roundedfilled.Favorite
import mihon.icons.materialsymbols.roundedfilled.Star
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.i18n.stringResource

/**
 * What a chip on the browse screen lists.
 */
@Immutable
sealed interface BrowseListing {
    data object Popular : BrowseListing
    data object Latest : BrowseListing
    data class Saved(val savedSearch: SavedSearch) : BrowseListing
}

val BrowseListing.icon: ImageVector
    get() = when (this) {
        BrowseListing.Popular -> MaterialSymbols.RoundedFilled.Favorite
        BrowseListing.Latest -> MaterialSymbols.Rounded.Verified
        is BrowseListing.Saved -> if (savedSearch.isDefault) {
            MaterialSymbols.RoundedFilled.Star
        } else {
            MaterialSymbols.Rounded.Bookmark
        }
    }

val BrowseListing.label: String
    @Composable
    get() = when (this) {
        BrowseListing.Popular -> stringResource(MR.strings.popular)
        BrowseListing.Latest -> stringResource(MR.strings.latest)
        is BrowseListing.Saved -> savedSearch.name
    }

/**
 * Popular, Latest when the source has it, then [savedSearches] in their order.
 */
fun browseListings(savedSearches: List<SavedSearch>, supportsLatest: Boolean): List<BrowseListing> = buildList {
    add(BrowseListing.Popular)
    if (supportsLatest) add(BrowseListing.Latest)
    savedSearches.forEach { add(BrowseListing.Saved(it)) }
}
