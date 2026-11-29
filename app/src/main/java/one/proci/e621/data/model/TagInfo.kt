package one.proci.e621.data.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * One row of the public `tags.json`. [relatedRaw] is e621's weighted related-tag string
 * ("canid 300 canine 300 mammal 300 anthro 252 …", scaled so the top pair is 300); parse it
 * with [parseRelatedTags]. It's refreshed lazily server-side, so rarely-used tags may have none.
 */
@Serializable
data class TagInfo(
    val name: String,
    @SerialName("post_count") val postCount: Int = 0,
    val category: Int = 0,
    @SerialName("related_tags") val relatedRaw: String? = null,
) {
    val tagCategory: TagCategory get() = tagCategoryOf(category)
    val related: List<RelatedTag> by lazy { parseRelatedTags(relatedRaw) }
}

data class RelatedTag(val name: String, val weight: Int)

/** e621's numeric tag category ids, shared by `tags.json`, autocomplete and `related_tag.json`. */
fun tagCategoryOf(id: Int): TagCategory = when (id) {
    1 -> TagCategory.ARTIST
    2 -> TagCategory.CONTRIBUTOR
    3 -> TagCategory.COPYRIGHT
    4 -> TagCategory.CHARACTER
    5 -> TagCategory.SPECIES
    7 -> TagCategory.META
    8 -> TagCategory.LORE
    else -> TagCategory.GENERAL
}

/**
 * "a 300 b 252 c" → [(a,300), (b,252)]. Malformed weights skip that pair, a trailing name with
 * no weight is dropped, and duplicates keep their first (highest-ranked) weight.
 */
fun parseRelatedTags(raw: String?): List<RelatedTag> {
    if (raw.isNullOrBlank()) return emptyList()
    val parts = raw.trim().split(Regex("\\s+"))
    val seen = HashSet<String>()
    val out = ArrayList<RelatedTag>(parts.size / 2)
    var i = 0
    while (i + 1 < parts.size) {
        val name = parts[i]
        val weight = parts[i + 1].toIntOrNull()
        if (weight == null) {
            // Out of step (a name with no weight): resync on the next token.
            i += 1
            continue
        }
        if (seen.add(name)) out += RelatedTag(name, weight)
        i += 2
    }
    return out
}
