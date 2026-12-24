package ir.nava.player.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Restore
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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ir.nava.player.playback.EqualizerController
import ir.nava.player.ui.theme.NavaColors
import kotlinx.coroutines.delay
import kotlin.math.abs

/**
 * Equalizer panel shared by the music player sheet and the audio settings page.
 * Everything is one column so a surrounding page or sheet only has to provide
 * scrolling and bottom padding. It follows the playing song live through
 * [EqualizerController.addListener].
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
        } else {
            enabled = fresh.enabled
            autoEnabled = fresh.autoEnabled
        }
    }

    // Live sync: song changes and every button or slider press arrive here.
    DisposableEffect(Unit) {
        val listener: () -> Unit = { refresh() }
        EqualizerController.addListener(listener)
        onDispose { EqualizerController.removeListener(listener) }
    }

    // Wait for the audio session when the panel is opened before a song plays.
    LaunchedEffect(snapshot.available) {
        if (!snapshot.available) {
            repeat(40) {
                delay(1_000)
                val fresh = EqualizerController.snapshot()
                if (fresh.available) {
                    refresh()
                    return@LaunchedEffect
                }
            }
        }
    }

    Column(modifier = modifier.fillMaxWidth()) {
        if (showHeader) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        painter = painterResource(ir.nava.player.R.drawable.ic_eq_bars),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(24.dp)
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
                        text = if (snapshot.currentTrackTitle.isNotBlank()) {
                            "هماهنگ با آهنگ: ${snapshot.currentTrackTitle}"
                        } else {
                            "با پخش آهنگ، خودکار با آن هماهنگ می‌شود"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Switch(
                    checked = enabled,
                    onCheckedChange = {
                        enabled = it
                        EqualizerController.setEnabled(it)
                        refresh()
                    }
                )
            }
        } else {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (enabled) "اکولایزر روشن است" else "اکولایزر خاموش است",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = if (snapshot.currentTrackTitle.isNotBlank()) {
                            "آهنگ فعلی: ${snapshot.currentTrackTitle}"
                        } else {
                            "روی همان آهنگ در حال پخش اعمال می‌شود"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Switch(
                    checked = enabled,
                    onCheckedChange = {
                        enabled = it
                        EqualizerController.setEnabled(it)
                        refresh()
                    }
                )
            }
        }

        if (!snapshot.available) {
            Spacer(Modifier.height(12.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.6f))
                    .padding(horizontal = 12.dp, vertical = 10.dp)
            ) {
                Text(
                    text = "برای فعال شدن اکولایزر، اول یک آهنگ پخش کن.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            return@Column
        }

        // ---- automatic preset based on the song's genre ----
        Spacer(Modifier.height(12.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.55f))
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
                    !autoEnabled -> "خاموش است؛ پریست انتخابی خودت روی آهنگ‌ها می‌ماند."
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
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.55f))
                    .padding(horizontal = 12.dp, vertical = 8.dp),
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
                            "برای «${snapshot.currentTrackTitle.ifBlank { "این آهنگ" }}» پریست $savedName ذخیره شده و هر بار پخش شود اعمال می‌شود."
                        } else {
                            "پریست انتخاب‌شده را برای این آهنگ ذخیره کن تا هر بار با پخش آن اعمال شود."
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
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "پریست‌های آماده",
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
                        text = "فعال: $activeName",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
            Spacer(Modifier.height(4.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                snapshot.presetNames.forEachIndexed { index, name ->
                    FilterChip(
                        selected = presetIndex == index && customActive < 0,
                        onClick = {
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
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = "پریست‌های من",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f)
            )
            Text(
                text = "روی اسم بزن تا اعمال شود",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (snapshot.customPresets.isNotEmpty()) {
            Spacer(Modifier.height(6.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                snapshot.customPresets.forEachIndexed { index, name ->
                    CustomPresetChip(
                        name = name,
                        selected = customActive == index,
                        onApply = {
                            EqualizerController.applyCustomPreset(index)
                            refresh()
                        },
                        onDelete = {
                            EqualizerController.deleteCustomPreset(index)
                            refresh()
                        }
                    )
                }
            }
        } else {
            Spacer(Modifier.height(2.dp))
            Text(
                text = "باندها را تنظیم کن و با یک اسم ذخیره کن تا بعداً با یک لمس همان تنظیم اعمال شود.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(Modifier.height(8.dp))
        FilledTonalButton(
            onClick = { showSaveDialog = true },
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth()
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
        Text(
            text = "تنظیم دستی باندها",
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface,
            fontWeight = FontWeight.Bold
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = "هر باند را بالا یا پایین بکش؛ تغییر همان لحظه روی آهنگ اعمال می‌شود.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(8.dp))
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.45f))
                .padding(horizontal = 4.dp, vertical = 10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                verticalAlignment = Alignment.Bottom
            ) {
                bands.forEach { band ->
                    BandFader(
                        label = bandLabel(band.centerHz),
                        value = band.level,
                        min = snapshot.minLevel,
                        max = snapshot.maxLevel,
                        modifier = Modifier.weight(1f),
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
        }

        // ---- quick bass / treble ----
        Spacer(Modifier.height(14.dp))
        Text(
            text = "تنظیم سریع بیس و تریبل",
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface,
            fontWeight = FontWeight.Bold
        )
        Spacer(Modifier.height(4.dp))
        val bassBand = bands.firstOrNull()
        val trebleBand = bands.lastOrNull()
        if (bassBand != null) {
            BandLevelRow(
                label = "بیس (${bandLabel(bassBand.centerHz)})",
                level = bassBand.level,
                min = snapshot.minLevel,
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
            BandLevelRow(
                label = "تریبل (${bandLabel(trebleBand.centerHz)})",
                level = trebleBand.level,
                min = snapshot.minLevel,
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

        // ---- extra effects ----
        Spacer(Modifier.height(14.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = "افکت‌های اضافه",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f)
            )
            TextButton(onClick = {
                EqualizerController.resetAll()
                presetIndex = -1
                customActive = -1
                bass = 0f
                width = 0f
                loudness = 0f
                refresh()
            }) {
                Icon(
                    imageVector = Icons.Filled.Restore,
                    contentDescription = null,
                    modifier = Modifier.size(17.dp)
                )
                Spacer(Modifier.width(4.dp))
                Text("بازنشانی همه")
            }
        }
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
        Spacer(Modifier.height(4.dp))
        Text(
            text = if (snapshot.bassSupported || snapshot.virtualizerSupported || snapshot.loudnessSupported) {
                "این افکت‌ها روی بعضی گوشی‌ها در دسترس نیستند."
            } else {
                "این گوشی افکت‌های اضافه را پشتیبانی نمی‌کند؛ اکولایزر باندها کار می‌کند."
            },
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(6.dp))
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
private fun CustomPresetChip(
    name: String,
    selected: Boolean,
    onApply: () -> Unit,
    onDelete: () -> Unit
) {
    val container = if (selected) MaterialTheme.colorScheme.tertiaryContainer
    else MaterialTheme.colorScheme.surfaceContainerHighest
    val content = if (selected) MaterialTheme.colorScheme.onTertiaryContainer
    else MaterialTheme.colorScheme.onSurface
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .background(container)
            .border(
                1.dp,
                if (selected) MaterialTheme.colorScheme.tertiary else Color.Transparent,
                RoundedCornerShape(12.dp)
            ),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = name,
            style = MaterialTheme.typography.labelLarge,
            color = content,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .clickable { onApply() }
                .padding(start = 12.dp, end = 6.dp, top = 9.dp, bottom = 9.dp)
        )
        Box(
            modifier = Modifier
                .size(34.dp)
                .clickable { onDelete() },
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Filled.Close,
                contentDescription = "حذف پریست $name",
                tint = content.copy(alpha = 0.75f),
                modifier = Modifier.size(15.dp)
            )
        }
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
            .padding(vertical = 0.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = if (enabled) MaterialTheme.colorScheme.onSurface
            else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
            modifier = Modifier.width(80.dp)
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
            textAlign = TextAlign.End,
            modifier = Modifier.width(38.dp)
        )
    }
}

@Composable
private fun BandLevelRow(
    label: String,
    level: Short,
    min: Short,
    max: Short,
    accent: Color,
    onChange: (Short) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 1.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.width(102.dp)
        )
        Slider(
            value = level.toFloat(),
            onValueChange = { onChange(it.toInt().toShort()) },
            valueRange = min.toFloat()..max.toFloat(),
            colors = SliderDefaults.colors(
                thumbColor = accent,
                activeTrackColor = accent,
                inactiveTrackColor = MaterialTheme.colorScheme.surfaceContainerHighest
            ),
            modifier = Modifier.weight(1f)
        )
        Text(
            text = formatLevel(level),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.End,
            modifier = Modifier.width(34.dp)
        )
    }
}

private fun bandLabel(centerHz: Int): String = when {
    centerHz >= 1000 -> {
        val k = centerHz / 1000f
        if (k == k.toInt().toFloat()) "${k.toInt()}k" else String.format("%.1fk", k)
    }
    else -> "${centerHz}"
}

/** Draws "+3" / "-2" / "0" for a band level in dB. */
private fun formatLevel(level: Short): String {
    val value = level / 100f
    val rounded = kotlin.math.round(value).toInt()
    return if (rounded > 0) "+$rounded" else "$rounded"
}

/**
 * Vertical band fader drawn by hand: full-height track, a zero mark, an
 * accent fill from zero to the current level and a round thumb. Tap or drag
 * anywhere on the track to set the level; the whole column is the target.
 */
@Composable
private fun BandFader(
    label: String,
    value: Short,
    min: Short,
    max: Short,
    modifier: Modifier = Modifier,
    onChange: (Short) -> Unit
) {
    val accent = MaterialTheme.colorScheme.primary
    val trackColor = MaterialTheme.colorScheme.surfaceVariant
    val zeroColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
    val span = (max - min).toFloat().coerceAtLeast(1f)
    val fraction = ((value - min) / span).coerceIn(0f, 1f)
    val zeroFraction = ((0 - min) / span).coerceIn(0f, 1f)

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = formatLevel(value),
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
            color = MaterialTheme.colorScheme.onSurface,
            fontWeight = FontWeight.Medium,
            maxLines = 1
        )
        Spacer(Modifier.height(4.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(132.dp)
                .pointerInput(min, max) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        fun levelAt(y: Float): Short {
                            val h = size.height.toFloat().coerceAtLeast(1f)
                            val f = 1f - (y / h).coerceIn(0f, 1f)
                            return (min + (max - min) * f).toInt().toShort()
                        }
                        onChange(levelAt(down.position.y))
                        down.consume()
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id }
                                ?: event.changes.firstOrNull()
                            if (change == null || !change.pressed) break
                            onChange(levelAt(change.position.y))
                            change.consume()
                        }
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val trackW = 6.dp.toPx()
                val cx = size.width / 2f
                val padTop = 8.dp.toPx()
                val padBottom = 8.dp.toPx()
                val usable = (size.height - padTop - padBottom).coerceAtLeast(1f)
                val top = padTop
                val bottom = padTop + usable
                val radius = CornerRadius(trackW / 2f, trackW / 2f)

                fun yFor(frac: Float): Float = top + usable * (1f - frac)

                // Base track.
                drawRoundRect(
                    color = trackColor,
                    topLeft = Offset(cx - trackW / 2f, top),
                    size = Size(trackW, usable),
                    cornerRadius = radius
                )
                // Zero centre mark.
                val zeroY = yFor(zeroFraction)
                drawRoundRect(
                    color = zeroColor,
                    topLeft = Offset(cx - 7.dp.toPx(), zeroY - 0.75.dp.toPx()),
                    size = Size(14.dp.toPx(), 1.5.dp.toPx()),
                    cornerRadius = CornerRadius(1f, 1f)
                )
                // Filled part from zero to the current value.
                val valueY = yFor(fraction)
                val fillTop = kotlin.math.min(valueY, zeroY)
                val fillHeight = abs(valueY - zeroY).coerceAtLeast(0.5f)
                drawRoundRect(
                    color = accent,
                    topLeft = Offset(cx - trackW / 2f, fillTop),
                    size = Size(trackW, fillHeight),
                    cornerRadius = radius
                )
                // Thumb.
                drawCircle(color = accent.copy(alpha = 0.22f), radius = 11.dp.toPx(), center = Offset(cx, valueY))
                drawCircle(color = accent, radius = 6.5.dp.toPx(), center = Offset(cx, valueY))
                drawCircle(color = Color.White, radius = 2.6.dp.toPx(), center = Offset(cx, valueY))
            }
        }
        Spacer(Modifier.height(4.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            maxLines = 1
        )
    }
}
