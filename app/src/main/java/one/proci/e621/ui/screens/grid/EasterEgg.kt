package one.proci.e621.ui.screens.grid

import android.content.Context
import android.graphics.BitmapFactory
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.view.HapticFeedbackConstants
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Pets
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import one.proci.e621.R
import one.proci.e621.ui.components.RainbowStripeColors
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

/** Easter egg trigger word - deliberately not a real e621 tag. */
internal const val EasterEggWord = "cooter"

/** Letters typed before the search bar starts lighting up: enough to tease, but everyday "co…" searches stay plain. */
private const val EggTeaseFrom = 3

/** Pixel aspect of res/raw/egg.png, so the art sits uncropped in its card window. */
private const val EggArtAspect = 538f / 800f

private val EggCardShape = RoundedCornerShape(22.dp)
private val EggGold = Color(0xFFFFD54F)

// ---------------------------------------------------------------------------------------------
// Hot/cold typing
// ---------------------------------------------------------------------------------------------

/**
 * How many letters of [EasterEggWord] [input] has typed so far, if it's heading that way (from
 * [EggTeaseFrom] letters up to one short of the full word); 0 otherwise.
 */
internal fun eggProgress(input: String): Int {
    val typed = input.removePrefix("-").trim().lowercase()
    return if (typed.length in EggTeaseFrom until EasterEggWord.length && EasterEggWord.startsWith(typed)) {
        typed.length
    } else {
        0
    }
}

/** Lights up the first [progress] letters of the magic word in the search field, one stripe colour each. */
internal data class EggRainbowTransformation(val progress: Int) : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        if (progress == 0) return TransformedText(text, OffsetMapping.Identity)
        val lit = buildAnnotatedString {
            append(text)
            var matched = 0
            text.text.forEachIndexed { i, c ->
                if (matched < progress && c.lowercaseChar() == EasterEggWord[matched]) {
                    addStyle(
                        SpanStyle(
                            color = RainbowStripeColors[matched % RainbowStripeColors.size],
                            fontWeight = FontWeight.Bold,
                            shadow = Shadow(Color.Black.copy(alpha = 0.45f), blurRadius = 3f),
                        ),
                        i,
                        i + 1,
                    )
                    matched++
                }
            }
        }
        return TransformedText(lit, OffsetMapping.Identity)
    }
}

/** A haptic tick for each new correct letter, getting stronger the closer you get. */
@Composable
internal fun EggTypingHaptics(progress: Int) {
    val view = LocalView.current
    var last by remember { mutableIntStateOf(0) }
    LaunchedEffect(progress) {
        if (progress > last) {
            view.performHapticFeedback(
                when (progress) {
                    EggTeaseFrom -> HapticFeedbackConstants.CLOCK_TICK
                    EggTeaseFrom + 1 -> HapticFeedbackConstants.VIRTUAL_KEY
                    else -> HapticFeedbackConstants.LONG_PRESS
                },
            )
        }
        last = progress
    }
}

/** The "almost there" popup: one pip per letter of the word, filled in rainbow as you go. */
@Composable
internal fun EggProgressHint(progress: Int) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            repeat(EasterEggWord.length) { i ->
                val pip = Modifier
                    .size(9.dp)
                    .clip(CircleShape)
                Box(
                    if (i < progress) {
                        pip.background(RainbowStripeColors[i % RainbowStripeColors.size])
                    } else {
                        pip.border(1.dp, MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f), CircleShape)
                    },
                )
            }
        }
        Spacer(Modifier.width(12.dp))
        Text(
            stringResource(if (progress >= EasterEggWord.length - 1) R.string.easter_egg_almost_there else R.string.easter_egg_warmer),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

// ---------------------------------------------------------------------------------------------
// The card
// ---------------------------------------------------------------------------------------------

/**
 * "Ta-da": a quick swell, tap, tap, then a big thunk. Driven through the Vibrator directly rather
 * than View.performHapticFeedback - the touch-feedback constants are short and soft, and a burst of
 * them gets clipped on many devices. Uses composed haptic primitives where the hardware has them,
 * else an amplitude waveform, else a plain on/off pattern.
 */
private fun Context.tada() {
    val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        getSystemService(VibratorManager::class.java)?.defaultVibrator
    } else {
        @Suppress("DEPRECATION")
        getSystemService(Vibrator::class.java)
    }
    if (vibrator == null || !vibrator.hasVibrator()) return
    val timings = longArrayOf(0, 30, 70, 30, 110, 90)
    val effect = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
        vibrator.areAllPrimitivesSupported(
            VibrationEffect.Composition.PRIMITIVE_QUICK_RISE,
            VibrationEffect.Composition.PRIMITIVE_CLICK,
            VibrationEffect.Composition.PRIMITIVE_THUD,
        )
    ) {
        VibrationEffect.startComposition()
            .addPrimitive(VibrationEffect.Composition.PRIMITIVE_QUICK_RISE, 0.7f)
            .addPrimitive(VibrationEffect.Composition.PRIMITIVE_CLICK, 1f, 30)
            .addPrimitive(VibrationEffect.Composition.PRIMITIVE_CLICK, 1f, 80)
            .addPrimitive(VibrationEffect.Composition.PRIMITIVE_THUD, 1f, 110)
            .compose()
    } else if (vibrator.hasAmplitudeControl()) {
        VibrationEffect.createWaveform(timings, intArrayOf(0, 180, 0, 200, 0, 255), -1)
    } else {
        VibrationEffect.createWaveform(timings, -1)
    }
    vibrator.vibrate(effect)
}

/** Where the card and the dialog root sit, so taps on the (tilted, squished) card map to particle-layer coordinates. */
private class EggLayout {
    var root: LayoutCoordinates? = null
    var card: LayoutCoordinates? = null

    fun toRoot(cardLocal: Offset): Offset? {
        val r = root?.takeIf { it.isAttached } ?: return null
        val c = card?.takeIf { it.isAttached } ?: return null
        return r.localPositionOf(c, cardLocal)
    }

    fun cardCentre(): Offset? = card?.let { toRoot(Offset(it.size.width / 2f, it.size.height / 2f)) }
}

/**
 * The egg itself: a foil "secret rare" trading card of the art. It springs in with confetti and a
 * ta-da haptic, catches the light as you tilt the phone (or drag the card), and can be petted -
 * each tap squishes it and floats up hearts, with a few escalating reactions for persistent pets.
 */
@Composable
internal fun EasterEggDialog(onDismiss: () -> Unit) {
    // res/raw is a plain byte stream rather than a drawable, so decode it by hand - painterResource
    // can't read it, and the app's Coil ImageLoader has no android.resource:// fetcher.
    val context = LocalContext.current
    val view = LocalView.current
    val density = LocalDensity.current.density
    val scope = rememberCoroutineScope()
    val art = remember {
        context.resources.openRawResource(R.raw.egg).use(BitmapFactory::decodeStream).asImageBitmap()
    }

    val deviceTilt = rememberDeviceTilt()
    val dragTilt = remember { Animatable(Offset.Zero, Offset.VectorConverter) }
    val entrance = remember { Animatable(0f) }
    val squishX = remember { Animatable(1f) }
    val squishY = remember { Animatable(1f) }
    val spin = remember { Animatable(0f) }
    var pets by remember { mutableIntStateOf(0) }
    var caption by remember { mutableIntStateOf(R.string.egg_tap_hint) }
    var shiny by remember { mutableStateOf(false) }
    val bursts = remember { mutableStateListOf<EggBurst>() }
    val layout = remember { EggLayout() }
    val tilt = { deviceTilt.value + dragTilt.value }

    fun launchBurst(burst: EggBurst) {
        bursts += burst
        scope.launch {
            burst.progress.animateTo(1f, tween(burst.durationMs, easing = LinearEasing))
            bursts.remove(burst)
        }
    }

    fun celebrate() {
        layout.cardCentre()?.let { launchBurst(confettiBurst(it, density)) }
        context.tada()
    }

    fun spinBy(degrees: Float, durationMs: Int) {
        scope.launch { spin.animateTo(spin.value + degrees, tween(durationMs, easing = FastOutSlowInEasing)) }
    }

    fun pet(at: Offset) {
        pets++
        view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
        scope.launch {
            squishX.snapTo(1.06f)
            squishY.snapTo(0.93f)
            launch { squishX.animateTo(1f, spring(dampingRatio = 0.3f, stiffness = 700f)) }
            squishY.animateTo(1f, spring(dampingRatio = 0.3f, stiffness = 700f))
        }
        layout.toRoot(at)?.let { launchBurst(heartBurst(it, density)) }
        when (pets) {
            5 -> caption = R.string.egg_pet_5
            10 -> {
                caption = R.string.egg_pet_10
                spinBy(360f, 900)
            }
            25 -> {
                caption = R.string.egg_pet_25
                celebrate()
            }
            50 -> {
                caption = R.string.egg_pet_50
                shiny = true
                spinBy(360f, 900)
                celebrate()
            }
            100 -> {
                caption = R.string.egg_pet_100
                spinBy(720f, 1400)
                celebrate()
            }
        }
    }

    LaunchedEffect(Unit) {
        launch { entrance.animateTo(1f, spring(dampingRatio = 0.42f, stiffness = 220f)) }
        delay(120) // let the card start landing (and get laid out) before it pops
        celebrate()
    }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .onGloballyPositioned { layout.root = it }
                .pointerInput(Unit) { detectTapGestures { onDismiss() } },
            contentAlignment = Alignment.Center,
        ) {
            // Width-limited on phones, height-limited in landscape (the card is ~1.5x as tall as wide).
            val cardWidth = minOf(maxWidth * 0.8f, 360.dp, (maxHeight * 0.75f - 90.dp) * EggArtAspect + 36.dp)
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Box(
                    modifier = Modifier
                        .width(cardWidth)
                        .graphicsLayer {
                            val e = entrance.value
                            val t = tilt()
                            val s = 0.35f + 0.65f * e
                            scaleX = s * squishX.value
                            scaleY = s * squishY.value
                            alpha = (e * 3f).coerceIn(0f, 1f)
                            rotationZ = (1f - e) * -16f
                            rotationY = t.x * 14f + spin.value
                            rotationX = -t.y * 14f
                            cameraDistance = 14f * this.density
                        }
                        .onGloballyPositioned { layout.card = it }
                        .pointerInput(Unit) {
                            val release: () -> Unit = {
                                scope.launch { dragTilt.animateTo(Offset.Zero, spring(dampingRatio = 0.35f, stiffness = 180f)) }
                            }
                            detectDragGestures(onDragEnd = release, onDragCancel = release) { change, amount ->
                                change.consume()
                                val next = dragTilt.value + Offset(amount.x / size.width, -amount.y / size.height) * 2.5f
                                scope.launch { dragTilt.snapTo(Offset(next.x.coerceIn(-1f, 1f), next.y.coerceIn(-1f, 1f))) }
                            }
                        }
                        .pointerInput(Unit) { detectTapGestures(onTap = { pet(it) }) },
                ) {
                    val showBack by remember {
                        derivedStateOf {
                            val a = ((spin.value % 360f) + 360f) % 360f
                            a > 90f && a < 270f
                        }
                    }
                    EggCardFront(
                        art = art,
                        shiny = shiny,
                        tilt = tilt,
                        modifier = Modifier.graphicsLayer { alpha = if (showBack) 0f else 1f },
                    )
                    if (showBack) EggCardBack(Modifier.matchParentSize())
                }
                Spacer(Modifier.height(20.dp))
                AnimatedContent(
                    targetState = caption,
                    transitionSpec = { (fadeIn() + slideInVertically { it / 2 }) togetherWith fadeOut() },
                    label = "eggCaption",
                ) { res ->
                    Text(
                        stringResource(res),
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 24.dp),
                    )
                }
            }
            EggParticleLayer(bursts, Modifier.fillMaxSize())
        }
    }
}

@Composable
private fun EggCardFront(art: ImageBitmap, shiny: Boolean, tilt: () -> Offset, modifier: Modifier = Modifier) {
    val drift = rememberInfiniteTransition(label = "foil").animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(if (shiny) 2600 else 7000, easing = LinearEasing), RepeatMode.Reverse),
        label = "foilDrift",
    )
    val foilAlpha = if (shiny) 0.38f else 0.16f
    val glareAlpha = if (shiny) 0.5f else 0.32f
    Box(
        modifier = modifier
            .clip(EggCardShape)
            // Offscreen so the Screen-blended foil only lightens the card, not whatever's behind it.
            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
            .drawWithContent {
                drawContent()
                val t = tilt()
                val w = size.width
                val h = size.height
                // Iridescent foil: a mirrored rainbow sweep that slides as the card tilts (and drifts on its own).
                val shift = (t.x - t.y) * 0.5f * w + drift.value * w * 0.6f
                drawRect(
                    Brush.linearGradient(
                        RainbowStripeColors.map { it.copy(alpha = foilAlpha) },
                        start = Offset(shift, 0f),
                        end = Offset(shift + w * 0.8f, h * 0.8f),
                        tileMode = TileMode.Mirror,
                    ),
                    blendMode = BlendMode.Screen,
                )
                // Specular glare that follows the light.
                drawRect(
                    Brush.radialGradient(
                        listOf(Color.White.copy(alpha = glareAlpha), Color.Transparent),
                        center = Offset(w * (0.5f + t.x * 0.55f), h * (0.5f - t.y * 0.55f)),
                        radius = w * 0.75f,
                    ),
                    blendMode = BlendMode.Screen,
                )
            },
    ) {
        ScrollingRainbowBackground(Modifier.matchParentSize())
        Column(
            modifier = Modifier
                .padding(6.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(Brush.verticalGradient(listOf(Color(0xFF23264A), Color(0xFF0D0E1A))))
                .padding(12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(R.string.egg_card_name),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    modifier = Modifier.weight(1f),
                )
                Icon(Icons.Filled.AutoAwesome, contentDescription = null, tint = EggGold, modifier = Modifier.size(22.dp))
            }
            Spacer(Modifier.height(8.dp))
            val artShape = RoundedCornerShape(10.dp)
            Image(
                bitmap = art,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(EggArtAspect)
                    .clip(artShape)
                    .border(2.dp, EggGold.copy(alpha = 0.7f), artShape),
            )
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(if (shiny) R.string.egg_card_rarity_shiny else R.string.egg_card_rarity),
                    style = MaterialTheme.typography.labelLarge,
                    color = EggGold,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    stringResource(R.string.egg_card_number),
                    style = MaterialTheme.typography.labelMedium,
                    color = Color.White.copy(alpha = 0.7f),
                )
            }
        }
    }
}

@Composable
private fun EggCardBack(modifier: Modifier = Modifier) {
    Box(modifier.clip(EggCardShape), contentAlignment = Alignment.Center) {
        ScrollingRainbowBackground(Modifier.matchParentSize())
        Box(
            modifier = Modifier
                .fillMaxWidth(0.42f)
                .aspectRatio(1f)
                .clip(CircleShape)
                .background(Color(0xFF0D0E1A)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Filled.Pets, contentDescription = null, tint = Color.White, modifier = Modifier.fillMaxSize(0.55f))
        }
    }
}

/**
 * Accelerometer tilt relative to however the phone was held when the card opened, each axis in
 * -1..1 and smoothed. The rest pose slowly re-centres, so shifting your grip doesn't leave the
 * card stuck leaning. Stays at zero on devices without an accelerometer (drag still works).
 */
@Composable
private fun rememberDeviceTilt(): State<Offset> {
    val context = LocalContext.current
    val tilt = remember { mutableStateOf(Offset.Zero) }
    DisposableEffect(context) {
        val manager = context.getSystemService(SensorManager::class.java)
        val sensor = manager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        if (manager == null || sensor == null) return@DisposableEffect onDispose { }
        var rest: Offset? = null
        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                val g = Offset(event.values[0], event.values[1]) / SensorManager.GRAVITY_EARTH
                val base = (rest ?: g).let { it + (g - it) * 0.004f }.also { rest = it }
                val target = Offset(
                    ((base.x - g.x) * 2.5f).coerceIn(-1f, 1f),
                    ((g.y - base.y) * 2.5f).coerceIn(-1f, 1f),
                )
                tilt.value += (target - tilt.value) * 0.18f
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }
        manager.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_GAME)
        onDispose { manager.unregisterListener(listener) }
    }
    return tilt
}

// ---------------------------------------------------------------------------------------------
// Confetti, paw prints and hearts
// ---------------------------------------------------------------------------------------------

private enum class EggShape { Confetti, Paw, Heart }

/**
 * One particle. It flies out at [velocity] (px/s), slowing with air [drag] (1/s), while drifting
 * at a steady [fall] speed (px/s; negative floats upward) and swaying side to side by [sway] px.
 */
@Immutable
private class EggParticle(
    val shape: EggShape,
    val origin: Offset,
    val velocity: Offset,
    val drag: Float,
    val fall: Float,
    val size: Float,
    val rotation: Float,
    val spin: Float,
    val sway: Float,
    val phase: Float,
    val color: Color,
)

private class EggBurst(val particles: List<EggParticle>, val durationMs: Int) {
    val progress = Animatable(0f)
}

private fun confettiBurst(origin: Offset, density: Float, count: Int = 56): EggBurst {
    val random = Random.Default
    return EggBurst(
        List(count) {
            val angle = random.nextFloat() * 2f * PI.toFloat()
            val speed = (360f + random.nextFloat() * 640f) * density
            val paw = random.nextFloat() < 0.25f
            EggParticle(
                shape = if (paw) EggShape.Paw else EggShape.Confetti,
                origin = origin,
                velocity = Offset(cos(angle) * speed, sin(angle) * speed - 300f * density),
                drag = 3f,
                fall = (140f + random.nextFloat() * 70f) * density,
                size = (if (paw) 16f + random.nextFloat() * 8f else 7f + random.nextFloat() * 4f) * density,
                rotation = random.nextFloat() * 360f,
                spin = (random.nextFloat() - 0.5f) * (if (paw) 240f else 900f),
                sway = (if (paw) 4f else 14f) * density,
                phase = random.nextFloat() * 2f * PI.toFloat(),
                color = RainbowStripeColors[random.nextInt(RainbowStripeColors.size)],
            )
        },
        durationMs = 2000,
    )
}

private fun heartBurst(origin: Offset, density: Float): EggBurst {
    val random = Random.Default
    return EggBurst(
        List(3) { i ->
            EggParticle(
                shape = EggShape.Heart,
                origin = origin,
                velocity = Offset(((i - 1) * 55f + (random.nextFloat() - 0.5f) * 30f) * density, -(180f + random.nextFloat() * 80f) * density),
                drag = 1.4f,
                fall = -40f * density,
                size = (18f + random.nextFloat() * 8f) * density,
                rotation = (i - 1) * 15f,
                spin = 0f,
                sway = 8f * density,
                phase = random.nextFloat() * 2f * PI.toFloat(),
                color = RainbowStripeColors[random.nextInt(RainbowStripeColors.size)],
            )
        },
        durationMs = 1200,
    )
}

@Composable
private fun EggParticleLayer(bursts: List<EggBurst>, modifier: Modifier = Modifier) {
    val paw = rememberVectorPainter(Icons.Filled.Pets)
    val heart = rememberVectorPainter(Icons.Filled.Favorite)
    Canvas(modifier) {
        for (burst in bursts) {
            val p01 = burst.progress.value
            val t = p01 * burst.durationMs / 1000f
            val alpha = if (p01 < 0.6f) 1f else 1f - (p01 - 0.6f) / 0.4f
            val pop = (p01 * 8f).coerceAtMost(1f)
            for (p in burst.particles) {
                val flown = p.velocity * ((1f - exp(-p.drag * t)) / p.drag)
                val pos = p.origin + flown + Offset(sin(t * 6f + p.phase) * p.sway, p.fall * t)
                val angle = p.rotation + p.spin * t
                val s = p.size * pop
                when (p.shape) {
                    EggShape.Confetti -> rotate(angle, pivot = pos) {
                        drawRect(
                            color = p.color.copy(alpha = alpha),
                            topLeft = Offset(pos.x - s / 2f, pos.y - s * 0.8f),
                            size = Size(s, s * 1.6f),
                        )
                    }
                    EggShape.Paw, EggShape.Heart -> translate(pos.x - s / 2f, pos.y - s / 2f) {
                        rotate(angle, pivot = Offset(s / 2f, s / 2f)) {
                            with(if (p.shape == EggShape.Paw) paw else heart) {
                                draw(Size(s, s), alpha = alpha, colorFilter = ColorFilter.tint(p.color))
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * An infinitely, seamlessly scrolling rainbow flag - equal-width solid stripes drawn directly as
 * rectangles (rather than a multi-stop gradient Brush, which turned out unreliable here - some
 * stops weren't rendering and the tile seam showed a gap), so there's no shader-stop ambiguity:
 * what you see is exactly the [RainbowStripeColors] list, tiled edge-to-edge with a 1px overlap
 * between rectangles to paper over any antialiasing seam, including where the last stripe wraps
 * back around to the first.
 */
@Composable
private fun ScrollingRainbowBackground(modifier: Modifier = Modifier) {
    val transition = rememberInfiniteTransition(label = "rainbow")
    val progress by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(animation = tween(6000, easing = LinearEasing)),
        label = "rainbowProgress",
    )
    Canvas(modifier = modifier.clipToBounds()) {
        // Oversized (2x) and rotated 45deg, so the diagonal sweep still fully covers every corner
        // of the visible area once rotated - a same-size square would leave gaps at the corners.
        val overW = size.width * 2f
        val overH = size.height * 2f
        val shiftPx = progress * overW
        val n = RainbowStripeColors.size
        val stripeWidth = overW / n
        val left = center.x - overW / 2f
        val top = center.y - overH / 2f

        rotate(degrees = 45f, pivot = center) {
            for (tile in 0..1) {
                val tileLeft = left - shiftPx + tile * overW
                for (i in 0 until n) {
                    drawRect(
                        color = RainbowStripeColors[i],
                        topLeft = Offset(tileLeft + i * stripeWidth, top),
                        size = Size(stripeWidth + 1f, overH),
                    )
                }
            }
        }
    }
}
