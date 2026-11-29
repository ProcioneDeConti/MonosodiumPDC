package one.proci.e621.ui.screens.detail

import android.os.Build
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import one.proci.e621.data.palette.PostPalette
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.anchoredDraggable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import kotlin.math.roundToInt
import kotlinx.coroutines.launch
import one.proci.e621.R
import one.proci.e621.data.download.DownloadQueue
import one.proci.e621.data.model.CategorizedTag
import one.proci.e621.data.model.Post
import one.proci.e621.data.model.TagCategory
import one.proci.e621.data.model.primaryArtists
import one.proci.e621.data.repository.AvatarRepository
import one.proci.e621.data.repository.PoolRepository
import one.proci.e621.data.repository.PostActionsRepository
import one.proci.e621.data.settings.Site
import one.proci.e621.ui.components.DetentDrag
import one.proci.e621.ui.components.MediaViewer
import one.proci.e621.ui.components.NetworkImage
import one.proci.e621.ui.navigation.postSharedBounds
import one.proci.e621.ui.screens.detail.bento.ArtistAvatarRing
import one.proci.e621.ui.screens.detail.bento.BENTO_COLUMNS
import one.proci.e621.ui.screens.detail.bento.BentoTileContent
import one.proci.e621.ui.screens.detail.bento.TileContext
import one.proci.e621.ui.screens.detail.bento.artistDisplayName
import one.proci.e621.ui.screens.detail.bento.bentoTiles
import one.proci.e621.ui.screens.detail.bento.layoutBento
import one.proci.e621.ui.theme.ChipShape
import one.proci.e621.ui.theme.PillShape
import one.proci.e621.ui.theme.RatingExplicit
import one.proci.e621.ui.theme.RatingQuestionable
import one.proci.e621.ui.theme.RatingSafe
import one.proci.e621.ui.theme.ViewerBackground
import one.proci.e621.ui.theme.tabular

/** Repositories and navigation shared by every page of the viewer. */
@Immutable
internal class PostViewerDeps(
    val site: Site,
    val postActionsRepository: PostActionsRepository,
    val postSetRepository: one.proci.e621.data.repository.PostSetRepository?,
    val localCollectionStore: one.proci.e621.data.settings.LocalCollectionStore?,
    val wikiRepository: one.proci.e621.data.repository.WikiRepository?,
    val avatarRepository: AvatarRepository,
    val poolRepository: PoolRepository?,
    val downloadQueue: DownloadQueue?,
    val downloadLocationUri: String?,
    val onPostUpdated: (Post) -> Unit,
    val onSearchTag: (String) -> Unit,
    val onAddTagToSearch: (String) -> Unit,
    val onExcludeTagFromSearch: (String) -> Unit,
    val onAddTagToBlacklist: (String) -> Unit,
    val onOpenArtist: ((String) -> Unit)?,
    val onOpenPool: (Long) -> Unit,
    val onOpenProfile: (Long) -> Unit,
    val onOpenComments: () -> Unit,
    val onBack: () -> Unit,
)

private val TopBarHeight = 56.dp
private val HeaderThumbSize = 72.dp
private val HeaderThumbInset = 16.dp
private val HeaderBottomGap = 12.dp
private val SliverPeek = 20.dp
private val HandleArea = 20.dp

/**
 * One post at the shared detent [state]. Everything is drawn from `state.progress`: the media
 * box lerps from its collapsed rect to the header thumbnail, the bottom block rides up on the
 * bento's top edge and fades, and the bento slides up beneath the header. Geometry is read in
 * layout and draw lambdas, so a drag relayouts rather than recomposes.
 */
@Composable
internal fun PostPage(
    post: Post,
    index: Int,
    total: Int,
    state: PostViewState,
    deps: PostViewerDeps,
    palette: PostPalette,
    isCurrent: Boolean,
    loadAllowed: Boolean,
    active: Boolean,
    chromeVisible: Boolean,
    onToggleChrome: () -> Unit,
    videoLoopEnabled: Boolean,
    videoPlaybackSpeed: Float,
    videoAutoplayEnabled: Boolean,
    highlightedTags: Set<String>,
    /** Wide window: art left, details right, both always shown. The detent is ignored. */
    twoPane: Boolean = false,
) {
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val controller = rememberPostActionsController(
        post = post,
        postActionsRepository = deps.postActionsRepository,
        downloadQueue = deps.downloadQueue,
        downloadLocationUri = deps.downloadLocationUri,
        site = deps.site,
        onPostUpdated = deps.onPostUpdated,
    )
    val onExploreTag = LocalPostViewConfig.current.onExploreTag
    val tagActions = remember(deps, highlightedTags, onExploreTag) {
        TagActions(
            onAddToBlacklist = deps.onAddTagToBlacklist,
            onSearch = deps.onSearchTag,
            onAddToSearch = deps.onAddTagToSearch,
            onExcludeFromSearch = deps.onExcludeTagFromSearch,
            onFetchRelated = deps.postActionsRepository::fetchRelatedTags,
            onFetchWiki = deps.wikiRepository?.let { repo -> { title -> repo.fetchPage(title)?.body } },
            onOpenArtist = deps.onOpenArtist,
            highlightedTags = highlightedTags,
            onExplore = onExploreTag,
        )
    }
    if (twoPane) {
        TwoPanePostPage(
            post = post,
            index = index,
            total = total,
            deps = deps,
            palette = palette,
            controller = controller,
            tagActions = tagActions,
            isCurrent = isCurrent,
            loadAllowed = loadAllowed,
            active = active,
            chromeVisible = chromeVisible,
            onToggleChrome = onToggleChrome,
            videoLoopEnabled = videoLoopEnabled,
            videoPlaybackSpeed = videoPlaybackSpeed,
            videoAutoplayEnabled = videoAutoplayEnabled,
        )
        return
    }
    val chrome by animateFloatAsState(if (chromeVisible) 1f else 0f, label = "chrome")
    val expanded = state.isExpanded
    val collapsed = state.isCollapsed
    val showDocked by remember(state) { derivedStateOf { state.progress > 0.3f } }
    val showBottomBlock by remember(state) { derivedStateOf { state.progress < 0.98f } }
    // Fullscreen only applies while collapsed; opening the details always brings the chrome back.
    val chromeShown = chromeVisible || !collapsed

    BoxWithConstraints(modifier = Modifier.fillMaxSize().background(ViewerBackground)) {
        val pageW = constraints.maxWidth.toFloat()
        val pageH = constraints.maxHeight.toFloat()
        val statusTop = WindowInsets.statusBars.getTop(density).toFloat()
        val navBottom = WindowInsets.navigationBars.getBottom(density).toFloat()
        val px = { dp: androidx.compose.ui.unit.Dp -> with(density) { dp.toPx() } }
        val headerRowTop = statusTop + px(TopBarHeight)
        val headerBottom = headerRowTop + px(HeaderThumbSize) + px(HeaderBottomGap)
        val collapsedBentoTop = pageH - navBottom - px(SliverPeek)
        var bottomBlockHeight by remember { mutableIntStateOf(0) }
        val distance = (collapsedBentoTop - headerBottom).coerceAtLeast(1f)
        SideEffect { state.updateDistance(distance) }

        // 1. Glow behind everything, dimmed further as the details open.
        PageGlow(post, palette, dimAlpha = { 0.35f + 0.45f * state.progress })

        // 2. Art, laid out at the lerped rect.
        val detentDrag = if (post.isVideo || !chromeShown) {
            null
        } else {
            DetentDrag(
                allowDown = expanded,
                onDelta = { state.dispatchRawDelta(it) },
                onEnd = { v -> scope.launch { state.settle(v) } },
            )
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .layout { measurable, c ->
                    val p = state.progress
                    val collapsedBottom = lerp(pageH, collapsedBentoTop - bottomBlockHeight, chrome)
                    val thumb = px(HeaderThumbSize)
                    val left = lerp(0f, px(HeaderThumbInset), p)
                    val top = lerp(0f, headerRowTop, p)
                    val w = lerp(pageW, thumb, p).roundToInt().coerceAtLeast(1)
                    val h = lerp(collapsedBottom, headerRowTop + thumb, p).minus(top).roundToInt().coerceAtLeast(1)
                    val placeable = measurable.measure(Constraints.fixed(w, h))
                    layout(c.maxWidth, c.maxHeight) { placeable.place(left.roundToInt(), top.roundToInt()) }
                },
        ) {
            MediaViewer(
                post = post,
                isActive = active && isCurrent,
                videoLoopEnabled = videoLoopEnabled,
                videoPlaybackSpeed = videoPlaybackSpeed,
                videoAutoplayEnabled = videoAutoplayEnabled,
                onTap = { if (collapsed) onToggleChrome() else scope.launch { state.collapse() } },
                onDismiss = deps.onBack,
                postActionsRepository = deps.postActionsRepository,
                siteName = deps.site.name,
                detentDrag = detentDrag,
                zoomEnabled = collapsed,
                suspended = expanded,
                modifier = Modifier
                    .fillMaxSize()
                    // Only the visible page morphs to/from its grid thumbnail.
                    .postSharedBounds(post.id, enabled = isCurrent && !post.isVideo)
                    .graphicsLayer {
                        shape = RoundedCornerShape(16.dp * state.progress)
                        clip = state.progress > 0f
                    },
            )
            if (post.isVideo) {
                VideoThumbCover(post = post, state = state)
            }
        }

        // 3. Top bar.
        AnimatedVisibility(
            visible = chromeShown,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.TopStart),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .anchoredDraggable(state.drag, Orientation.Vertical, enabled = expanded),
            ) {
                TopBar(
                    onBack = deps.onBack,
                    index = index,
                    total = total,
                    rating = post.rating,
                    soundWarning = "sound_warning" in post.allTags,
                )
            }
        }

        // 3b. Docked actions beside the header thumbnail.
        if (showDocked) {
            Row(
                modifier = Modifier
                    .offset { androidx.compose.ui.unit.IntOffset(0, headerRowTop.roundToInt()) }
                    // Inset outside the drag area so the thumbnail itself stays hit-testable: its
                    // own tap collapses and its drag-down is handled by the media's gesture loop.
                    .padding(start = HeaderThumbInset + HeaderThumbSize)
                    .fillMaxWidth()
                    .height(HeaderThumbSize + HeaderBottomGap)
                    .graphicsLayer { alpha = ((state.progress - 0.6f) / 0.4f).coerceIn(0f, 1f) }
                    .anchoredDraggable(state.drag, Orientation.Vertical)
                    .padding(start = 12.dp, end = 12.dp, bottom = HeaderBottomGap),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                PostButtonGroup(
                    post = post,
                    controller = controller,
                    onOpenComments = deps.onOpenComments,
                    compact = true,
                    modifier = Modifier.weight(1f),
                )
                CookieFavoriteButton(post = post, controller = controller, size = 40.dp, showCount = false)
            }
        }

        // 4. Bento, sliding up beneath the header. Its first row peeks out under the handle.
        val listState = rememberLazyListState()
        AnimatedVisibility(
            visible = chromeShown,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .offset { androidx.compose.ui.unit.IntOffset(0, headerBottom.roundToInt()) }
                .fillMaxWidth()
                .height(with(density) { (pageH - headerBottom).coerceAtLeast(0f).toDp() })
                .graphicsLayer { translationY = (1f - state.progress) * distance },
        ) {
            BentoList(
                post = post,
                state = state,
                listState = listState,
                ctx = TileContext(post, deps, controller, tagActions, loadAllowed, progress = { state.progress }),
                bottomPadding = with(density) { navBottom.toDp() } + 16.dp,
            )
        }

        // 5. Bottom block: artist row, button group, handle. Rides on the bento's top edge.
        if (showBottomBlock) {
            AnimatedVisibility(
                visible = chromeShown,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = with(density) { (navBottom + px(SliverPeek)).toDp() })
                    .graphicsLayer {
                        translationY = -state.progress * distance
                        alpha = (1f - state.progress * 1.6f).coerceIn(0f, 1f)
                    },
            ) {
                BottomBlock(
                    post = post,
                    deps = deps,
                    controller = controller,
                    tagActions = tagActions,
                    state = state,
                    swatches = palette.swatches,
                    modifier = Modifier.onSizeChanged { bottomBlockHeight = it.height },
                )
            }
        }
    }
}

private val SidePaneMinWidth = 360.dp
private val SidePaneMaxWidth = 460.dp

/**
 * The wide-window layout (tablets, foldables, landscape): the art on the left, the details pane on
 * the right, both always shown. There's no detent here, so no drag, no header thumbnail and no
 * docked actions; the artist row and the full-size actions head the pane's tile list instead.
 * Tapping the art still toggles fullscreen, which slides the pane away and gives the art the window.
 */
@Composable
private fun TwoPanePostPage(
    post: Post,
    index: Int,
    total: Int,
    deps: PostViewerDeps,
    palette: PostPalette,
    controller: PostActionsController,
    tagActions: TagActions,
    isCurrent: Boolean,
    loadAllowed: Boolean,
    active: Boolean,
    chromeVisible: Boolean,
    onToggleChrome: () -> Unit,
    videoLoopEnabled: Boolean,
    videoPlaybackSpeed: Float,
    videoAutoplayEnabled: Boolean,
) {
    val density = LocalDensity.current
    BoxWithConstraints(modifier = Modifier.fillMaxSize().background(ViewerBackground)) {
        val paneWidth = (maxWidth * 0.4f).coerceIn(SidePaneMinWidth, SidePaneMaxWidth)
        PageGlow(post, palette, dimAlpha = { 0.35f })
        Row(modifier = Modifier.fillMaxSize()) {
            Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                MediaViewer(
                    post = post,
                    isActive = active && isCurrent,
                    videoLoopEnabled = videoLoopEnabled,
                    videoPlaybackSpeed = videoPlaybackSpeed,
                    videoAutoplayEnabled = videoAutoplayEnabled,
                    onTap = onToggleChrome,
                    onDismiss = deps.onBack,
                    postActionsRepository = deps.postActionsRepository,
                    siteName = deps.site.name,
                    modifier = Modifier
                        .fillMaxSize()
                        .postSharedBounds(post.id, enabled = isCurrent && !post.isVideo),
                )
                FadingTopBar(
                    visible = chromeVisible,
                    onBack = deps.onBack,
                    index = index,
                    total = total,
                    post = post,
                    modifier = Modifier.align(Alignment.TopStart),
                )
            }
            AnimatedVisibility(
                visible = chromeVisible,
                enter = expandHorizontally(expandFrom = Alignment.Start) + fadeIn(),
                exit = shrinkHorizontally(shrinkTowards = Alignment.Start) + fadeOut(),
            ) {
                val scrim = animatedDim(palette)
                val listState = rememberLazyListState()
                Box(
                    modifier = Modifier
                        .width(paneWidth)
                        .fillMaxHeight()
                        .background(scrim.copy(alpha = 0.55f))
                        // A side nav bar or cutout in landscape sits on this pane's edge.
                        .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.End)),
                ) {
                    BentoList(
                        post = post,
                        state = null,
                        listState = listState,
                        ctx = TileContext(post, deps, controller, tagActions, loadAllowed),
                        topPadding = with(density) { WindowInsets.statusBars.getTop(this).toDp() } + 12.dp,
                        bottomPadding = with(density) { WindowInsets.navigationBars.getBottom(this).toDp() } + 16.dp,
                        leading = {
                            Column(modifier = Modifier.padding(horizontal = 4.dp)) {
                                ArtistRow(post = post, deps = deps, tagActions = tagActions, swatches = palette.swatches)
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    PostButtonGroup(
                                        post = post,
                                        controller = controller,
                                        onOpenComments = deps.onOpenComments,
                                        compact = false,
                                        modifier = Modifier.weight(1f, fill = false),
                                    )
                                    Spacer(Modifier.width(10.dp))
                                    CookieFavoriteButton(post = post, controller = controller, size = 56.dp, showCount = true)
                                }
                            }
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun FadingTopBar(
    visible: Boolean,
    onBack: () -> Unit,
    index: Int,
    total: Int,
    post: Post,
    modifier: Modifier = Modifier,
) {
    AnimatedVisibility(visible = visible, enter = fadeIn(), exit = fadeOut(), modifier = modifier) {
        TopBar(
            onBack = onBack,
            index = index,
            total = total,
            rating = post.rating,
            soundWarning = "sound_warning" in post.allTags,
        )
    }
}

/**
 * The page's backdrop: the preview, blurred and scaled up, under a dimming layer at [dimAlpha].
 * Modifier.blur needs API 31, so older versions get soft radial gradients of the swatches instead.
 */
@Composable
private fun PageGlow(post: Post, palette: PostPalette, dimAlpha: () -> Float) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
        PaletteGlow(palette.swatches)
    } else if (post.preview.url != null) {
        NetworkImage(
            model = post.preview.url,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = 1.4f
                    scaleY = 1.4f
                    alpha = 0.45f
                }
                .blur(48.dp),
        )
    }
    val dim = animatedDim(palette)
    Box(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer { alpha = dimAlpha() }
            .background(dim),
    )
}

/**
 * The scheme's tinted background (neutral when the art is grey), so the details sit on the art's
 * colour rather than plain charcoal. Fades over as the palette arrives.
 */
@Composable
private fun animatedDim(palette: PostPalette): Color {
    val dim by animateColorAsState(
        if (palette.seed != null) MaterialTheme.colorScheme.background else ViewerBackground,
        animationSpec = tween(450),
        label = "dim",
    )
    return dim
}

/**
 * Videos keep their player inside the media box, but a 72dp player with controls is no
 * thumbnail: once the details start opening, the preview fades in over it, and in the header
 * it's the tap-to-collapse / drag-down target the player's own gestures would otherwise eat.
 */
@Composable
private fun VideoThumbCover(post: Post, state: PostViewState) {
    val visible by remember(state) { derivedStateOf { state.progress > 0.02f } }
    if (!visible) return
    val scope = rememberCoroutineScope()
    NetworkImage(
        model = post.preview.url,
        contentDescription = null,
        contentScale = ContentScale.Crop,
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer { alpha = (state.progress * 2f).coerceIn(0f, 1f) }
            .background(ViewerBackground)
            .anchoredDraggable(state.drag, Orientation.Vertical)
            .clickable { scope.launch { state.collapse() } },
    )
}

@Composable
private fun BentoList(
    post: Post,
    /**
     * The detent the list hands drags to and staggers its tiles in on. Null in two-pane, where
     * there is none: the tiles just sit there, and [leading] (artist + actions) scrolls above them.
     */
    state: PostViewState?,
    listState: androidx.compose.foundation.lazy.LazyListState,
    ctx: TileContext,
    bottomPadding: androidx.compose.ui.unit.Dp,
    topPadding: androidx.compose.ui.unit.Dp = 0.dp,
    leading: (@Composable () -> Unit)? = null,
) {
    val rows = remember(post, ctx.deps.site) { layoutBento(bentoTiles(post, ctx.deps.site)) }
    // Stagger index of each row's first cell. Row 0 is the sliver peeking out while collapsed,
    // so it stays put; the rest count up from 0 in reading order.
    val firstIndex = remember(rows) { rows.runningFold(0) { acc, row -> acc + row.cells.size }.map { it - rows[0].cells.size } }
    val riseDistance = with(LocalDensity.current) { 28.dp.toPx() }
    LazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxSize()
            .then(if (state == null) Modifier else Modifier.nestedScroll(state.nestedScrollConnection)),
        contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = topPadding, bottom = bottomPadding),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (leading != null) item(key = "leading") { leading() }
        itemsIndexed(rows, key = { _, row -> row.cells.joinToString { it.kind.name } }) { rowIndex, row ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(if (row.cells.size > 1) Modifier.height(IntrinsicSize.Min) else Modifier),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                row.cells.forEachIndexed { cellIndex, cell ->
                    val stagger = if (rowIndex == 0 || state == null) null else firstIndex[rowIndex] + cellIndex
                    Box(
                        modifier = Modifier
                            .weight(cell.span.toFloat() / BENTO_COLUMNS)
                            .fillMaxHeight()
                            .then(
                                if (stagger == null || state == null) {
                                    Modifier
                                } else {
                                    // Driven by the drag itself, not a timer, so the tiles rise
                                    // with the finger and sink back when it reverses.
                                    Modifier.graphicsLayer {
                                        val t = tileReveal(state.progress, stagger)
                                        alpha = t
                                        translationY = (1f - t) * riseDistance
                                    }
                                },
                            ),
                    ) {
                        BentoTileContent(cell.kind, ctx)
                    }
                }
            }
        }
    }
}

/**
 * 0..1 reveal of the [index]th staggered tile at detent [progress]: each tile starts 0.04 later
 * than the one before over a 0.6 window. The delay is capped so even the last tile of a long
 * post is fully shown once the details are open.
 */
internal fun tileReveal(progress: Float, index: Int): Float {
    val delay = (index * 0.04f).coerceAtMost(0.4f)
    return ((progress - delay) / 0.6f).coerceIn(0f, 1f)
}

@Composable
private fun BottomBlock(
    post: Post,
    deps: PostViewerDeps,
    controller: PostActionsController,
    tagActions: TagActions,
    state: PostViewState,
    swatches: List<Color>,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    Column(
        modifier = modifier
            .fillMaxWidth()
            .anchoredDraggable(state.drag, Orientation.Vertical)
            .padding(horizontal = 16.dp),
    ) {
        ArtistRow(post = post, deps = deps, tagActions = tagActions, swatches = swatches)
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            PostButtonGroup(
                post = post,
                controller = controller,
                onOpenComments = deps.onOpenComments,
                compact = false,
                modifier = Modifier.weight(1f, fill = false),
            )
            Spacer(Modifier.width(10.dp))
            CookieFavoriteButton(post = post, controller = controller, size = 56.dp, showCount = true)
        }
        // Handle: tap toggles the details, and so do the accessibility actions.
        val showLabel = stringResource(R.string.post_view_show_details)
        val hideLabel = stringResource(R.string.post_view_hide_details)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(HandleArea)
                .clickable(onClickLabel = showLabel) {
                    scope.launch { if (state.isExpanded) state.collapse() else state.expand() }
                }
                .semantics {
                    contentDescription = showLabel
                    customActions = listOf(
                        CustomAccessibilityAction(showLabel) { scope.launch { state.expand() }; true },
                        CustomAccessibilityAction(hideLabel) { scope.launch { state.collapse() }; true },
                    )
                },
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = Modifier
                    .size(width = 32.dp, height = 4.dp)
                    .background(Color.White.copy(alpha = 0.45f), PillShape),
            )
        }
    }
}

@Composable
private fun ArtistRow(post: Post, deps: PostViewerDeps, tagActions: TagActions, swatches: List<Color>) {
    val artists = post.primaryArtists(deps.site)
    val first = artists.firstOrNull() ?: return
    var pickerOpen by remember(post.id) { mutableStateOf(false) }
    var tagMenuOpen by remember(post.id) { mutableStateOf(false) }
    val species = post.tags.species.take(3).joinToString(" · ") { it.replace('_', ' ') }
    Box {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .clickable {
                    when {
                        artists.size > 1 -> pickerOpen = true
                        deps.onOpenArtist != null -> deps.onOpenArtist.invoke(first)
                        else -> tagMenuOpen = true
                    }
                }
                .padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ArtistAvatarRing(first, size = 36)
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    artistDisplayName(artists),
                    color = Color.White,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (species.isNotEmpty()) {
                    Text(
                        species,
                        color = Color.White.copy(alpha = 0.65f),
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (swatches.size >= 3) {
                Spacer(Modifier.width(10.dp))
                SwatchStrip(swatches)
            }
        }
        DropdownMenu(expanded = pickerOpen, onDismissRequest = { pickerOpen = false }) {
            artists.forEach { name ->
                DropdownMenuItem(
                    text = { Text(name.replace('_', ' ')) },
                    onClick = {
                        pickerOpen = false
                        deps.onOpenArtist?.invoke(name) ?: deps.onSearchTag(name)
                    },
                )
            }
        }
        TagMenuHost(
            tag = CategorizedTag(first, TagCategory.ARTIST),
            actions = tagActions,
            expanded = tagMenuOpen,
            onDismiss = { tagMenuOpen = false },
        )
    }
}

/** The art's main colours as small dots, most common first. Decorative. */
@Composable
private fun SwatchStrip(swatches: List<Color>, modifier: Modifier = Modifier) {
    val ring = Color.White.copy(alpha = 0.25f)
    Row(modifier = modifier, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        swatches.forEach { color ->
            Box(
                modifier = Modifier
                    .size(14.dp)
                    .background(ring, CircleShape)
                    .padding(1.dp)
                    .background(color, CircleShape),
            )
        }
    }
}

/**
 * The glow for API 28–30, where Modifier.blur is a no-op: large, soft radial gradients of the
 * art's swatches placed around the page. Without a palette (still loading, or no preview) it
 * draws nothing and the page stays the plain viewer background.
 */
@Composable
private fun PaletteGlow(swatches: List<Color>) {
    if (swatches.isEmpty()) return
    // Anchor points as fractions of the page, roughly where the art's regions would bleed out.
    val anchors = remember {
        listOf(
            androidx.compose.ui.geometry.Offset(0.2f, 0.25f),
            androidx.compose.ui.geometry.Offset(0.85f, 0.6f),
            androidx.compose.ui.geometry.Offset(0.3f, 0.9f),
        )
    }
    Canvas(modifier = Modifier.fillMaxSize()) {
        val radius = size.maxDimension * 0.7f
        swatches.take(anchors.size).forEachIndexed { i, color ->
            val center = androidx.compose.ui.geometry.Offset(size.width * anchors[i].x, size.height * anchors[i].y)
            drawRect(
                brush = Brush.radialGradient(
                    colors = listOf(color.copy(alpha = 0.55f), color.copy(alpha = 0f)),
                    center = center,
                    radius = radius,
                ),
            )
        }
    }
}

@Composable
private fun TopBar(
    onBack: () -> Unit,
    index: Int,
    total: Int,
    rating: String,
    soundWarning: Boolean,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.65f), Color.Transparent)))
            .padding(top = with(LocalDensity.current) { WindowInsets.statusBars.getTop(this).toDp() })
            .height(TopBarHeight)
            .padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onBack) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.action_back), tint = Color.White)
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
        RatingChip(rating)
        if (soundWarning) {
            Spacer(modifier = Modifier.width(8.dp))
            SoundWarningIcon()
        }
        Spacer(modifier = Modifier.width(12.dp))
    }
}

@Composable
private fun SoundWarningIcon() {
    val label = stringResource(R.string.post_view_sound_warning)
    Box(modifier = Modifier.size(28.dp).semantics { contentDescription = label }) {
        Icon(
            Icons.AutoMirrored.Filled.VolumeUp,
            contentDescription = null,
            tint = RatingExplicit,
            modifier = Modifier.size(24.dp).align(Alignment.Center),
        )
        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .size(12.dp)
                .background(RatingExplicit, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Text("!", color = Color.White, fontSize = 9.sp, fontWeight = FontWeight.Black)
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
