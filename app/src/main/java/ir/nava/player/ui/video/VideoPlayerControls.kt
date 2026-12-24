package ir.nava.player.ui.video

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.Brightness6
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.FastRewind
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableFloatState
import androidx.compose.runtime.MutableIntState
import androidx.compose.runtime.MutableLongState
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import ir.nava.player.util.formatDuration
import kotlinx.coroutines.delay
import java.util.Locale
import kotlin.math.roundToInt

/** Turns Latin digits in [input] into Persian digits. */
internal fun faDigits(input: String): String {
    val out = StringBuilder(input.length)
    for (ch in input) {
        out.append(if (ch in '0'..'9') ('۰' + (ch - '0')) else ch)
    }
    return out.toString()
}

/** A short-lived message shown in the middle of the player. */
internal data class FeedbackMsg(val text: String, val id: Int)

/** Compact 38dp touch target that keeps the overlay bars thin. */
@Composable
internal fun CompactIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color = Color.White
) {
    Box(
        modifier = modifier
            .size(38.dp)
            .clip(CircleShape)
            .background(Color.Black.copy(alpha = 0.4f))
            .border(1.dp, Color.White.copy(alpha = 0.14f), CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = tint,
            modifier = Modifier.size(21.dp)
        )
    }
}

/** Current time on the start side of the seek bar (or the scrub target). */
@Composable
private fun TimelineTime(
    positionMs: MutableLongState,
    durationMs: MutableLongState,
    scrubFraction: MutableFloatState,
    modifier: Modifier = Modifier
) {
    val seconds by remember {
        derivedStateOf {
            val dur = durationMs.longValue
            val frac = scrubFraction.floatValue
            val ms = if (frac >= 0f && dur > 0L) {
                (frac * dur).toLong()
            } else {
                positionMs.longValue
            }
            ms.coerceAtLeast(0L) / 1000L
        }
    }
    Text(
        text = formatDuration(seconds * 1000L),
        color = Color.White,
        style = MaterialTheme.typography.labelSmall,
        textAlign = TextAlign.Center,
        maxLines = 1,
        modifier = modifier
    )
}

/**
 * Slim custom seek bar: 3dp track that glows while scrubbing, buffered part
 * drawn in white, played part in the accent gradient. Everything that moves
 * while playing or dragging is read in the draw phase, so the rest of the
 * player does not recompose.
 */
@Composable
private fun NavaSeekBar(
    positionMs: MutableLongState,
    bufferedMs: MutableLongState,
    durationMs: MutableLongState,
    scrubFraction: MutableFloatState,
    accent: Color,
    accentSecondary: Color,
    onScrubChanged: (Boolean) -> Unit,
    onSeek: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(28.dp)
            .pointerInput(Unit) {
                // One continuous gesture for tap and drag: the thumb follows
                // the finger from the first touch and never jumps back to the
                // playback position while it is being dragged.
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    if (durationMs.longValue <= 0L) return@awaitEachGesture
                    val inset = 6.dp.toPx()
                    val usable = (size.width - inset * 2f).coerceAtLeast(1f)
                    var fraction = ((down.position.x - inset) / usable).coerceIn(0f, 1f)
                    scrubFraction.floatValue = fraction
                    onScrubChanged(true)
                    down.consume()
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id }
                            ?: event.changes.firstOrNull()
                        if (change == null || !change.pressed) break
                        fraction = ((change.position.x - inset) / usable).coerceIn(0f, 1f)
                        scrubFraction.floatValue = fraction
                        change.consume()
                    }
                    scrubFraction.floatValue = -1f
                    onScrubChanged(false)
                    val dur = durationMs.longValue
                    if (dur > 0L) onSeek((fraction * dur).toLong())
                }
            }
    ) {
        val w = size.width
        val cy = size.height / 2f
        val inset = 6.dp.toPx()
        val usable = (w - inset * 2f).coerceAtLeast(1f)
        val dur = durationMs.longValue
        val frac = scrubFraction.floatValue
        val scrubbing = frac >= 0f
        val fraction = if (scrubbing) {
            frac
        } else if (dur > 0L) {
            positionMs.longValue.toFloat() / dur
        } else {
            0f
        }.coerceIn(0f, 1f)
        val bufferedFraction = if (dur > 0L) {
            bufferedMs.longValue.toFloat() / dur
        } else {
            0f
        }.coerceIn(0f, 1f)
        val trackHeight = if (scrubbing) 5.dp.toPx() else 3.dp.toPx()
        val radius = CornerRadius(trackHeight / 2f, trackHeight / 2f)
        val x = inset + fraction * usable

        // Full track.
        drawRoundRect(
            color = Color.White.copy(alpha = 0.24f),
            topLeft = Offset(inset, cy - trackHeight / 2f),
            size = Size(usable, trackHeight),
            cornerRadius = radius
        )
        // Buffered part.
        val bufferedWidth = bufferedFraction * usable
        if (bufferedWidth > 1f) {
            drawRoundRect(
                color = Color.White.copy(alpha = 0.42f),
                topLeft = Offset(inset, cy - trackHeight / 2f),
                size = Size(bufferedWidth, trackHeight),
                cornerRadius = radius
            )
        }
        // Played part.
        val playedWidth = x - inset
        if (playedWidth > 0.5f) {
            drawRoundRect(
                brush = Brush.horizontalGradient(
                    colors = listOf(accent, accentSecondary),
                    startX = inset,
                    endX = inset + usable
                ),
                topLeft = Offset(inset, cy - trackHeight / 2f),
                size = Size(playedWidth, trackHeight),
                cornerRadius = radius
            )
        }
        // Thumb.
        if (scrubbing) {
            drawCircle(
                color = accent.copy(alpha = 0.28f),
                radius = 14.dp.toPx(),
                center = Offset(x, cy)
            )
            drawCircle(color = Color.White, radius = 7.5.dp.toPx(), center = Offset(x, cy))
        } else {
            drawCircle(color = Color.White, radius = 5.dp.toPx(), center = Offset(x, cy))
        }
    }
}

/** One-line timeline: current time, slim seek bar and total duration. */
@Composable
internal fun PlayerTimeline(
    positionMs: MutableLongState,
    bufferedMs: MutableLongState,
    durationMs: MutableLongState,
    accent: Color,
    accentSecondary: Color,
    onScrubChanged: (Boolean) -> Unit,
    onSeek: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val scrubFraction = remember { mutableFloatStateOf(-1f) }
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Row(
            modifier = modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TimelineTime(
                positionMs = positionMs,
                durationMs = durationMs,
                scrubFraction = scrubFraction,
                modifier = Modifier.width(48.dp)
            )
            NavaSeekBar(
                positionMs = positionMs,
                bufferedMs = bufferedMs,
                durationMs = durationMs,
                scrubFraction = scrubFraction,
                accent = accent,
                accentSecondary = accentSecondary,
                onScrubChanged = onScrubChanged,
                onSeek = onSeek,
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 4.dp)
            )
            val totalSeconds by remember(durationMs) {
                derivedStateOf { durationMs.longValue.coerceAtLeast(0L) / 1000L }
            }
            Text(
                text = formatDuration(totalSeconds * 1000L),
                color = Color.White.copy(alpha = 0.75f),
                style = MaterialTheme.typography.labelSmall,
                textAlign = TextAlign.Center,
                maxLines = 1,
                modifier = Modifier.width(48.dp)
            )
        }
    }
}

/** Center message: skip feedback, "قفل کودک فعال شد" and the like. */
@Composable
internal fun FeedbackPill(
    feedback: MutableState<FeedbackMsg?>,
    modifier: Modifier = Modifier
) {
    val message = feedback.value ?: return
    LaunchedEffect(message.id) {
        delay(1_100)
        if (feedback.value?.id == message.id) feedback.value = null
    }
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(Color.Black.copy(alpha = 0.72f))
            .padding(horizontal = 18.dp, vertical = 11.dp)
    ) {
        Text(
            text = message.text,
            color = Color.White,
            style = MaterialTheme.typography.titleSmall
        )
    }
}

/** Gesture HUD: seek preview on top, brightness / volume on the sides. */
@Composable
internal fun GestureHud(
    mode: MutableIntState,
    percent: MutableFloatState,
    previewMs: MutableState<Long?>,
    deltaMs: MutableIntState,
    durationMs: MutableLongState,
    accent: Color,
    modifier: Modifier = Modifier
) {
    val g = mode.intValue
    if (g == 0) return
    Box(modifier = modifier.fillMaxSize()) {
        if (g == 1) {
            val seconds by remember {
                derivedStateOf { ((previewMs.value ?: 0L).coerceAtLeast(0L) / 1000L).toInt() }
            }
            val totalSeconds by remember {
                derivedStateOf { (durationMs.longValue.coerceAtLeast(0L) / 1000L).toInt() }
            }
            val deltaSeconds by remember {
                derivedStateOf { deltaMs.intValue / 1000 }
            }
            Row(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 86.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(Color.Black.copy(alpha = 0.74f))
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = if (deltaSeconds < 0) Icons.Filled.FastRewind
                    else Icons.Filled.FastForward,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = formatDuration(seconds * 1000L),
                    color = Color.White,
                    style = MaterialTheme.typography.titleSmall
                )
                Text(
                    text = "/ ${formatDuration(totalSeconds * 1000L)}",
                    color = Color.White.copy(alpha = 0.6f),
                    style = MaterialTheme.typography.labelSmall
                )
                if (deltaSeconds != 0) {
                    Text(
                        text = if (deltaSeconds > 0) "+${faDigits(deltaSeconds.toString())} ثانیه"
                        else "−${faDigits((-deltaSeconds).toString())} ثانیه",
                        color = accent,
                        style = MaterialTheme.typography.labelMedium
                    )
                }
            }
        } else {
            val brightness = g == 2
            Column(
                modifier = Modifier
                    .align(if (brightness) Alignment.CenterStart else Alignment.CenterEnd)
                    .padding(horizontal = 14.dp)
                    .clip(RoundedCornerShape(22.dp))
                    .background(Color.Black.copy(alpha = 0.74f))
                    .padding(horizontal = 9.dp, vertical = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(
                    imageVector = if (brightness) Icons.Filled.Brightness6
                    else Icons.Filled.VolumeUp,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(Modifier.height(8.dp))
                Canvas(
                    modifier = Modifier
                        .width(5.dp)
                        .height(108.dp)
                ) {
                    val p = percent.floatValue.coerceIn(0f, 1f)
                    val r = size.width / 2f
                    drawRoundRect(
                        color = Color.White.copy(alpha = 0.25f),
                        cornerRadius = CornerRadius(r, r)
                    )
                    val h = size.height * p
                    if (h > 1f) {
                        drawRoundRect(
                            color = accent,
                            topLeft = Offset(0f, size.height - h),
                            size = Size(size.width, h),
                            cornerRadius = CornerRadius(
                                r.coerceAtMost(h / 2f),
                                r.coerceAtMost(h / 2f)
                            )
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                val pct by remember {
                    derivedStateOf {
                        (percent.floatValue.coerceIn(0f, 1f) * 100f).roundToInt()
                    }
                }
                Text(
                    text = faDigits("$pct٪"),
                    color = Color.White,
                    style = MaterialTheme.typography.labelSmall
                )
            }
        }
    }
}

/** Small "sleep timer running" chip for the bottom bar. */
@Composable
internal fun SleepBadge(
    remainingSeconds: MutableIntState,
    atEnd: State<Boolean>,
    accent: Color,
    modifier: Modifier = Modifier
) {
    val secs = remainingSeconds.intValue
    val end = atEnd.value
    if (secs <= 0 && !end) return
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(Color.White.copy(alpha = 0.10f))
            .padding(horizontal = 7.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = Icons.Filled.Bedtime,
            contentDescription = "تایمر خواب",
            tint = accent,
            modifier = Modifier.size(14.dp)
        )
        Spacer(Modifier.width(4.dp))
        Text(
            text = if (end) "پایان ویدیو" else faDigits(
                String.format(Locale.US, "%02d:%02d", secs / 60, secs % 60)
            ),
            color = accent,
            style = MaterialTheme.typography.labelSmall,
            maxLines = 1
        )
    }
}
