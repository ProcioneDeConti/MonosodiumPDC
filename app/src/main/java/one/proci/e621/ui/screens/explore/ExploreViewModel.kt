package one.proci.e621.ui.screens.explore

import androidx.compose.runtime.Immutable
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.geometry.isUnspecified
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import one.proci.e621.data.model.NOISE_TAGS
import one.proci.e621.data.model.Post
import one.proci.e621.data.model.TagCategory
import one.proci.e621.data.model.TagInfo
import one.proci.e621.data.model.TagSuggestion
import one.proci.e621.data.repository.PostRepository
import one.proci.e621.data.repository.TagGraphRepository
import one.proci.e621.data.repository.TagSuggestionRepository
import one.proci.e621.data.settings.UserSettings
import one.proci.e621.data.util.messageOrDefault
import kotlin.math.log10

enum class Selection { NONE, SELECTED, EXCLUDED }

/**
 * One star. [weights] maps each star that brought this one into the sky to how strongly they're
 * related (e621's 0–300 scale); it drives the layout springs and pruning. [isNew] marks stars that
 * arrived by expanding a selected star (drawn faint and dashed) as opposed to the opening ring.
 */
@Immutable
data class StarNode(
    val name: String,
    val category: TagCategory,
    val postCount: Int,
    val weights: Map<String, Int>,
    val isNew: Boolean,
    val selection: Selection,
    val born: Int,
    val position: Offset,
    val radius: Float,
    /** The hub of a seedless sky: a label at the centre, not a tag. */
    val isHub: Boolean = false,
)

data class QueryTerm(val name: String, val excluded: Boolean) {
    override fun toString() = if (excluded) "-$name" else name
}

sealed interface CountState {
    data object Idle : CountState
    data object Loading : CountState
    /** Single tag: e621's own post_count (before the app's rating filter), so "about". */
    data class About(val count: Int) : CountState
    data class Exact(val count: Int) : CountState
    data class AtLeast(val count: Int) : CountState
    data object Failed : CountState
}

enum class SkyKind { SEEDED, YOUR_FAVOURITES, POPULAR }

@Immutable
data class ExploreState(
    val loading: Boolean = true,
    val kind: SkyKind = SkyKind.POPULAR,
    val nodes: Map<String, StarNode> = emptyMap(),
    /** Consecutive included query terms, in the order they were picked. */
    val links: List<Pair<String, String>> = emptyList(),
    val query: List<QueryTerm> = emptyList(),
    val count: CountState = CountState.Idle,
    val previews: List<Post> = emptyList(),
    /** One-shot message (errors, "no related tags yet") for a snackbar. */
    val message: ExploreMessage? = null,
    /** Bumps whenever the sky is rebuilt from scratch, so the canvas can re-centre. */
    val generation: Int = 0,
) {
    val queryString: String get() = query.joinToString(" ")
}

sealed interface ExploreMessage {
    data class Error(val text: String) : ExploreMessage
    data class NoRelated(val tag: String) : ExploreMessage
    data class UnknownTag(val tag: String) : ExploreMessage
}

class ExploreViewModel(
    initialSeed: String?,
    private val tags: TagGraphRepository,
    private val posts: PostRepository,
    private val suggestions: TagSuggestionRepository,
    private val settings: StateFlow<UserSettings>,
) : ViewModel() {

    private val _state = MutableStateFlow(ExploreState())
    val state: StateFlow<ExploreState> = _state.asStateFlow()

    private val ops = Mutex()
    private var born = 0
    private var countJob: Job? = null
    private var loadJob: Job? = null

    init {
        load(initialSeed)
    }

    /** Rebuild the sky around [seed] (space-separated tags are all pre-selected), or the user's own sky. */
    fun load(seed: String?) {
        loadJob?.cancel()
        countJob?.cancel()
        loadJob = viewModelScope.launch {
            ops.withLock {
                born = 0
                _state.update { ExploreState(loading = true, generation = it.generation + 1) }
                try {
                    val seedTags = seed.orEmpty().split(' ').map { it.trim().lowercase() }.filter { it.isNotEmpty() }
                    if (seedTags.isEmpty()) buildOwnSky() else buildSeededSky(seedTags)
                } catch (e: kotlinx.coroutines.CancellationException) {
                    throw e
                } catch (e: Exception) {
                    _state.update { it.copy(loading = false, message = ExploreMessage.Error(e.messageOrDefault())) }
                }
            }
            scheduleCount()
        }
    }

    fun consumeMessage() = _state.update { it.copy(message = null) }

    suspend fun suggest(prefix: String): List<TagSuggestion> =
        suggestions.suggest(prefix).filter { ':' !in it.name }

    /** Tap: select (and expand) an unselected star; deselect a selected one; un-exclude an excluded one. */
    fun toggle(name: String) = mutate {
        val node = _state.value.nodes[name] ?: return@mutate
        if (node.isHub) return@mutate
        when (node.selection) {
            Selection.NONE -> select(name)
            Selection.SELECTED -> deselect(name)
            Selection.EXCLUDED -> setSelection(name, Selection.NONE)
        }
    }

    /** Long-press → "Add to search" (same as a tap on an unselected star). */
    fun include(name: String) = mutate {
        val node = _state.value.nodes[name] ?: return@mutate
        if (node.selection == Selection.EXCLUDED) setSelection(name, Selection.NONE)
        if (node.selection != Selection.SELECTED) select(name)
    }

    fun exclude(name: String) = mutate {
        val node = _state.value.nodes[name] ?: return@mutate
        if (node.isHub) return@mutate
        if (node.selection == Selection.SELECTED) deselect(name)
        setSelection(name, Selection.EXCLUDED)
    }

    /** Removing a chip from the query bar. */
    fun removeTerm(name: String) = mutate {
        when (_state.value.nodes[name]?.selection) {
            Selection.SELECTED -> deselect(name)
            Selection.EXCLUDED -> setSelection(name, Selection.NONE)
            else -> Unit
        }
    }

    // --- building --------------------------------------------------------------------------------

    private suspend fun buildSeededSky(seedTags: List<String>) {
        val info = tags.info(seedTags)
        val known = seedTags.filter { it in info }
        if (known.isEmpty()) {
            _state.update { it.copy(loading = false, kind = SkyKind.SEEDED, message = ExploreMessage.UnknownTag(seedTags.first())) }
            return
        }
        val centre = info.getValue(known.first())
        val nodes = linkedMapOf<String, StarNode>()
        nodes[centre.name] = newNode(centre, weights = emptyMap(), isNew = false)
        _state.update { it.copy(kind = SkyKind.SEEDED, nodes = nodes) }
        // The ring: the first seed's related tags. Further seed tags are then selected in turn,
        // which expands each of them exactly as if the user had tapped them.
        addRelated(centre, isNew = false)
        _state.update { s -> s.copy(nodes = s.nodes.mapValues { (k, v) -> if (k == centre.name) v.copy(selection = Selection.SELECTED) else v }) }
        syncQuery(appendTo = centre.name)
        relayout(pin = mapOf(centre.name to Offset.Zero))
        for (extra in known.drop(1)) {
            if (_state.value.nodes[extra] == null) {
                val ti = info.getValue(extra)
                _state.update { s -> s.copy(nodes = s.nodes + (extra to newNode(ti, mapOf(centre.name to 150), isNew = true))) }
            }
            select(extra)
        }
        _state.update { it.copy(loading = false) }
        if (centre.related.isEmpty()) _state.update { it.copy(message = ExploreMessage.NoRelated(centre.name)) }
    }

    /** No seed: the user's most-favourited tags when signed in, else the site's most-used tags. */
    private suspend fun buildOwnSky() {
        val s = settings.value
        var ranked: List<String> = emptyList()
        var kind = SkyKind.POPULAR
        if (s.isAuthenticated) {
            val favs = runCatching { posts.fetchPosts(tags = "fav:${s.username}", limit = FAV_SAMPLE) }.getOrDefault(emptyList())
            if (favs.size >= 10) {
                ranked = favs.flatMap { it.tags.general + it.tags.species + it.tags.character + it.tags.copyright }
                    .groupingBy { it }.eachCount()
                    .entries.sortedByDescending { it.value }
                    .map { it.key }
                    .filter(::passesNameFilter)
                    .take(OWN_SKY_CANDIDATES)
                kind = SkyKind.YOUR_FAVOURITES
            }
        }
        val infos: List<TagInfo> = if (ranked.isNotEmpty()) {
            val map = tags.info(ranked)
            ranked.mapNotNull { map[it] }
        } else {
            kind = SkyKind.POPULAR
            val general = tags.popular(category = 0, limit = 40)
            val species = tags.popular(category = 5, limit = 20)
            general.take(26).interleave(species.take(12))
        }
        val picked = infos.filter(::passesInfoFilter).take(OWN_SKY_SIZE)
        val nodes = linkedMapOf<String, StarNode>()
        nodes[HUB] = StarNode(HUB, TagCategory.GENERAL, 0, emptyMap(), false, Selection.NONE, born++, Offset.Zero, 10f, isHub = true)
        picked.forEachIndexed { rank, ti ->
            nodes[ti.name] = newNode(ti, mapOf(HUB to (300 - rank * 9).coerceAtLeast(40)), isNew = false)
        }
        _state.update { it.copy(kind = kind, nodes = nodes) }
        relayout(pin = mapOf(HUB to Offset.Zero))
        _state.update { it.copy(loading = false) }
    }

    // --- graph edits ---------------------------------------------------------------------------

    private suspend fun select(name: String) {
        setSelection(name, Selection.SELECTED, layout = false)
        val info = tags.info(listOf(name))[name]
        if (info != null) {
            val added = addRelated(info, isNew = true)
            if (added == 0 && info.related.none { it.name != name }) {
                _state.update { it.copy(message = ExploreMessage.NoRelated(name)) }
            }
        }
        prune()
        relayout()
    }

    private suspend fun deselect(name: String) {
        _state.update { s ->
            val nodes = s.nodes.mapValues { (k, v) ->
                when {
                    k == name -> v.copy(selection = Selection.NONE)
                    name in v.weights -> v.copy(weights = v.weights - name)
                    else -> v
                }
            }.filterValues { v ->
                // A "new" star nobody brings in any more fades out, unless the user picked it.
                !(v.isNew && v.weights.isEmpty() && v.selection == Selection.NONE && v.name != name)
            }
            s.copy(nodes = nodes)
        }
        syncQuery()
        relayout()
    }

    private suspend fun setSelection(name: String, selection: Selection, layout: Boolean = true) {
        _state.update { s -> s.copy(nodes = s.nodes.mapValues { (k, v) -> if (k == name) v.copy(selection = selection) else v }) }
        syncQuery(appendTo = name.takeIf { selection != Selection.NONE })
        if (layout) relayout()
    }

    /**
     * Brings [from]'s related tags in as stars (or strengthens existing ones). Candidates are
     * name-filtered first, then resolved in one batched call (categories, counts, and their own
     * related lists for the next expansion), then category-filtered. Returns how many were new.
     */
    private suspend fun addRelated(from: TagInfo, isNew: Boolean): Int {
        val existing = _state.value.nodes
        val candidates = from.related
            .filter { it.name != from.name && passesNameFilter(it.name) }
            .take(CANDIDATES)
        val resolved = tags.info(candidates.filter { it.name !in existing }.map { it.name })
        var added = 0
        _state.update { s ->
            val nodes = LinkedHashMap(s.nodes)
            for (rel in candidates) {
                val current = nodes[rel.name]
                if (current != null) {
                    if (!current.isHub) nodes[rel.name] = current.copy(weights = current.weights + (from.name to rel.weight))
                    continue
                }
                if (added >= PER_EXPANSION) continue
                val ti = resolved[rel.name]?.takeIf(::passesInfoFilter) ?: continue
                nodes[rel.name] = newNode(ti, mapOf(from.name to rel.weight), isNew = isNew)
                added++
            }
            s.copy(nodes = nodes)
        }
        return added
    }

    /** Over the cap, the oldest unpicked "new" stars go first. */
    private fun prune() = _state.update { s ->
        val excess = s.nodes.size - MAX_STARS
        if (excess <= 0) return@update s
        val drop = s.nodes.values
            .filter { it.isNew && it.selection == Selection.NONE }
            .sortedBy { it.born }
            .take(excess)
            .mapTo(HashSet()) { it.name }
        s.copy(nodes = s.nodes.filterKeys { it !in drop }.mapValues { (_, v) -> v.copy(weights = v.weights - drop) })
    }

    /** Keeps the query's pick order: existing terms stay put, [appendTo] goes on the end. */
    private fun syncQuery(appendTo: String? = null) {
        _state.update { s ->
            val picked = s.nodes.values.filter { it.selection != Selection.NONE }.associateBy { it.name }
            val kept = s.query.filter { it.name in picked && it.name != appendTo }
                .map { QueryTerm(it.name, picked.getValue(it.name).selection == Selection.EXCLUDED) }
            val tail = appendTo?.let { picked[it] }?.let { listOf(QueryTerm(it.name, it.selection == Selection.EXCLUDED)) }.orEmpty()
            val query = kept + tail
            val included = query.filterNot { it.excluded }.map { it.name }
            s.copy(query = query, links = included.zipWithNext())
        }
        scheduleCount()
    }

    private suspend fun relayout(pin: Map<String, Offset> = emptyMap()) {
        val snapshot = _state.value.nodes
        val previous = snapshot.values.filter { it.position.isSpecified }.associate { it.name to it.position } + pin
        if (snapshot.values.none { it.position.isUnspecified } && pin.isEmpty()) return
        val positions = withContext(Dispatchers.Default) {
            val nodes = snapshot.values.map { LayoutNode(it.name, it.radius) }
            val edges = snapshot.values.flatMap { n ->
                n.weights.mapNotNull { (origin, w) ->
                    val o = snapshot[origin] ?: return@mapNotNull null
                    LayoutEdge(origin, n.name, restLength(w) + o.radius + n.radius)
                }
            }
            layoutConstellation(nodes, edges, previous, minGap = LAYOUT_GAP)
        }
        _state.update { s -> s.copy(nodes = s.nodes.mapValues { (k, v) -> positions[k]?.let { v.copy(position = it) } ?: v }) }
    }

    // --- count + previews ------------------------------------------------------------------------

    private fun scheduleCount() {
        countJob?.cancel()
        val query = _state.value.query
        if (query.isEmpty()) {
            _state.update { it.copy(count = CountState.Idle, previews = emptyList()) }
            return
        }
        _state.update { it.copy(count = CountState.Loading) }
        countJob = viewModelScope.launch {
            delay(COUNT_DEBOUNCE_MS)
            val q = query.joinToString(" ")
            try {
                val single = query.singleOrNull()?.takeIf { !it.excluded }
                val fetched = posts.fetchPosts(tags = q, limit = if (single != null) PREVIEW_FETCH else COUNT_LIMIT)
                val s = settings.value
                val visible = fetched.filterNot(s::isBlacklisted).take(PREVIEWS)
                val count = when {
                    single != null -> CountState.About(_state.value.nodes[single.name]?.postCount ?: fetched.size)
                    fetched.size >= COUNT_LIMIT -> CountState.AtLeast(COUNT_LIMIT)
                    else -> CountState.Exact(fetched.size)
                }
                _state.update { it.copy(count = count, previews = visible) }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(count = CountState.Failed, previews = emptyList()) }
            }
        }
    }

    // --- helpers ---------------------------------------------------------------------------------

    private fun mutate(block: suspend () -> Unit) {
        viewModelScope.launch {
            ops.withLock {
                try {
                    block()
                } catch (e: kotlinx.coroutines.CancellationException) {
                    throw e
                } catch (e: Exception) {
                    _state.update { it.copy(message = ExploreMessage.Error(e.messageOrDefault())) }
                    relayout()
                }
            }
        }
    }

    private fun newNode(info: TagInfo, weights: Map<String, Int>, isNew: Boolean) = StarNode(
        name = info.name,
        category = info.tagCategory,
        postCount = info.postCount,
        weights = weights,
        isNew = isNew,
        selection = Selection.NONE,
        born = born++,
        position = Unplaced,
        radius = starRadius(info.postCount),
    )

    /** Single-tag blacklist lines; multi-tag lines are combinations, not tags to hide outright. */
    private fun blacklistedTags(): Set<String> {
        val raw = settings.value.blacklist
        blacklistCache?.takeIf { it.first == raw }?.let { return it.second }
        val set = raw.lineSequence()
            .map { it.trim().lowercase() }
            .filter { it.isNotEmpty() && ' ' !in it && !it.startsWith("-") }
            .toSet()
        blacklistCache = raw to set
        return set
    }
    private var blacklistCache: Pair<String, Set<String>>? = null

    private fun passesNameFilter(name: String): Boolean =
        name !in NOISE_TAGS && !name.startsWith("rating:") && name !in blacklistedTags()

    private fun passesInfoFilter(info: TagInfo): Boolean =
        info.tagCategory != TagCategory.META && info.postCount > 0 && passesNameFilter(info.name)

    private fun <T> List<T>.interleave(other: List<T>): List<T> {
        val out = ArrayList<T>(size + other.size)
        val a = iterator()
        val b = other.iterator()
        var turn = 0
        while (a.hasNext() || b.hasNext()) {
            // Two general tags, then a species, so the popular sky isn't all one colour.
            if ((turn++ % 3 == 2 && b.hasNext()) || !a.hasNext()) out += b.next() else out += a.next()
        }
        return out
    }

    companion object {
        const val HUB = "\u0000hub"
        val Unplaced = Offset.Unspecified

        fun starRadius(postCount: Int): Float = 3.5f + 2.1f * log10(postCount.toFloat() + 1f)
        /** e621's weights top out at 300: the strongest relations sit closest. */
        fun restLength(weight: Int): Float = 72f + 180f * (1f - weight.coerceIn(0, 300) / 300f)

        /** Extra room between stars (world dp) so labels have somewhere to go. */
        private const val LAYOUT_GAP = 16f
        private const val CANDIDATES = 30
        private const val PER_EXPANSION = 20
        private const val MAX_STARS = 120
        private const val COUNT_DEBOUNCE_MS = 400L
        private const val COUNT_LIMIT = 320
        private const val PREVIEW_FETCH = 12
        private const val PREVIEWS = 6
        private const val FAV_SAMPLE = 150
        private const val OWN_SKY_CANDIDATES = 40
        private const val OWN_SKY_SIZE = 22
    }
}
