package one.proci.e621.data.palette

import android.annotation.SuppressLint
import android.content.Context
import android.util.LruCache
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.palette.graphics.Palette
import coil3.SingletonImageLoader
import coil3.request.CachePolicy
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.toBitmap
import com.google.android.material.color.utilities.Hct
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.withContext
import one.proci.e621.data.model.Post
import one.proci.e621.data.settings.Site

/**
 * Colours pulled from a post's preview. [seed] drives the viewer's colour scheme; null means the
 * art is too grey to carry one, so the default viewer scheme is used. [swatches] are the most
 * prominent distinct colours, most common first, for the artist row and the glow fallback.
 */
@Immutable
data class PostPalette(val seed: Color?, val swatches: List<Color>) {
    companion object {
        val None = PostPalette(seed = null, swatches = emptyList())
    }
}

/**
 * Process-wide palette cache, keyed by site and post id. Extraction decodes the small preview
 * (usually already in Coil's disk cache from the grid) at 64px and runs off the main thread.
 * Concurrent requests for the same post share one load.
 */
object PostPaletteCache {
    private const val MAX_ENTRIES = 200
    private const val DECODE_SIZE = 64

    /** Below this HCT chroma a swatch reads as grey, and seeding a scheme from it looks muddy. */
    private const val MIN_SEED_CHROMA = 12.0

    private val cache = LruCache<String, PostPalette>(MAX_ENTRIES)
    private val inFlight = ConcurrentHashMap<String, Deferred<PostPalette?>>()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private fun key(site: Site, post: Post) = "${site.name}:${post.id}"

    fun peek(site: Site, post: Post): PostPalette? = cache.get(key(site, post))

    /**
     * The post's palette, loading it if needed. Returns [PostPalette.None] when there is no
     * preview, and also when loading fails, in which case nothing is cached so a later call
     * retries.
     */
    suspend fun get(context: Context, site: Site, post: Post): PostPalette {
        val key = key(site, post)
        cache.get(key)?.let { return it }
        val url = post.preview.url ?: return PostPalette.None
        val appContext = context.applicationContext
        val deferred = inFlight.getOrPut(key) {
            scope.async {
                try {
                    load(appContext, url)?.also { cache.put(key, it) }
                } finally {
                    inFlight.remove(key)
                }
            }
        }
        return deferred.await() ?: PostPalette.None
    }

    /** Warms the cache without waiting for the result. */
    fun prefetch(context: Context, site: Site, post: Post) {
        if (post.preview.url == null || cache.get(key(site, post)) != null) return
        val appContext = context.applicationContext
        scope.async { get(appContext, site, post) }
    }

    private suspend fun load(context: Context, url: String): PostPalette? {
        val request = ImageRequest.Builder(context)
            .data(url)
            .size(DECODE_SIZE)
            // Palette reads pixels, which hardware bitmaps don't allow.
            .allowHardware(false)
            // The decoded 64px copy is only useful here, and the result is cached above.
            .memoryCachePolicy(CachePolicy.DISABLED)
            .build()
        val result = SingletonImageLoader.get(context).execute(request) as? SuccessResult ?: return null
        val bitmap = result.image.toBitmap()
        return withContext(Dispatchers.Default) { fromPalette(Palette.from(bitmap).maximumColorCount(16).generate()) }
    }

    @SuppressLint("RestrictedApi") // MDC's colour utilities; see PostTheme.kt.
    private fun fromPalette(palette: Palette): PostPalette {
        val seed = listOfNotNull(palette.vibrantSwatch, palette.dominantSwatch, palette.mutedSwatch)
            .firstOrNull { Hct.fromInt(it.rgb).chroma >= MIN_SEED_CHROMA }
            ?.let { Color(it.rgb) }
        return PostPalette(seed = seed, swatches = distinctSwatches(palette))
    }

    /** Up to five swatches, most common first, skipping ones too close to a colour already kept. */
    @SuppressLint("RestrictedApi")
    private fun distinctSwatches(palette: Palette): List<Color> {
        val kept = mutableListOf<Hct>()
        for (swatch in palette.swatches.sortedByDescending { it.population }) {
            val hct = Hct.fromInt(swatch.rgb)
            val tooClose = kept.any { other ->
                val hueDelta = 180.0 - kotlin.math.abs(kotlin.math.abs(hct.hue - other.hue) - 180.0)
                val bothColourful = hct.chroma >= MIN_SEED_CHROMA && other.chroma >= MIN_SEED_CHROMA
                kotlin.math.abs(hct.tone - other.tone) < 12.0 && (!bothColourful || hueDelta < 20.0)
            }
            if (!tooClose) kept += hct
            if (kept.size == 5) break
        }
        return kept.map { Color(it.toInt()) }
    }
}
