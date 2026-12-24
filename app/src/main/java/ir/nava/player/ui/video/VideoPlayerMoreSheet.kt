package ir.nava.player.ui.video

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Cast
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.ScreenShare
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.media3.ui.AspectRatioFrameLayout
import ir.nava.player.util.formatSpeed
import java.util.Locale

/**
 * Quick control centre for the video player. Every group is a collapsible
 * dropdown with a one-line summary of its current state next to the title,
 * so the sheet stays short; tapping a group opens all of its options.
 * Only one group is open at a time.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun VideoPlayerMoreSheet(
    accent: Color,
    sleepMinutes: Int,
    sleepRemaining: Int,
    sleepAtEnd: Boolean,
    onPickSleep: (minutes: Int, atEnd: Boolean) -> Unit,
    repeatOne: Boolean,
    onRepeatOne: (Boolean) -> Unit,
    autoNext: Boolean,
    onAutoNext: (Boolean) -> Unit,
    queueIndex: Int,
    queueSize: Int,
    skipMs: Int,
    onSkipMs: (Int) -> Unit,
    speed: Float,
    onSpeed: (Float) -> Unit,
    mirrorH: Boolean,
    mirrorV: Boolean,
    onMirrorH: (Boolean) -> Unit,
    onMirrorV: (Boolean) -> Unit,
    rotation: Int,
    onRotation: (Int) -> Unit,
    resizeMode: Int,
    onResizeMode: (Int) -> Unit,
    zoom: Float,
    onZoom: (Float) -> Unit,
    onResetPicture: () -> Unit,
    onCapture: () -> Unit,
    onInfo: () -> Unit,
    onPip: () -> Unit,
    onEditor: () -> Unit,
    onOpenWith: () -> Unit,
    castActiveName: String?,
    onCast: () -> Unit,
    onScreenCast: () -> Unit,
    onOpenSettings: () -> Unit,
    onDismiss: () -> Unit
) {
    var openSection by remember { mutableStateOf<String?>(null) }
    fun toggle(id: String) {
        openSection = if (openSection == id) null else id
    }

    // ---------- one-line summaries shown on each closed row ----------
    val sleepSummary = when {
        sleepAtEnd -> "پایان ویدیو"
        sleepRemaining > 0 -> "باقی‌مانده " + faDigits(
            String.format(Locale.US, "%02d:%02d", sleepRemaining / 60, sleepRemaining % 60)
        )
        sleepMinutes > 0 -> "تا ${faDigits(sleepMinutes.toString())} دقیقهٔ دیگر"
        else -> "خاموش"
    }
    val queueSummary = buildString {
        append(if (repeatOne) "تکرار همین ویدیو" else "بدون تکرار")
        append(" · ")
        append(if (autoNext) "پخش خودکار بعدی" else "بدون پخش خودکار")
        if (queueSize > 1) {
            append(" · ")
            append(faDigits((queueIndex + 1).toString()))
            append(" از ")
            append(faDigits(queueSize.toString()))
        }
    }
    val speedSummary = formatSpeed(speed)
    val pictureSummary = buildList {
        if (zoom != 1f) add("زوم ${formatSpeed(zoom)}")
        if (rotation != 0) add("چرخش ${faDigits(rotation.toString())}°")
        if (mirrorH) add("آینهٔ افقی")
        if (mirrorV) add("آینهٔ عمودی")
        if (resizeMode != AspectRatioFrameLayout.RESIZE_MODE_FIT) {
            add(if (resizeMode == AspectRatioFrameLayout.RESIZE_MODE_FILL) "پر کردن" else "برش")
        }
    }.joinToString(" · ").ifBlank { "اندازهٔ اصلی" }
    val toolsSummary = buildList {
        add("عکس از فریم")
        add("اطلاعات ویدیو")
        add("تصویر در تصویر")
        add("ویرایش ویدیو")
        if (castActiveName != null) add("ارسال به تلویزیون (فعال)") else add("ارسال به تلویزیون")
        add("و ۴ ابزار دیگر")
    }.joinToString("، ")

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 640.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .navigationBarsPadding()
                .padding(bottom = 20.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Filled.Tune,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(Modifier.width(8.dp))
                Column {
                    Text(
                        text = "امکانات بیشتر",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "هر بخش کشویی است؛ برای دیدن گزینه‌ها روی عنوانش بزن.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Spacer(Modifier.height(12.dp))

            // ---------- sleep timer ----------
            MoreSection(
                icon = Icons.Filled.Bedtime,
                title = "تایمر خواب",
                summary = sleepSummary,
                expanded = openSection == "sleep",
                onToggle = { toggle("sleep") }
            ) {
                ChipFlow {
                    listOf(
                        0 to "خاموش",
                        15 to "۱۵ دقیقه",
                        30 to "۳۰ دقیقه",
                        60 to "۶۰ دقیقه",
                        90 to "۹۰ دقیقه"
                    ).forEach { (minutes, label) ->
                        MoreChip(
                            label = label,
                            selected = !sleepAtEnd && sleepMinutes == minutes,
                            onClick = { onPickSleep(minutes, false) }
                        )
                    }
                    MoreChip(
                        label = "پایان ویدیو",
                        selected = sleepAtEnd,
                        onClick = { onPickSleep(0, true) }
                    )
                }
                when {
                    sleepAtEnd -> MoreStatus("با تمام شدن ویدیو پخش متوقف می‌شود.")
                    sleepRemaining > 0 -> Text(
                        text = "باقی‌مانده: " + faDigits(
                            String.format(
                                Locale.US,
                                "%02d:%02d",
                                sleepRemaining / 60,
                                sleepRemaining % 60
                            )
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = accent,
                        modifier = Modifier.padding(top = 8.dp)
                    )
                }
            }

            // ---------- repeat + next video ----------
            MoreSection(
                icon = Icons.Filled.Repeat,
                title = "تکرار و ویدیوی بعدی",
                summary = queueSummary,
                expanded = openSection == "queue",
                onToggle = { toggle("queue") }
            ) {
                ChipFlow {
                    MoreChip(
                        label = "بدون تکرار",
                        selected = !repeatOne,
                        onClick = { onRepeatOne(false) }
                    )
                    MoreChip(
                        label = "تکرار همین ویدیو",
                        selected = repeatOne,
                        onClick = { onRepeatOne(true) }
                    )
                    MoreChip(
                        label = "پخش خودکار ویدیوی بعدی",
                        selected = autoNext,
                        onClick = { onAutoNext(!autoNext) }
                    )
                }
                if (queueSize > 1) {
                    Spacer(Modifier.height(8.dp))
                    ChipFlow {
                        MoreChip(
                            label = "ویدیوی قبلی",
                            selected = false,
                            onClick = onPrevious
                        )
                        MoreChip(
                            label = "ویدیوی بعدی",
                            selected = false,
                            onClick = onNext
                        )
                    }
                }
            }

            // ---------- skip interval ----------
            MoreSection(
                icon = Icons.Filled.FastForward,
                title = "پرش زمانی",
                summary = "${faDigits((skipMs / 1000).toString())} ثانیه (دو لمس و دکمه‌های جلو/عقب)",
                expanded = openSection == "skip",
                onToggle = { toggle("skip") }
            ) {
                ChipFlow {
                    listOf(
                        5_000 to "۵ ثانیه",
                        10_000 to "۱۰ ثانیه",
                        15_000 to "۱۵ ثانیه",
                        30_000 to "۳۰ ثانیه",
                        60_000 to "۶۰ ثانیه"
                    ).forEach { (ms, label) ->
                        MoreChip(
                            label = label,
                            selected = skipMs == ms,
                            onClick = { onSkipMs(ms) }
                        )
                    }
                }
            }

            // ---------- speed ----------
            MoreSection(
                icon = Icons.Filled.Speed,
                title = "سرعت پخش",
                summary = speedSummary,
                expanded = openSection == "speed",
                onToggle = { toggle("speed") }
            ) {
                ChipFlow {
                    listOf(0.25f, 0.5f, 0.75f, 1f, 1.25f, 1.5f, 2f, 3f).forEach { option ->
                        MoreChip(
                            label = formatSpeed(option),
                            selected = speed == option,
                            onClick = { onSpeed(option) }
                        )
                    }
                }
            }

            // ---------- picture ----------
            MoreSection(
                icon = Icons.Filled.Tune,
                title = "تصویر، چرخش و زوم",
                summary = pictureSummary,
                expanded = openSection == "picture",
                onToggle = { toggle("picture") }
            ) {
                PanelLabel("آینه")
                ChipFlow {
                    MoreChip(
                        label = "قرینهٔ افقی",
                        selected = mirrorH,
                        onClick = { onMirrorH(!mirrorH) }
                    )
                    MoreChip(
                        label = "قرینهٔ عمودی",
                        selected = mirrorV,
                        onClick = { onMirrorV(!mirrorV) }
                    )
                }
                Spacer(Modifier.height(10.dp))
                PanelLabel("چرخش")
                ChipFlow {
                    listOf(
                        0 to "۰°",
                        90 to "۹۰°",
                        180 to "۱۸۰°",
                        270 to "۲۷۰°"
                    ).forEach { (degrees, label) ->
                        MoreChip(
                            label = label,
                            selected = rotation == degrees,
                            onClick = { onRotation(degrees) }
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
                PanelLabel("نسبت تصویر")
                ChipFlow {
                    listOf(
                        AspectRatioFrameLayout.RESIZE_MODE_FIT to "اصلی",
                        AspectRatioFrameLayout.RESIZE_MODE_FILL to "پر کردن",
                        AspectRatioFrameLayout.RESIZE_MODE_ZOOM to "برش"
                    ).forEach { (mode, label) ->
                        MoreChip(
                            label = label,
                            selected = resizeMode == mode,
                            onClick = { onResizeMode(mode) }
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
                PanelLabel("بزرگ‌نمایی")
                ChipFlow {
                    listOf(1f, 1.25f, 1.5f, 2f).forEach { option ->
                        MoreChip(
                            label = formatSpeed(option),
                            selected = zoom == option,
                            onClick = { onZoom(option) }
                        )
                    }
                }
                Spacer(Modifier.height(12.dp))
                ChipFlow {
                    MoreChip(
                        label = "بازنشانی تصویر",
                        selected = false,
                        onClick = onResetPicture
                    )
                }
            }

            // ---------- tools ----------
            MoreSection(
                icon = Icons.Filled.Build,
                title = "ابزارها",
                summary = toolsSummary,
                expanded = openSection == "tools",
                onToggle = { toggle("tools") }
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    MoreToolRow("عکس از فریم", Icons.Filled.CameraAlt, onCapture)
                    MoreToolRow("اطلاعات ویدیو", Icons.Filled.Info, onInfo)
                    MoreToolRow("تصویر در تصویر", Icons.Filled.PictureInPictureAlt, onPip)
                    MoreToolRow("ویرایش ویدیو", Icons.Filled.Edit, onEditor)
                    MoreToolRow(
                        if (castActiveName != null) "ارسال به تلویزیون (فعال: $castActiveName)"
                        else "ارسال به تلویزیون (Wi‑Fi)",
                        Icons.Filled.Cast,
                        onCast
                    )
                    MoreToolRow("بازتاب صفحه (Smart View)", Icons.Filled.ScreenShare, onScreenCast)
                    MoreToolRow("باز کردن با برنامهٔ دیگر", Icons.Filled.OpenInNew, onOpenWith)
                    MoreToolRow("تنظیمات کامل", Icons.Filled.Settings, onOpenSettings)
                }
            }
        }
    }
}

/** A single collapsible dropdown card inside the "more" sheet. */
@Composable
private fun MoreSection(
    icon: ImageVector,
    title: String,
    summary: String,
    expanded: Boolean,
    onToggle: () -> Unit,
    content: @Composable () -> Unit
) {
    val rotation by animateFloatAsState(if (expanded) 180f else 0f, label = "moreChevron")
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.55f))
            .padding(horizontal = 10.dp, vertical = 4.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .clickable { onToggle() }
                .padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(18.dp)
                )
            }
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = summary,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Icon(
                imageVector = Icons.Filled.ExpandMore,
                contentDescription = if (expanded) "بستن" else "باز کردن",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.rotate(rotation)
            )
        }
        AnimatedVisibility(
            visible = expanded,
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically()
        ) {
            Column(modifier = Modifier.padding(top = 2.dp, bottom = 12.dp)) {
                content()
            }
        }
    }
    Spacer(Modifier.height(8.dp))
}

/** A full-width tool row with an icon; clearer than a wrapping chip. */
@Composable
private fun MoreToolRow(label: String, icon: ImageVector, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable { onClick() }
            .padding(horizontal = 6.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(19.dp)
        )
        Spacer(Modifier.width(10.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ChipFlow(content: @Composable () -> Unit) {
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        content()
    }
}

@Composable
private fun MoreChip(label: String, selected: Boolean, onClick: () -> Unit) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        shape = RoundedCornerShape(10.dp),
        label = { Text(text = label, maxLines = 1, overflow = TextOverflow.Ellipsis) }
    )
}

@Composable
private fun PanelLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(bottom = 6.dp)
    )
}

@Composable
private fun MoreStatus(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 8.dp)
    )
}
