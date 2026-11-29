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
 * File/format/meta tags that sit in nearly every tag's related list, so they'd crowd the tag
 * explorer's sky without saying anything about the subject. Meta-category tags are dropped
 * separately; this covers the general-category ones and a few meta staples by name.
 */
val NOISE_TAGS = setOf(
    "hi_res", "absurd_res", "low_res", "superabsurd_res",
    "digital_media_(artwork)", "traditional_media_(artwork)", "digital_drawing_(artwork)",
    "16:9", "4:3", "3:2", "5:4", "widescreen",
    "text", "english_text", "dialogue", "signature", "watermark", "url", "logo",
    "animated", "short_playtime", "long_playtime", "sound", "webm", "has_audio",
    "monochrome", "colored", "sketch", "simple_background", "white_background", "transparent_background",
    "invalid_tag", "tagme", "conditional_dnp", "avoid_posting", "sound_warning",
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
