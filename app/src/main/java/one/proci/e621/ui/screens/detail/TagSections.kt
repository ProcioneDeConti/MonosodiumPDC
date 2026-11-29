package one.proci.e621.ui.screens.detail

import one.proci.e621.ui.components.RainbowSpinner
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountTree
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Brush
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import one.proci.e621.R
import one.proci.e621.data.model.CategorizedTag
import one.proci.e621.data.model.TagCategory
import one.proci.e621.ui.components.CautionStripeBrush
import one.proci.e621.ui.components.DTextView
import one.proci.e621.ui.theme.TagArtist
import one.proci.e621.ui.theme.TagCharacter
import one.proci.e621.ui.theme.TagCopyright
import one.proci.e621.ui.theme.TagGeneral
import one.proci.e621.ui.theme.TagSpecies
import one.proci.e621.ui.theme.ChipShape

private val TAG_SECTION_ORDER = listOf(
    TagCategory.ARTIST,
    TagCategory.CONTRIBUTOR,
    TagCategory.COPYRIGHT,
    TagCategory.CHARACTER,
    TagCategory.SPECIES,
    TagCategory.GENERAL,
    TagCategory.LORE,
    TagCategory.META,
)

@Composable
internal fun TagSections(
    tags: List<CategorizedTag>,
    onAddToBlacklist: (String) -> Unit,
    onSearch: (String) -> Unit,
    onAddToSearch: (String) -> Unit,
    onExcludeFromSearch: (String) -> Unit,
    onFetchRelated: suspend (String) -> List<CategorizedTag>,
    onFetchWiki: (suspend (String) -> String?)?,
    onOpenArtist: ((String) -> Unit)?,
    highlightedTags: Set<String>,
) {
    val grouped = tags.groupBy { it.category }
    Column {
        TAG_SECTION_ORDER.forEach { category ->
            val items = grouped[category]
            if (!items.isNullOrEmpty()) {
                TagSection(
                    category = category,
                    tags = items,
                    onAddToBlacklist = onAddToBlacklist,
                    onSearch = onSearch,
                    onAddToSearch = onAddToSearch,
                    onExcludeFromSearch = onExcludeFromSearch,
                    onFetchRelated = onFetchRelated,
                    onFetchWiki = onFetchWiki,
                    onOpenArtist = onOpenArtist,
                    highlightedTags = highlightedTags,
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TagSection(
    category: TagCategory,
    tags: List<CategorizedTag>,
    onAddToBlacklist: (String) -> Unit,
    onSearch: (String) -> Unit,
    onAddToSearch: (String) -> Unit,
    onExcludeFromSearch: (String) -> Unit,
    onFetchRelated: suspend (String) -> List<CategorizedTag>,
    onFetchWiki: (suspend (String) -> String?)?,
    onOpenArtist: ((String) -> Unit)?,
    highlightedTags: Set<String>,
) {
    val headerColor = when (category) {
        TagCategory.ARTIST -> TagArtist
        TagCategory.COPYRIGHT -> TagCopyright
        TagCategory.CHARACTER -> TagCharacter
        TagCategory.SPECIES -> TagSpecies
        TagCategory.CONTRIBUTOR, TagCategory.GENERAL, TagCategory.LORE, TagCategory.META -> Color.White
    }
    val label = when (category) {
        TagCategory.ARTIST -> "Artists"
        TagCategory.CONTRIBUTOR -> "Contributors"
        TagCategory.COPYRIGHT -> "Copyright"
        TagCategory.CHARACTER -> "Characters"
        TagCategory.SPECIES -> "Species"
        TagCategory.GENERAL -> "General"
        TagCategory.LORE -> "Lore"
        TagCategory.META -> "Meta"
    }
    Column(modifier = Modifier.padding(top = 12.dp)) {
        Text(
            text = "$label · ${tags.size}",
            color = headerColor,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
        )
        FlowRow(
            modifier = Modifier.padding(top = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            tags.forEach { tag ->
                TagChip(
                    tag = tag,
                    onAddToBlacklist = onAddToBlacklist,
                    onSearch = onSearch,
                    onAddToSearch = onAddToSearch,
                    onExcludeFromSearch = onExcludeFromSearch,
                    onFetchRelated = onFetchRelated,
                    onFetchWiki = onFetchWiki,
                    onOpenArtist = onOpenArtist,
                    isBlacklistMatch = tag.name.lowercase() in highlightedTags,
                )
            }
        }
    }
}

@Composable
private fun TagChip(
    tag: CategorizedTag,
    onAddToBlacklist: (String) -> Unit,
    onSearch: (String) -> Unit,
    onAddToSearch: (String) -> Unit,
    onExcludeFromSearch: (String) -> Unit,
    onFetchRelated: suspend (String) -> List<CategorizedTag>,
    onFetchWiki: (suspend (String) -> String?)?,
    onOpenArtist: ((String) -> Unit)?,
    isBlacklistMatch: Boolean = false,
) {
    var showRelated by remember { mutableStateOf(false) }
    var showWiki by remember { mutableStateOf(false) }
    val (background, content) = when (tag.category) {
        TagCategory.ARTIST -> TagArtist to Color.Black
        TagCategory.COPYRIGHT -> TagCopyright to Color.White
        TagCategory.CHARACTER -> TagCharacter to Color.Black
        TagCategory.SPECIES -> TagSpecies to Color.White
        TagCategory.CONTRIBUTOR, TagCategory.GENERAL, TagCategory.LORE, TagCategory.META -> TagGeneral to Color.White
    }
    val shape = ChipShape
    var menuExpanded by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val addedToBlacklistTemplate = stringResource(R.string.tag_added_to_blacklist)

    Box {
        Box(
            modifier = Modifier
                .background(background, shape)
                .then(
                    // Caution-tape border (same as PostThumbnail's "temporarily unhidden" grid
                    // indicator) takes priority - it's telling you *why* this post bypassed the
                    // blacklist, which matters more than the sound_warning callout below.
                    when {
                        isBlacklistMatch -> Modifier.border(2.dp, CautionStripeBrush, shape)
                        // sound_warning is easy to miss among a wall of tags, so it also gets a
                        // border on top of its normal category color.
                        tag.name == "sound_warning" -> Modifier.border(1.5.dp, Color.White, shape)
                        else -> Modifier
                    },
                )
                .clickable { menuExpanded = true }
                .padding(horizontal = 8.dp, vertical = 4.dp),
        ) {
            Text(tag.name.replace('_', ' '), color = content, fontSize = 12.sp)
        }
        DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
            Text(
                text = tag.name.replace('_', ' '),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            )
            HorizontalDivider()
            DropdownMenuItem(
                text = { Text(stringResource(R.string.tag_menu_search)) },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                onClick = {
                    menuExpanded = false
                    onSearch(tag.name)
                },
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.tag_menu_add_to_search)) },
                leadingIcon = { Icon(Icons.Filled.Add, contentDescription = null) },
                onClick = {
                    menuExpanded = false
                    onAddToSearch(tag.name)
                },
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.tag_menu_exclude_from_search)) },
                leadingIcon = { Icon(Icons.Filled.Remove, contentDescription = null) },
                onClick = {
                    menuExpanded = false
                    onExcludeFromSearch(tag.name)
                },
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.tag_menu_related)) },
                leadingIcon = { Icon(Icons.Filled.AccountTree, contentDescription = null) },
                onClick = {
                    menuExpanded = false
                    showRelated = true
                },
            )
            if (tag.category == TagCategory.ARTIST && onOpenArtist != null) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.tag_menu_artist_page)) },
                    leadingIcon = { Icon(Icons.Filled.Brush, contentDescription = null) },
                    onClick = {
                        menuExpanded = false
                        onOpenArtist(tag.name)
                    },
                )
            }
            if (onFetchWiki != null) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.tag_menu_wiki)) },
                    leadingIcon = { Icon(Icons.Filled.MenuBook, contentDescription = null) },
                    onClick = {
                        menuExpanded = false
                        showWiki = true
                    },
                )
            }
            DropdownMenuItem(
                text = {
                    Text(
                        stringResource(R.string.tag_menu_add_blacklist),
                        color = MaterialTheme.colorScheme.error,
                    )
                },
                leadingIcon = {
                    Icon(
                        Icons.Filled.Delete,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error,
                    )
                },
                onClick = {
                    menuExpanded = false
                    onAddToBlacklist(tag.name)
                    Toast.makeText(context, String.format(addedToBlacklistTemplate, tag.name), Toast.LENGTH_SHORT).show()
                },
            )
        }
    }

    if (showRelated) {
        RelatedTagsDialog(
            tag = tag.name,
            onFetchRelated = onFetchRelated,
            onSearch = { onSearch(it); showRelated = false },
            onAddToSearch = { onAddToSearch(it); showRelated = false },
            onExcludeFromSearch = { onExcludeFromSearch(it); showRelated = false },
            onDismiss = { showRelated = false },
        )
    }

    if (showWiki && onFetchWiki != null) {
        WikiPageDialog(
            tag = tag.name,
            fetch = onFetchWiki,
            onSearch = { onSearch(tag.name); showWiki = false },
            onDismiss = { showWiki = false },
        )
    }
}

@Composable
private fun WikiPageDialog(
    tag: String,
    fetch: suspend (String) -> String?,
    onSearch: () -> Unit,
    onDismiss: () -> Unit,
) {
    var body by remember(tag) { mutableStateOf<String?>(null) }
    var missing by remember(tag) { mutableStateOf(false) }
    LaunchedEffect(tag) {
        val result = runCatching { fetch(tag) }.getOrNull()
        if (result.isNullOrBlank()) missing = true else body = result
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tag.replace('_', ' ')) },
        text = {
            Box(modifier = Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
                when {
                    missing -> Text(stringResource(R.string.wiki_no_page))
                    body == null -> RainbowSpinner()
                    else -> DTextView(text = body!!, style = MaterialTheme.typography.bodyMedium)
                }
            }
        },
        confirmButton = { TextButton(onClick = onSearch) { Text(stringResource(R.string.wiki_view_posts)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.dialog_close)) } },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RelatedTagsDialog(
    tag: String,
    onFetchRelated: suspend (String) -> List<CategorizedTag>,
    onSearch: (String) -> Unit,
    onAddToSearch: (String) -> Unit,
    onExcludeFromSearch: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var related by remember(tag) { mutableStateOf<List<CategorizedTag>?>(null) }
    var failed by remember(tag) { mutableStateOf(false) }
    var selected by remember(tag) { mutableStateOf<CategorizedTag?>(null) }

    LaunchedEffect(tag) {
        runCatching { onFetchRelated(tag) }
            .onSuccess { related = it }
            .onFailure { failed = true }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.related_tags_title, tag.replace('_', ' '))) },
        text = {
            Box(modifier = Modifier.heightIn(max = 380.dp).verticalScroll(rememberScrollState())) {
                when {
                    failed -> Text(stringResource(R.string.related_tags_failed))
                    related == null -> RainbowSpinner()
                    related!!.isEmpty() -> Text(stringResource(R.string.related_tags_none))
                    else -> FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        related!!.forEach { rt ->
                            val (bg, fg) = when (rt.category) {
                                TagCategory.ARTIST -> TagArtist to Color.Black
                                TagCategory.COPYRIGHT -> TagCopyright to Color.White
                                TagCategory.CHARACTER -> TagCharacter to Color.Black
                                TagCategory.SPECIES -> TagSpecies to Color.White
                                else -> TagGeneral to Color.White
                            }
                            Box(
                                modifier = Modifier
                                    .clip(ChipShape)
                                    .background(bg)
                                    .clickable { selected = if (selected == rt) null else rt }
                                    .padding(horizontal = 8.dp, vertical = 4.dp),
                            ) {
                                Text(rt.name.replace('_', ' '), color = fg, fontSize = 12.sp)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            val sel = selected
            if (sel != null) {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(onClick = { onSearch(sel.name) }) { Text(stringResource(R.string.tag_menu_search)) }
                    TextButton(onClick = { onAddToSearch(sel.name) }) { Text("+") }
                    TextButton(onClick = { onExcludeFromSearch(sel.name) }) { Text("−") }
                }
            } else {
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.dialog_close)) }
            }
        },
    )
}
