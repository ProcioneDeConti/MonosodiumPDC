package one.proci.e621.ui.screens.detail

import one.proci.e621.ui.navigation.postSharedBounds
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Brush
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import one.proci.e621.R
import one.proci.e621.data.model.Post
import one.proci.e621.data.repository.AvatarRepository
import one.proci.e621.data.repository.PostActionsRepository
import one.proci.e621.data.settings.Site
import one.proci.e621.ui.components.MediaViewer
import one.proci.e621.ui.theme.RatingExplicit
import one.proci.e621.ui.theme.RatingQuestionable
import one.proci.e621.ui.theme.RatingSafe
import one.proci.e621.ui.theme.ViewerBackground
import one.proci.e621.ui.theme.ChipShape
import one.proci.e621.ui.theme.PillShape
import one.proci.e621.ui.theme.tabular

@Composable
fun PostDetailScreen(
    posts: List<Post>,
    initialIndex: Int,
    onBack: () -> Unit,
    onLoadMore: () -> Unit,
    onPostUpdated: (Post) -> Unit,
    postActionsRepository: PostActionsRepository,
    postSetRepository: one.proci.e621.data.repository.PostSetRepository? = null,
    localCollectionStore: one.proci.e621.data.settings.LocalCollectionStore? = null,
    wikiRepository: one.proci.e621.data.repository.WikiRepository? = null,
    downloadQueue: one.proci.e621.data.download.DownloadQueue? = null,
    avatarRepository: AvatarRepository,
    onAddTagToBlacklist: (String) -> Unit,
    onSearchTag: (String) -> Unit,
    onAddTagToSearch: (String) -> Unit,
    onExcludeTagFromSearch: (String) -> Unit,
    onOpenProfile: (Long) -> Unit,
    onOpenPool: (Long) -> Unit = {},
    /** Opens the artist page for an artist tag; null hides the menu item. */
    onOpenArtist: ((String) -> Unit)? = null,
    site: Site,
    videoLoopEnabled: Boolean,
    videoPlaybackSpeed: Float,
    videoAutoplayEnabled: Boolean,
    downloadLocationUri: String?,
    /**
     * Lowercased tags responsible for a post matching the blacklist - only meaningful (non-empty)
     * for a post being shown despite matching, i.e. while blacklistDisabled; see
     * [one.proci.e621.data.settings.UserSettings.matchingBlacklistTags]. Recomputed per page as
     * the pager swipes between posts, so each one's own matching tags (if any) get highlighted.
     */
    matchingBlacklistTags: (Post) -> Set<String> = { emptySet() },
    modifier: Modifier = Modifier,
) {
    if (posts.isEmpty()) return

    val pagerState = rememberPagerState(
        initialPage = initialIndex.coerceIn(0, posts.lastIndex),
        pageCount = { posts.size },
    )
    var infoVisible by remember { mutableStateOf(true) }
    var infoSheetVisible by remember { mutableStateOf(false) }
    var commentsSheetVisible by remember { mutableStateOf(false) }
    // Flipped the instant back is triggered (tap or system gesture), rather than waiting for this
    // screen to actually leave composition - the exit transition keeps it composed and visible for
    // a moment, and a playing video would otherwise keep running throughout that transition.
    var screenActive by remember { mutableStateOf(true) }

    fun handleBack() {
        screenActive = false
        onBack()
    }

    // No BackHandler: system back is left to the NavHost so the predictive back gesture can scrub
    // the shrink-into-thumbnail transition. The nav transition's target flips to PostExit as soon
    // as that gesture starts, which pauses a playing video just like tapping back does.
    val navScope = one.proci.e621.ui.navigation.LocalNavAnimatedScope.current
    val leaving = navScope?.transition?.targetState == androidx.compose.animation.EnterExitState.PostExit
    val active = screenActive && !leaving

    val shouldLoadMore by remember {
        derivedStateOf { pagerState.currentPage >= posts.size - 3 }
    }
    LaunchedEffect(shouldLoadMore) {
        if (shouldLoadMore) onLoadMore()
    }

    val currentPost = posts.getOrNull(pagerState.currentPage)
    androidx.compose.runtime.SideEffect {
        one.proci.e621.ui.navigation.DetailTransition.showingVideo = currentPost?.isVideo == true
    }

    // A weighted Column (rather than layering everything in one full-bleed Box) so the info
    // panel occupies its own space below the pager instead of covering the bottom of the
    // image; hiding it on tap lets the pager expand to fill the screen for a true fullscreen view.
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(ViewerBackground),
    ) {
        Box(modifier = Modifier.weight(1f)) {
            HorizontalPager(
                state = pagerState,
                modifier = Modifier.fillMaxSize(),
            ) { page ->
                val post = posts.getOrNull(page) ?: return@HorizontalPager
                MediaViewer(
                    post = post,
                    isActive = active && pagerState.currentPage == page,
                    videoLoopEnabled = videoLoopEnabled,
                    videoPlaybackSpeed = videoPlaybackSpeed,
                    videoAutoplayEnabled = videoAutoplayEnabled,
                    onTap = { infoVisible = !infoVisible },
                    onDismiss = ::handleBack,
                    postActionsRepository = postActionsRepository,
                    siteName = site.name,
                    // Only the visible page morphs to/from its grid thumbnail.
                    modifier = Modifier.fillMaxSize().postSharedBounds(
                        post.id,
                        enabled = page == pagerState.currentPage && !post.isVideo,
                    ),
                )
            }

            // Fully qualified: inside Column/Box scopes, Kotlin prefers the ColumnScope-member
            // overload of AnimatedVisibility over this top-level one, which fails to resolve.
            androidx.compose.animation.AnimatedVisibility(
                visible = infoVisible,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier.align(Alignment.TopStart),
            ) {
                TopBar(
                    onBack = ::handleBack,
                    index = pagerState.currentPage,
                    total = posts.size,
                    rating = currentPost?.rating,
                    onShowInfo = { infoSheetVisible = true },
                )
            }
        }

        androidx.compose.animation.AnimatedVisibility(
            visible = infoVisible && currentPost != null,
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically(),
        ) {
            if (currentPost != null) {
                InfoPanel(
                    post = currentPost,
                    postActionsRepository = postActionsRepository,
                    wikiRepository = wikiRepository,
                    downloadQueue = downloadQueue,
                    onPostUpdated = onPostUpdated,
                    onAddTagToBlacklist = onAddTagToBlacklist,
                    onSearchTag = onSearchTag,
                    onAddTagToSearch = onAddTagToSearch,
                    onExcludeTagFromSearch = onExcludeTagFromSearch,
                    onOpenArtist = onOpenArtist,
                    onOpenComments = { commentsSheetVisible = true },
                    site = site,
                    downloadLocationUri = downloadLocationUri,
                    highlightedTags = matchingBlacklistTags(currentPost),
                )
            }
        }
    }

    if (infoSheetVisible && currentPost != null) {
        PostInfoSheet(
            post = currentPost,
            postActionsRepository = postActionsRepository,
            postSetRepository = postSetRepository,
            localCollectionStore = localCollectionStore,
            wikiRepository = wikiRepository,
            onDismiss = { infoSheetVisible = false },
            onOpenComments = {
                infoSheetVisible = false
                commentsSheetVisible = true
            },
            onSearch = { query ->
                infoSheetVisible = false
                onSearchTag(query)
            },
            onOpenPool = { poolId ->
                infoSheetVisible = false
                onOpenPool(poolId)
            },
            site = site,
        )
    }
    if (commentsSheetVisible && currentPost != null) {
        CommentsSheet(
            post = currentPost,
            postActionsRepository = postActionsRepository,
            avatarRepository = avatarRepository,
            onDismiss = { commentsSheetVisible = false },
            onOpenProfile = onOpenProfile,
        )
    }
}

@Composable
private fun TopBar(onBack: () -> Unit, index: Int, total: Int, rating: String?, onShowInfo: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.65f), Color.Transparent)))
            .windowInsetsPadding(WindowInsets.statusBars)
            .padding(horizontal = 4.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onBack) {
            Icon(Icons.Filled.ArrowBack, contentDescription = stringResource(R.string.action_back), tint = Color.White)
        }
        // Tabular figures keep the pill from jittering in width as the index ticks over.
        Text(
            text = "${index + 1} / $total",
            color = Color.White,
            style = MaterialTheme.typography.labelLarge.tabular(),
            modifier = Modifier
                .background(Color.Black.copy(alpha = 0.35f), PillShape)
                .padding(horizontal = 12.dp, vertical = 6.dp),
        )
        Spacer(modifier = Modifier.weight(1f))
        if (rating != null) {
            RatingChip(rating)
            Spacer(modifier = Modifier.width(8.dp))
        }
        IconButton(onClick = onShowInfo) {
            Icon(Icons.Filled.Info, contentDescription = stringResource(R.string.action_info), tint = Color.White)
        }
    }
}

@Composable
private fun RatingChip(rating: String) {
    val (color, label) = when (rating) {
        "s" -> RatingSafe to "S"
        "q" -> RatingQuestionable to "Q"
        else -> RatingExplicit to "E"
    }
    Box(
        modifier = Modifier
            .size(28.dp)
            .background(color, ChipShape),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            color = Color.White,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
        )
    }
}
