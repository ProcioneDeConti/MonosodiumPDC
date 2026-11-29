package one.proci.e621.ui.screens.detail

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.runtime.produceState
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import one.proci.e621.data.model.Post
import one.proci.e621.data.palette.PostPalette
import one.proci.e621.data.palette.PostPaletteCache
import one.proci.e621.data.repository.AvatarRepository
import one.proci.e621.data.repository.PostActionsRepository
import one.proci.e621.data.settings.Site
import one.proci.e621.ui.theme.PostTheme
import one.proci.e621.ui.theme.ViewerBackground
import one.proci.e621.ui.theme.viewerColorScheme

/** Window width (the M3 medium breakpoint) from which the viewer goes two-pane. */
private const val TwoPaneMinWidthDp = 600

/** The post's palette: from the cache straight away if it's there, otherwise once it loads. */
@Composable
internal fun rememberPostPalette(post: Post, site: Site): PostPalette {
    val context = LocalContext.current
    val palette by produceState(
        initialValue = PostPaletteCache.peek(site, post) ?: PostPalette.None,
        site, post.id, post.preview.url,
    ) {
        // Keys can change under a live page (the list refreshed), so never keep the old post's colours.
        val cached = PostPaletteCache.peek(site, post)
        value = cached ?: PostPalette.None
        if (cached == null) value = PostPaletteCache.get(context, site, post)
    }
    return palette
}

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

    val config = LocalPostViewConfig.current
    val pagerState = rememberPagerState(
        initialPage = initialIndex.coerceIn(0, posts.lastIndex),
        pageCount = { posts.size },
    )
    // One detent for the whole pager, so swiping between posts keeps the details open.
    val viewState = rememberPostViewState(
        if (config.openExpanded) PostViewDetent.Expanded else PostViewDetent.Collapsed,
    )
    var chromeVisible by remember { mutableStateOf(true) }
    var commentsSheetVisible by remember { mutableStateOf(false) }
    // Flipped the instant back is triggered (tap or system gesture), rather than waiting for this
    // screen to actually leave composition - the exit transition keeps it composed and visible for
    // a moment, and a playing video would otherwise keep running throughout that transition.
    var screenActive by remember { mutableStateOf(true) }

    val latestOnBack by rememberUpdatedState(onBack)
    fun handleBack() {
        screenActive = false
        latestOnBack()
    }

    // Back is only intercepted while the details are open (it closes them). Collapsed, system back
    // is left to the NavHost so the predictive gesture can scrub the shrink-into-thumbnail
    // transition; the nav transition's target flips to PostExit as soon as that gesture starts,
    // which pauses a playing video just like tapping back does.
    // Wide windows show the art and the details side by side, with no detent to close: the
    // detent's state is kept (rotating back to portrait restores it) but back always leaves.
    val twoPane = LocalConfiguration.current.screenWidthDp >= TwoPaneMinWidthDp
    PostDetentBackHandler(viewState, enabled = !twoPane)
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
    SideEffect {
        one.proci.e621.ui.navigation.DetailTransition.showingVideo = currentPost?.isVideo == true
    }

    // Callers pass fresh lambdas every recomposition; reading them through these keeps [deps]
    // stable (so pages don't recompose for it) while still calling the latest one.
    val onPostUpdatedLatest = rememberUpdatedState(onPostUpdated)
    val onSearchTagLatest = rememberUpdatedState(onSearchTag)
    val onAddTagToSearchLatest = rememberUpdatedState(onAddTagToSearch)
    val onExcludeTagFromSearchLatest = rememberUpdatedState(onExcludeTagFromSearch)
    val onAddTagToBlacklistLatest = rememberUpdatedState(onAddTagToBlacklist)
    val onOpenArtistLatest = rememberUpdatedState(onOpenArtist)
    val onOpenPoolLatest = rememberUpdatedState(onOpenPool)
    val onOpenProfileLatest = rememberUpdatedState(onOpenProfile)
    val deps = remember(
        site, postActionsRepository, postSetRepository, localCollectionStore, wikiRepository,
        avatarRepository, config.poolRepository, downloadQueue, downloadLocationUri, onOpenArtist == null,
    ) {
        PostViewerDeps(
            site = site,
            postActionsRepository = postActionsRepository,
            postSetRepository = postSetRepository,
            localCollectionStore = localCollectionStore,
            wikiRepository = wikiRepository,
            avatarRepository = avatarRepository,
            poolRepository = config.poolRepository,
            downloadQueue = downloadQueue,
            downloadLocationUri = downloadLocationUri,
            onPostUpdated = { onPostUpdatedLatest.value(it) },
            onSearchTag = { onSearchTagLatest.value(it) },
            onAddTagToSearch = { onAddTagToSearchLatest.value(it) },
            onExcludeTagFromSearch = { onExcludeTagFromSearchLatest.value(it) },
            onAddTagToBlacklist = { onAddTagToBlacklistLatest.value(it) },
            onOpenArtist = onOpenArtist?.let { { name: String -> onOpenArtistLatest.value?.invoke(name) } },
            onOpenPool = { onOpenPoolLatest.value(it) },
            onOpenProfile = { onOpenProfileLatest.value(it) },
            onOpenComments = { commentsSheetVisible = true },
            onBack = ::handleBack,
        )
    }

    // Warm the palettes of the neighbours, so a swipe lands on an already-tinted page.
    val context = LocalContext.current
    LaunchedEffect(pagerState.currentPage, posts, site) {
        val current = pagerState.currentPage
        for (page in (current - 1)..(current + 1)) {
            posts.getOrNull(page)?.let { PostPaletteCache.prefetch(context, site, it) }
        }
    }

    // Remembered so the per-page PostTheme sees a stable base and doesn't refade on recomposition.
    val appScheme = MaterialTheme.colorScheme
    val viewerScheme = remember(appScheme) { viewerColorScheme(appScheme) }
    MaterialExpressiveTheme(
        colorScheme = viewerScheme,
        motionScheme = MotionScheme.expressive(),
        shapes = MaterialTheme.shapes,
        typography = MaterialTheme.typography,
    ) {
        HorizontalPager(
            state = pagerState,
            modifier = modifier
                .fillMaxSize()
                .background(ViewerBackground),
        ) { page ->
            val post = posts.getOrNull(page) ?: return@HorizontalPager
            val isCurrent = page == pagerState.currentPage
            val palette = rememberPostPalette(post, site)
            PostTheme(seed = palette.seed) {
                PostPage(
                    post = post,
                    index = page,
                    total = posts.size,
                    state = viewState,
                    deps = deps,
                    palette = palette,
                    isCurrent = isCurrent,
                    loadAllowed = isCurrent && !pagerState.isScrollInProgress,
                    active = active,
                    chromeVisible = chromeVisible,
                    onToggleChrome = { chromeVisible = !chromeVisible },
                    videoLoopEnabled = videoLoopEnabled,
                    videoPlaybackSpeed = videoPlaybackSpeed,
                    videoAutoplayEnabled = videoAutoplayEnabled,
                    highlightedTags = matchingBlacklistTags(post),
                    twoPane = twoPane,
                )
            }
        }

        if (commentsSheetVisible && currentPost != null) {
            PostTheme(seed = rememberPostPalette(currentPost, site).seed) {
                CommentsSheet(
                    post = currentPost,
                    postActionsRepository = postActionsRepository,
                    avatarRepository = avatarRepository,
                    onDismiss = { commentsSheetVisible = false },
                    onOpenProfile = onOpenProfile,
                )
            }
        }
    }
}
