package one.proci.e621.ui.screens.detail

import one.proci.e621.ui.components.RainbowSpinner
import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Comment
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.ArrowDropUp
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PlainTooltip
import androidx.compose.material3.Text
import androidx.compose.material3.TooltipBox
import androidx.compose.material3.TooltipDefaults
import androidx.compose.material3.rememberTooltipState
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
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import kotlinx.coroutines.launch
import one.proci.e621.R
import one.proci.e621.data.download.MediaDownloader
import one.proci.e621.data.download.MediaSharer
import one.proci.e621.data.model.Comment
import one.proci.e621.data.model.Post
import one.proci.e621.data.repository.PostActionsRepository
import one.proci.e621.data.settings.Site
import one.proci.e621.data.util.formatCount
import one.proci.e621.ui.theme.FavoriteGold
import one.proci.e621.ui.theme.ScoreHigh
import one.proci.e621.ui.theme.ScoreLow
import one.proci.e621.ui.theme.ScoreMid
import one.proci.e621.ui.theme.VoteDownActive
import one.proci.e621.ui.theme.VoteDownPale
import one.proci.e621.ui.theme.VoteUpActive
import one.proci.e621.ui.theme.VoteUpPale
import one.proci.e621.ui.theme.ChipShape
import one.proci.e621.ui.theme.PillShape
import one.proci.e621.ui.theme.tabular
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.togetherWith
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun InfoPanel(
    post: Post,
    postActionsRepository: PostActionsRepository,
    wikiRepository: one.proci.e621.data.repository.WikiRepository?,
    downloadQueue: one.proci.e621.data.download.DownloadQueue?,
    onPostUpdated: (Post) -> Unit,
    onAddTagToBlacklist: (String) -> Unit,
    onSearchTag: (String) -> Unit,
    onAddTagToSearch: (String) -> Unit,
    onExcludeTagFromSearch: (String) -> Unit,
    onOpenArtist: ((String) -> Unit)?,
    onOpenComments: () -> Unit,
    site: Site,
    downloadLocationUri: String?,
    highlightedTags: Set<String>,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var isDownloading by remember(post.id) { mutableStateOf(false) }
    var shareMenuExpanded by remember { mutableStateOf(false) }
    var isSharing by remember(post.id) { mutableStateOf(false) }
    // Queued downloads return immediately, so the spinner follows this post's job in the shared
    // queue (waiting or running) rather than the local flag, which only covers the no-queue path.
    val jobsFlow = remember(downloadQueue) {
        downloadQueue?.jobs ?: kotlinx.coroutines.flow.MutableStateFlow(emptyList())
    }
    val queueJobs by jobsFlow.collectAsState()
    val queueBusy = queueJobs.any {
        it.postId == post.id &&
            (it.state == one.proci.e621.data.download.DownloadState.QUEUED ||
                it.state == one.proci.e621.data.download.DownloadState.ACTIVE)
    }
    val downloadStartedMessage = stringResource(R.string.download_started)
    val downloadSavedMessage = stringResource(R.string.download_saved)
    val downloadFailedTemplate = stringResource(R.string.download_failed)
    val downloadPermissionDeniedMessage = stringResource(R.string.download_permission_denied)
    val shareFailedTemplate = stringResource(R.string.share_failed)

    fun startDownload(url: String) {
        Toast.makeText(context, downloadStartedMessage, Toast.LENGTH_SHORT).show()
        val queue = downloadQueue
        if (queue != null) {
            // Route through the shared queue so it's visible/retryable in Downloads.
            queue.enqueue(url, post.downloadFileName, post.mimeType, post.id, post.preview.url)
            return
        }
        isDownloading = true
        scope.launch {
            val result = MediaDownloader(context).download(url, post.downloadFileName, post.mimeType, downloadLocationUri)
            isDownloading = false
            val message = result.fold(
                onSuccess = { downloadSavedMessage },
                onFailure = { e -> String.format(downloadFailedTemplate, e.message ?: e.toString()) },
            )
            Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
        }
    }

    // Only the default MediaStore download path (no user-chosen SAF folder) needs this: scoped
    // storage lets that path skip WRITE_EXTERNAL_STORAGE from API 29 on, but not on API 23-28,
    // where it's still a dangerous permission that must be requested at runtime, not just declared
    // in the manifest (see AndroidManifest.xml's maxSdkVersion=28 declaration). The SAF path is
    // already permission-free at every version via the folder's persisted URI grant.
    var pendingDownloadUrl by remember(post.id) { mutableStateOf<String?>(null) }
    val storagePermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        val url = pendingDownloadUrl
        pendingDownloadUrl = null
        if (url == null) return@rememberLauncherForActivityResult
        if (granted) {
            startDownload(url)
        } else {
            Toast.makeText(context, downloadPermissionDeniedMessage, Toast.LENGTH_SHORT).show()
        }
    }

    fun downloadNeedsRuntimePermission() =
        downloadLocationUri == null &&
            Build.VERSION.SDK_INT in Build.VERSION_CODES.M..Build.VERSION_CODES.P &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = 420.dp)
            // A slightly raised, rounded-top surface so the panel reads as a sheet resting under
            // the media rather than a flat continuation of the black viewer background.
            .clip(InfoPanelShape)
            .background(InfoPanelSurface)
            .verticalScroll(rememberScrollState())
            .windowInsetsPadding(WindowInsets.navigationBars)
            .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        // Keyed so a swipe to another post resets the row instead of animating its counts.
        androidx.compose.runtime.key(post.id) {
            VoteFavoriteRow(
                post = post,
                postActionsRepository = postActionsRepository,
                onPostUpdated = onPostUpdated,
                onOpenComments = onOpenComments,
            )
        }

        Row(
            modifier = Modifier
                .padding(top = 10.dp)
                .fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(modifier = Modifier.weight(1f)) {
                TextAction(
                    icon = Icons.Filled.Download,
                    label = stringResource(R.string.download),
                    busy = isDownloading || queueBusy,
                    onClick = {
                        val url = post.playableUrl ?: return@TextAction
                        if (downloadNeedsRuntimePermission()) {
                            pendingDownloadUrl = url
                            storagePermissionLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
                        } else {
                            startDownload(url)
                        }
                    },
                )
            }
            Box(modifier = Modifier.weight(1f)) {
                TextAction(
                    icon = Icons.Filled.Share,
                    label = stringResource(R.string.action_share),
                    busy = isSharing,
                    onClick = { shareMenuExpanded = true },
                )
                DropdownMenu(expanded = shareMenuExpanded, onDismissRequest = { shareMenuExpanded = false }) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.share_image)) },
                        onClick = {
                            shareMenuExpanded = false
                            val url = post.playableUrl
                            if (url != null) {
                                isSharing = true
                                scope.launch {
                                    MediaSharer(context).shareFile(url, post.downloadFileName, post.mimeType)
                                        .also { isSharing = false }
                                        .onFailure { e ->
                                            Toast.makeText(
                                                context,
                                                String.format(shareFailedTemplate, e.message ?: e.toString()),
                                                Toast.LENGTH_SHORT,
                                            ).show()
                                        }
                                }
                            }
                        },
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.share_image_link)) },
                        onClick = {
                            shareMenuExpanded = false
                            post.playableUrl?.let { MediaSharer(context).shareText(it) }
                        },
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.share_post_link)) },
                        onClick = {
                            shareMenuExpanded = false
                            MediaSharer(context).shareText("${site.webBaseUrl}/posts/${post.id}")
                        },
                    )
                }
            }
        }

        if (post.categorizedTags.isNotEmpty()) {
            TagSections(
                tags = post.categorizedTags,
                onAddToBlacklist = onAddTagToBlacklist,
                onSearch = onSearchTag,
                onAddToSearch = onAddTagToSearch,
                onExcludeFromSearch = onExcludeTagFromSearch,
                onFetchRelated = postActionsRepository::fetchRelatedTags,
                onFetchWiki = wikiRepository?.let { repo -> { title -> repo.fetchPage(title)?.body } },
                onOpenArtist = onOpenArtist,
                highlightedTags = highlightedTags,
            )
        }
    }
}

@Composable
private fun VoteFavoriteRow(
    post: Post,
    postActionsRepository: PostActionsRepository,
    onPostUpdated: (Post) -> Unit,
    onOpenComments: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var isVoting by remember(post.id) { mutableStateOf(false) }
    var isFavoriting by remember(post.id) { mutableStateOf(false) }
    val voteFailedTemplate = stringResource(R.string.vote_failed)
    val favoriteFailedTemplate = stringResource(R.string.favorite_failed)
    val haptics = LocalHapticFeedback.current
    // Pops the star when it flips to favorited (not on page change, hence keyed on post.id).
    val starScale = remember(post.id) { Animatable(1f) }
    var lastFavorited by remember(post.id) { mutableStateOf(post.isFavorited) }
    LaunchedEffect(post.isFavorited) {
        if (post.isFavorited && !lastFavorited) {
            starScale.snapTo(0.6f)
            starScale.animateTo(1f, spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium))
        }
        lastFavorited = post.isFavorited
    }

    fun castVote(direction: Int) {
        if (isVoting) return
        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        isVoting = true
        scope.launch {
            runCatching { postActionsRepository.vote(post, direction) }
                .onSuccess(onPostUpdated)
                .onFailure { e ->
                    Toast.makeText(context, String.format(voteFailedTemplate, e.message ?: e.toString()), Toast.LENGTH_SHORT).show()
                }
            isVoting = false
        }
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
    ) {
        // Two grouped pill containers (Material "assist chip" styling already used for tag
        // chips elsewhere) so voting and favoriting read as distinct clusters rather than one
        // undifferentiated row of icons.
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .height(PillHeight)
                .background(PanelPillColor, ChipShape),
        ) {
            VoteTooltipIconButton(
                tooltipText = "${post.score.up} upvotes",
                onClick = { castVote(1) },
                enabled = !isVoting,
            ) {
                Icon(
                    Icons.Filled.ArrowDropUp,
                    contentDescription = "Upvote",
                    tint = if (post.voteBy == 1) VoteUpActive else VoteUpPale,
                    modifier = Modifier.size(40.dp),
                )
            }
            AnimatedCount(
                value = post.score.total,
                color = scoreColor(post.score.total),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )
            VoteTooltipIconButton(
                tooltipText = "${post.score.down} downvotes",
                onClick = { castVote(-1) },
                enabled = !isVoting,
            ) {
                Icon(
                    Icons.Filled.ArrowDropDown,
                    contentDescription = "Downvote",
                    tint = if (post.voteBy == -1) VoteDownActive else VoteDownPale,
                    modifier = Modifier.size(40.dp),
                )
            }
        }

        CommentCountPill(post.commentCount, onClick = onOpenComments)

        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .height(PillHeight)
                .background(PanelPillColor, ChipShape)
                .padding(end = 8.dp),
        ) {
            IconButton(
                enabled = !isFavoriting,
                modifier = Modifier.size(48.dp),
                onClick = {
                    if (isFavoriting) return@IconButton
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    isFavoriting = true
                    scope.launch {
                        runCatching {
                            if (post.isFavorited) {
                                postActionsRepository.unfavorite(post)
                            } else {
                                val favorited = postActionsRepository.favorite(post)
                                // Favoriting also upvotes, unless the post is already upvoted (voting
                                // the same direction again would just toggle the upvote back off).
                                if (favorited.voteBy != 1) postActionsRepository.vote(favorited, 1) else favorited
                            }
                        }.onSuccess(onPostUpdated)
                            .onFailure { e ->
                                Toast.makeText(
                                    context,
                                    String.format(favoriteFailedTemplate, e.message ?: e.toString()),
                                    Toast.LENGTH_SHORT,
                                ).show()
                            }
                        isFavoriting = false
                    }
                },
            ) {
                Icon(
                    if (post.isFavorited) Icons.Filled.Star else Icons.Filled.StarBorder,
                    contentDescription = "Favorite",
                    tint = FavoriteGold,
                    modifier = Modifier
                        .size(30.dp)
                        .graphicsLayer {
                            scaleX = starScale.value
                            scaleY = starScale.value
                        },
                )
            }
            AnimatedCount(
                value = post.favCount,
                color = Color.White,
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
}

/** Shared height so the rating, vote, comment-count, and favorite pills all line up. */
private val PillHeight = 52.dp

/** Pill fill for the panel; the viewer is always dark, so this doesn't follow the light theme. */
internal val PanelPillColor = Color.White.copy(alpha = 0.08f)

@Composable
private fun CommentCountPill(count: Int, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .height(PillHeight)
            .clip(ChipShape)
            .background(PanelPillColor)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(
            Icons.AutoMirrored.Filled.Comment,
            contentDescription = stringResource(R.string.action_comments),
            tint = Color.White.copy(alpha = 0.8f),
            modifier = Modifier.size(20.dp),
        )
        Text(
            text = formatCount(count),
            color = Color.White,
            style = MaterialTheme.typography.titleMedium.tabular(),
            fontWeight = FontWeight.Bold,
            softWrap = false,
        )
    }
}

/**
 * A count that rolls up or down when it changes (a vote or favorite landing) - but not when the
 * pager moves to another post, which would otherwise make every swipe animate.
 */
@Composable
private fun AnimatedCount(
    value: Int,
    color: Color,
    style: androidx.compose.ui.text.TextStyle,
    fontWeight: FontWeight? = null,
) {
    AnimatedContent(
        targetState = value,
        transitionSpec = {
            val up = targetState > initialState
            (slideInVertically { h -> if (up) h else -h } + fadeIn()) togetherWith
                (slideOutVertically { h -> if (up) -h else h } + fadeOut())
        },
        label = "count",
    ) { v ->
        Text(
            text = formatCount(v),
            color = color,
            style = style.tabular(),
            fontWeight = fontWeight,
            softWrap = false,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun VoteTooltipIconButton(
    tooltipText: String,
    onClick: () -> Unit,
    enabled: Boolean,
    icon: @Composable () -> Unit,
) {
    TooltipBox(
        positionProvider = TooltipDefaults.rememberPlainTooltipPositionProvider(),
        tooltip = { PlainTooltip { Text(tooltipText) } },
        state = rememberTooltipState(),
    ) {
        IconButton(onClick = onClick, enabled = enabled, modifier = Modifier.size(48.dp)) {
            icon()
        }
    }
}

/**
 * [netScore] is up+down (e621 reports down as a non-positive number, so this is already the net
 * vote differential). Within +/-5 votes counts as "roughly even" and stays yellow; beyond that it
 * grades toward green (net upvoted) or red (net downvoted), fully saturating at +/-25.
 */
private fun scoreColor(netScore: Int): Color {
    val flex = 5f
    val cap = 25f
    val n = netScore.toFloat()
    return when {
        n >= cap -> ScoreHigh
        n <= -cap -> ScoreLow
        n > flex -> lerp(ScoreMid, ScoreHigh, (n - flex) / (cap - flex))
        n < -flex -> lerp(ScoreMid, ScoreLow, (-n - flex) / (cap - flex))
        else -> ScoreMid
    }
}

/** Raised surface + shape for the viewer's bottom info panel. */
private val InfoPanelSurface = Color(0xFF1C1C1C)
private val InfoPanelShape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp)

/** Full-width tonal pill button for the panel's primary actions (download, share). */
@Composable
private fun TextAction(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    onClick: () -> Unit,
    busy: Boolean = false,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        modifier = Modifier
            .fillMaxWidth()
            .height(44.dp)
            .clip(PillShape)
            .background(Color.White.copy(alpha = 0.08f))
            .clickable(enabled = !busy, onClick = onClick)
            .padding(horizontal = 16.dp),
    ) {
        if (busy) {
            RainbowSpinner(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
        } else {
            Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
        }
        Text(label, color = Color.White, style = MaterialTheme.typography.labelLarge)
    }
}
