package one.proci.e621.data.repository

import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import one.proci.e621.data.api.E621ApiService
import one.proci.e621.data.model.TagInfo
import one.proci.e621.data.settings.UserSettings

/**
 * Batched, cached access to `tags.json` for the tag explorer. Tag stats drift slowly and an
 * explore session is short, so an in-memory LRU (keyed per site) is all the freshness needed.
 * Calls are serialised so a burst of taps can't fan out into parallel requests (e621 asks for
 * ≤ 2 requests/second).
 */
class TagGraphRepository(
    private val api: E621ApiService,
    private val settings: StateFlow<UserSettings>,
) {
    private val mutex = Mutex()
    private val cache = object : LinkedHashMap<String, TagInfo>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, TagInfo>) = size > MAX_CACHED
    }

    /** Names that came back empty, so they aren't re-requested every expansion. */
    private val missing = HashSet<String>()
    private var popular: Pair<String, List<TagInfo>>? = null

    private fun key(name: String) = "${settings.value.site.name}:$name"

    /** Resolves [names] (lowercased, exact) to their rows; unknown tags are simply absent. */
    suspend fun info(names: Collection<String>): Map<String, TagInfo> = mutex.withLock {
        val wanted = names.map { it.trim().lowercase() }.filter { it.isNotEmpty() }.distinct()
        val toFetch = wanted.filter { key(it) !in cache && key(it) !in missing }
        for (chunk in toFetch.chunked(BATCH)) {
            val rows = api.getTags(names = chunk.joinToString(","), limit = BATCH)
            rows.forEach { cache[key(it.name)] = it }
            val found = rows.mapTo(HashSet()) { it.name }
            chunk.filterNot { it in found }.forEach { missing += key(it) }
        }
        wanted.mapNotNull { name -> cache[key(name)]?.let { name to it } }.toMap()
    }

    /** The site's most-used tags of [category] (general by default), for a sky with no seed. */
    suspend fun popular(category: Int = 0, limit: Int = 40): List<TagInfo> = mutex.withLock {
        val k = "${settings.value.site.name}:$category:$limit"
        popular?.takeIf { it.first == k }?.let { return@withLock it.second }
        val rows = api.getTags(order = "count", hideEmpty = true, category = category, limit = limit)
        rows.forEach { cache[key(it.name)] = it }
        popular = k to rows
        rows
    }

    private companion object {
        const val BATCH = 100
        const val MAX_CACHED = 500
    }
}
