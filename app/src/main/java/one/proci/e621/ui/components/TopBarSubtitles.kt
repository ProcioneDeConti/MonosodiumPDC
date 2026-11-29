package one.proci.e621.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.pluralStringResource
import one.proci.e621.R

/**
 * Top-bar subtitle for a post grid: how many posts are showing, plus how many the blacklist hid.
 * [hidden] should be 0 while the blacklist is switched off, since those posts are showing.
 */
@Composable
fun postCountSubtitle(shown: Int, hidden: Int): String =
    if (hidden > 0) {
        pluralStringResource(R.plurals.topbar_post_count_hidden, shown, shown, hidden)
    } else {
        pluralStringResource(R.plurals.topbar_post_count, shown, shown)
    }
