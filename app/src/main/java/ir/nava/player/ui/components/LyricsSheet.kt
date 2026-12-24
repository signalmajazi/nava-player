package ir.nava.player.ui.components

import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material.icons.filled.Translate
import kotlinx.coroutines.launch
import ir.nava.player.data.LibraryStore
import ir.nava.player.ai.AiTranslator
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.Lyrics
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import ir.nava.player.data.AudioTrack
import ir.nava.player.playback.PlayerViewModel
import ir.nava.player.ui.LibraryViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/**
 * Lyrics sheet. Shows the user's own text if there is one, otherwise the
 * lyrics embedded in the file. From here the text can be written, edited,
 * imported from an .lrc/.txt file, copied or removed again.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LyricsHost(
    track: AudioTrack,
    library: LibraryViewModel,
    player: PlayerViewModel? = null,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var loading by remember { mutableStateOf(true) }
    var custom by remember(track.id) { mutableStateOf(library.lyricsFor(track)) }
    var translation by remember(track.id) { mutableStateOf(library.translatedLyricsFor(track)) }
    var embedded by remember(track.id) { mutableStateOf<String?>(null) }
    var editing by remember { mutableStateOf(false) }
    var draft by remember { mutableStateOf("") }
    var confirmDelete by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val store = remember { LibraryStore(context) }
    var tts by remember { mutableStateOf<android.speech.tts.TextToSpeech?>(null) }
    var ttsReady by remember { mutableStateOf(false) }

    androidx.compose.runtime.DisposableEffect(Unit) {
        val engine = android.speech.tts.TextToSpeech(context) { status ->
            ttsReady = status == android.speech.tts.TextToSpeech.SUCCESS
        }
        tts = engine
        onDispose {
            runCatching { engine.stop(); engine.shutdown() }
            tts = null
            ttsReady = false
        }
    }

    val shown = custom ?: embedded
    val lines = remember(shown) { shown?.let { parseLyrics(it) }.orEmpty() }
    val synced = lines.any { it.timeMs != null }
    // Translation lines sit under the matching original line, so both stay
    // readable at the same time.
    val translatedLines = remember(translation) {
        translation?.let { text -> parseLyrics(text).map { it.text } }.orEmpty()
    }

    // Position of the song that is actually playing, for LRC highlighting.
    var position by remember { mutableLongStateOf(0L) }
    val isCurrent = player?.state?.value?.mediaId == track.id.toString()
    LaunchedEffect(synced, isCurrent) {
        if (!synced || !isCurrent) return@LaunchedEffect
        while (true) {
            position = player?.currentPosition() ?: 0L
            delay(400)
        }
    }
    val activeIndex = remember(lines, position, synced) {
        if (!synced) -1 else activeLyricIndex(lines, position)
    }

    LaunchedEffect(track.id) {
        loading = true
        embedded = withContext(Dispatchers.IO) { LyricsReader.read(context, track.uri) }
        loading = false
    }

    val importer = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val text = runCatching {
            context.contentResolver.openInputStream(uri)?.use {
                it.readBytes().toString(Charsets.UTF_8)
            }
        }.getOrNull()
        if (text.isNullOrBlank()) {
            message = "خواندن فایل ممکن نشد"
        } else {
            library.saveLyrics(track.id, text)
            library.saveTranslatedLyrics(track.id, null)
            custom = library.lyricsFor(track)
            translation = null
            message = "متن از فایل اضافه شد"
        }
    }

    fun openEditor(initial: String) {
        draft = initial
        editing = true
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.Lyrics,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "متن آهنگ",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "${track.title} · ${track.artist}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                }
                Text(
                    text = if (custom != null) "متن خودت" else "از فایل",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            Spacer(Modifier.height(12.dp))

            // Actions
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                LyricAction(
                    icon = Icons.Filled.Edit,
                    label = if (shown == null) "نوشتن" else "ویرایش",
                    modifier = Modifier.weight(1f),
                    onClick = { openEditor(shown.orEmpty()) }
                )
                LyricAction(
                    icon = Icons.Filled.FileOpen,
                    label = "از فایل",
                    modifier = Modifier.weight(1f),
                    onClick = { importer.launch(arrayOf("text/plain", "*/*")) }
                )
                LyricAction(
                    icon = Icons.Filled.CloudDownload,
                    label = "از اینترنت",
                    enabled = !busy,
                    modifier = Modifier.weight(1f),
                    onClick = {
                        busy = true
                        message = "در حال جست‌وجوی متن…"
                        scope.launch {
                            val result = runCatching {
                                ir.nava.player.data.OnlineLyrics.fetch(
                                    title = track.title,
                                    artist = track.artist,
                                    album = track.album,
                                    durationMs = track.durationMs
                                )
                            }
                            busy = false
                            result.onSuccess { found ->
                                if (found == null) {
                                    message = "متنی برای این آهنگ در اینترنت پیدا نشد"
                                } else {
                                    library.saveLyrics(track.id, found.text)
                                    library.saveTranslatedLyrics(track.id, null)
                                    custom = library.lyricsFor(track)
                                    translation = null
                                    message = if (found.synced) {
                                        "متن هم‌خوان از ${found.source} اضافه شد"
                                    } else {
                                        "متن از ${found.source} اضافه شد (بدون زمان‌بندی هم‌خوانی)"
                                    }
                                }
                            }.onFailure { message = "جست‌وجوی متن ناموفق بود" }
                        }
                    }
                )
            }
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                LyricAction(
                    icon = Icons.Filled.ContentCopy,
                    label = "کپی",
                    enabled = !shown.isNullOrBlank(),
                    modifier = Modifier.weight(1f),
                    onClick = {
                        clipboard.setText(AnnotatedString(shown.orEmpty()))
                        message = "متن کپی شد"
                    }
                )
                LyricAction(
                    icon = Icons.Filled.Translate,
                    label = "ترجمه",
                    enabled = !shown.isNullOrBlank() && !busy,
                    modifier = Modifier.weight(1f),
                    onClick = {
                        if (!translation.isNullOrBlank()) {
                            message = "ترجمهٔ ذخیره‌شده زیر متن اصلی نشان داده می‌شود"
                            return@LyricAction
                        }
                        if (!AiTranslator.isConfigured(context)) {
                            message = "کلید هوش مصنوعی را در تنظیمات بگذار"
                            return@LyricAction
                        }
                        busy = true
                        message = "در حال ترجمه…"
                        scope.launch {
                            val result = runCatching {
                                AiTranslator.translateText(context, shown.orEmpty(), store.aiTargetLanguage)
                            }
                            busy = false
                            result.onSuccess { translated ->
                                library.saveTranslatedLyrics(track.id, translated)
                                translation = library.translatedLyricsFor(track)
                                message = "ترجمه زیر متن اصلی نشان داده می‌شود"
                            }.onFailure { message = it.message ?: "ترجمه ناموفق بود" }
                        }
                    }
                )
                LyricAction(
                    icon = Icons.Filled.VolumeUp,
                    label = "دوبله",
                    enabled = !shown.isNullOrBlank() && !busy,
                    modifier = Modifier.weight(1f),
                    onClick = {
                        if (!AiTranslator.isConfigured(context)) {
                            message = "کلید هوش مصنوعی را در تنظیمات بگذار"
                            return@LyricAction
                        }
                        busy = true
                        message = "در حال آماده‌سازی دوبله…"
                        scope.launch {
                            val result = runCatching {
                                if (!translation.isNullOrBlank() && shown != null) translation!!
                                else AiTranslator.translateText(context, shown.orEmpty(), store.aiTargetLanguage)
                            }
                            busy = false
                            result.onSuccess { translated ->
                                val engine = tts
                                if (engine == null || !ttsReady) {
                                    message = "موتور خواندن متن روی این گوشی نیست"
                                } else {
                                    runCatching {
                                        engine.language = java.util.Locale.forLanguageTag("fa-IR")
                                        engine.speak(
                                            translated.take(3000),
                                            android.speech.tts.TextToSpeech.QUEUE_FLUSH,
                                            null,
                                            "nava_dub"
                                        )
                                    }
                                    message = "دوبله پخش می‌شود"
                                }
                            }.onFailure { message = it.message ?: "دوبله ناموفق بود" }
                        }
                    }
                )
                LyricAction(
                    icon = Icons.Filled.Delete,
                    label = "حذف متن من",
                    enabled = custom != null,
                    danger = true,
                    modifier = Modifier.weight(1f),
                    onClick = { confirmDelete = true }
                )
            }

            if (message != null) {
                Spacer(Modifier.height(8.dp))
                Text(
                    text = message!!,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            Spacer(Modifier.height(12.dp))

            when {
                loading -> Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(140.dp),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator()
                }

                lines.isEmpty() -> Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(MaterialTheme.colorScheme.surface)
                        .padding(18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Lyrics,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "این آهنگ متن ندارد",
                        style = MaterialTheme.typography.titleSmall
                    )
                    Text(
                        text = "با دکمهٔ «نوشتن متن» می‌توانی متن را خودت بنویسی، یا فایل .lrc یا .txt را اضافه کنی.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                }

                else -> Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 430.dp)
                        .verticalScroll(rememberScrollState())
                        .clip(RoundedCornerShape(18.dp))
                        .background(MaterialTheme.colorScheme.surface)
                        .padding(18.dp)
                ) {
                    Column {
                        lines.forEachIndexed { index, line ->
                            val active = synced && index == activeIndex
                            Text(
                                text = line.text.ifBlank { " " },
                                style = MaterialTheme.typography.bodyLarge,
                                color = when {
                                    active -> MaterialTheme.colorScheme.primary
                                    synced -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f)
                                    else -> MaterialTheme.colorScheme.onSurface
                                },
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
                                modifier = Modifier.padding(top = if (synced) 4.dp else 2.dp)
                            )
                            val translated = translatedLines.getOrNull(index).orEmpty()
                            if (translated.isNotBlank()) {
                                Text(
                                    text = translated,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = if (active) MaterialTheme.colorScheme.primary.copy(alpha = 0.85f)
                                    else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(bottom = if (synced) 4.dp else 2.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (editing) {
        AlertDialog(
            onDismissRequest = { editing = false },
            title = { Text(if (custom == null) "نوشتن متن آهنگ" else "ویرایش متن آهنگ") },
            text = {
                Column {
                    Text(
                        text = "متن را این‌جا بنویس. برای هم‌خوانی خودکار، هر خط را با زمان شروع مثل [01:23.45] آغاز کن.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = draft,
                        onValueChange = { draft = it },
                        placeholder = { Text("متن آهنگ…") },
                        minLines = 8,
                        maxLines = 14,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    library.saveLyrics(track.id, draft)
                    library.saveTranslatedLyrics(track.id, null)
                    custom = library.lyricsFor(track)
                    translation = null
                    editing = false
                    message = if (draft.isBlank()) "متن حذف شد" else "متن ذخیره شد"
                }) { Text("ذخیره") }
            },
            dismissButton = {
                TextButton(onClick = { editing = false }) { Text("انصراف") }
            }
        )
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("متن حذف شود؟") },
            text = {
                Text(
                    "متنی که خودت نوشتی پاک می‌شود. اگر آهنگ متن داخلی داشته باشد، دوباره همان نشان داده می‌شود.",
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    library.saveLyrics(track.id, null)
                    custom = null
                    translation = null
                    confirmDelete = false
                    message = "متن خودت حذف شد"
                }) { Text("حذف", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) { Text("انصراف") }
            }
        )
    }
}

@Composable
private fun LyricAction(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    danger: Boolean = false,
    onClick: () -> Unit
) {
    val tint = when {
        !enabled -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
        danger -> MaterialTheme.colorScheme.error
        else -> MaterialTheme.colorScheme.primary
    }
    Row(
        modifier = modifier
            .height(42.dp)
            .clip(RoundedCornerShape(13.dp))
            .background(tint.copy(alpha = 0.10f))
            .clickable(enabled = enabled) { onClick() },
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(17.dp)
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = tint
        )
    }
}
