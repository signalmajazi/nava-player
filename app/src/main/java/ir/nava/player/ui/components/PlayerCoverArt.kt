package ir.nava.player.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableFloatState
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import ir.nava.player.R
import ir.nava.player.playback.AudioLevel
import ir.nava.player.ui.theme.PlayerStyle
import kotlin.math.cos
import kotlin.math.sin

/**
 * Draws the album art the way each player skin presents it: a glowing card,
 * a spinning vinyl record with a tonearm, a cassette whose reels turn, or a
 * compact disc that rotates. Motion only runs while [playing] is true, so a
 * paused player looks still. The same composable is used in the player and
 * in the style gallery, so the preview always matches the real thing.
 */
@Composable
fun PlayerCoverArt(
    style: PlayerStyle,
    artworkUri: String?,
    accent: Color,
    modifier: Modifier = Modifier,
    corner: Dp = 24.dp,
    playing: Boolean = true
) {
    when (style) {
        PlayerStyle.GLOW -> GlowArt(artworkUri, accent, modifier, corner, playing)
        PlayerStyle.VINYL -> VinylArt(artworkUri, accent, modifier, playing)
        PlayerStyle.CASSETTE -> CassetteArt(artworkUri, accent, modifier, playing)
        PlayerStyle.COMPACT -> CompactArt(artworkUri, accent, modifier, playing)
        PlayerStyle.MINIMAL -> MinimalArt(artworkUri, accent, modifier, corner, playing)
        PlayerStyle.NEON -> NeonArt(artworkUri, accent, modifier, corner, playing)
        PlayerStyle.DJ -> DjArt(artworkUri, accent, modifier, corner, playing)
        PlayerStyle.HALO -> HaloArt(artworkUri, accent, modifier, playing, rgb = false)
        PlayerStyle.RGB -> HaloArt(artworkUri, accent, modifier, playing, rgb = true)
    }
}

/**
 * Accumulates an angle while [active]. The state is read inside draw and
 * graphics layers only, so a spinning cover never triggers recomposition.
 */
@Composable
private fun rememberSpin(active: Boolean, degreesPerSecond: Float): MutableFloatState {
    val angle = remember { mutableFloatStateOf(0f) }
    LaunchedEffect(active, degreesPerSecond) {
        if (!active) return@LaunchedEffect
        var last = withFrameMillis { it }
        while (true) {
            withFrameMillis { now ->
                // Clamp the delta so a dropped frame cannot make the record jump.
                val dt = (now - last).coerceIn(0L, 64L) / 1000f
                last = now
                angle.floatValue = (angle.floatValue + degreesPerSecond * dt) % 360f
            }
        }
    }
    return angle
}

@Composable
private fun ArtImage(
    artworkUri: String?,
    modifier: Modifier = Modifier,
    placeholderTint: Color = Color.White.copy(alpha = 0.45f),
    placeholder: Brush = Brush.linearGradient(
        listOf(Color(0xFF2A2140), Color(0xFF123240))
    )
) {
    val context = LocalContext.current
    Box(
        modifier = modifier.background(placeholder),
        contentAlignment = Alignment.Center
    ) {
        // Songs without a cover show the AVA Player logo, complete and
        // centred (never cropped) on a soft light plate so it stays visible
        // in both light and dark themes.
        Box(
            modifier = Modifier
                .fillMaxSize(0.64f)
                .clip(RoundedCornerShape(28.dp))
                .background(Color.White.copy(alpha = 0.92f)),
            contentAlignment = Alignment.Center
        ) {
            Image(
                painter = painterResource(R.drawable.nava_logo),
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize(0.78f)
            )
        }
        if (!artworkUri.isNullOrBlank()) {
            AsyncImage(
                model = ImageRequest.Builder(context)
                    .data(artworkUri)
                    .crossfade(true)
                    .build(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}


/* ---------------- minimal ---------------- */

@Composable
private fun MinimalArt(
    artworkUri: String?,
    accent: Color,
    modifier: Modifier,
    corner: Dp,
    playing: Boolean
) {
    // A barely-there float keeps the flat cover from feeling frozen.
    val drift = rememberSpin(playing, 34f)
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        Box(
            modifier = Modifier
                .fillMaxSize(0.96f)
                .graphicsLayer {
                    translationY = sin(Math.toRadians(drift.floatValue.toDouble()))
                        .toFloat() * size.height * 0.010f
                }
                .shadow(18.dp, RoundedCornerShape(corner), clip = false)
                .clip(RoundedCornerShape(corner))
        ) {
            ArtImage(
                artworkUri = artworkUri,
                modifier = Modifier.fillMaxSize(),
                placeholder = Brush.linearGradient(
                    listOf(accent.copy(alpha = 0.45f), Color(0xFF1C2028))
                )
            )
            // Hairline edge instead of a heavy frame.
            Canvas(modifier = Modifier.fillMaxSize()) {
                drawRoundRect(
                    color = Color.White.copy(alpha = 0.14f),
                    cornerRadius = CornerRadius(corner.toPx()),
                    style = Stroke(width = 1.dp.toPx())
                )
            }
        }
    }
}

/* ---------------- neon ---------------- */

@Composable
private fun NeonArt(
    artworkUri: String?,
    accent: Color,
    modifier: Modifier,
    corner: Dp,
    playing: Boolean
) {
    // The frame light travels around the cover while music plays.
    val spin = rememberSpin(playing, 70f)

    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        Box(
            modifier = Modifier
                .fillMaxSize(0.90f)
                .clip(RoundedCornerShape(corner))
                .background(Color(0xFF0B0E14))
        ) {
            ArtImage(
                artworkUri = artworkUri,
                modifier = Modifier.fillMaxSize(),
                placeholder = Brush.linearGradient(
                    listOf(accent.copy(alpha = 0.45f), Color(0xFF0B0E14))
                )
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            listOf(Color.Transparent, Color.Black.copy(alpha = 0.38f))
                        )
                    )
            )
        }

        Canvas(modifier = Modifier.fillMaxSize()) {
            val inset = size.minDimension * 0.05f
            val frameSize = Size(size.width - inset * 2f, size.height - inset * 2f)
            val topLeft = Offset(inset, inset)
            val radius = CornerRadius(corner.toPx() + 2.dp.toPx())
            val neon = Brush.sweepGradient(
                listOf(
                    accent,
                    accent.copy(alpha = 0.10f),
                    Color.White.copy(alpha = 0.85f),
                    accent.copy(alpha = 0.10f),
                    accent
                ),
                center = center
            )

            // Wide, faint strokes first: they read as the glow around the tube.
            listOf(9f to 0.10f, 5f to 0.22f, 2.2f to 0.95f).forEach { (widthDp, alpha) ->
                rotate(spin.floatValue, center) {
                    drawRoundRect(
                        brush = neon,
                        topLeft = topLeft,
                        size = frameSize,
                        cornerRadius = radius,
                        alpha = alpha,
                        style = Stroke(width = widthDp.dp.toPx(), cap = StrokeCap.Round)
                    )
                }
            }
        }
    }
}

/* ---------------- glow ---------------- */

@Composable
private fun GlowArt(
    artworkUri: String?,
    accent: Color,
    modifier: Modifier,
    corner: Dp,
    playing: Boolean
) {
    // A slow breathing halo, frozen while paused.
    val pulse = rememberSpin(playing, 45f)
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val breathe = 1f + 0.05f * sin(Math.toRadians(pulse.floatValue.toDouble())).toFloat()
            val haloRadius = size.minDimension * 0.62f * breathe

            drawCircle(
                brush = Brush.radialGradient(
                    listOf(accent.copy(alpha = 0.42f), Color.Transparent),
                    center = center,
                    radius = haloRadius
                ),
                radius = haloRadius,
                center = center
            )
            // Second, tighter halo gives the cover a lit edge.
            drawCircle(
                brush = Brush.radialGradient(
                    listOf(accent.copy(alpha = 0.35f), Color.Transparent),
                    center = center,
                    radius = size.minDimension * 0.44f * breathe
                ),
                radius = size.minDimension * 0.44f * breathe,
                center = center
            )
        }
        Box(
            modifier = Modifier
                .fillMaxSize(0.92f)
                .shadow(22.dp, RoundedCornerShape(corner), clip = false)
                .clip(RoundedCornerShape(corner))
                .background(
                    Brush.linearGradient(
                        listOf(accent.copy(alpha = 0.9f), Color(0xFF23262E))
                    )
                )
        ) {
            ArtImage(
                artworkUri = artworkUri,
                modifier = Modifier.fillMaxSize(),
                placeholder = Brush.linearGradient(
                    listOf(accent.copy(alpha = 0.55f), Color(0xFF23262E))
                )
            )
            // Glass reflection across the top-left corner.
            Canvas(modifier = Modifier.fillMaxSize()) {
                drawRect(
                    brush = Brush.linearGradient(
                        listOf(
                            Color.White.copy(alpha = 0.18f),
                            Color.Transparent,
                            Color.Transparent
                        ),
                        start = Offset(0f, 0f),
                        end = Offset(size.width * 0.8f, size.height * 0.8f)
                    )
                )
            }
        }
    }
}

/* ---------------- vinyl ---------------- */

@Composable
private fun VinylArt(artworkUri: String?, accent: Color, modifier: Modifier, playing: Boolean) {
    val spin = rememberSpin(playing, 40f)
    val arm by animateFloatAsState(
        targetValue = if (playing) 1f else 0f,
        animationSpec = tween(700, easing = FastOutSlowInEasing),
        label = "tonearm"
    )

    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val radius = size.minDimension / 2f

            // Soft shadow under the record.
            drawCircle(
                brush = Brush.radialGradient(
                    listOf(Color.Black.copy(alpha = 0.55f), Color.Transparent),
                    center = Offset(center.x, center.y + radius * 0.10f),
                    radius = radius * 1.02f
                ),
                radius = radius * 1.02f,
                center = Offset(center.x, center.y + radius * 0.10f)
            )

            // Disc body with a subtle vinyl sheen.
            drawCircle(
                brush = Brush.radialGradient(
                    listOf(Color(0xFF23262C), Color(0xFF0C0E12), Color(0xFF050608)),
                    center = Offset(center.x - radius * 0.3f, center.y - radius * 0.3f),
                    radius = radius * 1.35f
                ),
                radius = radius,
                center = center
            )

            // Grooves: finer near the label, slightly brighter at the edge.
            var r = radius * 0.975f
            while (r > radius * 0.42f) {
                drawCircle(
                    color = Color.White.copy(alpha = 0.045f),
                    radius = r,
                    center = center,
                    style = Stroke(width = 1f)
                )
                r -= radius * 0.022f
            }

            // Rotating light sweep: the only groove-level cue that it is spinning.
            rotate(spin.floatValue, center) {
                drawArc(
                    brush = Brush.sweepGradient(
                        listOf(
                            Color.Transparent,
                            Color.White.copy(alpha = 0.16f),
                            Color.Transparent,
                            Color.White.copy(alpha = 0.10f),
                            Color.Transparent
                        ),
                        center = center
                    ),
                    startAngle = 0f,
                    sweepAngle = 360f,
                    useCenter = false,
                    topLeft = Offset(center.x - radius * 0.97f, center.y - radius * 0.97f),
                    size = Size(radius * 1.94f, radius * 1.94f),
                    style = Stroke(width = radius * 0.55f)
                )
            }

            // Static specular highlight from the top-left light.
            drawArc(
                brush = Brush.linearGradient(
                    listOf(Color.Transparent, Color.White.copy(alpha = 0.14f), Color.Transparent),
                    start = Offset(center.x - radius, center.y - radius),
                    end = Offset(center.x + radius, center.y + radius)
                ),
                startAngle = 200f,
                sweepAngle = 65f,
                useCenter = false,
                topLeft = Offset(center.x - radius * 0.9f, center.y - radius * 0.9f),
                size = Size(radius * 1.8f, radius * 1.8f),
                style = Stroke(width = radius * 0.16f, cap = StrokeCap.Round)
            )

            // Outer rim.
            drawCircle(
                color = Color.White.copy(alpha = 0.12f),
                radius = radius * 0.995f,
                center = center,
                style = Stroke(width = 1.5.dp.toPx())
            )
            drawCircle(
                color = accent.copy(alpha = 0.30f),
                radius = radius * 0.98f,
                center = center,
                style = Stroke(width = 1.dp.toPx())
            )
        }

        // The label (with the cover) is what visibly turns.
        Box(
            modifier = Modifier
                .fillMaxSize(0.54f)
                .graphicsLayer { rotationZ = spin.floatValue }
                .shadow(6.dp, CircleShape)
                .clip(CircleShape)
                .background(accent.copy(alpha = 0.35f))
        ) {
            ArtImage(
                artworkUri = artworkUri,
                modifier = Modifier.fillMaxSize(),
                placeholder = Brush.linearGradient(
                    listOf(accent.copy(alpha = 0.5f), Color(0xFF1A1D24))
                )
            )
        }

        // Spindle hole stays still, like a real record.
        Box(
            modifier = Modifier
                .size(9.dp)
                .clip(CircleShape)
                .background(Color(0xFF0A0B0E))
        )

        // Tonearm: swings onto the record when playback starts.
        Canvas(modifier = Modifier.fillMaxSize()) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val radius = size.minDimension / 2f
            val pivot = Offset(size.width * 0.90f, size.height * 0.08f)
            val rest = Offset(center.x + radius * 0.78f, center.y - radius * 0.80f)
            val engaged = Offset(center.x + radius * 0.40f, center.y - radius * 0.26f)
            val needle = Offset(
                rest.x + (engaged.x - rest.x) * arm,
                rest.y + (engaged.y - rest.y) * arm
            )

            // Base plate.
            drawCircle(Color(0xFF2A2E35), radius * 0.075f, pivot)
            drawCircle(
                color = Color.White.copy(alpha = 0.16f),
                radius = radius * 0.075f,
                center = pivot,
                style = Stroke(width = 1.dp.toPx())
            )

            // Arm.
            drawLine(
                color = Color(0xFFDDE1E7),
                start = pivot,
                end = needle,
                strokeWidth = radius * 0.024f,
                cap = StrokeCap.Round
            )
            drawLine(
                color = Color.White.copy(alpha = 0.55f),
                start = pivot,
                end = needle,
                strokeWidth = radius * 0.008f,
                cap = StrokeCap.Round
            )

            // Headshell.
            drawCircle(Color(0xFFB9BDC4), radius * 0.038f, needle)
            drawCircle(Color(0xFF6E747D), radius * 0.018f, needle)
        }
    }
}

/* ---------------- cassette ---------------- */

@Composable
private fun CassetteArt(artworkUri: String?, accent: Color, modifier: Modifier, playing: Boolean) {
    // Reels turn slowly and in opposite directions.
    val leftSpin = rememberSpin(playing, 55f)
    val rightSpin = rememberSpin(playing, -55f)

    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .shadow(14.dp, RoundedCornerShape(22.dp), clip = false)
                .clip(RoundedCornerShape(22.dp))
                .background(
                    Brush.linearGradient(
                        listOf(Color(0xFF3E4249), Color(0xFF2B2E34), Color(0xFF232529))
                    )
                )
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                // Shell edge and inner bevel.
                drawRoundRect(
                    color = Color.White.copy(alpha = 0.14f),
                    cornerRadius = CornerRadius(22.dp.toPx()),
                    style = Stroke(width = 1.5.dp.toPx())
                )
                drawRoundRect(
                    brush = Brush.linearGradient(
                        listOf(Color.White.copy(alpha = 0.10f), Color.Transparent)
                    ),
                    cornerRadius = CornerRadius(22.dp.toPx()),
                    style = Stroke(width = 4.dp.toPx())
                )

                // Screws.
                listOf(
                    Offset(size.width * 0.075f, size.height * 0.075f),
                    Offset(size.width * 0.925f, size.height * 0.075f),
                    Offset(size.width * 0.075f, size.height * 0.70f),
                    Offset(size.width * 0.925f, size.height * 0.70f)
                ).forEach { p ->
                    drawCircle(Color(0xFF1C1E22), size.minDimension * 0.024f, p)
                    drawCircle(
                        color = Color(0xFF5A6068),
                        radius = size.minDimension * 0.024f,
                        center = p,
                        style = Stroke(width = 1.dp.toPx())
                    )
                    drawLine(
                        color = Color(0xFF6B727B),
                        start = Offset(p.x - size.minDimension * 0.013f, p.y),
                        end = Offset(p.x + size.minDimension * 0.013f, p.y),
                        strokeWidth = 1.5.dp.toPx()
                    )
                }
            }

            // Tape window with the cover behind it.
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxSize()
                    .padding(horizontal = 26.dp, vertical = 34.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color(0xFF15171B))
            ) {
                ArtImage(
                    artworkUri = artworkUri,
                    modifier = Modifier.fillMaxSize(),
                    placeholder = Brush.linearGradient(
                        listOf(accent.copy(alpha = 0.45f), Color(0xFF1B1D21))
                    )
                )
                // Glass tint over the window so the reels read as "under glass".
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                listOf(Color.Black.copy(alpha = 0.10f), Color.Black.copy(alpha = 0.45f))
                            )
                        )
                )

                Canvas(modifier = Modifier.fillMaxSize()) {
                    val reelY = size.height * 0.58f
                    val reelR = size.minDimension * 0.115f
                    val leftX = size.width * 0.27f
                    val rightX = size.width * 0.73f

                    // Tape ribbon behind the reels.
                    drawLine(
                        color = Color(0xFF17191D),
                        start = Offset(leftX, reelY),
                        end = Offset(rightX, reelY),
                        strokeWidth = reelR * 0.55f
                    )
                    drawLine(
                        color = accent.copy(alpha = 0.55f),
                        start = Offset(leftX, reelY),
                        end = Offset(rightX, reelY),
                        strokeWidth = reelR * 0.10f
                    )

                    drawReel(leftX, reelY, reelR, leftSpin.floatValue)
                    drawReel(rightX, reelY, reelR, rightSpin.floatValue)
                }
            }

            // Bottom label plate with a small accent stripe.
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 26.dp)
                    .fillMaxSize(0.46f)
                    .clip(RoundedCornerShape(50))
                    .background(Color(0xFF23252A))
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    drawRoundRect(
                        color = Color.White.copy(alpha = 0.10f),
                        cornerRadius = CornerRadius(size.height / 2f),
                        style = Stroke(width = 1.dp.toPx())
                    )
                    drawLine(
                        color = accent.copy(alpha = 0.85f),
                        start = Offset(size.width * 0.30f, size.height / 2f),
                        end = Offset(size.width * 0.70f, size.height / 2f),
                        strokeWidth = 3.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                }
            }
        }
    }
}

/** One cassette reel: hub, teeth and a marker so rotation is visible. */
private fun DrawScope.drawReel(cx: Float, cy: Float, radius: Float, angle: Float) {
    drawCircle(Color.Black.copy(alpha = 0.45f), radius * 1.15f, Offset(cx, cy))
    drawCircle(Color(0xFF9AA0A8), radius, Offset(cx, cy), style = Stroke(width = 3.dp.toPx()))
    drawCircle(Color(0xFF6E747D), radius * 0.62f, Offset(cx, cy), style = Stroke(width = 1.5.dp.toPx()))

    rotate(angle, Offset(cx, cy)) {
        repeat(6) { i ->
            val a = Math.toRadians((i * 60).toDouble())
            drawLine(
                color = Color(0xFFB9BDC4),
                start = Offset(cx + radius * 0.30f * cos(a).toFloat(), cy + radius * 0.30f * sin(a).toFloat()),
                end = Offset(cx + radius * 0.95f * cos(a).toFloat(), cy + radius * 0.95f * sin(a).toFloat()),
                strokeWidth = 2.dp.toPx()
            )
        }
        // A single brighter tooth makes the spin readable at a glance.
        drawLine(
            color = Color.White.copy(alpha = 0.85f),
            start = Offset(cx, cy),
            end = Offset(cx + radius * 0.95f, cy),
            strokeWidth = 2.5.dp.toPx(),
            cap = StrokeCap.Round
        )
    }
    drawCircle(Color(0xFF8A9098), radius * 0.20f, Offset(cx, cy))
}

/* ---------------- compact disc ---------------- */

@Composable
private fun CompactArt(artworkUri: String?, accent: Color, modifier: Modifier, playing: Boolean) {
    val spin = rememberSpin(playing, 50f)

    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .shadow(16.dp, RoundedCornerShape(26.dp), clip = false)
                .clip(RoundedCornerShape(26.dp))
                .background(
                    Brush.verticalGradient(
                        listOf(Color(0xFF31353F), Color(0xFF1D2027), Color(0xFF15171C))
                    )
                )
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val discCenter = Offset(size.width / 2f, size.height * 0.47f)
                val discRadius = size.minDimension * 0.385f

                // Speaker grille dots either side of the disc.
                val dotRadius = size.minDimension * 0.007f
                listOf(size.width * 0.065f, size.width * 0.935f).forEach { x ->
                    var y = size.height * 0.30f
                    while (y < size.height * 0.62f) {
                        drawCircle(Color.White.copy(alpha = 0.16f), dotRadius, Offset(x, y))
                        y += dotRadius * 3.6f
                    }
                }

                // Disc well (the recess the disc sits in).
                drawCircle(
                    brush = Brush.radialGradient(
                        listOf(Color(0xFF0A0B0E), Color(0xFF15171C)),
                        center = discCenter,
                        radius = discRadius * 1.16f
                    ),
                    radius = discRadius * 1.16f,
                    center = discCenter
                )
                drawCircle(
                    color = Color.White.copy(alpha = 0.09f),
                    radius = discRadius * 1.16f,
                    center = discCenter,
                    style = Stroke(width = 2.dp.toPx())
                )

                // The disc itself, spinning.
                rotate(spin.floatValue, discCenter) {
                    // Iridescent body.
                    drawCircle(
                        brush = Brush.sweepGradient(
                            listOf(
                                Color(0xFF2B2F38),
                                accent.copy(alpha = 0.42f),
                                Color(0xFF353A45),
                                Color.White.copy(alpha = 0.20f),
                                accent.copy(alpha = 0.28f),
                                Color(0xFF2B2F38)
                            ),
                            center = discCenter
                        ),
                        radius = discRadius,
                        center = discCenter
                    )
                    // Fine data rings.
                    var r = discRadius * 0.96f
                    while (r > discRadius * 0.42f) {
                        drawCircle(
                            color = Color.White.copy(alpha = 0.05f),
                            radius = r,
                            center = discCenter,
                            style = Stroke(width = 1f)
                        )
                        r -= discRadius * 0.035f
                    }
                    // Rotating rainbow glints.
                    listOf(0f, 120f, 240f).forEach { start ->
                        drawArc(
                            brush = Brush.sweepGradient(
                                listOf(
                                    Color.Transparent,
                                    Color.White.copy(alpha = 0.22f),
                                    Color.Transparent
                                ),
                                center = discCenter
                            ),
                            startAngle = start,
                            sweepAngle = 40f,
                            useCenter = false,
                            topLeft = Offset(
                                discCenter.x - discRadius * 0.82f,
                                discCenter.y - discRadius * 0.82f
                            ),
                            size = Size(discRadius * 1.64f, discRadius * 1.64f),
                            style = Stroke(width = discRadius * 0.34f)
                        )
                    }
                }

                // Static highlight arc over the disc.
                drawArc(
                    brush = Brush.linearGradient(
                        listOf(Color.Transparent, Color.White.copy(alpha = 0.18f), Color.Transparent)
                    ),
                    startAngle = 205f,
                    sweepAngle = 60f,
                    useCenter = false,
                    topLeft = Offset(
                        discCenter.x - discRadius * 0.88f,
                        discCenter.y - discRadius * 0.88f
                    ),
                    size = Size(discRadius * 1.76f, discRadius * 1.76f),
                    style = Stroke(width = discRadius * 0.20f, cap = StrokeCap.Round)
                )

                // Centre hole ring.
                drawCircle(Color(0xFF0C0E12), discRadius * 0.12f, discCenter)
                drawCircle(
                    color = Color.White.copy(alpha = 0.20f),
                    radius = discRadius * 0.12f,
                    center = discCenter,
                    style = Stroke(width = 1.5.dp.toPx())
                )

                // Volume knob bottom-right.
                drawCircle(
                    color = Color(0xFF3A3E47),
                    size.minDimension * 0.072f,
                    Offset(size.width * 0.845f, size.height * 0.79f)
                )
                drawCircle(
                    color = accent.copy(alpha = 0.85f),
                    size.minDimension * 0.018f,
                    Offset(size.width * 0.858f, size.height * 0.768f)
                )
            }

            // Cover printed on the disc, turning with it.
            Box(
                modifier = Modifier
                    .fillMaxSize(0.58f)
                    .align(Alignment.Center)
                    .graphicsLayer {
                        rotationZ = spin.floatValue
                        translationY = -size.height * 0.03f
                    }
                    .clip(CircleShape)
                    .background(Color(0xFF0E1014))
            ) {
                ArtImage(
                    artworkUri = artworkUri,
                    modifier = Modifier.fillMaxSize(),
                    placeholder = Brush.linearGradient(
                        listOf(accent.copy(alpha = 0.4f), Color(0xFF0E1014))
                    )
                )
            }

            // Level strip on the left.
            Box(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(start = 22.dp, bottom = 22.dp)
                    .size(width = 8.dp, height = 52.dp)
                    .clip(RoundedCornerShape(50))
                    .background(Color.White.copy(alpha = 0.14f))
            ) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .size(width = 8.dp, height = 26.dp)
                        .clip(RoundedCornerShape(50))
                        .background(accent)
                )
            }
        }
    }
}

/* ---------------- dj ---------------- */

/**
 * DJ skin cover: the album art sits in the middle of a ring of light bars
 * that jump with the loudness of the song, plus a glow that breathes with
 * every beat. When nothing is playing the bars rest and a slow idle wave
 * keeps the cover from looking frozen.
 */
@Composable
private fun DjArt(
    artworkUri: String?,
    accent: Color,
    modifier: Modifier,
    corner: Dp,
    playing: Boolean
) {
    val level by AudioLevel.level.collectAsState()
    val beat by animateFloatAsState(
        targetValue = if (playing) level else 0f,
        animationSpec = tween(90),
        label = "djBeat"
    )
    val spin = rememberSpin(playing, 28f)

    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val maxR = size.minDimension / 2f
            val idle = if (playing) {
                0.26f + 0.18f * (0.5f + 0.5f * sin(Math.toRadians(spin.floatValue * 2.0)).toFloat())
            } else {
                0f
            }
            val energy = if (beat > 0.03f) beat else idle

            // Halo behind the cover.
            drawCircle(
                brush = Brush.radialGradient(
                    listOf(
                        accent.copy(alpha = 0.30f + 0.38f * energy),
                        accent.copy(alpha = 0.10f + 0.14f * energy),
                        Color.Transparent
                    ),
                    center = center,
                    radius = maxR * (0.86f + 0.12f * energy)
                ),
                radius = maxR * (0.86f + 0.12f * energy),
                center = center
            )

            // Ring of light bars turning slowly and bouncing with the sound.
            val barCount = 44
            val baseR = maxR * 0.80f
            rotate(spin.floatValue, center) {
                for (i in 0 until barCount) {
                    val angle = Math.toRadians((i.toFloat() / barCount * 360f).toDouble())
                    val dir = Offset(cos(angle).toFloat(), sin(angle).toFloat())
                    val wave = 0.5f + 0.5f * sin(i * 0.62f + spin.floatValue / 18f)
                    val height = maxR * (0.035f + 0.19f * energy * (0.35f + 0.65f * wave))
                    drawLine(
                        color = if (i % 3 == 0) accent else Color.White.copy(alpha = 0.50f + 0.35f * energy),
                        start = Offset(center.x + dir.x * baseR, center.y + dir.y * baseR),
                        end = Offset(center.x + dir.x * (baseR + height), center.y + dir.y * (baseR + height)),
                        strokeWidth = maxR * 0.022f,
                        cap = StrokeCap.Round
                    )
                }
            }

            // Thin ring right around the cover.
            drawCircle(
                color = accent.copy(alpha = 0.35f + 0.45f * energy),
                radius = maxR * 0.735f,
                center = center,
                style = Stroke(width = 2.dp.toPx())
            )
        }

        // The cover itself, gently pumping on loud moments. It is a round
        // disc inside the ring, matching the circular artwork look.
        Box(
            modifier = Modifier
                .fillMaxSize(0.62f)
                .graphicsLayer {
                    val scale = 1f + 0.035f * beat
                    scaleX = scale
                    scaleY = scale
                }
                .shadow(18.dp, CircleShape, clip = false)
                .clip(CircleShape)
        ) {
            ArtImage(
                artworkUri = artworkUri,
                modifier = Modifier.fillMaxSize(),
                placeholder = Brush.linearGradient(
                    listOf(Color(0xFF2B1A4D), Color(0xFF0F2F44))
                )
            )
        }
    }
}

/* ---------------- halo / rgb ring ---------------- */

/**
 * Circular cover inside a ring of short light ticks.
 *
 * With [rgb] false the ring stays in the accent colour; with [rgb] true every
 * tick cycles through red, green and blue around the ring and in time, and
 * the glow behind the disc follows the same colours. The ticks brighten and
 * grow with [AudioLevel] while the song plays.
 */
@Composable
private fun HaloArt(
    artworkUri: String?,
    accent: Color,
    modifier: Modifier,
    playing: Boolean,
    rgb: Boolean
) {
    val level by AudioLevel.level.collectAsState()
    val beat by animateFloatAsState(
        targetValue = if (playing) level else 0f,
        animationSpec = tween(90),
        label = "haloBeat"
    )
    val spin = rememberSpin(playing, if (rgb) 34f else 14f)

    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val maxR = size.minDimension / 2f
            val idle = if (playing) {
                0.34f + 0.22f * (0.5f + 0.5f * sin(Math.toRadians(spin.floatValue * 2.0)).toFloat())
            } else {
                0f
            }
            val energy = if (beat > 0.03f) beat else idle

            if (rgb) {
                // Three soft colour lamps drifting around the cover.
                for (i in 0 until 3) {
                    val angle = Math.toRadians(spin.floatValue + i * 120.0)
                    val lampCenter = Offset(
                        center.x + cos(angle).toFloat() * maxR * 0.72f,
                        center.y + sin(angle).toFloat() * maxR * 0.72f
                    )
                    val color = Color.hsv((spin.floatValue * 1.6f + i * 120f) % 360f, 0.85f, 1f)
                    drawCircle(
                        brush = Brush.radialGradient(
                            listOf(
                                color.copy(alpha = 0.26f + 0.32f * energy),
                                Color.Transparent
                            ),
                            center = lampCenter,
                            radius = maxR * 0.78f
                        ),
                        radius = maxR * 0.78f,
                        center = lampCenter
                    )
                }
            } else {
                drawCircle(
                    brush = Brush.radialGradient(
                        listOf(
                            accent.copy(alpha = 0.20f + 0.30f * energy),
                            Color.Transparent
                        ),
                        center = center,
                        radius = maxR * 0.98f
                    ),
                    radius = maxR * 0.98f,
                    center = center
                )
            }

            // Ring of short rounded ticks around the round cover.
            val tickCount = 56
            val baseR = maxR * 0.80f
            rotate(spin.floatValue * 0.35f, center) {
                for (i in 0 until tickCount) {
                    val angle = Math.toRadians(i.toDouble() / tickCount * 360.0)
                    val dir = Offset(cos(angle).toFloat(), sin(angle).toFloat())
                    val wave = 0.5f + 0.5f * sin(i * 0.72f + spin.floatValue / 24f)
                    val len = maxR * (0.042f + 0.085f * energy * (0.35f + 0.65f * wave))
                    val color = if (rgb) {
                        Color.hsv(
                            ((i.toFloat() / tickCount * 360f) + spin.floatValue * 1.8f) % 360f,
                            0.80f,
                            1f
                        ).copy(alpha = 0.40f + 0.60f * (0.30f + 0.70f * wave))
                    } else if (wave > 0.62f || i % 5 == 0) {
                        accent.copy(alpha = 0.55f + 0.45f * wave)
                    } else {
                        Color.White.copy(alpha = 0.26f + 0.34f * wave)
                    }
                    drawLine(
                        color = color,
                        start = Offset(center.x + dir.x * baseR, center.y + dir.y * baseR),
                        end = Offset(
                            center.x + dir.x * (baseR + len),
                            center.y + dir.y * (baseR + len)
                        ),
                        strokeWidth = maxR * 0.021f,
                        cap = StrokeCap.Round
                    )
                }
            }

            // Thin line hugging the disc.
            val ringColor = if (rgb) {
                Color.hsv((spin.floatValue * 1.6f) % 360f, 0.70f, 1f)
            } else {
                accent
            }
            drawCircle(
                color = ringColor.copy(alpha = 0.35f + 0.40f * energy),
                radius = maxR * 0.735f,
                center = center,
                style = Stroke(width = 1.5.dp.toPx())
            )
        }

        // Round cover in the middle.
        Box(
            modifier = Modifier
                .fillMaxSize(0.62f)
                .graphicsLayer {
                    val scale = 1f + 0.030f * beat
                    scaleX = scale
                    scaleY = scale
                }
                .shadow(20.dp, CircleShape, clip = false)
                .clip(CircleShape)
        ) {
            ArtImage(
                artworkUri = artworkUri,
                modifier = Modifier.fillMaxSize(),
                placeholder = if (rgb) {
                    Brush.linearGradient(listOf(Color(0xFF5A1A6E), Color(0xFF0E2F3D)))
                } else {
                    Brush.linearGradient(listOf(Color(0xFF223248), Color(0xFF0B1320)))
                }
            )
        }
    }
}
