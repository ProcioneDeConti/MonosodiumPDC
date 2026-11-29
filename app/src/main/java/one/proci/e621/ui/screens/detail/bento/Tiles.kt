package one.proci.e621.ui.screens.detail.bento

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.graphics.graphicsLayer
import kotlinx.coroutines.flow.first
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import one.proci.e621.R
import one.proci.e621.data.model.CategorizedTag
import one.proci.e621.data.model.Comment
import one.proci.e621.data.model.Post
import one.proci.e621.data.model.TagCategory
import one.proci.e621.data.model.primaryArtists
import one.proci.e621.data.repository.PoolNeighbors
import one.proci.e621.data.settings.Site
import one.proci.e621.data.util.formatCount
import one.proci.e621.data.util.formatRelativeTime
import one.proci.e621.ui.components.DTextView
import one.proci.e621.ui.components.NetworkImage
import one.proci.e621.ui.components.RainbowSpinner
import one.proci.e621.ui.components.UserAvatar
import one.proci.e621.ui.screens.detail.AnimatedCount
import one.proci.e621.ui.screens.detail.MoreTileContent
import one.proci.e621.ui.screens.detail.PostActionsController
import one.proci.e621.ui.screens.detail.PostViewerDeps
import one.proci.e621.ui.screens.detail.RelationshipsRow
import one.proci.e621.ui.screens.detail.TagActions
import one.proci.e621.ui.screens.detail.TagChip
import one.proci.e621.ui.screens.detail.TagMenuHost
import one.proci.e621.ui.screens.detail.TagSections
import one.proci.e621.ui.screens.detail.formatFileSize
import one.proci.e621.ui.screens.detail.scoreColor
import one.proci.e621.ui.theme.FavoriteGold
import one.proci.e621.ui.theme.RatingExplicit
import one.proci.e621.ui.theme.RatingQuestionable
import one.proci.e621.ui.theme.RatingSafe
import one.proci.e621.ui.theme.ScoreHigh
import one.proci.e621.ui.theme.ScoreLow
import one.proci.e621.ui.theme.tabular

enum class TileKind {
    Artist, Score, Favorites, Species, Comments, File, Pool, Tags, Uploaded, Relationships, Sources, Description, More,
}

/** The post's tiles in priority order; [layoutBento] turns them into rows. */
fun bentoTiles(post: Post, site: Site): List<TileSpec<TileKind>> = buildList {
    fun add(kind: TileKind, width: TileWidth) = add(TileSpec(kind, width))
    if (post.primaryArtists(site).isNotEmpty()) add(TileKind.Artist, TileWidth.Wide)
    add(TileKind.Score, TileWidth.Narrow)
    add(TileKind.Favorites, TileWidth.Narrow)
    if (post.tags.species.isNotEmpty()) add(TileKind.Species, TileWidth.Wide)
    add(TileKind.Comments, TileWidth.Wide)
    add(TileKind.File, TileWidth.Narrow)
    if (post.pools.isNotEmpty()) add(TileKind.Pool, TileWidth.Full)
    if (post.categorizedTags.isNotEmpty()) add(TileKind.Tags, TileWidth.Full)
    if (post.createdAt != null) add(TileKind.Uploaded, TileWidth.Narrow)
    if (post.relationships.parentId != null || post.relationships.hasChildren) add(TileKind.Relationships, TileWidth.Wide)
    if (post.sources.isNotEmpty()) add(TileKind.Sources, TileWidth.Full)
    if (post.description.isNotBlank()) add(TileKind.Description, TileWidth.Full)
    add(TileKind.More, TileWidth.Full)
}

internal val TileShape = RoundedCornerShape(24.dp)

/** What a tile needs beyond the post itself. */
internal class TileContext(
    val post: Post,
    val deps: PostViewerDeps,
    val controller: PostActionsController,
    val tagActions: TagActions,
    /** True once this page is the settled current one; network-backed tiles wait for it. */
    val loadAllowed: Boolean,
    /** The detent progress (0 collapsed, 1 open), for tiles that animate once they're revealed. */
    val progress: () -> Float = { 1f },
)

@Composable
internal fun BentoTileContent(kind: TileKind, ctx: TileContext) {
    when (kind) {
        TileKind.Artist -> ArtistTile(ctx)
        TileKind.Score -> ScoreTile(ctx)
        TileKind.Favorites -> FavoritesTile(ctx)
        TileKind.Species -> SpeciesTile(ctx)
        TileKind.Comments -> CommentsTile(ctx)
        TileKind.File -> FileTile(ctx)
        TileKind.Pool -> PoolTile(ctx)
        TileKind.Tags -> TagsTile(ctx)
        TileKind.Uploaded -> UploadedTile(ctx)
        TileKind.Relationships -> BentoTile(label = stringResource(R.string.info_relationships)) {
            RelationshipsRow(post = ctx.post, onSearch = ctx.deps.onSearchTag, showTitle = false)
        }
        TileKind.Sources -> SourcesTile(ctx)
        TileKind.Description -> DescriptionTile(ctx)
        TileKind.More -> BentoTile(label = stringResource(R.string.tile_more)) {
            MoreTileContent(
                post = ctx.post,
                postActionsRepository = ctx.deps.postActionsRepository,
                postSetRepository = ctx.deps.postSetRepository,
                localCollectionStore = ctx.deps.localCollectionStore,
                site = ctx.deps.site,
            )
        }
    }
}

/** The shared tile frame: tinted surface, 24dp corners, optional label line. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun BentoTile(
    modifier: Modifier = Modifier,
    label: String? = null,
    container: Color = MaterialTheme.colorScheme.surfaceContainerHigh,
    onClick: (() -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
    onClickLabel: String? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .clip(TileShape)
            .background(container)
            .then(
                if (onClick != null || onLongClick != null) {
                    Modifier.combinedClickable(
                        onClickLabel = onClickLabel,
                        role = Role.Button,
                        onLongClick = onLongClick,
                        onClick = { onClick?.invoke() },
                    )
                } else {
                    Modifier
                },
            )
            .padding(14.dp),
    ) {
        if (label != null) {
            Text(
                label.uppercase(),
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.8.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(8.dp))
        }
        content()
    }
}

@Composable
private fun ArtistTile(ctx: TileContext) {
    val artists = ctx.post.primaryArtists(ctx.deps.site)
    val first = artists.firstOrNull() ?: return
    var menuOpen by remember { mutableStateOf(false) }
    val openFirst = { ctx.deps.onOpenArtist?.invoke(first) ?: ctx.deps.onSearchTag(first) }
    Box {
        BentoTile(
            label = stringResource(artistLabelRes(ctx.deps.site)),
            onClick = openFirst,
            onLongClick = { menuOpen = true },
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                ArtistAvatarRing(first, size = 44)
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        artistDisplayName(artists),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            stringResource(R.string.tile_artist_view_all),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        Spacer(Modifier.width(4.dp))
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowForward,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(14.dp),
                        )
                    }
                }
            }
        }
        TagMenuHost(
            tag = CategorizedTag(first, TagCategory.ARTIST),
            actions = ctx.tagActions,
            expanded = menuOpen,
            onDismiss = { menuOpen = false },
        )
    }
}

internal fun artistLabelRes(site: Site): Int = when (site) {
    Site.E621 -> R.string.tile_artist
    Site.E6AI -> R.string.tile_director
}

/** "name" or "name +2", underscores shown as spaces. */
internal fun artistDisplayName(artists: List<String>): String {
    val name = artists.first().replace('_', ' ')
    return if (artists.size > 1) "$name +${artists.size - 1}" else name
}

/** e621 artists have no avatar, so this is their initial inside an accent ring. */
@Composable
internal fun ArtistAvatarRing(name: String, size: Int) {
    val primary = MaterialTheme.colorScheme.primary
    Box(
        modifier = Modifier
            .size(size.dp)
            .border(2.dp, Brush.sweepGradient(listOf(primary, primary.copy(alpha = 0.35f), primary)), CircleShape)
            .padding(4.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.primaryContainer),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            name.firstOrNull { it.isLetterOrDigit() }?.uppercase() ?: "?",
            color = MaterialTheme.colorScheme.onPrimaryContainer,
            fontWeight = FontWeight.Bold,
            fontSize = (size * 0.38f).sp,
        )
    }
}

@Composable
private fun ScoreTile(ctx: TileContext) {
    val score = ctx.post.score
    var menuOpen by remember { mutableStateOf(false) }
    var showCounts by remember { mutableStateOf(false) }
    Box {
        BentoTile(
            label = stringResource(R.string.score),
            onClick = { menuOpen = true },
            onLongClick = { showCounts = !showCounts },
        ) {
            // Fills and centres within a row stretched to its partner's height.
            Box(
                modifier = Modifier.fillMaxWidth().weight(1f),
                contentAlignment = Alignment.Center,
            ) {
                // Sweeps in once per post, the first time the details are mostly open (the
                // tile already sits in the collapsed sliver, so composing isn't "shown").
                val sweep = remember(ctx.post.id) { Animatable(0f) }
                LaunchedEffect(ctx.post.id) {
                    snapshotFlow { ctx.progress() > 0.5f }.first { it }
                    sweep.animateTo(1f, tween(durationMillis = 900, easing = FastOutSlowInEasing))
                }
                ScoreRing(up = score.up, down = -score.down, sweep = { sweep.value }, modifier = Modifier.size(64.dp))
                AnimatedCount(
                    value = score.total,
                    color = scoreColor(score.total),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
            }
            if (showCounts) {
                Text(
                    stringResource(R.string.tile_score_counts, score.up, -score.down),
                    style = MaterialTheme.typography.labelSmall.tabular(),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.align(Alignment.CenterHorizontally).padding(top = 6.dp),
                )
            }
        }
        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.action_upvote)) },
                leadingIcon = {
                    Icon(Icons.Filled.ArrowUpward, contentDescription = null, tint = if (ctx.post.voteBy == 1) ScoreHigh else MaterialTheme.colorScheme.onSurface)
                },
                enabled = !ctx.controller.isVoting,
                onClick = {
                    menuOpen = false
                    ctx.controller.vote(1)
                },
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.action_downvote)) },
                leadingIcon = {
                    Icon(Icons.Filled.ArrowDownward, contentDescription = null, tint = if (ctx.post.voteBy == -1) ScoreLow else MaterialTheme.colorScheme.onSurface)
                },
                enabled = !ctx.controller.isVoting,
                onClick = {
                    menuOpen = false
                    ctx.controller.vote(-1)
                },
            )
        }
    }
}

/** A ring split into an upvote (green) arc and a downvote (red) arc; grey when nobody voted. */
@Composable
private fun ScoreRing(up: Int, down: Int, sweep: () -> Float, modifier: Modifier = Modifier) {
    val track = MaterialTheme.colorScheme.surfaceContainerHighest
    Box(
        modifier = modifier.drawBehind {
            val stroke = 6.dp.toPx()
            val inset = stroke / 2
            val arcSize = Size(size.width - stroke, size.height - stroke)
            val topLeft = Offset(inset, inset)
            val total = up + down
            if (total <= 0) {
                drawArc(track, 0f, 360f, false, topLeft, arcSize, style = Stroke(stroke))
                return@drawBehind
            }
            // [sweep] (0..1) draws the ring clockwise from 12 o'clock; the part not reached yet
            // shows the plain track.
            val drawn = 360f * sweep()
            if (drawn < 360f) drawArc(track, -90f + drawn, 360f - drawn, false, topLeft, arcSize, style = Stroke(stroke))
            val gap = if (up > 0 && down > 0) 8f else 0f
            val upSweep = 360f * up / total
            val upArc = (minOf(upSweep, drawn) - gap).coerceAtLeast(0f)
            if (up > 0 && upArc > 0f) {
                drawArc(ScoreHigh, -90f + gap / 2, upArc, false, topLeft, arcSize, style = Stroke(stroke, cap = StrokeCap.Round))
            }
            val downArc = (drawn - upSweep - gap).coerceAtLeast(0f)
            if (down > 0 && downArc > 0f) {
                drawArc(ScoreLow, -90f + upSweep + gap / 2, downArc, false, topLeft, arcSize, style = Stroke(stroke, cap = StrokeCap.Round))
            }
        },
    )
}

@Composable
private fun FavoritesTile(ctx: TileContext) {
    val favorited = ctx.post.isFavorited
    val container by animateColorAsState(
        if (favorited) FavoriteGold.copy(alpha = 0.28f) else MaterialTheme.colorScheme.surfaceContainerHigh,
        label = "favTile",
    )
    // Favoriting flips the tile over (a full turn, so it lands face up) as it goes gold;
    // unfavoriting just fades back. Keyed on post.id so paging never flips it.
    val flip = remember(ctx.post.id) { Animatable(0f) }
    var lastFavorited by remember(ctx.post.id) { mutableStateOf(favorited) }
    val flipSpec = MaterialTheme.motionScheme.slowSpatialSpec<Float>()
    LaunchedEffect(favorited) {
        if (favorited && !lastFavorited) {
            flip.snapTo(0f)
            flip.animateTo(360f, flipSpec)
        }
        lastFavorited = favorited
    }
    BentoTile(
        modifier = Modifier.graphicsLayer {
            rotationY = flip.value
            cameraDistance = 12f * density
        },
        label = stringResource(R.string.info_favorites),
        container = container,
        onClick = { if (!ctx.controller.isFavoriting) ctx.controller.toggleFavorite() },
        onClickLabel = stringResource(R.string.action_favorite),
    ) {
        // Fills and centres: the tile is stretched to its row partner's height (usually the
        // taller Species tile), so top-aligned content left a gap underneath.
        Column(
            modifier = Modifier.fillMaxWidth().weight(1f),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Icon(
                if (favorited) Icons.Filled.Star else Icons.Filled.StarBorder,
                contentDescription = null,
                tint = FavoriteGold,
                modifier = Modifier.size(36.dp),
            )
            AnimatedCount(
                value = ctx.post.favCount,
                color = MaterialTheme.colorScheme.onSurface,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SpeciesTile(ctx: TileContext) {
    val species = ctx.post.tags.species
    BentoTile(label = stringResource(R.string.tile_species)) {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
            maxLines = 2,
        ) {
            species.take(6).forEach { TagChip(CategorizedTag(it, TagCategory.SPECIES), ctx.tagActions) }
        }
        Spacer(Modifier.height(8.dp))
        val (ratingColor, ratingName) = ratingInfo(ctx.post.rating)
        Text(
            buildRatedLine(stringResource(R.string.tile_species_rated), ratingName, ratingColor, stringResource(R.string.tile_species_total, ctx.post.categorizedTags.size)),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun ratingInfo(rating: String): Pair<Color, String> = when (rating) {
    "s" -> RatingSafe to stringResource(R.string.settings_rating_safe)
    "q" -> RatingQuestionable to stringResource(R.string.settings_rating_questionable)
    else -> RatingExplicit to stringResource(R.string.settings_rating_explicit)
}

private fun buildRatedLine(rated: String, rating: String, color: Color, total: String): AnnotatedString =
    androidx.compose.ui.text.buildAnnotatedString {
        append("$rated ")
        pushStyle(androidx.compose.ui.text.SpanStyle(color = color, fontWeight = FontWeight.Bold))
        append(rating)
        pop()
        append(" · $total")
    }

@Composable
private fun CommentsTile(ctx: TileContext) {
    val post = ctx.post
    var latest by remember(post.id) { mutableStateOf<Comment?>(null) }
    var loading by remember(post.id) { mutableStateOf(false) }
    LaunchedEffect(post.id, post.commentCount, ctx.loadAllowed) {
        if (!ctx.loadAllowed || post.commentCount <= 0 || latest != null) return@LaunchedEffect
        loading = true
        latest = runCatching { ctx.deps.postActionsRepository.fetchComments(post.id) }
            .getOrNull()
            ?.maxByOrNull { it.id }
        loading = false
    }
    BentoTile(
        label = stringResource(R.string.info_comments),
        onClick = ctx.deps.onOpenComments,
        onClickLabel = stringResource(R.string.action_comments),
    ) {
        Text(
            formatCount(post.commentCount),
            style = MaterialTheme.typography.headlineSmall.tabular(),
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(Modifier.height(6.dp))
        val comment = latest
        when {
            post.commentCount <= 0 -> Text(
                stringResource(R.string.tile_comments_none),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            comment != null -> Row(verticalAlignment = Alignment.CenterVertically) {
                UserAvatar(
                    userId = comment.creatorId,
                    name = comment.creatorName,
                    avatarRepository = ctx.deps.avatarRepository,
                    size = 24.dp,
                )
                Spacer(Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        comment.creatorName.orEmpty(),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        comment.body.lineSequence().firstOrNull { it.isNotBlank() }.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            loading -> RainbowSpinner(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
        }
    }
}

@Composable
private fun FileTile(ctx: TileContext) {
    val file = ctx.post.file
    val clipboard = LocalClipboardManager.current
    val context = LocalContext.current
    val copied = stringResource(R.string.tile_file_md5_copied)
    BentoTile(
        label = stringResource(R.string.tile_file),
        onClick = file.md5?.let { md5 ->
            {
                clipboard.setText(AnnotatedString(md5))
                Toast.makeText(context, copied, Toast.LENGTH_SHORT).show()
            }
        },
        onClickLabel = stringResource(R.string.tile_file_copy_md5),
    ) {
        Text(
            ctx.post.extension.uppercase(),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Text(
            "${file.width} × ${file.height}",
            style = MaterialTheme.typography.bodySmall.tabular(),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            formatFileSize(file.size),
            style = MaterialTheme.typography.bodySmall.tabular(),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun PoolTile(ctx: TileContext) {
    val post = ctx.post
    val poolId = post.pools.firstOrNull() ?: return
    val repository = ctx.deps.poolRepository
    var neighbors by remember(post.id, poolId) { mutableStateOf<PoolNeighbors?>(null) }
    var failed by remember(post.id, poolId) { mutableStateOf(false) }
    LaunchedEffect(post.id, poolId, ctx.loadAllowed) {
        if (!ctx.loadAllowed || repository == null || neighbors != null) return@LaunchedEffect
        runCatching { repository.fetchPoolNeighbors(poolId, post.id) }
            .onSuccess { neighbors = it }
            .onFailure { failed = true }
    }
    val loaded = neighbors
    BentoTile(
        label = stringResource(R.string.info_pools),
        onClick = { ctx.deps.onOpenPool(poolId) },
    ) {
        Text(
            loaded?.pool?.displayName ?: "#$poolId",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        val subtitle = buildList {
            if (loaded != null && loaded.index >= 0) add(stringResource(R.string.tile_pool_position, loaded.index + 1, loaded.pool.postIds.size))
            if (post.pools.size > 1) add(stringResource(R.string.tile_pool_more, post.pools.size - 1))
        }
        if (subtitle.isNotEmpty()) {
            Text(
                subtitle.joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.height(10.dp))
        when {
            loaded != null && loaded.posts.isNotEmpty() -> Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                loaded.posts.forEach { neighbor ->
                    val current = neighbor.id == post.id
                    NetworkImage(
                        model = neighbor.preview.url,
                        contentDescription = "#${neighbor.id}",
                        contentScale = ContentScale.Crop,
                        shimmerWhileLoading = true,
                        modifier = Modifier
                            .size(56.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .then(
                                if (current) {
                                    Modifier.border(2.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(12.dp))
                                } else {
                                    Modifier
                                },
                            )
                            .clickable { ctx.deps.onOpenPool(poolId) },
                    )
                }
            }
            !failed && repository != null -> RainbowSpinner(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TagsTile(ctx: TileContext) {
    val tags = ctx.post.categorizedTags
    var expanded by remember(ctx.post.id) { mutableStateOf(false) }
    BentoTile(
        modifier = Modifier.animateContentSize(),
        label = stringResource(R.string.tags),
    ) {
        if (expanded) {
            TagSections(tags = tags, actions = ctx.tagActions)
        } else {
            // A taste of the most telling tags: who and what before the general wall.
            val preview = remember(tags) {
                tags.sortedBy {
                    when (it.category) {
                        TagCategory.COPYRIGHT -> 0
                        TagCategory.CHARACTER -> 1
                        TagCategory.GENERAL -> 2
                        else -> 3
                    }
                }.filter { it.category != TagCategory.ARTIST && it.category != TagCategory.SPECIES }
            }
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                maxLines = 2,
            ) {
                preview.take(24).forEach { TagChip(it, ctx.tagActions) }
            }
        }
        Row(
            modifier = Modifier
                .padding(top = 10.dp)
                .clip(RoundedCornerShape(50))
                .clickable { expanded = !expanded }
                .padding(horizontal = 4.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                if (expanded) stringResource(R.string.tile_tags_collapse) else stringResource(R.string.tile_tags_show_all, tags.size),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
            )
            Icon(
                if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

@Composable
private fun UploadedTile(ctx: TileContext) {
    val post = ctx.post
    val uploader = post.uploaderId
    BentoTile(
        label = stringResource(R.string.tile_uploaded),
        onClick = uploader?.let { id -> { ctx.deps.onOpenProfile(id) } },
    ) {
        Text(
            formatRelativeTime(post.createdAt),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        post.createdAt?.let {
            Text(it.take(10), style = MaterialTheme.typography.bodySmall.tabular(), color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (uploader != null) {
            Text(
                stringResource(R.string.tile_uploaded_by, uploader),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun SourcesTile(ctx: TileContext) {
    val context = LocalContext.current
    BentoTile(label = stringResource(R.string.info_sources)) {
        ctx.post.sources.forEach { source ->
            val uri = remember(source) { runCatching { Uri.parse(source) }.getOrNull() }
            val host = uri?.host?.removePrefix("www.")
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .clickable { runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(source))) } }
                    .padding(vertical = 8.dp, horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(modifier = Modifier.size(20.dp), contentAlignment = Alignment.Center) {
                    Icon(Icons.Filled.Link, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(16.dp))
                    if (host != null && uri.scheme?.startsWith("http") == true) {
                        NetworkImage(
                            model = "${uri.scheme}://${uri.host}/favicon.ico",
                            contentDescription = null,
                            modifier = Modifier.size(20.dp).clip(RoundedCornerShape(4.dp)),
                        )
                    }
                }
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        host ?: source,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (host != null) {
                        Text(
                            source,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DescriptionTile(ctx: TileContext) {
    var expanded by remember(ctx.post.id) { mutableStateOf(false) }
    val wiki = ctx.deps.wikiRepository
    val description = ctx.post.description
    // Roughly four lines' worth; shorter descriptions show whole with no toggle.
    val long = remember(description) { description.length > 240 || description.count { it == '\n' } >= 4 }
    BentoTile(
        modifier = Modifier.animateContentSize(),
        label = stringResource(R.string.info_description),
    ) {
        Box(modifier = if (expanded || !long) Modifier else Modifier.heightIn(max = 88.dp).clipToBounds()) {
            DTextView(
                text = description,
                style = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurface),
                wikiPreview = wiki?.let { repo -> { title -> repo.fetchPage(title)?.body } },
            )
        }
        if (long) Text(
            if (expanded) stringResource(R.string.tile_show_less) else stringResource(R.string.tile_show_more),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier
                .padding(top = 8.dp)
                .clip(RoundedCornerShape(50))
                .clickable { expanded = !expanded }
                .padding(4.dp),
        )
    }
}
