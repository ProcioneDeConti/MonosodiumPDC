package one.proci.e621.ui.screens.detail

import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.AnchoredDraggableState
import androidx.compose.foundation.gestures.DraggableAnchors
import androidx.compose.foundation.gestures.animateTo
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.unit.Velocity
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.launch
import one.proci.e621.data.repository.PoolRepository

/** The viewer's two resting states: the media view (I) and the details bento (J). */
enum class PostViewDetent { Collapsed, Expanded }

/**
 * The one detent shared by every page of the viewer's pager, so swiping between posts keeps the
 * details open. Offsets run from [distance] (collapsed) down to 0 (expanded): dragging up is a
 * negative delta, which is what both `anchoredDraggable` and the media's drag-up hand over.
 */
@Stable
class PostViewState(initial: PostViewDetent) {
    val drag = AnchoredDraggableState(initial)

    /** Pixels between the two anchors, from the page's measured layout. */
    var distance by mutableFloatStateOf(0f)
        private set

    fun updateDistance(px: Float) {
        if (px <= 0f || px == distance) return
        distance = px
        drag.updateAnchors(
            DraggableAnchors {
                PostViewDetent.Collapsed at px
                PostViewDetent.Expanded at 0f
            },
            drag.targetValue,
        )
    }

    /** 0 = collapsed (media view), 1 = expanded (bento). */
    val progress: Float
        get() {
            val offset = drag.offset
            if (offset.isNaN() || distance <= 0f) {
                return if (drag.currentValue == PostViewDetent.Expanded) 1f else 0f
            }
            return (1f - offset / distance).coerceIn(0f, 1f)
        }

    /** Past halfway counts as open: video pauses and back collapses rather than leaving. */
    val isExpanded: Boolean by derivedStateOf { progress > 0.5f }

    /** Fully settled on the media view, the only state where zoom and fullscreen apply. */
    val isCollapsed: Boolean by derivedStateOf { progress <= 0f }

    fun dispatchRawDelta(delta: Float): Float = drag.dispatchRawDelta(delta)

    suspend fun expand() = drag.animateTo(PostViewDetent.Expanded, SettleSpring)

    suspend fun collapse() = drag.animateTo(PostViewDetent.Collapsed, SettleSpring)

    /** Settles after a hand-rolled drag (the media's drag-up), by fling then by position. */
    suspend fun settle(velocity: Float) {
        val target = when {
            velocity < -FlingVelocity -> PostViewDetent.Expanded
            velocity > FlingVelocity -> PostViewDetent.Collapsed
            progress > 0.5f -> PostViewDetent.Expanded
            else -> PostViewDetent.Collapsed
        }
        drag.animateTo(target, SettleSpring)
    }

    /**
     * Lets the bento's list hand drags to the detent the way a bottom sheet does: pushing up
     * opens the details before the list scrolls, and pulling down past the list's top closes them.
     */
    val nestedScrollConnection = object : NestedScrollConnection {
        override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
            val delta = available.y
            return if (delta < 0f && source == NestedScrollSource.UserInput && progress < 1f) {
                Offset(0f, dispatchRawDelta(delta))
            } else {
                Offset.Zero
            }
        }

        override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
            return if (source == NestedScrollSource.UserInput && available.y > 0f) {
                Offset(0f, dispatchRawDelta(available.y))
            } else {
                Offset.Zero
            }
        }

        override suspend fun onPreFling(available: Velocity): Velocity {
            val p = progress
            if (p > 0f && p < 1f) {
                settle(available.y)
                return available
            }
            return Velocity.Zero
        }

        override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
            val p = progress
            if (p > 0f && p < 1f) settle(available.y)
            return available
        }
    }

    companion object {
        private const val FlingVelocity = 1200f
        private val SettleSpring = spring<Float>(dampingRatio = 0.85f, stiffness = 500f)

        val Saver = Saver<PostViewState, String>(
            save = { it.drag.settledValue.name },
            restore = { PostViewState(PostViewDetent.valueOf(it)) },
        )
    }
}

@Composable
fun rememberPostViewState(initial: PostViewDetent): PostViewState =
    rememberSaveable(saver = PostViewState.Saver) { PostViewState(initial) }

/**
 * While the details are open, system back scrubs them closed with the predictive-back gesture.
 * Disabled once collapsed, so back goes to the NavHost and its shrink-into-thumbnail transition.
 */
@Composable
fun PostDetentBackHandler(state: PostViewState, enabled: Boolean = true) {
    val scope = rememberCoroutineScope()
    PredictiveBackHandler(enabled = enabled && state.isExpanded) { events ->
        val start = state.drag.offset.takeUnless { it.isNaN() } ?: 0f
        try {
            events.collect { event ->
                // Scrub the first ~40% of the way, so releasing still has something left to animate.
                val target = start + (state.distance - start) * event.progress * 0.4f
                state.dispatchRawDelta(target - state.drag.offset)
            }
            state.collapse()
        } catch (e: CancellationException) {
            scope.launch { state.expand() }
            throw e
        }
    }
}

/**
 * Viewer-wide settings and data sources that would otherwise need threading through every one of
 * the NavGraph's PostDetailScreen call sites. Provided once, at the NavHost.
 */
data class PostViewConfig(
    val openExpanded: Boolean = false,
    val poolRepository: PoolRepository? = null,
    /** Opens the tag explorer from a tag's menu. Keep the lambda stable (remembered) at the provider. */
    val onExploreTag: ((String) -> Unit)? = null,
)

val LocalPostViewConfig = compositionLocalOf { PostViewConfig() }
