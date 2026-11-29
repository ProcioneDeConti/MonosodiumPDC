package one.proci.e621.ui.screens.detail

import one.proci.e621.ui.components.RainbowSpinner
import android.content.Intent
import android.net.Uri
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
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Comment
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Collections
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DataObject
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.PlaylistAdd
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import one.proci.e621.R
import one.proci.e621.data.model.Comment
import one.proci.e621.data.model.Post
import one.proci.e621.data.repository.PostActionsRepository
import one.proci.e621.data.settings.Site
import one.proci.e621.ui.components.AddToSetDialog
import one.proci.e621.ui.components.DTextView
import one.proci.e621.ui.theme.FavoriteGold
import one.proci.e621.ui.theme.PostStatusActive
import one.proci.e621.ui.theme.PostStatusDeleted
import one.proci.e621.ui.theme.PostStatusFlagged
import one.proci.e621.ui.theme.PostStatusPending
import one.proci.e621.ui.theme.RatingExplicit
import one.proci.e621.ui.theme.VoteDownActive
import one.proci.e621.ui.theme.VoteUpActive
import one.proci.e621.ui.theme.ViewerBackground
import one.proci.e621.ui.theme.ChipShape
import one.proci.e621.ui.theme.PillShape
import one.proci.e621.ui.theme.SheetShape
import one.proci.e621.ui.theme.CardShape
import one.proci.e621.ui.theme.tabular

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun PostInfoSheet(
    post: Post,
    postActionsRepository: PostActionsRepository,
    postSetRepository: one.proci.e621.data.repository.PostSetRepository?,
    localCollectionStore: one.proci.e621.data.settings.LocalCollectionStore?,
    wikiRepository: one.proci.e621.data.repository.WikiRepository?,
    onDismiss: () -> Unit,
    onOpenComments: () -> Unit,
    onSearch: (String) -> Unit,
    onOpenPool: (Long) -> Unit,
    site: Site,
) {
    val sheetState = rememberModalBottomSheetState()
    val clipboard = LocalClipboardManager.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var showJsonDialog by remember { mutableStateOf(false) }
    var jsonText by remember(post.id) { mutableStateOf<String?>(null) }
    var jsonLoading by remember { mutableStateOf(false) }
    var jsonError by remember { mutableStateOf<String?>(null) }
    val jsonFailedTemplate = stringResource(R.string.raw_json_failed)
    var showFlagDialog by remember(post.id) { mutableStateOf(false) }
    var flagReasonDraft by remember(post.id) { mutableStateOf("") }
    var flagging by remember(post.id) { mutableStateOf(false) }
    val flagSentMessage = stringResource(R.string.post_flag_sent)
    val flagFailedTemplate = stringResource(R.string.post_flag_failed)
    var showAddToSetDialog by remember(post.id) { mutableStateOf(false) }
    var showAddToCollectionDialog by remember(post.id) { mutableStateOf(false) }
    var showHistoryDialog by remember(post.id) { mutableStateOf(false) }

    // The sheet's own Surface is painted in the accent color and shaped with the standard
    // rounded-top corners; the actual content sits in an inner surface inset by a few dp, which
    // leaves a ring of accent color tracing that curve rather than a flat bar sitting inside it.
    val sheetShape = SheetShape
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = sheetShape,
        containerColor = MaterialTheme.colorScheme.primary,
        dragHandle = null,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 5.dp)
                .clip(SheetShape)
                .background(ViewerBackground),
        ) {
            Box(
                modifier = Modifier
                    .padding(top = 10.dp)
                    .align(Alignment.CenterHorizontally)
                    .size(width = 32.dp, height = 4.dp)
                    .background(Color.White.copy(alpha = 0.4f), PillShape),
            )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(top = 12.dp, bottom = 32.dp),
        ) {
            Text(
                stringResource(R.string.info_title),
                style = MaterialTheme.typography.titleLarge,
                color = Color.White,
                fontWeight = FontWeight.Bold,
            )
            Spacer(modifier = Modifier.height(12.dp))

            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                PillAction(
                    icon = Icons.Filled.ContentCopy,
                    label = stringResource(R.string.copy_tags),
                    onClick = { clipboard.setText(AnnotatedString(post.allTags.joinToString(" "))) },
                )
                PillAction(
                    icon = Icons.Filled.Public,
                    label = stringResource(R.string.view_on_e621, site.displayName),
                    onClick = {
                        runCatching {
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("${site.webBaseUrl}/posts/${post.id}")))
                        }
                    },
                )
                PillAction(
                    icon = Icons.Filled.DataObject,
                    label = stringResource(R.string.view_raw_json),
                    onClick = {
                        showJsonDialog = true
                        if (jsonText == null && !jsonLoading) {
                            jsonLoading = true
                            jsonError = null
                            scope.launch {
                                runCatching { postActionsRepository.fetchRawJson(post.id) }
                                    .onSuccess { jsonText = it }
                                    .onFailure { e -> jsonError = String.format(jsonFailedTemplate, e.message ?: e.toString()) }
                                jsonLoading = false
                            }
                        }
                    },
                )
                PillAction(
                    icon = Icons.AutoMirrored.Filled.Comment,
                    label = stringResource(R.string.action_comments),
                    onClick = onOpenComments,
                )
                PillAction(
                    icon = Icons.Filled.Flag,
                    label = stringResource(R.string.post_flag_action),
                    onClick = { showFlagDialog = true },
                )
                PillAction(
                    icon = Icons.Filled.History,
                    label = stringResource(R.string.post_history_action),
                    onClick = { showHistoryDialog = true },
                )
                if (postSetRepository != null) {
                    PillAction(
                        icon = Icons.Filled.PlaylistAdd,
                        label = stringResource(R.string.add_to_set_action),
                        onClick = { showAddToSetDialog = true },
                    )
                }
                if (localCollectionStore != null) {
                    PillAction(
                        icon = Icons.Filled.Collections,
                        label = stringResource(R.string.add_to_collection_action),
                        onClick = { showAddToCollectionDialog = true },
                    )
                }
            }
            Spacer(modifier = Modifier.height(12.dp))

            // Rows grouped on a card so the facts read as one block, distinct from the actions above
            // and the relationships/sources/description below.
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(CardShape)
                    .background(Color.White.copy(alpha = 0.05f))
                    .padding(horizontal = 14.dp, vertical = 6.dp),
            ) {
            InfoRow(stringResource(R.string.info_post_id), "#${post.id}")
            InfoRow(stringResource(R.string.info_dimensions), "${post.file.width} × ${post.file.height}")
            InfoRow(stringResource(R.string.info_file_size), formatFileSize(post.file.size))
            InfoRow(stringResource(R.string.info_file_type), post.extension.uppercase())
            post.file.md5?.let { InfoRow(stringResource(R.string.info_md5), it) }
            post.uploaderId?.let { InfoRow(stringResource(R.string.info_uploader), "#$it") }
            post.approverId?.let { InfoRow(stringResource(R.string.info_approver), "#$it") }
            post.createdAt?.let { InfoRow(stringResource(R.string.info_created), it.take(10)) }
            post.updatedAt?.let { InfoRow(stringResource(R.string.info_updated), it.take(10)) }
            InfoRow(stringResource(R.string.info_comments), "${post.commentCount}")
            InfoRow(stringResource(R.string.info_favorites), "${post.favCount}")
            InfoRow(stringResource(R.string.score), "+${post.score.up} / ${post.score.down} / ${post.score.total}")
            StatusInfoRow(post)
            }
            if (post.flags.flagged) {
                FlagReasonBox(postId = post.id, postActionsRepository = postActionsRepository)
            }
            RelationshipsRow(post = post, onSearch = onSearch)
            if (post.pools.isNotEmpty()) {
                Column(modifier = Modifier.padding(vertical = 6.dp)) {
                    Text(
                        stringResource(R.string.info_pools),
                        color = Color.White.copy(alpha = 0.6f),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    FlowRow(
                        modifier = Modifier.padding(top = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        post.pools.forEach { poolId ->
                            RelationshipChip("#$poolId") { onOpenPool(poolId) }
                        }
                    }
                }
            }

            if (post.sources.isNotEmpty()) {
                Spacer(modifier = Modifier.height(16.dp))
                Text(stringResource(R.string.info_sources), style = MaterialTheme.typography.titleSmall, color = Color.White)
                post.sources.forEach { src ->
                    Text(
                        src,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .padding(top = 6.dp)
                            .clickable {
                                runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(src))) }
                            },
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
            Text(stringResource(R.string.info_description), style = MaterialTheme.typography.titleSmall, color = Color.White)
            if (post.description.isBlank()) {
                Text(
                    stringResource(R.string.info_no_description),
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White.copy(alpha = 0.85f),
                    modifier = Modifier.padding(top = 6.dp),
                )
            } else {
                DTextView(
                    text = post.description,
                    style = MaterialTheme.typography.bodyMedium.copy(color = Color.White.copy(alpha = 0.85f)),
                    modifier = Modifier.padding(top = 6.dp),
                    wikiPreview = wikiRepository?.let { repo -> { title -> repo.fetchPage(title)?.body } },
                )
            }
        }
        }
    }

    if (showJsonDialog) {
        AlertDialog(
            onDismissRequest = { showJsonDialog = false },
            confirmButton = {
                TextButton(onClick = { showJsonDialog = false }) {
                    Text(stringResource(R.string.dialog_close))
                }
            },
            title = { Text(stringResource(R.string.raw_json_title)) },
            text = {
                Box(modifier = Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
                    when {
                        jsonLoading -> RainbowSpinner()
                        jsonError != null -> Text(jsonError.orEmpty())
                        jsonText != null -> Text(
                            text = jsonText.orEmpty(),
                            fontFamily = FontFamily.Monospace,
                            fontSize = 12.sp,
                        )
                    }
                }
            },
        )
    }

    if (showFlagDialog) {
        AlertDialog(
            onDismissRequest = { if (!flagging) showFlagDialog = false },
            title = { Text(stringResource(R.string.post_flag_title)) },
            text = {
                OutlinedTextField(
                    value = flagReasonDraft,
                    onValueChange = { flagReasonDraft = it },
                    placeholder = { Text(stringResource(R.string.post_flag_hint)) },
                    modifier = Modifier.fillMaxWidth(),
                    maxLines = 4,
                    enabled = !flagging,
                )
            },
            confirmButton = {
                TextButton(
                    enabled = flagReasonDraft.isNotBlank() && !flagging,
                    onClick = {
                        flagging = true
                        scope.launch {
                            val result = runCatching { postActionsRepository.reportPost(post.id, flagReasonDraft.trim()) }
                            flagging = false
                            showFlagDialog = false
                            val message = result.fold(
                                onSuccess = { flagSentMessage },
                                onFailure = { e -> String.format(flagFailedTemplate, e.message ?: e.toString()) },
                            )
                            Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
                        }
                    },
                ) { Text(stringResource(R.string.post_flag_send)) }
            },
            dismissButton = {
                TextButton(enabled = !flagging, onClick = { showFlagDialog = false }) {
                    Text(stringResource(R.string.comment_action_cancel))
                }
            },
        )
    }

    if (showAddToSetDialog && postSetRepository != null) {
        AddToSetDialog(
            postIds = listOf(post.id),
            repository = postSetRepository,
            onDismiss = { showAddToSetDialog = false },
        )
    }

    if (showAddToCollectionDialog && localCollectionStore != null) {
        AddToCollectionDialog(
            postId = post.id,
            store = localCollectionStore,
            onDismiss = { showAddToCollectionDialog = false },
        )
    }

    if (showHistoryDialog) {
        PostHistoryDialog(
            postId = post.id,
            fetch = postActionsRepository::fetchPostVersions,
            onDismiss = { showHistoryDialog = false },
        )
    }
}

@Composable
private fun PostHistoryDialog(
    postId: Long,
    fetch: suspend (Long) -> List<one.proci.e621.data.model.PostVersion>,
    onDismiss: () -> Unit,
) {
    var versions by remember(postId) { mutableStateOf<List<one.proci.e621.data.model.PostVersion>?>(null) }
    var error by remember(postId) { mutableStateOf(false) }

    LaunchedEffect(postId) {
        runCatching { fetch(postId) }.onSuccess { versions = it }.onFailure { error = true }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.post_history_title)) },
        text = {
            Box(modifier = Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
                when {
                    error -> Text(stringResource(R.string.post_history_failed))
                    versions == null -> RainbowSpinner()
                    versions!!.isEmpty() -> Text(stringResource(R.string.post_history_empty))
                    else -> Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        versions!!.forEach { v ->
                            Column {
                                Text(
                                    buildString {
                                        append("#${v.version}")
                                        v.updaterName?.takeIf { it.isNotBlank() }?.let { append(" · $it") }
                                        v.updatedAt?.let { append(" · ${it.take(10)}") }
                                    },
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                )
                                if (v.addedTags.isNotEmpty()) {
                                    Text("+ ${v.addedTags.joinToString(" ")}", style = MaterialTheme.typography.bodySmall, color = VoteUpActive)
                                }
                                if (v.removedTags.isNotEmpty()) {
                                    Text("− ${v.removedTags.joinToString(" ")}", style = MaterialTheme.typography.bodySmall, color = VoteDownActive)
                                }
                                val flags = buildList {
                                    if (v.ratingChanged) add(stringResource(R.string.post_history_rating))
                                    if (v.descriptionChanged) add(stringResource(R.string.post_history_description))
                                    if (v.parentChanged) add(stringResource(R.string.post_history_parent))
                                    if (v.sourceChanged) add(stringResource(R.string.post_history_source))
                                }
                                if (flags.isNotEmpty()) {
                                    Text(flags.joinToString(", "), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.dialog_close)) } },
    )
}

@Composable
private fun AddToCollectionDialog(
    postId: Long,
    store: one.proci.e621.data.settings.LocalCollectionStore,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val collections by store.collectionsFlow.collectAsState(initial = emptyList())
    var newName by remember { mutableStateOf("") }
    val addedTemplate = stringResource(R.string.add_to_set_added)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.add_to_collection_action)) },
        text = {
            Column(modifier = Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState())) {
                if (collections.isEmpty()) {
                    Text(
                        stringResource(R.string.collections_empty),
                        color = Color.White.copy(alpha = 0.7f),
                        modifier = Modifier.padding(bottom = 8.dp),
                    )
                }
                collections.forEach { collection ->
                    val alreadyIn = postId in collection.postIds
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(enabled = !alreadyIn) {
                                scope.launch {
                                    store.addPost(collection.id, postId)
                                    Toast.makeText(context, String.format(addedTemplate, collection.name), Toast.LENGTH_SHORT).show()
                                }
                            }
                            .padding(vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(collection.name, modifier = Modifier.weight(1f))
                        if (alreadyIn) Icon(Icons.Filled.Star, contentDescription = null, tint = FavoriteGold, modifier = Modifier.size(18.dp))
                    }
                }
                HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                OutlinedTextField(
                    value = newName,
                    onValueChange = { newName = it },
                    label = { Text(stringResource(R.string.add_to_set_new)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    trailingIcon = {
                        IconButton(
                            enabled = newName.isNotBlank(),
                            onClick = {
                                val name = newName.trim()
                                newName = ""
                                scope.launch {
                                    val created = store.create(name)
                                    store.addPost(created.id, postId)
                                    Toast.makeText(context, String.format(addedTemplate, name), Toast.LENGTH_SHORT).show()
                                }
                            },
                        ) { Icon(Icons.Filled.Add, contentDescription = stringResource(R.string.add_to_set_new)) }
                    },
                )
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.dialog_close)) } },
    )
}

/** Compact, individually-backgrounded action pill - sized so 3 fit on one row without scrolling. */
@Composable
private fun PillAction(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, onClick: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        modifier = Modifier
            .background(PanelPillColor, ChipShape)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 8.dp),
    ) {
        Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
        Text(label, color = Color.White, fontSize = 12.sp)
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    val clipboard = LocalClipboardManager.current
    val context = LocalContext.current
    val copiedMessage = stringResource(R.string.info_copied)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable {
                clipboard.setText(AnnotatedString(value))
                Toast.makeText(context, copiedMessage, Toast.LENGTH_SHORT).show()
            }
            .padding(vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(label, color = Color.White.copy(alpha = 0.6f), style = MaterialTheme.typography.bodyMedium)
        Text(
            value,
            color = MaterialTheme.colorScheme.primary,
            style = MaterialTheme.typography.bodyMedium.tabular(),
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
            textAlign = androidx.compose.ui.text.style.TextAlign.End,
            modifier = Modifier.weight(1f, fill = false).padding(start = 16.dp),
        )
    }
}

/**
 * Unlike other info rows, status is colored by what it actually says rather than a copy-affordance
 * hint - deleted/pending/flagged are worth catching at a glance, so each gets its own color instead
 * of blending into the accent-colored value text every other row uses.
 */
@Composable
private fun StatusInfoRow(post: Post) {
    val (color, label) = when {
        post.flags.deleted -> PostStatusDeleted to stringResource(R.string.status_deleted)
        post.flags.pending -> PostStatusPending to stringResource(R.string.status_pending)
        post.flags.flagged -> PostStatusFlagged to stringResource(R.string.status_flagged)
        else -> PostStatusActive to stringResource(R.string.status_active)
    }
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(stringResource(R.string.info_status), color = Color.White.copy(alpha = 0.6f), style = MaterialTheme.typography.bodyMedium)
        Box(
            modifier = Modifier
                .clip(ChipShape)
                .background(color)
                .padding(horizontal = 10.dp, vertical = 3.dp),
        ) {
            Text(label, color = Color.White, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
        }
    }
}

/**
 * Parent / children navigation, mirroring desktop's InfoPanel Relationships row. "Parent #X"
 * searches `~id:X ~parent:X` (the parent post plus all its siblings); "N children" searches
 * `parent:<this id>`. Nothing renders when the post has no parent and no children.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RelationshipsRow(post: Post, onSearch: (String) -> Unit) {
    val rel = post.relationships
    if (rel.parentId == null && !rel.hasChildren) return
    Column(modifier = Modifier.padding(vertical = 6.dp)) {
        Text(
            stringResource(R.string.info_relationships),
            color = Color.White.copy(alpha = 0.6f),
            style = MaterialTheme.typography.bodyMedium,
        )
        FlowRow(
            modifier = Modifier.padding(top = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            rel.parentId?.let { parentId ->
                RelationshipChip(stringResource(R.string.relationship_parent, parentId)) {
                    onSearch("~id:$parentId ~parent:$parentId")
                }
            }
            if (rel.hasChildren) {
                val count = rel.children.size
                val label = if (count > 0) {
                    pluralStringResource(R.plurals.relationship_children, count, count)
                } else {
                    stringResource(R.string.info_relationships)
                }
                RelationshipChip(label) { onSearch("parent:${post.id}") }
            }
        }
    }
}

@Composable
private fun RelationshipChip(label: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(ChipShape)
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 5.dp),
    ) {
        Text(label, color = MaterialTheme.colorScheme.primary, fontSize = 12.sp, fontWeight = FontWeight.Medium)
    }
}

/**
 * e621's flag reason (post_flags.json's `reason` field) is always public, unlike the separate
 * `note` field it also has (visibility of that one depends on server config) - so this is safe to
 * always attempt, but silently shows nothing if e621 has no visible flag record for the post
 * (e.g. the flag was since resolved) rather than an awkward "unavailable" placeholder.
 */
@Composable
private fun FlagReasonBox(postId: Long, postActionsRepository: PostActionsRepository) {
    var reason by remember(postId) { mutableStateOf<String?>(null) }

    LaunchedEffect(postId) {
        reason = runCatching { postActionsRepository.fetchFlagReason(postId) }.getOrNull()
    }

    val text = reason
    if (!text.isNullOrBlank()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 6.dp)
                .clip(ChipShape)
                .background(RatingExplicit.copy(alpha = 0.2f))
                .border(1.dp, RatingExplicit, ChipShape)
                .padding(10.dp),
        ) {
            Text(
                text = String.format(stringResource(R.string.flag_reason_prefix), text),
                color = Color.White,
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.Medium,
            )
        }
    }
}

private fun formatFileSize(bytes: Long): String {
    if (bytes <= 0) return "—"
    val kb = bytes / 1024.0
    if (kb < 1024) return "%.1f KB".format(kb)
    return "%.2f MB".format(kb / 1024.0)
}
