package ir.nava.player.ui.editor

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowForward
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import ir.nava.player.audio.AudioJob
import ir.nava.player.audio.AudioTool
import ir.nava.player.audio.MixSource
import ir.nava.player.audio.OutputFormat
import ir.nava.player.audio.PcmRecorder
import ir.nava.player.audio.SupportedBitrates
import ir.nava.player.audio.estimateBytes
import ir.nava.player.data.AudioTrack
import ir.nava.player.util.formatDuration
import ir.nava.player.util.formatSize
import kotlinx.coroutines.delay
import java.io.File
import kotlin.math.roundToInt

private data class PickedAudio(val uri: Uri, val name: String, val durationMs: Long)

private data class LayerItem(
    val id: Long,
    val uri: Uri,
    val name: String,
    val durationMs: Long,
    val volume: Float = 1f,
    val offsetSec: Float = 0f
)

private val speedOptions = listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 2f)
private val ratioOptions = listOf(2f, 4f, 8f)
private val splitOptions = listOf(2, 3, 4, 5, 6)

/**
 * One focused audio tool: pick a file, adjust the tool's own controls, export.
 * Every tool shares the same source card, preview and output format card.
 */
@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun AudioToolScreen(
    tool: AudioTool,
    initialFormat: OutputFormat,
    initialBitrate: Int,
    exporting: Boolean,
    progress: Float,
    statusMessage: String?,
    exportDone: Boolean,
    exo: ExoPlayer,
    libraryTracks: List<AudioTrack>,
    initialUri: Uri?,
    initialName: String,
    initialDurationMs: Long,
    onBack: () -> Unit,
    onLoadPreview: (Uri) -> Unit,
    onExport: (AudioJob) -> Unit,
    onSaveRecording: (File) -> Unit
) {
    val context = LocalContext.current
    val cacheDir = remember { File(context.cacheDir, "audio_edit") }

    var source by remember {
        mutableStateOf(
            initialUri?.let {
                PickedAudio(it, initialName.ifBlank { "آهنگ" }, initialDurationMs)
            }
        )
    }
    var showTrackPicker by remember { mutableStateOf(false) }
    var layers by remember { mutableStateOf(listOf<LayerItem>()) }
    var nextLayerId by remember { mutableLongStateOf(1L) }
    var addingLayer by remember { mutableStateOf(false) }

    var format by remember { mutableStateOf(initialFormat) }
    var bitrate by remember { mutableIntStateOf(initialBitrate) }
    var gainDb by remember { mutableFloatStateOf(0f) }
    var fadeInSec by remember { mutableFloatStateOf(1f) }
    var fadeOutSec by remember { mutableFloatStateOf(1f) }
    var thresholdDb by remember { mutableFloatStateOf(-15f) }
    var ratio by remember { mutableFloatStateOf(4f) }
    var semitones by remember { mutableFloatStateOf(0f) }
    var speed by remember { mutableFloatStateOf(1f) }
    var keepPitch by remember { mutableStateOf(true) }
    var splitCount by remember { mutableIntStateOf(2) }
    var range by remember { mutableStateOf(0f..1f) }

    var durationMs by remember(source?.uri) { mutableLongStateOf(source?.durationMs ?: 0L) }
    var isPlaying by remember { mutableStateOf(false) }
    var position by remember { mutableLongStateOf(0L) }

    // Recording state (only used by the recorder tool).
    var recorder by remember { mutableStateOf<PcmRecorder?>(null) }
    var recording by remember { mutableStateOf(false) }
    var recStartedAt by remember { mutableLongStateOf(0L) }
    var recElapsed by remember { mutableLongStateOf(0L) }
    var recLevel by remember { mutableFloatStateOf(0f) }
    var recError by remember { mutableStateOf<String?>(null) }
    var recFile by remember { mutableStateOf<File?>(null) }

    // A song picked in the editor hub is ready to preview as soon as we open.
    LaunchedEffect(Unit) {
        source?.let { onLoadPreview(it.uri) }
    }

    fun applyPicked(uri: Uri, name: String, duration: Long) {
        if (addingLayer) {
            layers = layers + LayerItem(
                id = nextLayerId++,
                uri = uri,
                name = name,
                durationMs = duration
            )
        } else {
            source = PickedAudio(uri, name, duration)
            durationMs = duration
            layers = emptyList()
            onLoadPreview(uri)
        }
        addingLayer = false
    }

    val picker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri, Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
            val probed = probeAudio(context, uri)
            applyPicked(uri, probed.first, probed.second)
        }
    }

    fun chooseFile(asLayer: Boolean) {
        addingLayer = asLayer
        showTrackPicker = true
    }

    fun startRecording() {
        recError = null
        cacheDir.mkdirs()
        val file = File(cacheDir, "nava-rec-${System.currentTimeMillis() / 1000}.wav")
        val rec = PcmRecorder(context, file)
        if (rec.start()) {
            recorder = rec
            recFile = file
            recording = true
            recStartedAt = System.currentTimeMillis()
            recElapsed = 0L
        } else {
            recError = rec.failure?.message ?: "ضبط شروع نشد."
        }
    }

    fun stopRecording() {
        val rec = recorder
        recording = false
        rec?.stop()
        recorder = null
        val fail = rec?.failure
        val file = recFile
        if (fail != null) {
            recError = fail.message ?: "ضبط کامل نشد."
        } else if (file != null && file.exists() && file.length() > 1024L) {
            onSaveRecording(file)
            recFile = null
        } else {
            recError = "ضبط خیلی کوتاه بود و ذخیره نشد."
        }
    }

    val micPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            startRecording()
        } else {
            recError = "برای ضبط صدا، اجازهٔ دسترسی به میکروفون لازم است."
        }
    }

    fun toggleRecording() {
        if (recording) {
            stopRecording()
            return
        }
        val granted = context.checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
        if (granted) startRecording() else micPermission.launch(android.Manifest.permission.RECORD_AUDIO)
    }

    BackHandler {
        when {
            recording -> stopRecording()
            addingLayer -> addingLayer = false
            !exporting -> onBack()
            else -> Unit
        }
    }

    // Keep the preview position and the duration in sync with the player.
    LaunchedEffect(source?.uri) {
        if (source == null) return@LaunchedEffect
        while (true) {
            isPlaying = exo.isPlaying
            position = exo.currentPosition.coerceAtLeast(0L)
            val realDuration = exo.duration
            if (realDuration > 0 && realDuration != C.TIME_UNSET) durationMs = realDuration
            delay(250)
        }
    }

    LaunchedEffect(durationMs) {
        val max = durationMs.toFloat().coerceAtLeast(1f)
        range = 0f..max
    }

    LaunchedEffect(recording) {
        while (recording) {
            recElapsed = System.currentTimeMillis() - recStartedAt
            recLevel = recorder?.level ?: 0f
            delay(100)
        }
    }

    val rangeTools = tool == AudioTool.CUTTER || tool == AudioTool.REMOVE || tool == AudioTool.MUTE
    val rangeOk = !rangeTools || range.endInclusive - range.start > 500f
    val needsLayers = tool == AudioTool.MERGER || tool == AudioTool.MIXER
    val layersOk = !needsLayers || layers.isNotEmpty()
    val canExport = source != null && rangeOk && layersOk && !exporting

    val outDurationMs = when (tool) {
        AudioTool.CUTTER -> (range.endInclusive - range.start).toLong()
        AudioTool.REMOVE -> (durationMs - (range.endInclusive - range.start)).toLong().coerceAtLeast(0L)
        AudioTool.SPEED -> (durationMs / speed).toLong()
        AudioTool.SPLITTER -> (durationMs / splitCount).toLong()
        else -> durationMs
    }
    val estimatedBytes = estimateBytes(outDurationMs, format, bitrate, 44100, 2)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = { if (!exporting) onBack() }) {
                Icon(Icons.Filled.ArrowForward, contentDescription = "بازگشت")
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = tool.title,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = tool.hint,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
        ) {
            Spacer(Modifier.height(8.dp))

            if (tool == AudioTool.RECORDER) {
                RecordCard(
                    recording = recording,
                    elapsedMs = recElapsed,
                    level = recLevel,
                    onToggle = { toggleRecording() }
                )
                recError?.let { message ->
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = message,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            } else {
                SourceCard(
                    source = source,
                    prompt = "فایل صوتی را انتخاب کن",
                    onChoose = { chooseFile(false) }
                )

                if (source != null) {
                    Spacer(Modifier.height(12.dp))
                    PreviewCard(
                        playing = isPlaying,
                        positionMs = position,
                        durationMs = durationMs,
                        onToggle = {
                            if (exo.isPlaying) {
                                exo.pause()
                            } else {
                                if (exo.playbackState == Player.STATE_IDLE) exo.prepare()
                                exo.play()
                            }
                        }
                    )
                }

                Spacer(Modifier.height(12.dp))

                when (tool) {
                    AudioTool.CUTTER -> {
                        RangeCard(
                            title = "بازه‌ای که نگه داشته می‌شود",
                            hint = "دو سر نشانگر را بکش تا فقط صدای بین آن‌ها جدا شود.",
                            range = range,
                            durationMs = durationMs,
                            onChange = { range = it }
                        )
                    }

                    AudioTool.REMOVE -> {
                        RangeCard(
                            title = "بازه‌ای که حذف می‌شود",
                            hint = "بازهٔ انتخاب‌شده کامل از فایل برداشته می‌شود و دو طرفش به هم می‌چسبند.",
                            range = range,
                            durationMs = durationMs,
                            onChange = { range = it }
                        )
                    }

                    AudioTool.MUTE -> {
                        RangeCard(
                            title = "بازه‌ای که بی‌صدا می‌شود",
                            hint = "این بازه شنیده نمی‌شود ولی زمان فایل عوض نمی‌شود.",
                            range = range,
                            durationMs = durationMs,
                            onChange = { range = it }
                        )
                    }

                    AudioTool.VOLUME -> {
                        EditorCard {
                            Text(
                                text = "بلندی صدا",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Medium
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = "عدد مثبت صدا را بلندتر و عدد منفی آرام‌تر می‌کند.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(Modifier.height(8.dp))
                            LabeledSlider(
                                label = "تقویت",
                                valueText = "${if (gainDb > 0) "+" else ""}${gainDb.roundToInt()} dB",
                                value = gainDb,
                                range = -15f..15f,
                                onChange = { gainDb = it }
                            )
                        }
                    }

                    AudioTool.FADE -> {
                        EditorCard {
                            Text(
                                text = "فید ورود و خروج",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Medium
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = "شروع صدا آرام بالا می‌آید و پایانش آرام کم می‌شود.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(Modifier.height(8.dp))
                            LabeledSlider(
                                label = "فید ورود",
                                valueText = "${fadeInSec.roundToInt()} ثانیه",
                                value = fadeInSec,
                                range = 0f..10f,
                                onChange = { fadeInSec = it }
                            )
                            LabeledSlider(
                                label = "فید خروج",
                                valueText = "${fadeOutSec.roundToInt()} ثانیه",
                                value = fadeOutSec,
                                range = 0f..10f,
                                onChange = { fadeOutSec = it }
                            )
                        }
                    }

                    AudioTool.COMPRESS -> {
                        EditorCard {
                            Text(
                                text = "فشرده‌ساز",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Medium
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = "صداهای بلند را پایین می‌آورد تا بلندی فایل یکدست‌تر شود و همه‌چیز واضح شنیده شود.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(Modifier.height(8.dp))
                            LabeledSlider(
                                label = "آستانه",
                                valueText = "${thresholdDb.roundToInt()} dB",
                                value = thresholdDb,
                                range = -30f..-5f,
                                onChange = { thresholdDb = it }
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = "میزان فشرده‌سازی",
                                style = MaterialTheme.typography.bodyMedium
                            )
                            Spacer(Modifier.height(6.dp))
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                ratioOptions.forEach { option ->
                                    FilterChip(
                                        selected = ratio == option,
                                        onClick = { ratio = option },
                                        label = {
                                            Text(
                                                text = "${option.roundToInt()}:۱",
                                                maxLines = 1,
                                                softWrap = false
                                            )
                                        }
                                    )
                                }
                            }
                        }
                    }

                    AudioTool.PITCH -> {
                        EditorCard {
                            Text(
                                text = "زیر و بم صدا",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Medium
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = "صدا را زیرتر یا بم‌تر می‌کند ولی سرعت و مدت فایل تغییر نمی‌کند.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(Modifier.height(10.dp))
                            LabeledSlider(
                                label = "نیم‌پرده",
                                valueText = if (semitones > 0) "+${semitones.roundToInt()}" else "${semitones.roundToInt()}",
                                value = semitones,
                                range = -12f..12f,
                                onChange = { semitones = it }
                            )
                            Spacer(Modifier.height(4.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                TextButton(onClick = { semitones = -2f }) { Text("بم‌تر −۲") }
                                TextButton(onClick = { semitones = 0f }) { Text("عادی") }
                                TextButton(onClick = { semitones = 2f }) { Text("زیرتر +۲") }
                            }
                        }
                    }

                    AudioTool.SPEED -> {
                        EditorCard {
                            Text(
                                text = "سرعت پخش",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Medium
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = "سرعت بیشتر، فایل را کوتاه‌تر می‌کند. با گزینهٔ زیر می‌توانی زیر و بم صدا را ثابت نگه داری.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(Modifier.height(10.dp))
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                maxItemsInEachRow = 3
                            ) {
                                speedOptions.forEach { option ->
                                    FilterChip(
                                        selected = speed == option,
                                        onClick = { speed = option },
                                        label = {
                                            Text(
                                                text = formatSpeedLabel(option),
                                                maxLines = 1,
                                                softWrap = false
                                            )
                                        }
                                    )
                                }
                            }
                            Spacer(Modifier.height(10.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "زیر و بم ثابت بماند",
                                        style = MaterialTheme.typography.bodyMedium
                                    )
                                    Text(
                                        text = if (keepPitch) {
                                            "صدا طبیعی می‌ماند و فقط تندتر یا کندتر می‌شود."
                                        } else {
                                            "مثل نوار کاست، با تندتر شدن صدا زیرتر هم می‌شود."
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Switch(checked = keepPitch, onCheckedChange = { keepPitch = it })
                            }
                        }
                    }

                    AudioTool.SPLITTER -> {
                        EditorCard {
                            Text(
                                text = "تعداد بخش‌ها",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Medium
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = "فایل به بخش‌های مساوی تقسیم می‌شود و هر بخش یک فایل جدا در Music/Ava ذخیره می‌شود.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(Modifier.height(10.dp))
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                splitOptions.forEach { option ->
                                    FilterChip(
                                        selected = splitCount == option,
                                        onClick = { splitCount = option },
                                        label = {
                                            Text(
                                                text = "$option بخش",
                                                maxLines = 1,
                                                softWrap = false
                                            )
                                        }
                                    )
                                }
                            }
                        }
                    }

                    AudioTool.MERGER -> {
                        ExtraLayersCard(
                            layers = layers,
                            mixMode = false,
                            durationMs = durationMs,
                            onAdd = { chooseFile(true) },
                            onRemove = { index -> layers = layers.filterIndexed { i, _ -> i != index } },
                            onVolume = { _, _ -> },
                            onOffset = { _, _ -> }
                        )
                    }

                    AudioTool.MIXER -> {
                        ExtraLayersCard(
                            layers = layers,
                            mixMode = true,
                            durationMs = durationMs,
                            onAdd = { chooseFile(true) },
                            onRemove = { index -> layers = layers.filterIndexed { i, _ -> i != index } },
                            onVolume = { index, value ->
                                layers = layers.mapIndexed { i, item ->
                                    if (i == index) item.copy(volume = value) else item
                                }
                            },
                            onOffset = { index, value ->
                                layers = layers.mapIndexed { i, item ->
                                    if (i == index) item.copy(offsetSec = value) else item
                                }
                            }
                        )
                    }

                    AudioTool.CONVERTER -> {
                        EditorCard {
                            Text(
                                text = "تبدیل فرمت",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Medium
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = "فایل انتخاب‌شده را به قالب دلخواه با همان صدا و مدت تبدیل می‌کند.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    AudioTool.REVERSE -> {
                        EditorCard {
                            Text(
                                text = "پخش معکوس",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Medium
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = "کل صدا از انتها به ابتدا برعکس می‌شود؛ برای ساختن افکت‌های خاص یا معماهای صوتی.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    else -> Unit
                }

                Spacer(Modifier.height(12.dp))

                FormatCard(
                    format = format,
                    bitrate = bitrate,
                    onFormat = { format = it },
                    onBitrate = { bitrate = it }
                )
            }

            Spacer(Modifier.height(16.dp))
        }

        Surface(
            color = MaterialTheme.colorScheme.surface,
            shadowElevation = 14.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 12.dp)
            ) {
                if (tool == AudioTool.RECORDER) {
                    if (exporting) {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = "در حال ذخیرهٔ ضبط…",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        Text(
                            text = "ضبط با کیفیت WAV و بدون افت صدا در Music/Ava ذخیره می‌شود.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = when (tool) {
                                AudioTool.SPLITTER -> "هر بخش: ${formatDuration(outDurationMs)}"
                                else -> "خروجی: ${formatDuration(outDurationMs)}"
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "حدود ${formatSize(estimatedBytes)}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(Modifier.height(12.dp))

                    if (exporting) {
                        LinearProgressIndicator(
                            progress = { progress },
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = "در حال ساخت فایل… ${(progress * 100).toInt()}٪",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        Button(
                            onClick = {
                                val picked = source ?: return@Button
                                val baseName = picked.name.substringBeforeLast('.').ifBlank { "ava" } + "-edited"
                                val extraLayers = layers.map { layer ->
                                    MixSource(
                                        uri = layer.uri,
                                        volume = layer.volume,
                                        offsetMs = (layer.offsetSec * 1000L).toLong()
                                    )
                                }
                                val job = when (tool) {
                                    AudioTool.CUTTER -> AudioJob(
                                        tool = tool, source = picked.uri, outputDir = cacheDir,
                                        outputBaseName = baseName, format = format, bitrateKbps = bitrate,
                                        startMs = range.start.toLong(), endMs = range.endInclusive.toLong()
                                    )

                                    AudioTool.REMOVE -> AudioJob(
                                        tool = tool, source = picked.uri, outputDir = cacheDir,
                                        outputBaseName = baseName, format = format, bitrateKbps = bitrate,
                                        cutStartMs = range.start.toLong(),
                                        cutEndMs = range.endInclusive.toLong()
                                    )

                                    AudioTool.MUTE -> AudioJob(
                                        tool = tool, source = picked.uri, outputDir = cacheDir,
                                        outputBaseName = baseName, format = format, bitrateKbps = bitrate,
                                        cutStartMs = range.start.toLong(),
                                        cutEndMs = range.endInclusive.toLong()
                                    )

                                    AudioTool.VOLUME -> AudioJob(
                                        tool = tool, source = picked.uri, outputDir = cacheDir,
                                        outputBaseName = baseName, format = format, bitrateKbps = bitrate,
                                        gainDb = gainDb
                                    )

                                    AudioTool.FADE -> AudioJob(
                                        tool = tool, source = picked.uri, outputDir = cacheDir,
                                        outputBaseName = baseName, format = format, bitrateKbps = bitrate,
                                        fadeInMs = (fadeInSec * 1000f).toLong(),
                                        fadeOutMs = (fadeOutSec * 1000f).toLong()
                                    )

                                    AudioTool.COMPRESS -> AudioJob(
                                        tool = tool, source = picked.uri, outputDir = cacheDir,
                                        outputBaseName = baseName, format = format, bitrateKbps = bitrate,
                                        thresholdDb = thresholdDb, ratio = ratio
                                    )

                                    AudioTool.PITCH -> AudioJob(
                                        tool = tool, source = picked.uri, outputDir = cacheDir,
                                        outputBaseName = baseName, format = format, bitrateKbps = bitrate,
                                        pitchSemitones = semitones
                                    )

                                    AudioTool.SPEED -> AudioJob(
                                        tool = tool, source = picked.uri, outputDir = cacheDir,
                                        outputBaseName = baseName, format = format, bitrateKbps = bitrate,
                                        speed = speed, keepPitch = keepPitch
                                    )

                                    AudioTool.SPLITTER -> AudioJob(
                                        tool = tool, source = picked.uri, outputDir = cacheDir,
                                        outputBaseName = baseName, format = format, bitrateKbps = bitrate,
                                        splitCount = splitCount
                                    )

                                    AudioTool.MERGER, AudioTool.MIXER -> AudioJob(
                                        tool = tool, source = picked.uri, outputDir = cacheDir,
                                        outputBaseName = baseName, format = format, bitrateKbps = bitrate,
                                        layers = extraLayers
                                    )

                                    else -> AudioJob(
                                        tool = tool, source = picked.uri, outputDir = cacheDir,
                                        outputBaseName = baseName, format = format, bitrateKbps = bitrate
                                    )
                                }
                                onExport(job)
                            },
                            enabled = canExport,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp)
                        ) {
                            Text(
                                text = when {
                                    tool == AudioTool.SPLITTER ->
                                        "ساختن $splitCount بخش · ${format.label}"

                                    source == null -> "اول یک فایل صوتی انتخاب کن"
                                    needsLayers && layers.isEmpty() ->
                                        if (tool == AudioTool.MIXER) "حداقل یک صدای دیگر اضافه کن"
                                        else "حداقل یک فایل دیگر اضافه کن"

                                    format.lossless -> "ساختن فایل ${format.label}"
                                    else -> "ساختن فایل ${format.label} · $bitrate kbps"
                                },
                                style = MaterialTheme.typography.titleSmall
                            )
                        }
                    }
                }

                val message = statusMessage ?: if (tool == AudioTool.RECORDER) recError else null
                if (message != null) {
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = message,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (exportDone) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.error
                    )
                }
                if (exportDone) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "فایل اصلی دست‌نخورده می‌ماند و نسخهٔ جدید در کتابخانه هم دیده می‌شود.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }

    if (showTrackPicker) {
        AudioLibrarySheet(
            tracks = libraryTracks,
            title = if (addingLayer) "کدام آهنگ اضافه شود؟" else "کدام آهنگ ویرایش شود؟",
            onDismiss = {
                showTrackPicker = false
                addingLayer = false
            },
            onPick = { track ->
                showTrackPicker = false
                applyPicked(track.uri, track.title, track.durationMs)
            },
            onBrowse = {
                showTrackPicker = false
                picker.launch(arrayOf("audio/*"))
            }
        )
    }
}

/** Bottom sheet listing every song of the player library for the audio editor. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AudioLibrarySheet(
    tracks: List<AudioTrack>,
    title: String,
    onDismiss: () -> Unit,
    onPick: (AudioTrack) -> Unit,
    onBrowse: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var query by remember { mutableStateOf("") }
    val filtered = remember(tracks, query) {
        if (query.isBlank()) {
            tracks
        } else {
            tracks.filter { track ->
                track.title.contains(query, ignoreCase = true) ||
                    track.artist.contains(query, ignoreCase = true) ||
                    track.album.contains(query, ignoreCase = true)
            }
        }
    }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(bottom = 16.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp)
            )
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("جست‌وجوی آهنگ، خواننده یا آلبوم") },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp)
            )
            TextButton(
                onClick = onBrowse,
                modifier = Modifier.padding(horizontal = 8.dp)
            ) {
                Text("انتخاب فایل صوتی از حافظه")
            }
            if (filtered.isEmpty()) {
                Text(
                    text = if (tracks.isEmpty()) {
                        "آهنگی در کتابخانه پیدا نشد. اول کتابخانه را اسکن کن یا از حافظه انتخاب کن."
                    } else {
                        "آهنگی با این نام پیدا نشد."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 14.dp)
                )
            } else {
                LazyColumn(modifier = Modifier.heightIn(max = 420.dp)) {
                    items(filtered, key = { it.id }) { track ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onPick(track) }
                                .padding(horizontal = 20.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Filled.LibraryMusic,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = track.title,
                                    style = MaterialTheme.typography.bodyMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${track.artist.ifBlank { "ناشناس" }} · ${formatDuration(track.durationMs)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/* ---------------- cards ---------------- */

@Composable
private fun SourceCard(
    source: PickedAudio?,
    prompt: String,
    onChoose: () -> Unit
) {
    EditorCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Filled.MusicNote,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                if (source == null) {
                    Text(
                        text = "فایل صوتی انتخاب نشده",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        text = prompt,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    Text(
                        text = source.name,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "مدت: ${formatDuration(source.durationMs)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Spacer(Modifier.width(8.dp))
            TextButton(onClick = onChoose) {
                Text(if (source == null) "انتخاب فایل" else "تغییر فایل")
            }
        }
    }
}

@Composable
private fun PreviewCard(
    playing: Boolean,
    positionMs: Long,
    durationMs: Long,
    onToggle: () -> Unit
) {
    EditorCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(52.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer)
                    .clickable(onClick = onToggle),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (playing) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                    contentDescription = if (playing) "توقف" else "پخش",
                    tint = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }
            Spacer(Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text("پیش‌نمایش", style = MaterialTheme.typography.titleSmall)
                Text(
                    text = "${formatDuration(positionMs)} از ${formatDuration(durationMs)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun RangeCard(
    title: String,
    hint: String,
    range: ClosedFloatingPointRange<Float>,
    durationMs: Long,
    onChange: (ClosedFloatingPointRange<Float>) -> Unit
) {
    EditorCard {
        Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Medium)
        Spacer(Modifier.height(4.dp))
        Text(
            text = hint,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(6.dp))
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            RangeSlider(
                value = range,
                onValueChange = onChange,
                valueRange = 0f..(durationMs.toFloat().coerceAtLeast(1f))
            )
        }
        Row(modifier = Modifier.fillMaxWidth()) {
            Text(
                text = "شروع: ${formatDuration(range.start.toLong())}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.weight(1f))
            Text(
                text = "پایان: ${formatDuration(range.endInclusive.toLong())}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(Modifier.height(4.dp))
        Text(
            text = "مدت انتخاب‌شده: ${formatDuration((range.endInclusive - range.start).toLong())}",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.primary
        )
    }
}

@Composable
private fun ExtraLayersCard(
    layers: List<LayerItem>,
    mixMode: Boolean,
    durationMs: Long,
    onAdd: () -> Unit,
    onRemove: (Int) -> Unit,
    onVolume: (Int, Float) -> Unit,
    onOffset: (Int, Float) -> Unit
) {
    EditorCard {
        Text(
            text = if (mixMode) "صداهای اضافه" else "فایل‌های بعدی",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Medium
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = if (mixMode) {
                "هر صدا را با حجم و زمان شروع دلخواه روی صدای اصلی می‌اندازیم."
            } else {
                "فایل‌ها به همین ترتیب پشت سر هم چسبانده می‌شوند."
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(8.dp))

        if (layers.isEmpty()) {
            Text(
                text = "هنوز فایلی اضافه نشده است.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(4.dp))
        }

        val maxOffset = (durationMs / 1000f).coerceIn(10f, 300f)
        layers.forEachIndexed { index, layer ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "${index + 1}.",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.width(22.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = layer.name,
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = formatDuration(layer.durationMs),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(onClick = { onRemove(index) }) {
                    Icon(Icons.Filled.Close, contentDescription = "حذف")
                }
            }
            if (mixMode) {
                LabeledSlider(
                    label = "حجم صدا",
                    valueText = "${(layer.volume * 100).roundToInt()}٪",
                    value = layer.volume,
                    range = 0f..2f,
                    onChange = { onVolume(index, it) }
                )
                LabeledSlider(
                    label = "شروع در",
                    valueText = "${layer.offsetSec.roundToInt()} ثانیه",
                    value = layer.offsetSec,
                    range = 0f..maxOffset,
                    onChange = { onOffset(index, it) }
                )
            }
            if (index < layers.lastIndex) {
                Spacer(Modifier.height(4.dp))
            }
        }

        Spacer(Modifier.height(6.dp))
        TextButton(onClick = onAdd) {
            Icon(Icons.Filled.Add, contentDescription = null)
            Spacer(Modifier.width(6.dp))
            Text(if (mixMode) "افزودن صدای دیگر" else "افزودن فایل بعدی")
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FormatCard(
    format: OutputFormat,
    bitrate: Int,
    onFormat: (OutputFormat) -> Unit,
    onBitrate: (Int) -> Unit
) {
    EditorCard {
        Text(
            text = "فرمت خروجی",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Medium
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = "MP3 برای اشتراک‌گذاری سریع، M4A کوچک‌تر و با کیفیت خوب، WAV بدون افت کیفیت.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(10.dp))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutputFormat.entries.forEach { option ->
                FilterChip(
                    selected = format == option,
                    onClick = { onFormat(option) },
                    label = { Text(option.label, maxLines = 1, softWrap = false) }
                )
            }
        }

        Spacer(Modifier.height(12.dp))
        if (format.lossless) {
            Text(
                text = "WAV فشرده نمی‌شود و بیت‌ریت ندارد؛ بهترین کیفیت را دارد.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            Text(
                text = "کیفیت (بیت‌ریت)",
                style = MaterialTheme.typography.bodyMedium
            )
            Spacer(Modifier.height(6.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                maxItemsInEachRow = 3
            ) {
                SupportedBitrates.forEach { option ->
                    FilterChip(
                        selected = bitrate == option,
                        onClick = { onBitrate(option) },
                        label = {
                            Text(
                                text = when (option) {
                                    128 -> "۱۲۸ kbps"
                                    192 -> "۱۹۲ kbps"
                                    else -> "۳۲۰ kbps"
                                },
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
            Text(
                text = when (bitrate) {
                    128 -> "۱۲۸ کیلوبیت: حجم کم، مناسب ارسال در پیام‌رسان."
                    192 -> "۱۹۲ کیلوبیت: تعادل خوب بین حجم و کیفیت."
                    else -> "۳۲۰ کیلوبیت: بالاترین کیفیت MP3، حجم بیشتر."
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (format == OutputFormat.MP3) {
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "تبدیل به MP3 روی خود گوشی انجام می‌شود و کمی زمان می‌برد؛ تا پایان، برنامه را باز نگه دار.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun RecordCard(
    recording: Boolean,
    elapsedMs: Long,
    level: Float,
    onToggle: () -> Unit
) {
    EditorCard {
        Text(
            text = "ضبط با میکروفون",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Medium
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = "دکمه را بزن و صدا را ضبط کن. برای تمام کردن، دوباره همان دکمه را بزن.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(18.dp))
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .size(84.dp)
                    .clip(CircleShape)
                    .background(
                        if (recording) MaterialTheme.colorScheme.error
                        else MaterialTheme.colorScheme.primary
                    )
                    .clickable(onClick = onToggle),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (recording) Icons.Filled.Stop else Icons.Filled.Mic,
                    contentDescription = if (recording) "پایان ضبط" else "شروع ضبط",
                    tint = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.size(36.dp)
                )
            }
            Spacer(Modifier.height(12.dp))
            Text(
                text = if (recording) "در حال ضبط… ${formatDuration(elapsedMs)}"
                else "برای شروع ضبط بزن",
                style = MaterialTheme.typography.bodyMedium
            )
            if (recording) {
                Spacer(Modifier.height(12.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(10.dp)
                        .clip(RoundedCornerShape(50))
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(level.coerceIn(0.03f, 1f))
                            .height(10.dp)
                            .background(MaterialTheme.colorScheme.error)
                    )
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "بلندی صدا",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Spacer(Modifier.height(10.dp))
    }
}

@Composable
private fun EditorCard(content: @Composable () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .padding(16.dp)
    ) {
        content()
    }
}

@Composable
private fun LabeledSlider(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onChange: (Float) -> Unit
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.width(76.dp)
        )
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            Slider(
                value = value.coerceIn(range.start, range.endInclusive),
                onValueChange = onChange,
                valueRange = range,
                modifier = Modifier.weight(1f)
            )
        }
        Spacer(Modifier.width(8.dp))
        Text(
            text = valueText,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(64.dp)
        )
    }
}

/** Persian label for a playback speed chip. */
private fun formatSpeedLabel(speed: Float): String = when (speed) {
    0.5f -> "۰٫۵×"
    0.75f -> "۰٫۷۵×"
    1f -> "عادی"
    1.25f -> "۱٫۲۵×"
    1.5f -> "۱٫۵×"
    2f -> "۲×"
    else -> "${speed}×"
}

/** Reads a display name and duration for a file picked through the system picker. */
private fun probeAudio(context: Context, uri: Uri): Pair<String, Long> {
    var name = "آهنگ"
    var duration = 0L
    runCatching {
        context.contentResolver
            .query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val value = cursor.getString(0)
                    if (!value.isNullOrBlank()) name = value
                }
            }
    }
    runCatching {
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(context, uri)
            duration = retriever
                .extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull() ?: 0L
        } finally {
            runCatching { retriever.release() }
        }
    }
    return name to duration
}
