package one.proci.e621.ui.screens.detail

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Comment
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.graphics.shapes.Morph
import one.proci.e621.ui.theme.MorphShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.zIndex
import androidx.compose.material.icons.filled.ThumbUp
import one.proci.e621.ui.components.iconBurst
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import one.proci.e621.R
import one.proci.e621.data.download.DownloadJob
import one.proci.e621.data.download.DownloadQueue
import one.proci.e621.data.download.DownloadState
import one.proci.e621.data.download.MediaDownloader
import one.proci.e621.data.download.MediaSharer
import one.proci.e621.data.model.Post
import one.proci.e621.data.repository.PostActionsRepository
import one.proci.e621.data.settings.Site
import one.proci.e621.data.util.formatCount
import one.proci.e621.ui.components.RainbowSpinner
import one.proci.e621.ui.theme.FavoriteGold
import one.proci.e621.ui.theme.ScoreHigh
import one.proci.e621.ui.theme.ScoreLow
import one.proci.e621.ui.theme.ScoreMid
import one.proci.e621.ui.theme.tabular

enum class ShareKind { File, FileLink, PostLink }

/**
 * Vote, favorite, download and share for one post, shared by the collapsed button group, the
 * docked header row and the Score/Favorites tiles so they all show the same busy state.
 */
@Stable
internal class PostActionsController {
    var isVoting by mutableStateOf(false)
        internal set
    var isFavoriting by mutableStateOf(false)
        internal set
    var isSharing by mutableStateOf(false)
        internal set
    internal var isDownloading by mutableStateOf(false)
    internal var postId: Long = 0
    internal var queueJobs: State<List<DownloadJob>>? = null

    /**
     * Queued downloads return immediately, so this follows the post's job in the shared queue
     * (waiting or running) as well as the local flag, which only covers the no-queue path.
     */
    val isDownloadBusy: Boolean
        get() = isDownloading || queueJobs?.value.orEmpty().any {
            it.postId == postId && (it.state == DownloadState.QUEUED || it.state == DownloadState.ACTIVE)
        }

    internal var voteImpl: (Int) -> Unit = {}
    internal var favoriteImpl: () -> Unit = {}
    internal var downloadImpl: () -> Unit = {}
    internal var shareImpl: (ShareKind) -> Unit = {}

    fun vote(direction: Int) = voteImpl(direction)
    fun toggleFavorite() = favoriteImpl()
    fun download() = downloadImpl()
    fun share(kind: ShareKind) = shareImpl(kind)
}

@Composable
internal fun rememberPostActionsController(
    post: Post,
    postActionsRepository: PostActionsRepository,
    downloadQueue: DownloadQueue?,
    downloadLocationUri: String?,
    site: Site,
    onPostUpdated: (Post) -> Unit,
): PostActionsController {
    val controller = remember(post.id) { PostActionsController() }
    val latest by rememberUpdatedState(post)
    val latestOnPostUpdated by rememberUpdatedState(onPostUpdated)
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current

    val jobsFlow = remember(downloadQueue) { downloadQueue?.jobs ?: MutableStateFlow(emptyList()) }
    controller.queueJobs = jobsFlow.collectAsState()
    controller.postId = post.id

    val voteFailedTemplate = stringResource(R.string.vote_failed)
    val favoriteFailedTemplate = stringResource(R.string.favorite_failed)
    val downloadStartedMessage = stringResource(R.string.download_started)
    val downloadSavedMessage = stringResource(R.string.download_saved)
    val downloadFailedTemplate = stringResource(R.string.download_failed)
    val downloadPermissionDeniedMessage = stringResource(R.string.download_permission_denied)
    val shareFailedTemplate = stringResource(R.string.share_failed)

    fun toast(message: String) = Toast.makeText(context, message, Toast.LENGTH_SHORT).show()

    fun startDownload(url: String) {
        val p = latest
        toast(downloadStartedMessage)
        val queue = downloadQueue
        if (queue != null) {
            // Route through the shared queue so it's visible/retryable in Downloads.
            queue.enqueue(url, p.downloadFileName, p.mimeType, p.id, p.preview.url)
            return
        }
        controller.isDownloading = true
        scope.launch {
            val result = MediaDownloader(context).download(url, p.downloadFileName, p.mimeType, downloadLocationUri)
            controller.isDownloading = false
            toast(
                result.fold(
                    onSuccess = { downloadSavedMessage },
                    onFailure = { e -> String.format(downloadFailedTemplate, e.message ?: e.toString()) },
                ),
            )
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
        if (granted) startDownload(url) else toast(downloadPermissionDeniedMessage)
    }

    fun downloadNeedsRuntimePermission() =
        downloadLocationUri == null &&
            Build.VERSION.SDK_INT in Build.VERSION_CODES.M..Build.VERSION_CODES.P &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED

    controller.downloadImpl = {
        val url = latest.playableUrl
        if (url != null) {
            if (downloadNeedsRuntimePermission()) {
                pendingDownloadUrl = url
                storagePermissionLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
            } else {
                startDownload(url)
            }
        }
    }

    controller.voteImpl = { direction ->
        if (!controller.isVoting) {
            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            controller.isVoting = true
            scope.launch {
                runCatching { postActionsRepository.vote(latest, direction) }
                    .onSuccess { latestOnPostUpdated(it) }
                    .onFailure { e -> toast(String.format(voteFailedTemplate, e.message ?: e.toString())) }
                controller.isVoting = false
            }
        }
    }

    controller.favoriteImpl = {
        if (!controller.isFavoriting) {
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
            controller.isFavoriting = true
            scope.launch {
                val p = latest
                runCatching {
                    if (p.isFavorited) {
                        postActionsRepository.unfavorite(p)
                    } else {
                        val favorited = postActionsRepository.favorite(p)
                        // Favoriting also upvotes, unless the post is already upvoted (voting
                        // the same direction again would just toggle the upvote back off).
                        if (favorited.voteBy != 1) postActionsRepository.vote(favorited, 1) else favorited
                    }
                }.onSuccess { latestOnPostUpdated(it) }
                    .onFailure { e -> toast(String.format(favoriteFailedTemplate, e.message ?: e.toString())) }
                controller.isFavoriting = false
            }
        }
    }

    controller.shareImpl = { kind ->
        val p = latest
        when (kind) {
            ShareKind.File -> p.playableUrl?.let { url ->
                controller.isSharing = true
                scope.launch {
                    MediaSharer(context).shareFile(url, p.downloadFileName, p.mimeType)
                        .also { controller.isSharing = false }
                        .onFailure { e -> toast(String.format(shareFailedTemplate, e.message ?: e.toString())) }
                }
            }
            ShareKind.FileLink -> p.playableUrl?.let { MediaSharer(context).shareText(it) }
            ShareKind.PostLink -> MediaSharer(context).shareText("${site.webBaseUrl}/posts/${p.id}")
        }
    }

    return controller
}

/**
 * The viewer's connected button group: vote (up with the score, down), comments, save and share.
 * [compact] is the 40dp variant docked in the details header.
 */
@Composable
internal fun PostButtonGroup(
    post: Post,
    controller: PostActionsController,
    onOpenComments: () -> Unit,
    compact: Boolean,
    modifier: Modifier = Modifier,
) {
    val height = if (compact) 40.dp else 52.dp
    val iconSize = if (compact) 18.dp else 20.dp
    val padding = PaddingValues(horizontal = if (compact) 4.dp else 12.dp)
    val countGap = if (compact) 4.dp else 6.dp
    val countStyle = (if (compact) MaterialTheme.typography.labelLarge else MaterialTheme.typography.titleSmall)
    var shareMenuExpanded by remember { mutableStateOf(false) }

    Row(
        modifier = modifier.height(height),
        horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Docked beside the header thumbnail there's less room than the segments' minimum
        // widths add up to, which crushed whichever came last (Share). Compact segments split
        // the row by weight instead; the vote segment gets more for its score.
        fun segment(weight: Float = 1f) = if (compact) Modifier.weight(weight).fillMaxHeight() else Modifier.fillMaxHeight()
        val upvoted = post.voteBy == 1
        // Thumbs fly out when an upvote lands, but not when a page opens already upvoted.
        var thumbsBurst by remember(post.id) { mutableIntStateOf(0) }
        var wasUpvoted by remember(post.id) { mutableStateOf(upvoted) }
        LaunchedEffect(upvoted) {
            if (upvoted && !wasUpvoted) thumbsBurst++
            wasUpvoted = upvoted
        }
        ToggleButton(
            checked = upvoted,
            onCheckedChange = { controller.vote(1) },
            enabled = !controller.isVoting,
            shapes = ButtonGroupDefaults.connectedLeadingButtonShapes(),
            contentPadding = padding,
            modifier = segment(1.6f)
                // Above the later segments, which would otherwise paint over the thumbs.
                .zIndex(1f)
                .iconBurst(
                    trigger = thumbsBurst,
                    icon = Icons.Filled.ThumbUp,
                    colors = ThumbsBurstColors,
                    count = 9,
                    particleSize = if (compact) 13.dp else 16.dp,
                    reach = if (compact) 30.dp else 40.dp,
                    rise = 18.dp,
                ),
        ) {
            Icon(Icons.Filled.ArrowUpward, contentDescription = stringResource(R.string.action_upvote), modifier = Modifier.size(iconSize))
            Spacer(Modifier.width(countGap))
            AnimatedCount(
                value = post.score.total,
                color = if (upvoted) MaterialTheme.colorScheme.onPrimary else scoreColor(post.score.total),
                style = countStyle,
                fontWeight = FontWeight.Bold,
            )
        }
        ToggleButton(
            checked = post.voteBy == -1,
            onCheckedChange = { controller.vote(-1) },
            enabled = !controller.isVoting,
            shapes = ButtonGroupDefaults.connectedMiddleButtonShapes(),
            contentPadding = padding,
            modifier = segment(),
        ) {
            Icon(Icons.Filled.ArrowDownward, contentDescription = stringResource(R.string.action_downvote), modifier = Modifier.size(iconSize))
        }
        ToggleButton(
            checked = false,
            onCheckedChange = { onOpenComments() },
            shapes = ButtonGroupDefaults.connectedMiddleButtonShapes(),
            contentPadding = padding,
            modifier = segment(),
        ) {
            Icon(Icons.AutoMirrored.Filled.Comment, contentDescription = stringResource(R.string.action_comments), modifier = Modifier.size(iconSize))
            // The docked row beside the header thumbnail has no room for it; the Comments tile
            // right below shows the count anyway.
            if (!compact) {
                Spacer(Modifier.width(6.dp))
                Text(formatCount(post.commentCount), style = countStyle.tabular(), fontWeight = FontWeight.Bold, softWrap = false)
            }
        }
        ToggleButton(
            checked = false,
            onCheckedChange = { controller.download() },
            enabled = !controller.isDownloadBusy,
            shapes = ButtonGroupDefaults.connectedMiddleButtonShapes(),
            contentPadding = padding,
            modifier = segment(),
        ) {
            if (controller.isDownloadBusy) {
                ButtonSpinner(iconSize)
            } else {
                Icon(Icons.Filled.Download, contentDescription = stringResource(R.string.download), modifier = Modifier.size(iconSize))
            }
        }
        Box(modifier = if (compact) Modifier.weight(1f) else Modifier) {
            ToggleButton(
                checked = false,
                onCheckedChange = { shareMenuExpanded = true },
                enabled = !controller.isSharing,
                shapes = ButtonGroupDefaults.connectedTrailingButtonShapes(),
                contentPadding = padding,
                modifier = if (compact) Modifier.fillMaxWidth().height(height) else Modifier.height(height),
            ) {
                if (controller.isSharing) {
                    ButtonSpinner(iconSize)
                } else {
                    Icon(Icons.Filled.Share, contentDescription = stringResource(R.string.action_share), modifier = Modifier.size(iconSize))
                }
            }
            DropdownMenu(expanded = shareMenuExpanded, onDismissRequest = { shareMenuExpanded = false }) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.share_image)) },
                    onClick = {
                        shareMenuExpanded = false
                        controller.share(ShareKind.File)
                    },
                )
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.share_image_link)) },
                    onClick = {
                        shareMenuExpanded = false
                        controller.share(ShareKind.FileLink)
                    },
                )
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.share_post_link)) },
                    onClick = {
                        shareMenuExpanded = false
                        controller.share(ShareKind.PostLink)
                    },
                )
            }
        }
    }
}

/**
 * The favorite toggle: a Material cookie shape that fills gold once favorited. [showCount] puts
 * the favorite count under the star (the full-size button; the docked one has no room).
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun CookieFavoriteButton(
    post: Post,
    controller: PostActionsController,
    size: Dp,
    showCount: Boolean,
    modifier: Modifier = Modifier,
) {
    val favorited = post.isFavorited
    val container by animateColorAsState(
        if (favorited) FavoriteGold else MaterialTheme.colorScheme.surfaceContainerHighest,
        label = "favContainer",
    )
    val content = if (favorited) Color.Black else FavoriteGold
    // Circle when not favorited, cookie when favorited, morphing on the expressive spatial
    // spring (its overshoot exaggerates the scallops for a beat). Each toggle also turns the
    // shape a little, a third of a scallop either way. Keyed on post.id so a page change
    // snaps rather than animates.
    val morph = remember { Morph(MaterialShapes.Circle, MaterialShapes.Cookie9Sided) }
    val morphProgress = remember(post.id) { Animatable(if (favorited) 1f else 0f) }
    val spin = remember(post.id) { Animatable(0f) }
    val spatial = MaterialTheme.motionScheme.defaultSpatialSpec<Float>()
    var starBurst by remember(post.id) { mutableIntStateOf(0) }
    LaunchedEffect(favorited) {
        val target = if (favorited) 1f else 0f
        if (morphProgress.targetValue == target) return@LaunchedEffect
        if (favorited) starBurst++
        launch { spin.animateTo(spin.targetValue + if (favorited) 40f else -40f, spatial) }
        morphProgress.animateTo(target, spatial)
    }
    val label = stringResource(R.string.action_favorite)

    Box(
        modifier = modifier
            // Before the clip, so the stars fly out past the cookie's edge.
            .iconBurst(
                trigger = starBurst,
                icon = Icons.Filled.Star,
                colors = StarBurstColors,
                count = 12,
                particleSize = size * 0.26f,
                reach = size * 0.85f,
            )
            .size(size)
            .graphicsLayer {
                shape = MorphShape(morph, morphProgress.value, spin.value)
                clip = true
            }
            .background(container)
            .toggleable(
                value = favorited,
                enabled = !controller.isFavoriting,
                role = Role.Checkbox,
                onValueChange = { controller.toggleFavorite() },
            )
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(
                if (favorited) Icons.Filled.Star else Icons.Filled.StarBorder,
                contentDescription = null,
                tint = content,
                modifier = Modifier.size(size * 0.42f),
            )
            if (showCount) {
                Text(
                    formatCount(post.favCount),
                    color = content,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    style = MaterialTheme.typography.labelSmall.tabular(),
                    softWrap = false,
                )
            }
        }
    }
}

/** Gold, a paler gold and a warm white, so the star burst sparkles rather than reading as one blob. */
private val StarBurstColors = listOf(FavoriteGold, Color(0xFFFFE082), Color(0xFFFFF8E1))

/** Upvote greens, with a light one for contrast against the filled segment. */
private val ThumbsBurstColors = listOf(ScoreHigh, Color(0xFF81C784), Color(0xFFC8E6C9))

/** Pill fill for the viewer's dark surfaces; doesn't follow the light theme. */
internal val PanelPillColor = Color.White.copy(alpha = 0.08f)

/**
 * A count that rolls up or down when it changes (a vote or favorite landing) - but not when the
 * pager moves to another post, since each page has its own instance.
 */
@Composable
internal fun AnimatedCount(
    value: Int,
    color: Color,
    style: TextStyle,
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

/**
 * [netScore] is up+down (e621 reports down as a non-positive number, so this is already the net
 * vote differential). Within +/-5 votes counts as "roughly even" and stays yellow; beyond that it
 * grades toward green (net upvoted) or red (net downvoted), fully saturating at +/-25.
 */
internal fun scoreColor(netScore: Int): Color {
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

/**
 * A busy spinner standing in for a button icon. It takes the icon's [slot] in layout (so the button
 * keeps its width) but draws larger, since the loading shape only fills part of its box.
 */
@Composable
private fun ButtonSpinner(slot: Dp) {
    Box(Modifier.size(slot), contentAlignment = Alignment.Center) {
        RainbowSpinner(modifier = Modifier.requiredSize(slot + 10.dp))
    }
}
