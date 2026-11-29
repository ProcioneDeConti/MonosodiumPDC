package one.proci.e621.data.model

import one.proci.e621.data.settings.Site

/** Artist-category tags that aren't really artists: warnings, DNP markers and placeholders. */
val NON_ARTIST_TAGS = setOf(
    "conditional_dnp",
    "sound_warning",
    "unknown_artist",
    "anonymous_artist",
    "epilepsy_warning",
    "avoid_posting",
)

/**
 * Tag categories that credit the person behind a post, in order of preference. The first one
 * with any real (non-[NON_ARTIST_TAGS]) tag wins.
 *
 * Kept per-site so an e6AI replacement with its own credit category can slot in here; e6ai.net
 * itself has shut down, so every site uses e621's order for now.
 */
@Suppress("UNUSED_PARAMETER")
private fun creditCategories(site: Site): List<(PostTags) -> List<String>> =
    listOf(PostTags::artist, PostTags::contributor)

/** The post's credited artists (or e6AI directors), filtered of placeholder tags. */
fun Post.primaryArtists(site: Site): List<String> {
    for (category in creditCategories(site)) {
        val names = category(tags).filter { it !in NON_ARTIST_TAGS }
        if (names.isNotEmpty()) return names
    }
    return emptyList()
}
