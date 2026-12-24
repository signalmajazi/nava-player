package ir.nava.player.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import ir.nava.player.playback.EqualizerController
import ir.nava.player.ui.theme.NavaColors
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Equalizer panel: automatic preset by song genre, ready-made and user-made
 * presets, vertical band sliders and two knobs for quick bass / treble.
 * The title is drawn once here; pass [showHeader] = false where a surrounding
 * section already prints the title.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EqualizerPanel(modifier: Modifier = Modifier, showHeader: Boolean = true) {
    var snapshot by remember { mutableStateOf(EqualizerController.snapshot()) }
    var bands by remember { mutableStateOf(snapshot.bands) }
    var presetIndex by remember { mutableStateOf(snapshot.presetIndex) }
    var customActive by remember { mutableStateOf(snapshot.activeCustomIndex) }
    var enabled by remember { mutableStateOf(snapshot.enabled) }
    var autoEnabled by remember { mutableStateOf(snapshot.autoEnabled) }
    var bass by remember { mutableFloatStateOf(snapshot.bassStrength.toFloat()) }
    var width by remember { mutableFloatStateOf(snapshot.virtualizerStrength.toFloat()) }
    var loudness by remember { mutableFloatStateOf(snapshot.loudnessGainMb.toFloat()) }
    var showSaveDialog by remember { mutableStateOf(false) }
    var presetName by remember { mutableStateOf("") }

    fun refresh() {
        val fresh = EqualizerController.snapshot()
        snapshot = fresh
        if (fresh.available) {
            bands = fresh.bands
            presetIndex = fresh.presetIndex
            customActive = fresh.activeCustomIndex
            enabled = fresh.enabled
            autoEnabled = fresh.autoEnabled
            bass = fresh.bassStrength.toFloat()
            width = fresh.virtualizerStrength.toFloat()
            loudness = fresh.loudnessGainMb.toFloat()
        }
    }

    LaunchedEffect(snapshot) {
        if (snapshot.available) {
            bands = snapshot.bands
            presetIndex = snapshot.presetIndex
            customActive = snapshot.activeCustomIndex
            enabled = snapshot.enabled
            autoEnabled = snapshot.autoEnabled
            bass = snapshot.bassStrength.toFloat()
            width = snapshot.virtualizerStrength.toFloat()
            loudness = snapshot.loudnessGainMb.toFloat()
        }
    }

    LaunchedEffect(snapshot.available) {
        if (!snapshot.available) {
            repeat(20) {
                delay(1_500)
                val fresh = EqualizerController.snapshot()
                if (fresh.available) {
                    refresh()
                    return@LaunchedEffect
                }
            }
        }
    }

    // Keep the automatic preset label in sync when the song changes.
    LaunchedEffect(Unit) {
        while (true) {
            delay(1_500)
            val fresh = EqualizerController.snapshot()
            if (fresh.available && snapshot.available &&
                (fresh.autoGenre != snapshot.autoGenre ||
                    fresh.autoPresetName != snapshot.autoPresetName ||
                    fresh.currentTrackId != snapshot.currentTrackId ||
                    fresh.trackPresetIndex != snapshot.trackPresetIndex ||
                    fresh.presetIndex != snapshot.presetIndex)
            ) {
                refresh()
            }
        }
    }

    Column(modifier = modifier.fillMaxWidth()) {
        if (showHeader) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.GraphicEq,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(22.dp)
                    )
                }
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "اکولایزر",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "پریست آماده، پریست خودت یا تنظیم دستی باندها",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = enabled,
                    onCheckedChange = {
                        enabled = it
                        EqualizerController.setEnabled(it)
                    }
                )
            }
        } else {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = if (enabled) "اکولایزر روشن است" else "اکولایزر خاموش است",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
                Switch(
                    checked = enabled,
                    onCheckedChange = {
                        enabled = it
                        EqualizerController.setEnabled(it)
                    }
                )
            }
        }

        if (!snapshot.available) {
            Spacer(Modifier.height(12.dp))
            Text(
                text = "برای فعال شدن اکولایزر، اول یک آهنگ پخش کن.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            return@Column
        }

        // ---- automatic preset based on the song's genre ----
        Spacer(Modifier.height(14.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.6f))
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Filled.AutoAwesome,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp)
            )
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "پریست خودکار بر اساس سبک آهنگ",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.Bold
                )
                val autoHint = when {
                    !autoEnabled -> "خاموش است؛ پریست انتخابی خودت می‌ماند."
                    snapshot.autoGenre.isNotBlank() && snapshot.autoPresetName != null ->
                        "سبک «${snapshot.autoGenre}» ← پریست ${snapshot.autoPresetName}"
                    snapshot.autoGenre.isNotBlank() -> "سبک «${snapshot.autoGenre}»"
                    else -> "با عوض شدن آهنگ، پریست مناسب سبکش خودکار انتخاب می‌شود."
                }
                Text(
                    text = autoHint,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Switch(
                checked = autoEnabled,
                onCheckedChange = {
                    autoEnabled = it
                    EqualizerController.setAutoPresetEnabled(it)
                    refresh()
                }
            )
        }

        // ---- preset saved for this exact song ----
        val trackId = snapshot.currentTrackId
        if (trackId != null && snapshot.presetNames.isNotEmpty()) {
            val savedPreset = snapshot.trackPresetIndex
            val savedName = savedPreset?.let { snapshot.presetNames.getOrNull(it) }
            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.6f))
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Filled.Bookmark,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "پریست مخصوص همین آهنگ",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = if (savedName != null) {
                            "برای «${snapshot.currentTrackTitle.ifBlank { "این آهنگ" }}» پریست ${savedName} ذخیره شده و هر بار پخش شود اعمال می‌شود."
                        } else {
                            "پریست انتخاب‌شده را برای همین آهنگ ذخیره کن تا هر بار با پخش آن اعمال شود."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (savedPreset != null) {
                    TextButton(onClick = {
                        EqualizerController.setTrackPreset(trackId, null)
                        refresh()
                    }) { Text("برداشتن") }
                } else {
                    TextButton(
                        onClick = {
                            if (presetIndex >= 0) {
                                EqualizerController.setTrackPreset(trackId, presetIndex)
                                refresh()
                            }
                        },
                        enabled = presetIndex >= 0
                    ) { Text("ذخیره") }
                }
            }
        }

        // ---- ready-made presets ----
        if (snapshot.presetNames.isNotEmpty()) {
            Spacer(Modifier.height(14.dp))
            Text(
                text = "پریست‌های آماده",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(6.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                snapshot.presetNames.forEachIndexed { index, name ->
                    FilterChip(
                        selected = presetIndex == index && customActive < 0,
                        onClick = {
                            presetIndex = index
                            customActive = -1
                            EqualizerController.setPreset(index)
                            refresh()
                        },
                        label = { Text(name) },
                        shape = RoundedCornerShape(12.dp),
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    )
                }
            }
        }

        // ---- user-made presets ----
        Spacer(Modifier.height(12.dp))
        Text(
            text = "پریست‌های من",
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface,
            fontWeight = FontWeight.Bold
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = "باندها را با سلیقهٔ خودت تنظیم کن و با یک اسم ذخیره کن؛ دفعهٔ بعد با یک لمس همان تنظیم اعمال می‌شود.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        if (snapshot.customPresets.isNotEmpty()) {
            Spacer(Modifier.height(6.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                snapshot.customPresets.forEachIndexed { index, name ->
                    FilterChip(
                        selected = customActive == index,
                        onClick = {
                            EqualizerController.applyCustomPreset(index)
                            refresh()
                        },
                        label = { Text(name) },
                        trailingIcon = {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = "حذف پریست",
                                modifier = Modifier
                                    .size(16.dp)
                                    .clip(RoundedCornerShape(50))
                                    .clickable {
                                        EqualizerController.deleteCustomPreset(index)
                                        refresh()
                                    }
                            )
                        },
                        shape = RoundedCornerShape(12.dp),
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.tertiaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.onTertiaryContainer
                        )
                    )
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        FilledTonalButton(
            onClick = { showSaveDialog = true },
            shape = RoundedCornerShape(12.dp)
        ) {
            Icon(
                imageVector = Icons.Filled.Add,
                contentDescription = null,
                modifier = Modifier.size(18.dp)
            )
            Spacer(Modifier.width(6.dp))
            Text("ذخیرهٔ تنظیم فعلی به‌عنوان پریست من")
        }

        // ---- manual bands ----
        Spacer(Modifier.height(16.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = "تنظیم دستی",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f)
            )
            val activeName = when {
                customActive >= 0 -> snapshot.customPresets.getOrNull(customActive)
                presetIndex in snapshot.presetNames.indices -> snapshot.presetNames.getOrNull(presetIndex)
                else -> null
            }
            if (activeName != null) {
                Text(
                    text = "پریست: $activeName",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
        Spacer(Modifier.height(10.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            bands.forEach { band ->
                BandColumn(
                    label = bandLabel(band.centerHz),
                    value = band.level,
                    min = snapshot.minLevel,
                    max = snapshot.maxLevel,
                    onChange = { level ->
                        bands = bands.map {
                            if (it.index == band.index) it.copy(level = level) else it
                        }
                        EqualizerController.setBandLevel(band.index, level)
                        presetIndex = -1
                        customActive = -1
                    }
                )
            }
        }

        // ---- quick knobs ----
        Spacer(Modifier.height(18.dp))
        Text(
            text = "تنظیم سریع",
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface,
            fontWeight = FontWeight.Bold
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = "گردونه‌ها را بالا و پایین بکش تا بیس و تِربل تنظیم شود.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(10.dp))

        val bassBand = bands.firstOrNull()
        val trebleBand = bands.lastOrNull()
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            if (bassBand != null) {
                KnobControl(
                    title = "بیس",
                    level = bassBand.level,
                    max = snapshot.maxLevel,
                    accent = NavaColors.Teal,
                    onChange = { level ->
                        bands = bands.map {
                            if (it.index == bassBand.index) it.copy(level = level) else it
                        }
                        EqualizerController.setBandLevel(bassBand.index, level)
                        presetIndex = -1
                        customActive = -1
                    }
                )
            }
            if (trebleBand != null && trebleBand.index != bassBand?.index) {
                KnobControl(
                    title = "تربل",
                    level = trebleBand.level,
                    max = snapshot.maxLevel,
                    accent = NavaColors.Blue,
                    onChange = { level ->
                        bands = bands.map {
                            if (it.index == trebleBand.index) it.copy(level = level) else it
                        }
                        EqualizerController.setBandLevel(trebleBand.index, level)
                        presetIndex = -1
                        customActive = -1
                    }
                )
            }
        }

        // ---- extra effects ----
        Spacer(Modifier.height(18.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = "افکت‌های اضافه",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f)
            )
            Text(
                text = "بازنشانی همه",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .clickable {
                        EqualizerController.resetAll()
                        presetIndex = -1
                        customActive = -1
                        bass = 0f
                        width = 0f
                        loudness = 0f
                        refresh()
                    }
                    .padding(horizontal = 10.dp, vertical = 6.dp)
            )
        }
        Spacer(Modifier.height(6.dp))

        EffectSlider(
            label = "بوست بیس",
            value = bass,
            max = 1000f,
            enabled = snapshot.bassSupported,
            onChange = {
                bass = it
                EqualizerController.setBassStrength(it.toInt().toShort())
            }
        )
        EffectSlider(
            label = "پهنای صدا",
            value = width,
            max = 1000f,
            enabled = snapshot.virtualizerSupported,
            onChange = {
                width = it
                EqualizerController.setVirtualizerStrength(it.toInt().toShort())
            }
        )
        EffectSlider(
            label = "بلندی صدا",
            value = loudness,
            max = 1000f,
            enabled = snapshot.loudnessSupported,
            onChange = {
                loudness = it
                EqualizerController.setLoudnessGain(it.toInt())
            }
        )
        Text(
            text = "این افکت‌ها روی بعضی گوشی‌ها در دسترس نیستند.",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }

    if (showSaveDialog) {
        AlertDialog(
            onDismissRequest = { showSaveDialog = false },
            title = { Text("ذخیرهٔ پریست من") },
            text = {
                Column {
                    Text(
                        text = "تنظیم فعلی باندها با این اسم ذخیره می‌شود و بعداً با یک لمس قابل استفاده است.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(
                        value = presetName,
                        onValueChange = { presetName = it.take(24) },
                        label = { Text("نام پریست") },
                        placeholder = { Text("مثلاً بیس سنگین من") },
                        singleLine = true
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (EqualizerController.saveCustomPreset(presetName)) {
                            presetName = ""
                            showSaveDialog = false
                            refresh()
                        }
                    },
                    enabled = presetName.isNotBlank()
                ) {
                    Text("ذخیره")
                }
            },
            dismissButton = {
                TextButton(onClick = { showSaveDialog = false }) {
                    Text("انصراف")
                }
            }
        )
    }
}

@Composable
private fun EffectSlider(
    label: String,
    value: Float,
    max: Float,
    enabled: Boolean = true,
    onChange: (Float) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = if (enabled) MaterialTheme.colorScheme.onSurface
            else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
            modifier = Modifier.width(92.dp)
        )
        Slider(
            value = value.coerceIn(0f, max),
            onValueChange = onChange,
            enabled = enabled,
            valueRange = 0f..max,
            colors = SliderDefaults.colors(
                thumbColor = MaterialTheme.colorScheme.primary,
                activeTrackColor = MaterialTheme.colorScheme.primary,
                inactiveTrackColor = MaterialTheme.colorScheme.surfaceContainerHighest
            ),
            modifier = Modifier.weight(1f)
        )
        Text(
            text = if (enabled) "${(value / max * 100).toInt()}٪" else "—",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(40.dp)
        )
    }
}

private fun bandLabel(centerHz: Int): String = when {
    centerHz >= 1000 -> {
        val k = centerHz / 1000f
        if (k == k.toInt().toFloat()) "${k.toInt()}kHz" else String.format("%.1fkHz", k)
    }
    else -> "${centerHz}Hz"
}

@Composable
private fun BandColumn(
    label: String,
    value: Short,
    min: Short,
    max: Short,
    onChange: (Short) -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.width(58.dp)
    ) {
        Text(
            text = formatLevel(value),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontWeight = FontWeight.Medium
        )
        Box(
            modifier = Modifier
                .height(150.dp)
                .width(52.dp),
            contentAlignment = Alignment.Center
        ) {
            Slider(
                value = value.toFloat(),
                onValueChange = { onChange(it.toInt().toShort()) },
                valueRange = min.toFloat()..max.toFloat(),
                colors = SliderDefaults.colors(
                    thumbColor = MaterialTheme.colorScheme.primary,
                    activeTrackColor = MaterialTheme.colorScheme.primary,
                    inactiveTrackColor = MaterialTheme.colorScheme.surfaceContainerHighest
                ),
                modifier = Modifier
                    .width(150.dp)
                    .rotate(-90f)
            )
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            maxLines = 1
        )
    }
}

private fun formatLevel(level: Short): String {
    val value = level / 100f
    return if (value > 0) "+${value.toInt()}" else "${value.toInt()}"
}

@Composable
private fun KnobControl(
    title: String,
    level: Short,
    max: Short,
    accent: Color,
    onChange: (Short) -> Unit
) {
    var normalized by remember {
        mutableFloatStateOf((level.toFloat() / max.toFloat()).coerceIn(-1f, 1f))
    }

    // Follow presets or external changes without fighting an active drag.
    LaunchedEffect(level, max) {
        val target = (level.toFloat() / max.toFloat()).coerceIn(-1f, 1f)
        if (kotlin.math.abs(target - normalized) > 0.02f) normalized = target
    }
    val trackColor = MaterialTheme.colorScheme.surfaceContainerHighest
    val labelColor = MaterialTheme.colorScheme.onSurfaceVariant

    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            modifier = Modifier
                .size(112.dp)
                .pointerInput(max) {
                    detectDragGestures { change, dragAmount ->
                        change.consume()
                        normalized = (normalized - dragAmount.y / 220f).coerceIn(-1f, 1f)
                        onChange((normalized * max).toInt().toShort())
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.size(112.dp)) {
                val stroke = 10.dp.toPx()
                val inset = stroke / 2 + 4.dp.toPx()
                val arcSize = Size(size.width - inset * 2, size.height - inset * 2)
                val topLeft = Offset(inset, inset)
                val center = Offset(size.width / 2f, size.height / 2f)
                val radius = arcSize.width / 2f

                // dotted scale
                val dots = 32
                for (i in 0 until dots) {
                    val angle = (135f + 270f * i / (dots - 1)) * PI.toFloat() / 180f
                    val dx = center.x + radius * cos(angle)
                    val dy = center.y + radius * sin(angle)
                    drawCircle(
                        color = trackColor,
                        radius = 1.8.dp.toPx(),
                        center = Offset(dx, dy)
                    )
                }

                drawArc(
                    color = trackColor,
                    startAngle = 135f,
                    sweepAngle = 270f,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(stroke, cap = StrokeCap.Round)
                )

                val progress = (normalized + 1f) / 2f
                drawArc(
                    color = accent,
                    startAngle = 135f,
                    sweepAngle = 270f * progress,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(stroke, cap = StrokeCap.Round)
                )

                val handleAngle = (135f + 270f * progress) * PI.toFloat() / 180f
                drawCircle(
                    color = accent,
                    radius = 6.dp.toPx(),
                    center = Offset(
                        center.x + radius * cos(handleAngle),
                        center.y + radius * sin(handleAngle)
                    )
                )
            }

            Text(
                text = formatLevel((normalized * max).toInt().toShort()),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
        Spacer(Modifier.height(4.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.labelMedium,
            color = labelColor
        )
    }
}
