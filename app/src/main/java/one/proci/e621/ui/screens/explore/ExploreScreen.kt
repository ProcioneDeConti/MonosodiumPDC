package one.proci.e621.ui.screens.explore

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ViewList
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.InputChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.core.view.WindowCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import one.proci.e621.R
import one.proci.e621.data.model.CategorizedTag
import one.proci.e621.data.model.TagSuggestion
import one.proci.e621.data.util.formatCount
import one.proci.e621.ui.components.NetworkImage
import one.proci.e621.ui.components.RainbowLinearIndicator
import one.proci.e621.ui.components.RainbowSpinner
import one.proci.e621.ui.screens.detail.TagActions
import one.proci.e621.ui.screens.detail.TagMenuHost

/** Navigation-level actions the explorer hands off to the rest of the app. */
class ExploreActions(
    val onBack: () -> Unit,
    val onSearch: (String) -> Unit,
    val onOpenPost: (Long) -> Unit,
    val onOpenArtist: (String) -> Unit,
    val onAddToBlacklist: (String) -> Unit,
    val onFetchRelated: suspend (String) -> List<CategorizedTag>,
    val onFetchWiki: (suspend (String) -> String?)?,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExploreScreen(viewModel: ExploreViewModel, state: ExploreState, actions: ExploreActions) {
    val transform = remember { SkyTransform() }
    val snackbar = remember { SnackbarHostState() }
    // The last long-pressed star stays composed after its menu closes, so the Related/Wiki
    // dialogs that TagMenuHost opens from it aren't torn down with the menu.
    var menuFor by remember { mutableStateOf<Pair<String, Offset>?>(null) }
    var menuOpen by remember { mutableStateOf(false) }
    var seedFieldOpen by remember { mutableStateOf(false) }
    var listMode by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(state.generation) { transform.reset() }
    val motion = rememberConstellationMotion(state)
    val scope = rememberCoroutineScope()
    val skyAlpha = remember { Animatable(1f) }
    // Set while the sky zooms into the picked cluster on its way to the results grid; undone
    // when the user comes back, so they return to the sky exactly as they left it.
    var leftForSearch by remember { mutableStateOf<Pair<Float, Offset>?>(null) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        leftForSearch?.let { (scale, pan) ->
            transform.scale = scale
            transform.pan = pan
            leftForSearch = null
            scope.launch { skyAlpha.snapTo(1f) }
        }
    }
    val density = LocalDensity.current.density
    fun search() {
        val query = state.queryString
        if (query.isBlank() || leftForSearch != null) return
        val picked = state.nodes.values.filter { it.selection == Selection.SELECTED && it.position.isSpecified }
        if (motion.reduced || listMode || picked.isEmpty()) {
            actions.onSearch(query)
            return
        }
        val startScale = transform.scale
        val startPan = transform.pan
        leftForSearch = startScale to startPan
        val centroid = picked.fold(Offset.Zero) { acc, n -> acc + n.position } / picked.size.toFloat()
        val spread = picked.maxOf { (it.position - centroid).getDistance() + it.radius }
        // Fit the cluster into ~a third of the short side, then push in a bit further as we fade.
        val fit = (120f / spread.coerceAtLeast(20f)).coerceIn(1f, 3.5f)
        val targetScale = (maxOf(startScale, fit) * 1.6f).coerceAtMost(4.5f)
        scope.launch {
            val progress = Animatable(0f)
            launch { skyAlpha.animateTo(0f, tween(SEARCH_FADE_MS, delayMillis = 140, easing = FastOutSlowInEasing)) }
            progress.animateTo(1f, tween(SEARCH_ZOOM_MS, easing = FastOutSlowInEasing)) {
                transform.scale = startScale + (targetScale - startScale) * value
                val targetPan = -(centroid * (density * transform.scale))
                transform.pan = startPan + (targetPan - startPan) * value
            }
            actions.onSearch(query)
        }
    }

    val unknownTemplate = stringResource(R.string.explore_unknown_tag)
    val noRelatedTemplate = stringResource(R.string.explore_no_related)
    LaunchedEffect(state.message) {
        val msg = state.message ?: return@LaunchedEffect
        viewModel.consumeMessage()
        val text = when (msg) {
            is ExploreMessage.Error -> msg.text
            is ExploreMessage.NoRelated -> noRelatedTemplate.format(msg.tag.replace('_', ' '))
            is ExploreMessage.UnknownTag -> unknownTemplate.format(msg.tag.replace('_', ' '))
        }
        snackbar.showSnackbar(text)
    }

    val tagActions = remember(actions) {
        TagActions(
            onAddToBlacklist = actions.onAddToBlacklist,
            onSearch = actions.onSearch,
            onAddToSearch = viewModel::include,
            onExcludeFromSearch = viewModel::exclude,
            onFetchRelated = actions.onFetchRelated,
            onFetchWiki = actions.onFetchWiki,
            onOpenArtist = actions.onOpenArtist,
            highlightedTags = emptySet(),
            onExplore = { tag -> viewModel.load(tag) },
        )
    }

    // The sky is always dark, whatever the app theme: keep the status bar icons light while here.
    val view = LocalView.current
    DisposableEffect(view) {
        val window = (view.context as? android.app.Activity)?.window
        val controller = window?.let { WindowCompat.getInsetsController(it, view) }
        val wasLight = controller?.isAppearanceLightStatusBars
        controller?.isAppearanceLightStatusBars = false
        onDispose { if (wasLight != null) controller.isAppearanceLightStatusBars = wasLight }
    }

    val wide = LocalConfiguration.current.screenWidthDp >= TWO_PANE_MIN_DP
    val skyDescription = stringResource(R.string.explore_sky_description)

    Row(Modifier.fillMaxSize().background(Color(0xFF05070F))) {
        Box(Modifier.weight(1f).fillMaxHeight()) {
            if (listMode) {
                ExploreList(
                    state = state,
                    tagActions = tagActions,
                    onToggle = viewModel::toggle,
                    contentPadding = PaddingValues(top = 72.dp, bottom = if (wide) 24.dp else 160.dp),
                    modifier = Modifier.statusBarsPadding(),
                )
            } else {
                ConstellationCanvas(
                    state = state,
                    transform = transform,
                    motion = motion,
                    hubLabel = stringResource(
                        if (state.kind == SkyKind.YOUR_FAVOURITES) R.string.explore_hub_yours else R.string.explore_hub_popular,
                    ),
                    onTapStar = viewModel::toggle,
                    onLongPressStar = { name, pos ->
                        menuFor = name to pos
                        menuOpen = true
                    },
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer { alpha = skyAlpha.value }
                        .semantics { contentDescription = skyDescription },
                )

                menuFor?.let { (name, pos) ->
                    val category = state.nodes[name]?.category ?: one.proci.e621.data.model.TagCategory.GENERAL
                    Box(Modifier.offset { IntOffset(pos.x.toInt(), pos.y.toInt()) }) {
                        TagMenuHost(
                            tag = CategorizedTag(name, category),
                            actions = tagActions,
                            expanded = menuOpen,
                            onDismiss = { menuOpen = false },
                        )
                    }
                }
            }

            if (state.loading) {
                RainbowSpinner(Modifier.align(Alignment.Center).size(48.dp))
            }

            Column(Modifier.fillMaxWidth().statusBarsPadding()) {
                TopAppBar(
                    title = { Text(stringResource(R.string.explore_title)) },
                    navigationIcon = {
                        IconButton(onClick = actions.onBack) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.action_back))
                        }
                    },
                    actions = {
                        IconButton(onClick = { seedFieldOpen = !seedFieldOpen }) {
                            Icon(
                                if (seedFieldOpen) Icons.Filled.Close else Icons.Filled.Search,
                                contentDescription = stringResource(R.string.explore_seed_hint),
                            )
                        }
                        IconButton(onClick = { listMode = !listMode }) {
                            Icon(
                                if (listMode) Icons.Filled.AutoAwesome else Icons.AutoMirrored.Filled.ViewList,
                                contentDescription = stringResource(if (listMode) R.string.explore_show_sky else R.string.explore_show_list),
                            )
                        }
                        if (!listMode) {
                            IconButton(onClick = transform::reset) {
                                Icon(Icons.Filled.CenterFocusStrong, contentDescription = stringResource(R.string.explore_recentre))
                            }
                        }
                    },
                    windowInsets = WindowInsets(0),
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = if (listMode) Color(0xFF05070F).copy(alpha = 0.92f) else Color.Transparent,
                        titleContentColor = Color.White,
                        navigationIconContentColor = Color.White,
                        actionIconContentColor = Color.White,
                    ),
                )
                AnimatedVisibility(seedFieldOpen) {
                    SeedField(
                        suggest = viewModel::suggest,
                        onPick = { tag ->
                            seedFieldOpen = false
                            viewModel.load(tag)
                        },
                    )
                }
            }

            Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth()) {
                SnackbarHost(snackbar)
                if (!wide) QueryBar(state = state, actions = actions, onRemove = viewModel::removeTerm, onSearch = ::search)
            }
        }
        if (wide) {
            ExploreSidePanel(
                state = state,
                actions = actions,
                onRemove = viewModel::removeTerm,
                onSearch = ::search,
                modifier = Modifier.width(SIDE_PANEL_WIDTH),
            )
        }
    }
}

@Composable
private fun SeedField(suggest: suspend (String) -> List<TagSuggestion>, onPick: (String) -> Unit) {
    var text by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<TagSuggestion>>(emptyList()) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    LaunchedEffect(text) {
        delay(200)
        results = if (text.trim().length >= 2) runCatching { suggest(text) }.getOrDefault(emptyList()).take(8) else emptyList()
    }
    fun pick(name: String) {
        val clean = name.trim().lowercase().replace(' ', '_')
        if (clean.isNotEmpty()) onPick(clean)
    }
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        shape = RoundedCornerShape(20.dp),
        modifier = Modifier.padding(horizontal = 12.dp).fillMaxWidth(),
    ) {
        Column {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                singleLine = true,
                placeholder = { Text(stringResource(R.string.explore_seed_hint)) },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { pick(results.firstOrNull()?.name ?: text) }),
                modifier = Modifier.fillMaxWidth().padding(8.dp).focusRequester(focus),
            )
            for (s in results) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clickable { pick(s.name) }
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.size(8.dp).clip(RoundedCornerShape(50)).background(starColor(s.tagCategory)))
                    Spacer(Modifier.width(12.dp))
                    Text(s.name.replace('_', ' '), modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(formatCount(s.postCount), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

/** Bottom sheet-style bar on phones: chain chips, count, three previews, Search. */
@Composable
private fun QueryBar(state: ExploreState, actions: ExploreActions, onRemove: (String) -> Unit, onSearch: () -> Unit) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.94f),
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.navigationBarsPadding().padding(top = 12.dp, bottom = 12.dp)) {
            if (state.query.isEmpty()) {
                Text(
                    stringResource(R.string.explore_hint),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
                )
                return@Column
            }
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                contentPadding = PaddingValues(horizontal = 16.dp),
            ) {
                items(state.query, key = { it.name }) { term ->
                    QueryTermChip(term, state.nodes[term.name]?.category ?: one.proci.e621.data.model.TagCategory.GENERAL) { onRemove(term.name) }
                }
            }
            Row(
                Modifier.fillMaxWidth().padding(start = 20.dp, end = 16.dp, top = 8.dp).heightIn(min = 48.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CountLabel(state.count, Modifier.weight(1f))
                for (post in state.previews.take(3)) {
                    NetworkImage(
                        model = post.preview.url,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .padding(end = 6.dp)
                            .size(44.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { actions.onOpenPost(post.id) },
                    )
                }
                Spacer(Modifier.width(4.dp))
                SearchButton(onSearch)
            }
        }
    }
}

private const val SEARCH_ZOOM_MS = 520
private const val SEARCH_FADE_MS = 420
private const val TWO_PANE_MIN_DP = 600
private val SIDE_PANEL_WIDTH = 340.dp
