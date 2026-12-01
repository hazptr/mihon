package eu.kanade.tachiyomi.ui.browse.source.browse

import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import eu.kanade.presentation.components.AdaptiveSheet
import eu.kanade.tachiyomi.source.model.Filter
import kotlinx.coroutines.delay
import mihon.icons.materialsymbols.MaterialSymbols
import mihon.icons.materialsymbols.rounded.KeyboardArrowDown
import mihon.icons.materialsymbols.rounded.KeyboardArrowUp
import mihon.icons.materialsymbols.rounded.Refresh
import tachiyomi.core.common.preference.TriState
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.components.CheckboxItem
import tachiyomi.presentation.core.components.HeadingItem
import tachiyomi.presentation.core.components.SelectItem
import tachiyomi.presentation.core.components.SettingsItemsPaddings
import tachiyomi.presentation.core.components.SortItem
import tachiyomi.presentation.core.components.TextItem
import tachiyomi.presentation.core.components.TriStateIcons
import tachiyomi.presentation.core.components.TriStateItem
import tachiyomi.presentation.core.components.material.padding
import tachiyomi.presentation.core.components.rememberTriStateIcons
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.theme.header

/**
 * @param onReset puts the source's defaults into the sheet.
 */
@Composable
fun SourceFilterDialog(
    state: FilterSheetState,
    onDismissRequest: () -> Unit,
    onReset: () -> Unit,
    onFilter: () -> Unit,
    snackbarHostState: SnackbarHostState? = null,
) {
    AdaptiveSheet(onDismissRequest = onDismissRequest) {
        val tree = state.tree ?: return@AdaptiveSheet
        FilterSheet(
            tree = tree,
            state = state,
            onReset = onReset,
            onFilter = {
                onFilter()
                onDismissRequest()
            },
            snackbarHostState = snackbarHostState,
        )
    }
}

@Composable
private fun FilterSheet(
    tree: FilterTree,
    state: FilterSheetState,
    onReset: () -> Unit,
    onFilter: () -> Unit,
    snackbarHostState: SnackbarHostState?,
) {
    val expansion = rememberSaveable(tree.layout, saver = Expansion.Saver) { Expansion() }
    val rows = remember(tree, expansion) { derivedStateOf { filterRows(tree.nodes) { it in expansion.expanded } } }

    Column {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    start = SettingsItemsPaddings.Horizontal,
                    end = SettingsItemsPaddings.Horizontal,
                    top = 16.dp,
                    bottom = 8.dp,
                ),
            horizontalArrangement = Arrangement.End,
        ) {
            ResetButton(busy = state.busy, onClick = onReset)
        }
        Box(modifier = Modifier.weight(1f, fill = false)) {
            FilterList(rows = rows, expansion = expansion)
            snackbarHostState?.let {
                SnackbarHost(hostState = it, modifier = Modifier.align(Alignment.BottomCenter))
            }
        }
        HorizontalDivider()
        Row(
            modifier = Modifier
                .height(IntrinsicSize.Min)
                .padding(horizontal = SettingsItemsPaddings.Horizontal, vertical = 12.dp),
        ) {
            Button(
                onClick = onFilter,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
                enabled = !state.busy,
                contentPadding = FilterSheetButtonPadding,
            ) {
                Text(
                    text = stringResource(MR.strings.action_filter),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun ResetButton(busy: Boolean, onClick: () -> Unit) {
    val containerColor = filterSheetRaisedColor()
    FilledTonalIconButton(
        onClick = onClick,
        modifier = Modifier.size(56.dp),
        enabled = !busy,
        colors = IconButtonDefaults.filledTonalIconButtonColors(containerColor = containerColor),
    ) {
        if (rememberDelayedBusy(busy)) {
            CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
        } else {
            Icon(
                imageVector = MaterialSymbols.Rounded.Refresh,
                contentDescription = stringResource(MR.strings.sourceFilterSheet_reset),
            )
        }
    }
}

internal val FilterSheetButtonPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)

@Composable
internal fun rememberDelayedBusy(busy: Boolean): Boolean {
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(busy) {
        if (busy) delay(BUSY_INDICATOR_DELAY_MS)
        shown = busy
    }
    return shown
}

/**
 * The colour of what sits on the sheet, like its search bar and menus. Derived from the sheet's own colour, as the
 * surface container colours are too close together in some themes.
 */
@Composable
@ReadOnlyComposable
internal fun filterSheetRaisedColor(): Color {
    return MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)
        .compositeOver(MaterialTheme.colorScheme.surfaceContainerHigh)
}

/**
 * Which groups and sorts the user expanded.
 */
@Stable
private class Expansion(expanded: Set<String> = emptySet()) {
    var expanded by mutableStateOf(expanded)

    /**
     * The group or sort the user just opened, whose rows fade in.
     */
    var fading by mutableStateOf<String?>(null)

    fun toggle(row: FilterRow.Heading) {
        val id = row.node.id
        fading = id.takeIf { !row.expanded && row.size <= FADE_MAX_ROWS }
        expanded = if (row.expanded) expanded - id else expanded + id
    }

    companion object {
        val Saver = Saver<Expansion, ArrayList<String>>(
            save = { ArrayList(it.expanded) },
            restore = { Expansion(it.toSet()) },
        )
    }
}

@Composable
private fun FilterList(
    rows: State<List<FilterRow>>,
    expansion: Expansion,
) {
    val triStateIcons = rememberTriStateIcons()
    val fading = expansion.fading
    LaunchedEffect(fading) {
        if (fading != null) {
            delay(FADE_MS.toLong())
            expansion.fading = null
        }
    }
    LazyColumn {
        items(items = rows.value, key = { it.key }, contentType = { it.contentType() }) { row ->
            Box(
                modifier = if (fading != null && row.parentId == fading) {
                    Modifier.animateItem(fadeInSpec = tween(FADE_MS), fadeOutSpec = null, placementSpec = null)
                } else {
                    Modifier
                },
            ) {
                when (row) {
                    is FilterRow.Heading -> FilterHeading(row) { expansion.toggle(row) }
                    is FilterRow.Item -> FilterItem(row.node, triStateIcons)
                    is FilterRow.SortOption -> SortOptionItem(row.node, row.index)
                }
            }
        }
    }
}

@Composable
private fun FilterHeading(row: FilterRow.Heading, onToggle: () -> Unit) {
    val state = stringResource(
        if (row.expanded) MR.strings.sourceFilterSheet_expanded else MR.strings.sourceFilterSheet_collapsed,
    )
    val action = stringResource(
        if (row.expanded) MR.strings.sourceFilterSheet_collapse else MR.strings.sourceFilterSheet_expand,
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClickLabel = action, onClick = onToggle)
            .semantics {
                heading()
                stateDescription = state
            }
            .padding(horizontal = SettingsItemsPaddings.Horizontal, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = row.node.name,
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.header,
        )
        Icon(
            imageVector = if (row.expanded) {
                MaterialSymbols.Rounded.KeyboardArrowUp
            } else {
                MaterialSymbols.Rounded.KeyboardArrowDown
            },
            contentDescription = null,
        )
    }
}

@Composable
private fun FilterItem(node: FilterNode, triStateIcons: TriStateIcons) {
    when (node) {
        is HeaderNode -> HeadingItem(node.name)
        is SeparatorNode -> HorizontalDivider()
        is CheckBoxNode -> {
            val checked = node.value
            CheckboxItem(label = node.name, checked = checked) { node.set(!checked) }
        }
        is TriStateNode -> {
            TriStateItem(label = node.name, state = node.value.toTriState(), icons = triStateIcons) {
                node.set(it.toFilterState())
            }
        }
        is TextNode -> TextItem(label = node.name, value = node.value, onChange = node::set)
        is SelectNode -> SelectItem(label = node.name, options = node.values, selectedIndex = node.value) {
            node.set(it)
        }
        is GroupNode, is SortNode -> {}
    }
}

@Composable
private fun SortOptionItem(node: SortNode, index: Int) {
    val selection = node.value
    val ascending = selection?.ascending?.takeIf { selection.index == index }
    SortItem(
        label = node.options[index],
        sortDescending = ascending?.not(),
        onClick = {
            node.set(
                Filter.Sort.Selection(
                    index = index,
                    ascending = if (selection?.index == index) !selection.ascending else selection?.ascending ?: true,
                ),
            )
        },
    )
}

private fun Int.toTriState(): TriState = when (this) {
    Filter.TriState.STATE_INCLUDE -> TriState.ENABLED_IS
    Filter.TriState.STATE_EXCLUDE -> TriState.ENABLED_NOT
    else -> TriState.DISABLED
}

private fun TriState.toFilterState(): Int = when (this) {
    TriState.DISABLED -> Filter.TriState.STATE_IGNORE
    TriState.ENABLED_IS -> Filter.TriState.STATE_INCLUDE
    TriState.ENABLED_NOT -> Filter.TriState.STATE_EXCLUDE
}

private fun FilterRow.contentType(): Int = when (this) {
    is FilterRow.Heading -> 0
    is FilterRow.SortOption -> 1
    is FilterRow.Item -> when (node) {
        is HeaderNode -> 2
        is SeparatorNode -> 3
        is CheckBoxNode -> 4
        is TriStateNode -> 5
        is TextNode -> 6
        is SelectNode -> 7
        else -> 8
    }
}

private const val FADE_MAX_ROWS = 50
private const val FADE_MS = 220
private const val BUSY_INDICATOR_DELAY_MS = 250L
