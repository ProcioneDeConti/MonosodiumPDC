package one.proci.e621.ui.screens.detail

import one.proci.e621.ui.components.RainbowSpinner
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Comment
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.ThumbDown
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import one.proci.e621.R
import one.proci.e621.data.model.Comment
import one.proci.e621.data.model.Post
import one.proci.e621.data.repository.AvatarRepository
import one.proci.e621.data.repository.PostActionsRepository
import one.proci.e621.ui.components.DTextView
import one.proci.e621.ui.components.UserAvatar
import one.proci.e621.ui.theme.RatingExplicit
import one.proci.e621.ui.theme.RatingQuestionable
import one.proci.e621.ui.theme.VoteDownActive
import one.proci.e621.ui.theme.VoteUpActive
import one.proci.e621.ui.theme.ViewerBackground
import one.proci.e621.ui.theme.ChipShape
import one.proci.e621.ui.theme.PillShape
import one.proci.e621.ui.theme.SheetShape

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CommentsSheet(
    post: Post,
    postActionsRepository: PostActionsRepository,
    avatarRepository: AvatarRepository,
    onDismiss: () -> Unit,
    onOpenProfile: (Long) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState()
    val scope = rememberCoroutineScope()
    val context = LocalContext.current

    var comments by remember(post.id) { mutableStateOf<List<Comment>?>(null) }
    var loading by remember(post.id) { mutableStateOf(true) }
    var loadError by remember(post.id) { mutableStateOf<String?>(null) }
    var draft by remember(post.id) { mutableStateOf("") }
    var posting by remember { mutableStateOf(false) }
    // Own-comment gate for the edit/delete controls; null until users/me.json resolves (or stays
    // null when signed out).
    var myUserId by remember(post.id) { mutableStateOf<Long?>(null) }

    val loadFailedTemplate = stringResource(R.string.comments_load_failed)
    val postFailedTemplate = stringResource(R.string.comments_post_failed)
    val anonymousLabel = stringResource(R.string.comments_anonymous)
    val voteFailedTemplate = stringResource(R.string.comment_vote_failed)
    val editFailedTemplate = stringResource(R.string.comment_edit_failed)
    val deleteFailedTemplate = stringResource(R.string.comment_delete_failed)
    val reportFailedTemplate = stringResource(R.string.comment_report_failed)

    fun toast(message: String) = Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
    fun patch(updated: Comment) {
        comments = comments?.map { if (it.id == updated.id) updated else it }
    }

    LaunchedEffect(post.id) {
        loading = true
        loadError = null
        runCatching { postActionsRepository.fetchComments(post.id) }
            .onSuccess { comments = it }
            .onFailure { e -> loadError = String.format(loadFailedTemplate, e.message ?: e.toString()) }
        loading = false
    }
    LaunchedEffect(post.id) {
        myUserId = postActionsRepository.currentUserId()
    }

    fun voteComment(comment: Comment, direction: Int) = scope.launch {
        runCatching { postActionsRepository.voteComment(comment, direction) }
            .onSuccess(::patch)
            .onFailure { e -> toast(String.format(voteFailedTemplate, e.message ?: e.toString())) }
    }
    fun editComment(comment: Comment, body: String, onDone: () -> Unit) = scope.launch {
        runCatching { postActionsRepository.editComment(comment, body) }
            .onSuccess { patch(it); onDone() }
            .onFailure { e -> toast(String.format(editFailedTemplate, e.message ?: e.toString())) }
    }
    fun deleteComment(comment: Comment) = scope.launch {
        runCatching { postActionsRepository.deleteComment(comment.id) }
            .onSuccess { comments = comments?.filterNot { it.id == comment.id } }
            .onFailure { e -> toast(String.format(deleteFailedTemplate, e.message ?: e.toString())) }
    }
    fun reportComment(comment: Comment, reason: String, onDone: () -> Unit) = scope.launch {
        runCatching { postActionsRepository.reportComment(comment.id, reason) }
            .onSuccess { onDone() }
            .onFailure { e -> toast(String.format(reportFailedTemplate, e.message ?: e.toString())) }
    }

    fun submitComment() {
        val body = draft.trim()
        if (body.isEmpty() || posting) return
        posting = true
        scope.launch {
            runCatching { postActionsRepository.postComment(post.id, body) }
                .onSuccess { created ->
                    comments = comments.orEmpty() + created
                    draft = ""
                }
                .onFailure { e ->
                    Toast.makeText(
                        context,
                        String.format(postFailedTemplate, e.message ?: e.toString()),
                        Toast.LENGTH_SHORT,
                    ).show()
                }
            posting = false
        }
    }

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
            Text(
                text = "${stringResource(R.string.comments_title)} (${comments?.size ?: post.commentCount})",
                style = MaterialTheme.typography.titleLarge,
                color = Color.White,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
            )

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 380.dp),
            ) {
                when {
                    loading -> Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                        RainbowSpinner()
                    }
                    loadError != null -> Text(
                        loadError.orEmpty(),
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
                    )
                    comments.isNullOrEmpty() -> Text(
                        stringResource(R.string.comments_none),
                        color = Color.White.copy(alpha = 0.7f),
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
                    )
                    else -> LazyColumn(modifier = Modifier.fillMaxWidth()) {
                        items(comments.orEmpty(), key = { it.id }) { comment ->
                            CommentRow(
                                comment = comment,
                                anonymousLabel = anonymousLabel,
                                avatarRepository = avatarRepository,
                                onOpenProfile = onOpenProfile,
                                isOwn = myUserId != null && comment.creatorId == myUserId,
                                canAct = myUserId != null,
                                onVote = { direction -> voteComment(comment, direction) },
                                onEdit = { body, onDone -> editComment(comment, body, onDone) },
                                onDelete = { deleteComment(comment) },
                                onReport = { reason, onDone -> reportComment(comment, reason, onDone) },
                            )
                        }
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .windowInsetsPadding(WindowInsets.navigationBars)
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = draft,
                    onValueChange = { draft = it },
                    placeholder = { Text(stringResource(R.string.comments_add_hint)) },
                    modifier = Modifier.weight(1f),
                    maxLines = 4,
                )
                if (posting) {
                    RainbowSpinner(modifier = Modifier.size(24.dp))
                } else {
                    IconButton(onClick = ::submitComment, enabled = draft.isNotBlank()) {
                        Icon(
                            Icons.AutoMirrored.Filled.Send,
                            contentDescription = stringResource(R.string.comments_post),
                            tint = if (draft.isNotBlank()) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.4f),
                        )
                    }
                }
            }
        }
    }
}

/**
 * One comment: avatar/author/date header, DText body (or an inline edit field), and a
 * vote / edit / delete / report action row. Edit + delete show only for [isOwn] comments;
 * report shows for everyone else. [canAct] gates every write on being signed in.
 */
@Composable
private fun CommentRow(
    comment: Comment,
    anonymousLabel: String,
    avatarRepository: AvatarRepository,
    onOpenProfile: (Long) -> Unit,
    isOwn: Boolean,
    canAct: Boolean,
    onVote: (Int) -> Unit,
    onEdit: (body: String, onDone: () -> Unit) -> Unit,
    onDelete: () -> Unit,
    onReport: (reason: String, onDone: () -> Unit) -> Unit,
) {
    var mode by remember(comment.id) { mutableStateOf(CommentRowMode.VIEW) }
    var editDraft by remember(comment.id) { mutableStateOf(comment.body) }
    var reportReason by remember(comment.id) { mutableStateOf("") }
    var reported by remember(comment.id) { mutableStateOf(false) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        val creatorId = comment.creatorId
        val profileModifier = if (creatorId != null) Modifier.clickable { onOpenProfile(creatorId) } else Modifier
        UserAvatar(
            userId = comment.creatorId,
            name = comment.creatorName ?: anonymousLabel,
            avatarRepository = avatarRepository,
            size = 32.dp,
            modifier = profileModifier,
        )
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    comment.creatorName ?: anonymousLabel,
                    color = MaterialTheme.colorScheme.primary,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = profileModifier,
                )
                comment.createdAt?.let {
                    Text(it.take(10), color = Color.White.copy(alpha = 0.5f), style = MaterialTheme.typography.bodySmall)
                }
            }

            if (mode == CommentRowMode.EDITING) {
                OutlinedTextField(
                    value = editDraft,
                    onValueChange = { editDraft = it },
                    modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                    maxLines = 6,
                )
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                ) {
                    TextButton(onClick = { mode = CommentRowMode.VIEW; editDraft = comment.body }) {
                        Text(stringResource(R.string.comment_action_cancel))
                    }
                    TextButton(
                        enabled = editDraft.isNotBlank(),
                        onClick = { onEdit(editDraft.trim()) { mode = CommentRowMode.VIEW } },
                    ) {
                        Text(stringResource(R.string.comment_edit_save))
                    }
                }
            } else {
                DTextView(
                    text = comment.body,
                    style = MaterialTheme.typography.bodyMedium.copy(color = Color.White),
                    modifier = Modifier.padding(top = 4.dp),
                )
            }

            // Action row
            Row(
                modifier = Modifier.padding(top = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                CommentActionIcon(Icons.Filled.ThumbUp, stringResource(R.string.comment_upvote), enabled = canAct,
                    tint = if (comment.voteBy > 0) VoteUpActive else Color.White.copy(alpha = 0.6f)) { onVote(1) }
                Text(
                    comment.score.toString(),
                    color = Color.White.copy(alpha = 0.7f),
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.width(24.dp),
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                )
                CommentActionIcon(Icons.Filled.ThumbDown, stringResource(R.string.comment_downvote), enabled = canAct,
                    tint = if (comment.voteBy < 0) VoteDownActive else Color.White.copy(alpha = 0.6f)) { onVote(-1) }

                Spacer(Modifier.weight(1f))

                if (isOwn) {
                    CommentActionIcon(Icons.Filled.Edit, stringResource(R.string.comment_edit), enabled = mode != CommentRowMode.EDITING) {
                        editDraft = comment.body
                        mode = CommentRowMode.EDITING
                    }
                    CommentActionIcon(Icons.Filled.Delete, stringResource(R.string.comment_delete)) {
                        mode = if (mode == CommentRowMode.CONFIRM_DELETE) CommentRowMode.VIEW else CommentRowMode.CONFIRM_DELETE
                    }
                } else {
                    CommentActionIcon(
                        Icons.Filled.Flag,
                        if (reported) stringResource(R.string.comment_reported) else stringResource(R.string.comment_report),
                        enabled = canAct && !reported,
                        tint = if (reported) RatingQuestionable else Color.White.copy(alpha = 0.6f),
                    ) {
                        mode = if (mode == CommentRowMode.REPORTING) CommentRowMode.VIEW else CommentRowMode.REPORTING
                    }
                }
            }

            if (mode == CommentRowMode.CONFIRM_DELETE) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp)
                        .clip(ChipShape)
                        .background(RatingExplicit.copy(alpha = 0.15f))
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        stringResource(R.string.comment_delete_confirm),
                        color = Color.White,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = { mode = CommentRowMode.VIEW }) {
                        Text(stringResource(R.string.comment_action_cancel))
                    }
                    TextButton(onClick = { mode = CommentRowMode.VIEW; onDelete() }) {
                        Text(stringResource(R.string.comment_delete), color = RatingExplicit)
                    }
                }
            }

            if (mode == CommentRowMode.REPORTING) {
                Column(modifier = Modifier.fillMaxWidth().padding(top = 4.dp)) {
                    OutlinedTextField(
                        value = reportReason,
                        onValueChange = { reportReason = it },
                        placeholder = { Text(stringResource(R.string.comment_report_hint)) },
                        modifier = Modifier.fillMaxWidth(),
                        maxLines = 3,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                    ) {
                        TextButton(onClick = { mode = CommentRowMode.VIEW }) {
                            Text(stringResource(R.string.comment_action_cancel))
                        }
                        TextButton(
                            enabled = reportReason.isNotBlank(),
                            onClick = {
                                onReport(reportReason.trim()) {
                                    reported = true
                                    mode = CommentRowMode.VIEW
                                }
                            },
                        ) {
                            Text(stringResource(R.string.comment_report_send), color = RatingExplicit)
                        }
                    }
                }
            }
        }
    }
}

private enum class CommentRowMode { VIEW, EDITING, CONFIRM_DELETE, REPORTING }

@Composable
private fun CommentActionIcon(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    enabled: Boolean = true,
    tint: Color = Color.White.copy(alpha = 0.6f),
    onClick: () -> Unit,
) {
    IconButton(onClick = onClick, enabled = enabled, modifier = Modifier.size(32.dp)) {
        Icon(icon, contentDescription = contentDescription, tint = if (enabled) tint else Color.White.copy(alpha = 0.25f), modifier = Modifier.size(16.dp))
    }
}
