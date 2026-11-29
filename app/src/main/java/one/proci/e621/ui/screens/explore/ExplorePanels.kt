package one.proci.e621.ui.screens.explore

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.InputChip
import androidx.compose.material3.InputChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import one.proci.e621.R
import one.proci.e621.data.model.CategorizedTag
import one.proci.e621.data.model.TagCategory
import one.proci.e621.data.util.formatCount
import one.proci.e621.ui.components.NetworkImage
import one.proci.e621.ui.components.RainbowLinearIndicator
import one.proci.e621.ui.screens.detail.TagActions
import one.proci.e621.ui.screens.detail.TagMenuHost

internal val ExcludedChipRed = Color(0xFFFF4D5E)

// --- shared query pieces -----------------------------------------------------------------------

@Composable
internal fun QueryTermChip(term: QueryTerm, category: TagCategory, onRemove: () -> Unit) {
    InputChip(
        selected = true,
        onClick = onRemove,
        label = { Text((if (term.excluded) "−" else "") + term.name.replace('_', ' ')) },
        leadingIcon = {
            Box(Modifier.size(8.dp).clip(RoundedCornerShape(50)).background(if (term.excluded) ExcludedChipRed else starColor(category)))
        },
        trailingIcon = {
            Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.explore_remove_term), Modifier.size(InputChipDefaults.IconSize))
        },
    )
}

@Composable
internal fun CountLabel(count: CountState, modifier: Modifier = Modifier) {
    Box(modifier) {
        when (count) {
            CountState.Loading -> RainbowLinearIndicator(Modifier.width(72.dp).height(10.dp).align(Alignment.CenterStart))
            else -> Text(countText(count), style = MaterialTheme.typography.titleSmall)
        }
    }
}

@Composable
internal fun SearchButton(onSearch: () -> Unit, modifier: Modifier = Modifier) {
    Button(onClick = onSearch, modifier = modifier) {
        Icon(Icons.Filled.Search, contentDescription = null, Modifier.size(18.dp))
        Spacer(Modifier.width(6.dp))
        Text(stringResource(R.string.explore_search))
    }
}

@Composable
internal fun countText(c: CountState): String = when (c) {
    is CountState.About -> stringResource(R.string.explore_count_about, formatCount(c.count))
    is CountState.Exact -> pluralStringResource(R.plurals.explore_count_exact, c.count, c.count)
    is CountState.AtLeast -> stringResource(R.string.explore_count_at_least, c.count)
    CountState.Failed -> stringResource(R.string.explore_count_failed)
    CountState.Idle, CountState.Loading -> ""
}

// --- two-pane side panel -------------------------------------------------------------------------

/**
 * Right-hand pane on wide windows: the chain as wrapping chips, the count, a 3-wide grid of
 * previews, and Search pinned at the bottom.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ExploreSidePanel(
    state: ExploreState,
    actions: ExploreActions,
    onRemove: (String) -> Unit,
    onSearch: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(color = MaterialTheme.colorScheme.surfaceContainer, modifier = modifier.fillMaxHeight()) {
        Column(Modifier.statusBarsPadding().navigationBarsPadding().padding(20.dp)) {
            Text(stringResource(R.string.explore_your_search), style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(12.dp))
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                if (state.query.isEmpty()) {
                    Text(
                        stringResource(R.string.explore_hint),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        for (term in state.query) {
                            QueryTermChip(term, state.nodes[term.name]?.category ?: TagCategory.GENERAL) { onRemove(term.name) }
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    CountLabel(state.count, Modifier.height(24.dp))
                    Spacer(Modifier.height(12.dp))
                    PreviewGrid(state, actions)
                }
            }
            if (state.query.isNotEmpty()) {
                Spacer(Modifier.height(12.dp))
                SearchButton(onSearch, Modifier.fillMaxWidth())
            }
        }
    }
}

@Composable
private fun PreviewGrid(state: ExploreState, actions: ExploreActions) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        for (row in state.previews.chunked(3)) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                for (post in row) {
                    NetworkImage(
                        model = post.preview.url,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .weight(1f)
                            .aspectRatio(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { actions.onOpenPost(post.id) },
                    )
                }
                repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

// --- list view -------------------------------------------------------------------------------------

/**
 * The same graph as grouped chips: what's in the search, the opening ring, and stars that
 * arrived by expanding. It's the accessible fallback (the canvas is opaque to TalkBack) and an
 * easier read on small screens. Tap toggles exactly like tapping a star; long-press opens the
 * tag menu.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ExploreList(
    state: ExploreState,
    tagActions: TagActions,
    onToggle: (String) -> Unit,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
) {
    val stars = state.nodes.values.filter { !it.isHub }
    fun strength(n: StarNode) = n.weights.values.maxOrNull() ?: 0
    val picked = stars.filter { it.selection != Selection.NONE }
        .sortedBy { n -> state.query.indexOfFirst { it.name == n.name }.let { if (it < 0) Int.MAX_VALUE else it } }
    val ring = stars.filter { it.selection == Selection.NONE && !it.isNew }.sortedByDescending(::strength)
    val fresh = stars.filter { it.selection == Selection.NONE && it.isNew }.sortedByDescending(::strength)
    val sections = listOf(
        R.string.explore_section_picked to picked,
        R.string.explore_section_related to ring,
        R.string.explore_section_new to fresh,
    ).filter { it.second.isNotEmpty() }

    LazyColumn(modifier.fillMaxSize(), contentPadding = contentPadding) {
        for ((title, nodes) in sections) {
            item(key = "h$title") {
                Text(
                    stringResource(title),
                    style = MaterialTheme.typography.titleSmall,
                    color = Color.White.copy(alpha = 0.7f),
                    modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 8.dp),
                )
            }
            item(key = "s$title") {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(horizontal = 16.dp),
                ) {
                    for (n in nodes) StarChip(n, tagActions, onToggle)
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun StarChip(node: StarNode, tagActions: TagActions, onToggle: (String) -> Unit) {
    var menuOpen by remember { mutableStateOf(false) }
    val colour = starColor(node.category)
    val shape = RoundedCornerShape(50)
    val selectedDesc = stringResource(R.string.explore_state_selected)
    val excludedDesc = stringResource(R.string.explore_state_excluded)
    Box {
        Row(
            Modifier
                .clip(shape)
                .background(
                    when (node.selection) {
                        Selection.SELECTED -> colour.copy(alpha = 0.28f)
                        Selection.EXCLUDED -> ExcludedChipRed.copy(alpha = 0.18f)
                        Selection.NONE -> Color.White.copy(alpha = if (node.isNew) 0.05f else 0.09f)
                    },
                )
                .border(
                    1.dp,
                    when (node.selection) {
                        Selection.SELECTED -> colour
                        Selection.EXCLUDED -> ExcludedChipRed
                        Selection.NONE -> colour.copy(alpha = if (node.isNew) 0.35f else 0.55f)
                    },
                    shape,
                )
                .combinedClickable(onClick = { onToggle(node.name) }, onLongClick = { menuOpen = true })
                .semantics {
                    when (node.selection) {
                        Selection.SELECTED -> stateDescription = selectedDesc
                        Selection.EXCLUDED -> stateDescription = excludedDesc
                        Selection.NONE -> Unit
                    }
                }
                .padding(horizontal = 12.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(8.dp).clip(shape).background(if (node.selection == Selection.EXCLUDED) ExcludedChipRed else colour))
            Spacer(Modifier.width(8.dp))
            Text(
                (if (node.selection == Selection.EXCLUDED) "−" else "") + node.name.replace('_', ' '),
                color = Color.White,
                fontWeight = if (node.selection == Selection.SELECTED) FontWeight.SemiBold else null,
                style = MaterialTheme.typography.labelLarge,
            )
            Spacer(Modifier.width(6.dp))
            Text(formatCount(node.postCount), color = Color.White.copy(alpha = 0.55f), style = MaterialTheme.typography.labelSmall)
        }
        TagMenuHost(
            tag = CategorizedTag(node.name, node.category),
            actions = tagActions,
            expanded = menuOpen,
            onDismiss = { menuOpen = false },
        )
    }
}
