package one.proci.e621

import one.proci.e621.data.model.RelatedTag
import one.proci.e621.data.model.parseRelatedTags
import org.junit.Assert.assertEquals
import org.junit.Test

class ParseRelatedTagsTest {

    @Test fun parsesWeightedPairs() {
        assertEquals(
            listOf(RelatedTag("canid", 300), RelatedTag("canine", 300), RelatedTag("anthro", 252)),
            parseRelatedTags("canid 300 canine 300 anthro 252"),
        )
    }

    @Test fun nullBlankAndEmpty() {
        assertEquals(emptyList<RelatedTag>(), parseRelatedTags(null))
        assertEquals(emptyList<RelatedTag>(), parseRelatedTags(""))
        assertEquals(emptyList<RelatedTag>(), parseRelatedTags("   "))
    }

    @Test fun trailingNameWithoutWeightIsDropped() {
        assertEquals(listOf(RelatedTag("a", 10)), parseRelatedTags("a 10 b"))
    }

    @Test fun resyncsAfterMissingWeight() {
        assertEquals(listOf(RelatedTag("b", 5), RelatedTag("c", 3)), parseRelatedTags("a b 5 c 3"))
    }

    @Test fun keepsPunctuatedNamesAndExtraWhitespace() {
        assertEquals(
            listOf(RelatedTag("digital_media_(artwork)", 90), RelatedTag("16:9", 4)),
            parseRelatedTags("  digital_media_(artwork)   90\n16:9 4 "),
        )
    }

    @Test fun duplicatesKeepFirstWeight() {
        assertEquals(listOf(RelatedTag("a", 300), RelatedTag("b", 7)), parseRelatedTags("a 300 b 7 a 2"))
    }
}
