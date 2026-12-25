package ir.nava.player.ui.editor

import android.content.Context
import android.content.Intent
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.filled.ArrowForward
import androidx.compose.material.icons.filled.CallSplit
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.FastRewind
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PlaylistAdd
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material.icons.filled.Tag
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.VolumeOff
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material.icons.filled.Waves
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import ir.nava.player.audio.AudioTool
import ir.nava.player.data.AudioTrack
import ir.nava.player.data.VideoItem
import ir.nava.player.ui.LibraryViewModel
import ir.nava.player.ui.components.SettingsNavRow
import ir.nava.player.ui.components.TagEditorSheet
import ir.nava.player.util.formatDuration

/** Icon shown for each audio tool; mirrors the classic music-editor layout. */
private fun AudioTool.icon(): ImageVector = when (this) {
    AudioTool.CONVERTER -> Icons.Filled.SwapHoriz
    AudioTool.MERGER -> Icons.Filled.PlaylistAdd
    AudioTool.CUTTER -> Icons.Filled.ContentCut
    AudioTool.TAG -> Icons.Filled.Tag
    AudioTool.MIXER -> Icons.Filled.Tune
    AudioTool.RECORDER -> Icons.Filled.Mic
    AudioTool.REVERSE -> Icons.Filled.FastRewind
    AudioTool.SPLITTER -> Icons.Filled.CallSplit
    AudioTool.REMOVE -> Icons.Filled.DeleteSweep
    AudioTool.MUTE -> Icons.Filled.VolumeOff
    AudioTool.VOLUME -> Icons.Filled.VolumeUp
    AudioTool.FADE -> Icons.Filled.Waves
    AudioTool.COMPRESS -> Icons.Filled.GraphicEq
    AudioTool.PITCH -> Icons.Filled.SwapVert
    AudioTool.SPEED -> Icons.Filled.Speed
}

/** Short label under the round buttons, in the same order as the screenshot. */
private fun AudioTool.shortLabel(): String = when (this) {
    AudioTool.CONVERTER -> "تبدیل فرمت"
    AudioTool.MERGER -> "ادغام"
    AudioTool.CUTTER -> "برش"
    AudioTool.TAG -> "ویرایش تگ"
    AudioTool.MIXER -> "میکس"
    AudioTool.RECORDER -> "ضبط صدا"
    AudioTool.REVERSE -> "معکوس"
    AudioTool.SPLITTER -> "تقسیم"
    AudioTool.REMOVE -> "حذف بخش"
    AudioTool.MUTE -> "بی‌صدا کردن بخش"
    AudioTool.VOLUME -> "تقویت صدا"
    AudioTool.FADE -> "فید"
    AudioTool.COMPRESS -> "فشرده‌ساز"
    AudioTool.PITCH -> "زیر و بم"
    AudioTool.SPEED -> "سرعت"
}

/**
 * The dedicated editor section. The home view has two clearly separate
 * entries: «ویرایش آهنگ» (every song of the player library plus the audio
 * tools) and «ویرایش ویدیو» (every video of the library). They never mix.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditorHubScreen(
    library: LibraryViewModel,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val tracks by library.tracks.collectAsState()
    val videos by library.videos.collectAsState()

    /** 0 = home, 1 = audio editor. Video editing opens its own screen. */
    var section by remember { mutableStateOf(0) }
    var selectedTrack by remember { mutableStateOf<AudioTrack?>(null) }
    var trackPicker by remember { mutableStateOf(false) }
    var pendingTool by remember { mutableStateOf<AudioTool?>(null) }
    var tagTarget by remember { mutableStateOf<AudioTrack?>(null) }
    var videoPicker by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        if (tracks.isEmpty() || videos.isEmpty()) library.refresh()
    }

    val audioLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        library.refresh()
    }

    val videoEditorLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        library.refresh()
    }

    val videoFilePicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri, Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
            val probed = probeVideo(context, uri)
            runCatching {
                videoEditorLauncher.launch(
                    VideoEditorActivity.intent(context, uri, probed.first, probed.second)
                )
            }
        }
    }

    fun openTool(tool: AudioTool) {
        val track = selectedTrack
        if (tool == AudioTool.TAG && track != null) {
            tagTarget = track
        } else if (track == null) {
            pendingTool = tool
            trackPicker = true
        } else {
            audioLauncher.launch(EditorActivity.toolIntent(context, tool, track))
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .navigationBarsPadding()
            .padding(bottom = 28.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp)
                .padding(top = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = {
                if (section == 1) section = 0 else onBack()
            }) {
                Icon(Icons.Filled.ArrowForward, contentDescription = "بازگشت")
            }
            Column {
                Text(
                    text = if (section == 0) "ویرایشگر" else "ویرایش آهنگ",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = if (section == 0) {
                        "ویرایش آهنگ و ویدیو، جدا از هم و همه روی خود گوشی"
                    } else {
                        "آهنگ‌های پلیر، ابزارهای ویرایش و خروجی در Music/Ava"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        Spacer(Modifier.height(10.dp))

        if (section == 0) {
            Column(modifier = Modifier.padding(horizontal = 20.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .background(MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.5f))
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Filled.Tune,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = "یکی از دو بخش را انتخاب کن: ویرایش آهنگ (متن، صدا و ابزارهای موسیقی) یا ویرایش ویدیو (تصویر، کیفیت، متن و آهنگ). فایل اصلی دست‌نخورده می‌ماند.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Spacer(Modifier.height(18.dp))
                HubCard {
                    SettingsNavRow(
                        icon = Icons.Filled.MusicNote,
                        title = "ویرایش آهنگ",
                        subtitle = "همهٔ آهنگ‌های پلیر؛ برش، میکس، تبدیل، تگ و ۱۵ ابزار صوتی",
                        onClick = { section = 1 }
                    )
                }
                Spacer(Modifier.height(12.dp))
                HubCard {
                    SettingsNavRow(
                        icon = Icons.Filled.Movie,
                        title = "ویرایش ویدیو",
                        subtitle = "کیفیت ۴۸۰p تا ۴K، نسبت تصویر، متن و برچسب کشیدنی، عکس اول و آهنگ از پلیر",
                        onClick = { videoPicker = true }
                    )
                }
                Spacer(Modifier.height(10.dp))
                Text(
                    text = "ویرایش ویدیو بخش جدای خودش را دارد و هیچ ابزار ویدیویی داخل بخش آهنگ نیست.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            Column(modifier = Modifier.padding(horizontal = 20.dp)) {
                val track = selectedTrack
                if (track == null) {
                    Text(
                        text = "آهنگ موردنظر را از کتابخانهٔ پلیر انتخاب کن",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "همهٔ آهنگ‌های گوشی این‌جاست؛ یا مستقیم روی هر ابزار بزن تا آهنگ را همان‌جا انتخاب کنی.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    HubCard {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Filled.MusicNote,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = track.title,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Bold,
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
                            TextButton(onClick = { selectedTrack = null }) {
                                Text("تغییر آهنگ")
                            }
                        }
                    }
                }

                Spacer(Modifier.height(14.dp))
                Text(
                    text = "ابزارهای ویرایش آهنگ",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = if (track == null) {
                        "روی هر ابزار بزن؛ اول آهنگ را انتخاب می‌کنی و بعد ابزار باز می‌شود."
                    } else {
                        "روی هر ابزار بزن تا روی همین آهنگ باز شود."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(14.dp))
                val tools = AudioTool.entries
                tools.chunked(3).forEach { rowTools ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        rowTools.forEach { tool ->
                            ToolTile(
                                tool = tool,
                                modifier = Modifier.weight(1f),
                                onClick = { openTool(tool) }
                            )
                        }
                        repeat(3 - rowTools.size) {
                            Spacer(Modifier.weight(1f))
                        }
                    }
                    Spacer(Modifier.height(16.dp))
                }

                Spacer(Modifier.height(4.dp))
                Text(
                    text = "همهٔ آهنگ‌های پلیر (${tracks.size})",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.height(8.dp))
                AudioLibraryList(
                    tracks = tracks,
                    selected = selectedTrack,
                    onPick = { selectedTrack = it }
                )
            }
        }
    }

    if (trackPicker) {
        TrackPickerSheet(
            tracks = tracks,
            title = if (pendingTool != null) {
                "آهنگ را انتخاب کن تا «${pendingTool?.shortLabel() ?: "ابزار"}» باز شود"
            } else {
                "کدام آهنگ ویرایش شود؟"
            },
            onDismiss = {
                trackPicker = false
                pendingTool = null
            },
            onPick = { track ->
                trackPicker = false
                val tool = pendingTool
                pendingTool = null
                if (tool == null) {
                    selectedTrack = track
                } else if (tool == AudioTool.TAG) {
                    selectedTrack = track
                    tagTarget = track
                } else {
                    audioLauncher.launch(EditorActivity.toolIntent(context, tool, track))
                }
            }
        )
    }

    tagTarget?.let { track ->
        TagEditorSheet(
            tracks = listOf(track),
            library = library,
            onDismiss = { tagTarget = null }
        )
    }

    if (videoPicker) {
        VideoPickerSheet(
            videos = videos,
            onDismiss = { videoPicker = false },
            onPick = { video ->
                videoPicker = false
                runCatching {
                    videoEditorLauncher.launch(
                        VideoEditorActivity.intent(
                            context, video.uri, video.title, video.durationMs
                        )
                    )
                }
            },
            onBrowse = {
                videoPicker = false
                videoFilePicker.launch(arrayOf("video/*"))
            }
        )
    }
}

/** Searchable inline list of every song of the player library. */
@Composable
private fun AudioLibraryList(
    tracks: List<AudioTrack>,
    selected: AudioTrack?,
    onPick: (AudioTrack) -> Unit
) {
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
    OutlinedTextField(
        value = query,
        onValueChange = { query = it },
        placeholder = { Text("جست‌وجوی آهنگ، خواننده یا آلبوم") },
        singleLine = true,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth()
    )
    Spacer(Modifier.height(8.dp))
    if (filtered.isEmpty()) {
        Text(
            text = if (tracks.isEmpty()) {
                "آهنگی در کتابخانه پیدا نشد. کتابخانه را اسکن کن."
            } else {
                "آهنگی با این نام پیدا نشد."
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(vertical = 12.dp)
        )
    } else {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(MaterialTheme.colorScheme.surface)
                .heightIn(max = 420.dp)
        ) {
            LazyColumn(modifier = Modifier.heightIn(max = 420.dp)) {
                items(filtered, key = { it.id }) { track ->
                    val isSelected = selected?.id == track.id
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onPick(track) }
                            .background(
                                if (isSelected) {
                                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                                } else {
                                    Color.Transparent
                                }
                            )
                            .padding(horizontal = 14.dp, vertical = 12.dp),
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

/** A plain rounded card used for the editor shortcuts. */
@Composable
private fun HubCard(content: @Composable () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(MaterialTheme.colorScheme.surface)
            .padding(horizontal = 14.dp, vertical = 6.dp)
    ) {
        content()
    }
}

@Composable
private fun ToolTile(
    tool: AudioTool,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp, horizontal = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .size(62.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceContainerHigh),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = tool.icon(),
                contentDescription = tool.title,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(30.dp)
            )
        }
        Spacer(Modifier.height(7.dp))
        Text(
            text = tool.shortLabel(),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TrackPickerSheet(
    tracks: List<AudioTrack>,
    title: String,
    onDismiss: () -> Unit,
    onPick: (AudioTrack) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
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
            if (tracks.isEmpty()) {
                Text(
                    text = "آهنگی در کتابخانه پیدا نشد. اول اسکن کتابخانه را انجام بده.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 14.dp)
                )
            } else {
                LazyColumn(modifier = Modifier.heightIn(max = 460.dp)) {
                    items(tracks, key = { it.id }) { track ->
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun VideoPickerSheet(
    videos: List<VideoItem>,
    onDismiss: () -> Unit,
    onPick: (VideoItem) -> Unit,
    onBrowse: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(bottom = 16.dp)
        ) {
            Text(
                text = "کدام ویدیو ویرایش شود؟",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp)
            )
            Column(modifier = Modifier.padding(horizontal = 12.dp)) {
                HubCard {
                    SettingsNavRow(
                        icon = Icons.Filled.Movie,
                        title = "انتخاب فایل از حافظه",
                        subtitle = "هر ویدیویی که در کتابخانه نیست",
                        onClick = onBrowse
                    )
                }
            }
            if (videos.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                LazyColumn(modifier = Modifier.heightIn(max = 380.dp)) {
                    items(videos, key = { it.id }) { video ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onPick(video) }
                                .padding(horizontal = 20.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Movie,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = video.title,
                                    style = MaterialTheme.typography.bodyMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = formatDuration(video.durationMs),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Reads a display name and duration for a file picked through the system picker. */
private fun probeVideo(context: Context, uri: Uri): Pair<String, Long> {
    var title = "ویدیو"
    var duration = 0L
    runCatching {
        context.contentResolver
            .query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val name = cursor.getString(0)
                    if (!name.isNullOrBlank()) {
                        title = name.substringBeforeLast('.').ifBlank { name }
                    }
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
    return title to duration
}
