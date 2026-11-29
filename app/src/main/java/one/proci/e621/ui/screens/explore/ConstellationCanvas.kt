package one.proci.e621.ui.screens.explore

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.sp
import one.proci.e621.data.model.TagCategory
import one.proci.e621.ui.theme.TagArtist
import one.proci.e621.ui.theme.TagCharacter
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/**
 * Pan/zoom/turn of the sky. World units are dp, centred on the origin; each star also has a
 * depth (see [ConstellationMotion.depthOf]) and the sky is projected with a gentle perspective,
 * turned by [yaw] (two-finger twist) plus the ambient sway.
 */
@Stable
class SkyTransform {
    var scale by mutableFloatStateOf(1f)
    var pan by mutableStateOf(Offset.Zero)
    var yaw by mutableFloatStateOf(0f)

    fun reset() {
        scale = 1f
        pan = Offset.Zero
        yaw = 0f
    }

    /**
     * World point at depth [z] (−1 far … 1 near) to screen. Rotating about the vertical axis
     * by [turn] slides near and far stars in opposite directions; the perspective factor makes
     * near ones bigger and makes them move more when panning (parallax).
     */
    fun project(world: Offset, z: Float, turn: Float, centre: Offset, density: Float): Projected {
        val zw = z * DEPTH
        val c = cos(turn)
        val s = sin(turn)
        val x = world.x * c + zw * s
        val zr = -world.x * s + zw * c
        val persp = FOCAL / (FOCAL - zr)
        val screen = centre + (pan + Offset(x, world.y) * (density * scale)) * persp
        return Projected(screen, persp, ((zr / DEPTH + 1f) / 2f).coerceIn(0f, 1f))
    }

    /** Inverse for the depth-0 plane, used to keep the zoom pivot under the fingers. */
    fun toWorld(screen: Offset, centre: Offset, density: Float): Offset = (screen - centre - pan) / (density * scale)

    companion object {
        /** How far (world dp) the nearest and farthest stars sit from the middle plane. */
        const val DEPTH = 120f
        const val FOCAL = 700f
    }
}

/** A projected point: where it lands, how much perspective enlarges it, and 0 (far) … 1 (near). */
class Projected(val pos: Offset, val persp: Float, val nearness: Float)

/** Star colours: the app's tag-category hues, lifted where they'd vanish against the night sky. */
fun starColor(category: TagCategory): Color = when (category) {
    TagCategory.ARTIST -> TagArtist
    TagCategory.CONTRIBUTOR -> Color(0xFFE8C468)
    TagCategory.COPYRIGHT -> Color(0xFFC08BE8)
    TagCategory.CHARACTER -> TagCharacter
    TagCategory.SPECIES -> Color(0xFFFF6B6B)
    TagCategory.LORE -> Color(0xFF7FD6A6)
    TagCategory.META -> Color(0xFF8A8FA3)
    TagCategory.GENERAL -> Color(0xFFF2F4FF)
}

private val SkyInner = Color(0xFF1A2246)
private val SkyOuter = Color(0xFF05070F)
private val ExcludedRed = Color(0xFFFF4D5E)

/** Background star: screen fraction, size, brightness, and a parallax layer (0 far … 2 near). */
private class BackgroundStar(val fx: Float, val fy: Float, val r: Float, val alpha: Float, val layer: Int)

/** One star as drawn this frame. */
private class DrawnStar(val node: StarNode, val pos: Offset, val r: Float, val alpha: Float, val nearness: Float, val pop: Float?)

/**
 * The sky itself: background, links, stars and labels, plus hand-rolled hit testing (nearest star
 * within its radius + 12dp) for tap, long-press and double-tap (re-centre). All motion comes from
 * [motion] and is read inside the draw lambda, so it redraws without recomposing.
 */
@Composable
fun ConstellationCanvas(
    state: ExploreState,
    transform: SkyTransform,
    motion: ConstellationMotion,
    hubLabel: String,
    onTapStar: (String) -> Unit,
    onLongPressStar: (String, Offset) -> Unit,
    modifier: Modifier = Modifier,
) {
    val measurer = rememberTextMeasurer(cacheSize = 256)
    val background = remember {
        val rnd = Random(621)
        List(190) {
            BackgroundStar(rnd.nextFloat(), rnd.nextFloat(), 0.4f + rnd.nextFloat() * 1.1f, 0.15f + rnd.nextFloat() * 0.5f, it % 3)
        }
    }
    // Which side each label sat on last frame: kept while it still fits, so labels don't hop.
    val labelSlots = remember { HashMap<String, Int>() }
    var size by remember { mutableStateOf(IntSize.Zero) }

    fun turn() = transform.yaw + motion.sway(motion.clock.longValue)

    fun hit(screen: Offset, density: Float): String? {
        val centre = Offset(size.width / 2f, size.height / 2f)
        val slop = 12f * density
        val t = turn()
        return state.nodes.values
            .filter { !it.isHub && it.position.isSpecified }
            .map { n ->
                val p = transform.project(n.position, motion.depthOf(n), t, centre, density)
                Triple(n, (p.pos - screen).getDistance(), n.radius * density * transform.scale * p.persp)
            }
            .filter { (_, d, r) -> d <= r + slop }
            .minByOrNull { it.second }
            ?.first?.name
    }

    Canvas(
        modifier
            .onSizeChanged { size = it }
            .pointerInput(Unit) {
                detectTransformGestures { centroid, panChange, zoom, rotation ->
                    val centre = Offset(size.width / 2f, size.height / 2f)
                    val world = transform.toWorld(centroid, centre, density)
                    val newScale = (transform.scale * zoom).coerceIn(MIN_SCALE, MAX_SCALE)
                    transform.scale = newScale
                    transform.pan = centroid + panChange - centre - world * (density * newScale)
                    if (rotation != 0f) {
                        transform.yaw = (transform.yaw + rotation * (PI.toFloat() / 180f) * TWIST_GAIN).coerceIn(-MAX_YAW, MAX_YAW)
                    }
                }
            }
            .pointerInput(state.nodes) {
                detectTapGestures(
                    onTap = { pos -> hit(pos, density)?.let(onTapStar) },
                    onDoubleTap = { transform.reset() },
                    onLongPress = { pos -> hit(pos, density)?.let { onLongPressStar(it, pos) } },
                )
            },
    ) {
        val d = density
        val centre = center
        val time = motion.clock.longValue
        val w = this.size.width
        val h = this.size.height
        val t = transform.yaw + motion.sway(time)
        drawRect(Brush.radialGradient(listOf(SkyInner, SkyOuter), center = centre, radius = this.size.maxDimension * 0.75f))

        // Background field in three parallax layers: nearer layers follow the pan and the turn more.
        background.forEachIndexed { i, b ->
            val depthFactor = 0.03f + 0.05f * b.layer
            val shift = transform.pan * depthFactor + Offset(-t * w * depthFactor * 1.5f, 0f)
            val x = ((b.fx * w + shift.x) % w + w) % w
            val y = ((b.fy * h + shift.y) % h + h) % h
            val tw = if (i % 3 == 0) 0.55f + 0.45f * motion.twinkle("bg$i", time) else 1f
            drawCircle(Color.White.copy(alpha = b.alpha * tw * (0.6f + 0.2f * b.layer)), radius = b.r * d * (0.8f + 0.2f * b.layer), center = Offset(x, y))
        }

        val nodes = state.nodes
        // Where each visible star lands this frame: layout position, sprung out from its parent
        // while entering, projected at its depth, plus its drift.
        val drawn = HashMap<String, DrawnStar>(nodes.size * 2)
        for (n in nodes.values) {
            if (!n.position.isSpecified) continue
            val a = motion.appear[n.name] ?: continue
            val v = a.progress.value
            val world = a.from + (n.position - a.from) * v
            val p = transform.project(world, motion.depthOf(n), t, centre, d)
            val pos = p.pos + motion.drift(n.name, time) * d
            val r = n.radius * d * transform.scale * p.persp * v.coerceIn(0f, 1.15f)
            // Depth fog: far stars dim toward the sky.
            val alpha = v.coerceIn(0f, 1f) * (0.5f + 0.5f * p.nearness)
            drawn[n.name] = DrawnStar(n, pos, r, alpha, p.nearness, motion.pops[n.name]?.value)
        }

        // Faint "who brought this in" threads for new stars, then the bright query chain on top.
        for (s in drawn.values) {
            if (!s.node.isNew) continue
            for (origin in s.node.weights.keys) {
                val o = drawn[origin] ?: continue
                drawLine(Color.White.copy(alpha = 0.07f * s.alpha), o.pos, s.pos, strokeWidth = 1f * d)
            }
        }
        for ((link, anim) in motion.links) {
            val a = drawn[link.first] ?: continue
            val b = drawn[link.second] ?: continue
            val k = anim.value.coerceIn(0f, 1f)
            if (k <= 0f) continue
            val tip = a.pos + (b.pos - a.pos) * k
            val ca = starColor(a.node.category)
            val cb = starColor(b.node.category)
            drawLine(Brush.linearGradient(listOf(ca, cb), a.pos, b.pos), a.pos, tip, strokeWidth = 2f * d * ((a.nearness + b.nearness) / 2f * 0.6f + 0.7f), alpha = 0.75f)
            if (k < 1f) {
                drawGlow(tip, 9f * d, Color.White, 0.9f * (1f - k * 0.4f))
                drawCircle(Color.White, radius = 1.8f * d, center = tip)
            }
        }

        // Stars that just left fade out where they stood.
        for ((_, leave) in motion.leaving) {
            val n = leave.node
            val v = leave.progress.value.coerceIn(0f, 1f)
            if (v <= 0f || n.isHub) continue
            val p = transform.project(n.position, motion.depthOf(n), t, centre, d)
            drawStar(n.copy(selection = Selection.NONE), p.pos, n.radius * d * transform.scale * p.persp * v, d, alpha = v * (0.5f + 0.5f * p.nearness), twinkle = 0.5f, pop = null)
        }

        // Far to near, so nearer stars pass in front.
        val ordered = drawn.values.sortedBy { it.nearness }
        for (s in ordered) {
            val n = s.node
            val p = s.pos
            if (p.x < -s.r * 4 || p.y < -s.r * 4 || p.x > w + s.r * 4 || p.y > h + s.r * 6) continue
            if (n.isHub) {
                val tw = motion.twinkle(n.name, time)
                drawGlow(p, 26f * d * transform.scale * (0.92f + 0.16f * tw), Color(0xFFB8C6FF), 0.35f * s.alpha)
                continue
            }
            drawStar(n, p, s.r, d, alpha = s.alpha, twinkle = motion.twinkle(n.name, time), pop = s.pop)
        }

        drawLabels(drawn, ordered, measurer, labelSlots, hubLabel, transform.scale, d, w, h)
    }
}

/**
 * Labels, placed greedily so they never overlap each other or another star: picked stars first,
 * then the biggest/nearest. Each tries below, above, right and left (starting with the side it
 * used last frame); a label with nowhere free is hidden until you zoom in. Picked stars always
 * keep theirs.
 */
private fun DrawScope.drawLabels(
    drawn: Map<String, DrawnStar>,
    ordered: List<DrawnStar>,
    measurer: TextMeasurer,
    slots: HashMap<String, Int>,
    hubLabel: String,
    scale: Float,
    d: Float,
    w: Float,
    h: Float,
) {
    val shadow = Shadow(Color.Black.copy(alpha = 0.95f), offset = Offset.Zero, blurRadius = 6f * d)
    val base = TextStyle(color = Color.White, fontSize = 11.sp, shadow = shadow)
    val placed = ArrayList<Rect>()
    val pad = 2f * d

    fun overlapsStar(rect: Rect, self: DrawnStar): Boolean {
        for (o in drawn.values) {
            if (o === self || o.node.isHub || o.alpha < 0.05f) continue
            val cx = o.pos.x.coerceIn(rect.left, rect.right)
            val cy = o.pos.y.coerceIn(rect.top, rect.bottom)
            val dx = o.pos.x - cx
            val dy = o.pos.y - cy
            val rr = o.r + pad
            if (dx * dx + dy * dy < rr * rr) return true
        }
        return false
    }

    fun rectFor(slot: Int, s: DrawnStar, layout: TextLayoutResult, gap: Float): Rect {
        val lw = layout.size.width.toFloat()
        val lh = layout.size.height.toFloat()
        val p = s.pos
        return when (slot) {
            SLOT_BELOW -> Rect(p.x - lw / 2f, p.y + gap, p.x + lw / 2f, p.y + gap + lh)
            SLOT_ABOVE -> Rect(p.x - lw / 2f, p.y - gap - lh, p.x + lw / 2f, p.y - gap)
            SLOT_RIGHT -> Rect(p.x + gap, p.y - lh / 2f, p.x + gap + lw, p.y + lh / 2f)
            else -> Rect(p.x - gap - lw, p.y - lh / 2f, p.x - gap, p.y + lh / 2f)
        }
    }

    // Hub label first: it sits in the middle of everything.
    ordered.firstOrNull { it.node.isHub }?.let { hub ->
        val layout = measurer.measure(hubLabel, base.copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Color.White.copy(alpha = 0.85f * hub.alpha)))
        val rect = Rect(hub.pos.x - layout.size.width / 2f, hub.pos.y - layout.size.height / 2f, hub.pos.x + layout.size.width / 2f, hub.pos.y + layout.size.height / 2f)
        drawText(layout, topLeft = rect.topLeft)
        placed += rect.inflate(pad)
    }

    val candidates = ordered
        .filter { !it.node.isHub && it.alpha > 0.05f }
        .sortedWith(compareByDescending<DrawnStar> { it.node.selection != Selection.NONE }.thenByDescending { it.r })
    for (s in candidates) {
        val n = s.node
        val picked = n.selection != Selection.NONE
        // Tiny far stars only get a label once zoomed in.
        if (!picked && s.r / d < MIN_LABEL_RADIUS_DP && scale < LABEL_ALL_SCALE) continue
        val colour = when (n.selection) {
            Selection.SELECTED -> Color.White
            Selection.EXCLUDED -> ExcludedRed
            Selection.NONE -> Color.White.copy(alpha = if (n.isNew) 0.62f else 0.85f)
        }
        val labelAlpha = s.alpha.coerceIn(0f, 1f) * (0.65f + 0.35f * s.nearness).let { if (picked) 1f else it }
        val style = base.copy(
            color = colour.copy(alpha = colour.alpha * labelAlpha),
            fontWeight = if (n.selection == Selection.SELECTED) FontWeight.Bold else null,
            fontSize = if (picked) 12.sp else 11.sp,
        )
        val layout = measurer.measure(n.name.replace('_', ' '), style)
        val gap = s.r * selectedScaleFor(n, s.pop) + 4f * d
        val preferred = slots[n.name] ?: SLOT_BELOW
        val order = listOf(preferred) + (0 until 4).filter { it != preferred }
        var chosen: Rect? = null
        for (slot in order) {
            val rect = rectFor(slot, s, layout, gap)
            if (rect.right < 0 || rect.left > w || rect.bottom < 0 || rect.top > h) continue
            if (placed.any { it.overlaps(rect) }) continue
            if (overlapsStar(rect, s)) continue
            chosen = rect
            slots[n.name] = slot
            break
        }
        if (chosen == null && picked) chosen = rectFor(preferred, s, layout, gap)
        if (chosen == null) continue
        drawText(layout, topLeft = chosen.topLeft)
        placed += chosen.inflate(pad)
    }
}

private fun DrawScope.drawGlow(p: Offset, radius: Float, color: Color, alpha: Float) {
    if (radius <= 0f || alpha <= 0f) return
    drawCircle(Brush.radialGradient(listOf(color.copy(alpha = alpha.coerceAtMost(1f)), Color.Transparent), center = p, radius = radius), radius = radius, center = p)
}

private fun easeOut(t: Float): Float = 1f - (1f - t) * (1f - t)

/**
 * Selected stars rest 15% larger. While [pop] runs (0 → 1) they overshoot to about 1.3× and settle:
 * the rest size eases in, and a sine bump on top decays away.
 */
private fun selectedScaleFor(n: StarNode, pop: Float?): Float {
    if (n.selection != Selection.SELECTED) return 1f
    if (pop == null) return 1.15f
    return 1f + 0.15f * easeOut(pop) + 0.32f * sin(PI.toFloat() * pop.coerceAtMost(1f)) * (1f - pop)
}

/**
 * One star. [alpha] fades the whole thing (entrances/exits, depth fog), [twinkle] in [0, 1]
 * breathes its glow and core, and [pop] (0 → 1, or null) runs the select pop: overshoot,
 * expanding halo, sparkles.
 */
private fun DrawScope.drawStar(n: StarNode, p: Offset, baseR: Float, d: Float, alpha: Float, twinkle: Float, pop: Float?) {
    if (baseR <= 0f || alpha <= 0f) return
    val c = starColor(n.category)
    val bright = 0.8f + 0.2f * twinkle
    val glowGrow = 0.9f + 0.2f * twinkle
    val r = baseR * selectedScaleFor(n, pop)
    when (n.selection) {
        Selection.SELECTED -> {
            drawGlow(p, r * 4f * glowGrow, c, 0.55f * bright * alpha)
            drawCircle(c.copy(alpha = alpha), radius = r, center = p)
            drawCircle(Color.White.copy(alpha = 0.9f * bright * alpha), radius = r * 0.45f, center = p)
            val haloGrow = if (pop != null) easeOut((pop * 1.6f).coerceAtMost(1f)) else 1f
            drawCircle(Color.White.copy(alpha = 0.85f * alpha), radius = r + 5f * d * haloGrow, center = p, style = Stroke(1.5f * d))
            if (pop != null && pop < 1f) {
                // Burst ring + sparkles flying out and fading.
                val out = easeOut(pop)
                drawCircle(c.copy(alpha = 0.6f * (1f - pop) * alpha), radius = r + 26f * d * out, center = p, style = Stroke(2f * d * (1f - pop) + 0.5f))
                val spin = (hash(n.name) % 360) / 180f * PI.toFloat()
                for (k in 0 until SPARKLES) {
                    val ang = spin + k * (2f * PI.toFloat() / SPARKLES)
                    val dist = r + 6f * d + 22f * d * out
                    val sp = p + Offset(cos(ang), sin(ang)) * dist
                    val sr = (1.9f - 1.2f * pop) * d
                    drawCircle((if (k % 2 == 0) Color.White else c).copy(alpha = (1f - pop) * alpha), radius = sr, center = sp)
                }
            }
        }
        Selection.EXCLUDED -> {
            drawCircle(c.copy(alpha = 0.35f * alpha), radius = r, center = p)
            drawCircle(ExcludedRed.copy(alpha = alpha), radius = r + 4f * d, center = p, style = Stroke(2f * d))
            val k = (r + 4f * d) * 0.7071f
            drawLine(ExcludedRed.copy(alpha = alpha), p + Offset(-k, k), p + Offset(k, -k), strokeWidth = 2f * d)
        }
        Selection.NONE -> if (n.isNew) {
            drawGlow(p, r * 2.6f * glowGrow, c, 0.18f * bright * alpha)
            drawCircle(c.copy(alpha = 0.5f * bright * alpha), radius = r, center = p)
            drawCircle(
                c.copy(alpha = 0.7f * alpha), radius = r + 3f * d, center = p,
                style = Stroke(1f * d, pathEffect = PathEffect.dashPathEffect(floatArrayOf(3f * d, 3f * d))),
            )
        } else {
            drawGlow(p, r * 3f * glowGrow, c, 0.32f * bright * alpha)
            drawCircle(c.copy(alpha = 0.92f * alpha), radius = r, center = p)
            drawCircle(Color.White.copy(alpha = 0.55f * bright * alpha), radius = r * 0.35f, center = p)
        }
    }
}

private const val SPARKLES = 8
private const val MIN_SCALE = 0.35f
private const val MAX_SCALE = 3.5f
/** Unpicked stars smaller than this on screen (dp) only get a label once zoomed in. */
private const val MIN_LABEL_RADIUS_DP = 7f
private const val LABEL_ALL_SCALE = 1.5f
/** Two-finger twist turns the sky (radians of yaw per radian of twist), capped either side. */
private const val TWIST_GAIN = 0.8f
private const val MAX_YAW = 0.7f
private const val SLOT_BELOW = 0
private const val SLOT_ABOVE = 1
private const val SLOT_RIGHT = 2
