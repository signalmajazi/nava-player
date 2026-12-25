package ir.nava.player.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.FloatState
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameMillis
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import ir.nava.player.playback.AudioLevel
import kotlin.math.sin

/**
 * Smoothed loudness for the animated skins. The value is updated from a
 * frame loop and read only in the draw phase, so a 60 fps animation or a
 * 30 Hz loudness feed never recomposes the player screen.
 */
@Composable
internal fun rememberSmoothedEnergy(playing: Boolean): FloatState {
    val energy = remember { mutableFloatStateOf(0f) }
    val target = remember { mutableFloatStateOf(0f) }
    LaunchedEffect(Unit) {
        AudioLevel.level.collect { target.floatValue = it }
    }
    LaunchedEffect(playing) {
        if (!playing) {
            while (energy.floatValue > 0.001f) {
                energy.floatValue *= 0.82f
                withFrameNanos { }
            }
            energy.floatValue = 0f
            return@LaunchedEffect
        }
        while (true) {
            withFrameNanos { }
            val goal = target.floatValue
            val current = energy.floatValue
            energy.floatValue = current + (goal - current) * 0.35f
        }
    }
    return energy
}

private val rgbSpotColors = listOf(
    Color(0xFFFF2D55),
    Color(0xFF25E86B),
    Color(0xFF2D7BFF)
)

/**
 * The club lights of the DJ skin, drawn behind the player controls: moving
 * stage beams from the top, glowing side lamps, a row of spotlights and an
 * equalizer along the bottom. Everything follows [AudioLevel], so loud
 * beats make the beams flare and the bars jump while quiet passages calm
 * them down. Nothing is drawn when the song is paused and the level is
 * quiet.
 */
@Composable
fun DjLightsLayer(
    accent: Color,
    playing: Boolean,
    modifier: Modifier = Modifier,
    intensity: Float = 1f
) {
    val energy = rememberSmoothedEnergy(playing)
    val motion = remember { mutableFloatStateOf(0f) }

    LaunchedEffect(playing) {
        if (!playing) {
            return@LaunchedEffect
        }
        var last = withFrameMillis { it }
        while (true) {
            withFrameMillis { now ->
                val dt = (now - last).coerceIn(0L, 64L)
                last = now
                motion.floatValue = (motion.floatValue + dt * 0.045f) % 7200f
            }
        }
    }

    Canvas(modifier = modifier.fillMaxSize()) {
        val t = motion.floatValue
        val w = size.width
        val h = size.height
        // When the song is playing but the measured level is still near zero
        // (silence, or the style gallery preview) use a gentle wave so the
        // lights stay alive without pretending the music is loud.
        val rawEnergy = energy.floatValue
        val idle = 0.24f + 0.12f * sin(Math.toRadians(t * 2.0)).toFloat()
        val e = when {
            rawEnergy > 0.03f -> rawEnergy
            playing -> idle
            else -> 0f
        } * intensity.coerceIn(0f, 1f)
        if (e <= 0f) return@Canvas

        // Side lamps: two soft glowing blobs drifting up and down.
        for (s in 0 until 2) {
            val side = if (s == 0) -1f else 1f
            val drift = sin(Math.toRadians((t * 1.6 + side * 90f).toDouble())).toFloat()
            val lampCenter = Offset(w * (0.5f + side * 0.56f), h * (0.36f + 0.24f * drift))
            val lampRadius = w * 0.62f
            drawCircle(
                brush = Brush.radialGradient(
                    listOf(
                        accent.copy(alpha = 0.12f + 0.26f * e),
                        accent.copy(alpha = 0.05f + 0.10f * e),
                        Color.Transparent
                    ),
                    center = lampCenter,
                    radius = lampRadius
                ),
                radius = lampRadius,
                center = lampCenter
            )
        }

        // Stage beams fanning down from the top edge.
        val beamCount = 5
        val beamTop = Offset(w / 2f, -h * 0.05f)
        for (i in 0 until beamCount) {
            val phase = sin(Math.toRadians((t * 1.2 + i * 41f).toDouble())).toFloat()
            val slot = -1f + i * (2f / (beamCount - 1))
            val baseX = w * (0.5f + slot * 0.42f) + phase * w * 0.10f
            val spread = w * (0.12f + 0.05f * e)
            val beam = Path().apply {
                moveTo(beamTop.x, beamTop.y)
                lineTo(baseX - spread, h)
                lineTo(baseX + spread, h)
                close()
            }
            val alpha = (0.05f + 0.26f * e) * (0.65f + 0.35f * phase)
            drawPath(
                path = beam,
                brush = Brush.verticalGradient(
                    colors = listOf(
                        accent.copy(alpha = alpha * 1.7f),
                        accent.copy(alpha = alpha * 0.7f),
                        Color.Transparent
                    ),
                    startY = 0f,
                    endY = h
                )
            )
        }

        // Row of spotlights along the top edge.
        val spotCount = 7
        for (i in 0 until spotCount) {
            val x = w * (i + 0.5f) / spotCount
            val blink = 0.5f + 0.5f * sin(Math.toRadians((t * 3.2 + i * 57f).toDouble())).toFloat()
            val y = h * 0.035f
            val radius = w * (0.012f + 0.018f * e * blink)
            drawCircle(
                brush = Brush.radialGradient(
                    listOf(
                        Color.White.copy(alpha = 0.45f + 0.45f * e * blink),
                        accent.copy(alpha = 0.35f + 0.40f * e * blink),
                        Color.Transparent
                    ),
                    center = Offset(x, y),
                    radius = radius * 3.2f
                ),
                radius = radius * 3.2f,
                center = Offset(x, y)
            )
        }

        // Equalizer bars along the bottom, like a sound system display.
        val barCount = 30
        val slot = w / barCount
        val maxBar = h * 0.16f
        for (i in 0 until barCount) {
            val wave = 0.5f + 0.5f * sin(Math.toRadians((t * 3.4 + i * 27f).toDouble())).toFloat()
            val second = 0.5f + 0.5f * sin(Math.toRadians((t * 1.9 + i * 61f).toDouble())).toFloat()
            val shape = (wave * 0.65f + second * 0.35f)
            val barHeight = h * 0.012f + maxBar * e * (0.25f + 0.75f * shape)
            drawRoundRect(
                color = if (i % 4 == 0) {
                    accent.copy(alpha = 0.30f + 0.50f * e)
                } else {
                    Color.White.copy(alpha = 0.12f + 0.30f * e)
                },
                topLeft = Offset(slot * i + slot * 0.22f, h - barHeight),
                size = Size(slot * 0.56f, barHeight),
                cornerRadius = CornerRadius(slot * 0.28f)
            )
        }
    }
}

/**
 * The club lights of the RGB skin: the same moving beams, spotlights and
 * bottom equalizer as the DJ skin, but every light cycles through red,
 * green and blue. The hue of each beam is offset by its position, so at any
 * moment the stage shows the three colours side by side while they keep
 * flowing, and loud beats make the beams flare like in the DJ skin.
 */
@Composable
fun RgbLightsLayer(
    playing: Boolean,
    modifier: Modifier = Modifier,
    intensity: Float = 1f
) {
    val energy = rememberSmoothedEnergy(playing)
    val motion = remember { mutableFloatStateOf(0f) }

    LaunchedEffect(playing) {
        if (!playing) {
            return@LaunchedEffect
        }
        var last = withFrameMillis { it }
        while (true) {
            withFrameMillis { now ->
                val dt = (now - last).coerceIn(0L, 64L)
                last = now
                motion.floatValue = (motion.floatValue + dt * 0.045f) % 7200f
            }
        }
    }

    Canvas(modifier = modifier.fillMaxSize()) {
        val t = motion.floatValue
        val w = size.width
        val h = size.height
        val rawEnergy = energy.floatValue
        val idle = 0.24f + 0.12f * sin(Math.toRadians(t * 2.0)).toFloat()
        val e = when {
            rawEnergy > 0.03f -> rawEnergy
            playing -> idle
            else -> 0f
        } * intensity.coerceIn(0f, 1f)
        if (e <= 0f) return@Canvas

        fun hue(base: Float, offset: Float): Color =
            Color.hsv(((base + offset) % 360f + 360f) % 360f, 0.88f, 1f)

        // Side lamps: two coloured blobs drifting up and down.
        for (s in 0 until 2) {
            val side = if (s == 0) -1f else 1f
            val drift = sin(Math.toRadians((t * 1.6 + side * 90f).toDouble())).toFloat()
            val lampCenter = Offset(w * (0.5f + side * 0.56f), h * (0.36f + 0.24f * drift))
            val lampRadius = w * 0.62f
            val color = hue(t * 1.4f, if (side < 0f) 0f else 120f)
            drawCircle(
                brush = Brush.radialGradient(
                    listOf(
                        color.copy(alpha = 0.12f + 0.26f * e),
                        color.copy(alpha = 0.05f + 0.10f * e),
                        Color.Transparent
                    ),
                    center = lampCenter,
                    radius = lampRadius
                ),
                radius = lampRadius,
                center = lampCenter
            )
        }

        // Stage beams fanning down from the top edge, one colour per beam.
        val beamCount = 5
        val beamTop = Offset(w / 2f, -h * 0.05f)
        for (i in 0 until beamCount) {
            val phase = sin(Math.toRadians((t * 1.2 + i * 41f).toDouble())).toFloat()
            val slot = -1f + i * (2f / (beamCount - 1))
            val baseX = w * (0.5f + slot * 0.42f) + phase * w * 0.10f
            val spread = w * (0.12f + 0.05f * e)
            val color = hue(t * 2.0f, i * (360f / beamCount))
            val beam = Path().apply {
                moveTo(beamTop.x, beamTop.y)
                lineTo(baseX - spread, h)
                lineTo(baseX + spread, h)
                close()
            }
            val alpha = (0.05f + 0.26f * e) * (0.65f + 0.35f * phase)
            drawPath(
                path = beam,
                brush = Brush.verticalGradient(
                    colors = listOf(
                        color.copy(alpha = alpha * 1.7f),
                        color.copy(alpha = alpha * 0.7f),
                        Color.Transparent
                    ),
                    startY = 0f,
                    endY = h
                )
            )
        }

        // Row of spotlights along the top edge in red, green and blue.
        val spotCount = 7
        val spotBase = rgbSpotColors
        for (i in 0 until spotCount) {
            val x = w * (i + 0.5f) / spotCount
            val blink = 0.5f + 0.5f * sin(Math.toRadians((t * 3.2 + i * 57f).toDouble())).toFloat()
            val y = h * 0.035f
            val radius = w * (0.012f + 0.018f * e * blink)
            val color = spotBase[i % 3]
            drawCircle(
                brush = Brush.radialGradient(
                    listOf(
                        Color.White.copy(alpha = 0.45f + 0.45f * e * blink),
                        color.copy(alpha = 0.40f + 0.45f * e * blink),
                        Color.Transparent
                    ),
                    center = Offset(x, y),
                    radius = radius * 3.2f
                ),
                radius = radius * 3.2f,
                center = Offset(x, y)
            )
        }

        // Equalizer bars along the bottom, grouped red / green / blue.
        val barCount = 30
        val slot = w / barCount
        val maxBar = h * 0.16f
        for (i in 0 until barCount) {
            val wave = 0.5f + 0.5f * sin(Math.toRadians((t * 3.4 + i * 27f).toDouble())).toFloat()
            val second = 0.5f + 0.5f * sin(Math.toRadians((t * 1.9 + i * 61f).toDouble())).toFloat()
            val shape = (wave * 0.65f + second * 0.35f)
            val barHeight = h * 0.012f + maxBar * e * (0.25f + 0.75f * shape)
            val color = spotBase[(i / 2) % 3]
            drawRoundRect(
                color = if (i % 3 == 0) {
                    color.copy(alpha = 0.35f + 0.55f * e)
                } else {
                    color.copy(alpha = 0.16f + 0.36f * e)
                },
                topLeft = Offset(slot * i + slot * 0.22f, h - barHeight),
                size = Size(slot * 0.56f, barHeight),
                cornerRadius = CornerRadius(slot * 0.28f)
            )
        }
    }
}
