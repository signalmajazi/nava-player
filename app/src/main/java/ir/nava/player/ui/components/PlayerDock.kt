package ir.nava.player.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.OpenInFull
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import ir.nava.player.playback.PlayerViewModel
import kotlinx.coroutines.delay

/**
 * One in-progress upload shown to the user: which file of how many, how much
 * has gone up and how many files are still waiting.
 */
data class UploadProgressInfo(
    val title: String,
    val index: Int,
    val total: Int,
    val sentBytes: Long,
    val totalBytes: Long,
    val bytesPerSec: Long = 0L,
    val waitingMessage: String? = null
) {
    val remaining: Int get() = (total - index).coerceAtLeast(0)
    val fraction: Float
        get() = if (totalBytes > 0L) (sentBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f) else 0f
    val percent: Int get() = (fraction * 100f).toInt()
    val isWaiting: Boolean get() = !waitingMessage.isNullOrBlank()
    /** Seconds left for the current file, or -1 when it cannot be estimated yet. */
    val etaSeconds: Long
        get() {
            if (bytesPerSec <= 0L || totalBytes <= sentBytes) return -1L
            return ((totalBytes - sentBytes) / bytesPerSec).coerceAtLeast(1L)
        }
}

/**
 * The AVA player itself, embedded at the top of the send and room screens.
 * Every control here talks straight to [PlayerViewModel], so what plays here
 * is the same song as the full player and the mini player.
 */
@Composable
fun ConnectedPlayerDock(
    player: PlayerViewModel,
    onOpenPlayer: () -> Unit,
    modifier: Modifier = Modifier,
    roomLabel: String? = null
) {
    val state by player.state.collectAsState()
    var posMs by remember { mutableStateOf(0L) }
    var dragValue by remember { mutableStateOf<Float?>(null) }

    LaunchedEffect(state.mediaId, state.isPlaying) {
        while (true) {
            posMs = player.currentPosition()
            delay(if (player.state.value.isPlaying) 400L else 1200L)
        }
    }

    val duration = state.durationMs.coerceAtLeast(0L)
    val shownPos = dragValue?.toLong()?.coerceIn(0L, duration.coerceAtLeast(1L)) ?: posMs

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(
                Brush.linearGradient(
                    listOf(
                        MaterialTheme.colorScheme.primary,
                        MaterialTheme.colorScheme.secondary
                    )
                )
            )
            .padding(horizontal = 14.dp, vertical = 12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(50.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color.Black.copy(alpha = 0.22f)),
                contentAlignment = Alignment.Center
            ) {
                if (!state.artworkUri.isNullOrBlank()) {
                    AsyncImage(
                        model = state.artworkUri,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxWidth().height(50.dp)
                    )
                } else {
                    Icon(
                        imageVector = if (state.hasMedia) Icons.Filled.MusicNote else Icons.Filled.GraphicEq,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(26.dp)
                    )
                }
            }
            Spacer(Modifier.width(10.dp))
            Column(
                modifier = Modifier
                    .weight(1f)
                    .clickable { onOpenPlayer() }
            ) {
                Text(
                    text = state.title.ifBlank { "پلیر آوا آماده است" },
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = when {
                        !state.hasMedia -> "از کتابخانه یک آهنگ یا فیلم انتخاب کن"
                        state.artist.isNotBlank() -> state.artist
                        state.isPlaying -> "در حال پخش"
                        else -> "متوقف"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.85f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (!roomLabel.isNullOrBlank()) {
                    Text(
                        text = roomLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.9f),
                        maxLines = 1
                    )
                }
            }
            DockRoundButton(Icons.Filled.Replay10) {
                player.seekTo((player.currentPosition() - 10_000L).coerceAtLeast(0L))
            }
            Spacer(Modifier.width(6.dp))
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.onPrimary)
                    .clickable { player.togglePlayPause() },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (state.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                    contentDescription = if (state.isPlaying) "مکث" else "پخش",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(26.dp)
                )
            }
            Spacer(Modifier.width(6.dp))
            DockRoundButton(Icons.Filled.Forward10) {
                val wanted = player.currentPosition() + 10_000L
                val maxPos = player.state.value.durationMs
                player.seekTo(if (maxPos > 0L) wanted.coerceAtMost(maxPos) else wanted)
            }
        }

        if (state.hasMedia && duration > 0L) {
            Slider(
                value = shownPos.coerceIn(0L, duration).toFloat(),
                onValueChange = { dragValue = it },
                onValueChangeFinished = {
                    dragValue?.let { player.seekTo(it.toLong()) }
                    dragValue = null
                },
                valueRange = 0f..duration.toFloat(),
                colors = SliderDefaults.colors(
                    thumbColor = MaterialTheme.colorScheme.onPrimary,
                    activeTrackColor = MaterialTheme.colorScheme.onPrimary,
                    inactiveTrackColor = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.3f)
                ),
                modifier = Modifier.fillMaxWidth().height(28.dp)
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = dockClock(shownPos),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.9f)
                )
                Text(
                    text = dockClock(duration),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.9f)
                )
            }
        } else {
            Spacer(Modifier.height(4.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Filled.OpenInFull,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.9f),
                    modifier = Modifier.size(14.dp)
                )
                Spacer(Modifier.width(4.dp))
                Text(
                    text = "این پلیر به آوا پلیر متصل است؛ روی نام آهنگ بزن تا پلیر کامل باز شود.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.9f)
                )
            }
        }
    }
}

@Composable
private fun DockRoundButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .size(34.dp)
            .clip(CircleShape)
            .background(Color.Black.copy(alpha = 0.18f))
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onPrimary,
            modifier = Modifier.size(20.dp)
        )
    }
}

/**
 * Live upload card: file name, step counter, percent, uploaded/total megabytes
 * and how many files of the batch are still waiting.
 */
@Composable
fun UploadProgressCard(
    info: UploadProgressInfo,
    modifier: Modifier = Modifier,
    onCancel: (() -> Unit)? = null
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(MaterialTheme.colorScheme.primaryContainer)
            .padding(14.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = if (info.isWaiting) Icons.Filled.CloudOff else Icons.Filled.GraphicEq,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.size(20.dp)
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = if (info.isWaiting) "در انتظار اتصال اینترنت…"
                else "در حال آپلود ${dockPersian(info.index.toString())} از ${dockPersian(info.total.toString())}",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.weight(1f)
            )
            Text(
                text = "${dockPersian(info.percent.toString())}٪",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onPrimaryContainer
            )
        }
        Spacer(Modifier.height(4.dp))
        Text(
            text = "«${info.title}»",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onPrimaryContainer,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(Modifier.height(8.dp))
        LinearProgressIndicator(
            progress = { info.fraction },
            modifier = Modifier
                .fillMaxWidth()
                .height(9.dp)
                .clip(RoundedCornerShape(50)),
            color = MaterialTheme.colorScheme.primary,
            trackColor = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.18f)
        )
        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = if (info.totalBytes > 0L) {
                    "${dockMb(info.sentBytes)} از ${dockMb(info.totalBytes)} مگابایت آپلود شد"
                } else {
                    "${dockMb(info.sentBytes)} مگابایت آپلود شد"
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.weight(1f)
            )
            if (onCancel != null) {
                Text(
                    text = "لغو آپلود",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { onCancel() }
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = buildString {
                    if (info.bytesPerSec > 0L) {
                        append("سرعت: ")
                        append(dockSpeed(info.bytesPerSec))
                    }
                    if (info.etaSeconds > 0L) {
                        if (isNotEmpty()) append(" · ")
                        append("زمان باقی‌مانده: ")
                        append(dockClock(info.etaSeconds * 1000L))
                    }
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.9f),
                modifier = Modifier.weight(1f)
            )
        }
        if (info.isWaiting) {
            Spacer(Modifier.height(4.dp))
            Text(
                text = info.waitingMessage.orEmpty(),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onPrimaryContainer
            )
        }
        Text(
            text = when {
                info.remaining > 0 -> "${dockPersian(info.remaining.toString())} فایل دیگر مانده · فقط با لغو خودت متوقف می‌شود"
                else -> "این آخرین فایل است؛ بعد از آن کدها ساخته می‌شوند · فقط با لغو خودت متوقف می‌شود"
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
        )
    }
}

private fun dockClock(ms: Long): String {
    val total = (ms.coerceAtLeast(0L) / 1000L)
    val m = total / 60
    val s = total % 60
    return dockPersian(String.format(java.util.Locale.US, "%d:%02d", m, s))
}

private fun dockMb(bytes: Long): String {
    if (bytes <= 0L) return dockPersian("0")
    val mb = bytes / 1048576.0
    return if (mb >= 100.0) dockPersian(String.format(java.util.Locale.US, "%.0f", mb))
    else dockPersian(String.format(java.util.Locale.US, "%.1f", mb))
}

private fun dockSpeed(bytesPerSec: Long): String {
    return if (bytesPerSec >= 1048576L) {
        dockPersian(String.format(java.util.Locale.US, "%.1f", bytesPerSec / 1048576.0)) + " مگابایت بر ثانیه"
    } else {
        dockPersian((bytesPerSec / 1024L).coerceAtLeast(1L).toString()) + " کیلوبایت بر ثانیه"
    }
}

private fun dockPersian(input: String): String = buildString {
    for (ch in input) {
        if (ch in '0'..'9') append(('۰' + (ch - '0'))) else append(ch)
    }
}
