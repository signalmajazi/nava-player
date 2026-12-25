package ir.nava.player.ui.components

import android.app.Activity
import android.content.ContentValues
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.Bookmarks
import androidx.compose.material.icons.filled.Lyrics
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.PlaylistAdd
import androidx.compose.material.icons.filled.QueueMusic
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RemoveCircleOutline
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import ir.nava.player.data.AudioTrack
import ir.nava.player.playback.PlayerViewModel
import ir.nava.player.ui.LibraryViewModel

private enum class SheetMode { MENU, PLAYLISTS }

/**
 * The player's overflow menu: everything MIUI-style players offer —
 * queue actions, playlists, sleep timer, speed, tag editing and sharing.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlayerOptionsSheet(
    track: AudioTrack?,
    player: PlayerViewModel,
    library: LibraryViewModel,
    onDismiss: () -> Unit,
    onOpenSpeed: () -> Unit,
    onOpenSleep: () -> Unit,
    onOpenEq: () -> Unit,
    onOpenQueue: () -> Unit,
    onOpenRoom: (String) -> Unit = {}
) {
    val context = LocalContext.current
    val resolver = context.contentResolver
    val favorites by library.favorites.collectAsState()
    val playlists by library.playlists.collectAsState()

    var mode by remember { mutableStateOf(SheetMode.MENU) }
    var showEditInfo by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var coverVersion by remember { mutableStateOf(0) }
    var showLyrics by remember { mutableStateOf(false) }
    var showMarks by remember { mutableStateOf(false) }
    var showAb by remember { mutableStateOf(false) }
    var showShare by remember { mutableStateOf(false) }
    var marksVersion by remember { mutableStateOf(0) }

    val deleteMedia = rememberMediaDeleter { removed ->
        if (removed) {
            message = "فایل از گوشی حذف شد."
            library.refresh()
        } else {
            message = "حذف انجام نشد."
        }
    }
    var pendingValues by remember { mutableStateOf<ContentValues?>(null) }
    var pendingUri by remember { mutableStateOf<Uri?>(null) }

    val coverPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        val current = track ?: return@rememberLauncherForActivityResult
        if (uri != null) {
            library.setCustomArtwork(current.id, uri)
            coverVersion++
            message = "جلد آلبوم تغییر کرد."
        }
    }

    val writeLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val uri = pendingUri
            val values = pendingValues
            if (uri != null && values != null) {
                runCatching { resolver.update(uri, values, null, null) }
                    .onSuccess {
                        message = "اطلاعات آهنگ ذخیره شد."
                        library.refresh()
                    }
                    .onFailure { message = "ذخیره نشد؛ فایل قابل تغییر نیست." }
            }
        } else {
            message = "اجازهٔ تغییر فایل داده نشد."
        }
        pendingUri = null
        pendingValues = null
    }

    fun saveInfo(values: ContentValues, uri: Uri) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val request = MediaStore.createWriteRequest(resolver, listOf(uri))
            pendingValues = values
            pendingUri = uri
            writeLauncher.launch(IntentSenderRequest.Builder(request.intentSender).build())
        } else {
            runCatching { resolver.update(uri, values, null, null) }
                .onSuccess {
                    message = "اطلاعات آهنگ ذخیره شد."
                    library.refresh()
                }
                .onFailure { message = "ذخیره نشد؛ فایل قابل تغییر نیست." }
        }
    }

    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 32.dp)
        ) {
            if (mode == SheetMode.PLAYLISTS) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "افزودن به فهرست پخش",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = "بازگشت",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { mode = SheetMode.MENU }
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
                Spacer(Modifier.height(8.dp))
                if (playlists.isEmpty()) {
                    Text(
                        text = "هنوز پلی‌لیستی نساخته‌ای. از صفحهٔ خانه یکی بساز.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                playlists.forEach { playlist ->
                    val contains = track != null && playlist.trackIds.contains(track.id)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable {
                                val current = track ?: return@clickable
                                if (contains) {
                                    library.removeFromPlaylist(playlist.name, current.id)
                                } else {
                                    library.addToPlaylist(playlist.name, current.id)
                                }
                            }
                            .padding(vertical = 12.dp, horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .clip(RoundedCornerShape(9.dp))
                                .background(
                                    if (contains) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.surfaceContainerHighest
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (contains) Icons.Filled.Check
                                else Icons.Filled.PlaylistAdd,
                                contentDescription = null,
                                tint = if (contains) MaterialTheme.colorScheme.onPrimary
                                else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Text(
                            text = playlist.name,
                            style = MaterialTheme.typography.bodyLarge,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = "${playlist.trackIds.size} آهنگ",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                if (message != null) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = message!!,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                return@Column
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                AlbumArt(track?.artworkUri?.toString(), size = 52.dp, corner = 12.dp)
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = track?.title ?: "در حال پخش",
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = track?.artist ?: "آوا پلیر",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Spacer(Modifier.height(10.dp))

            if (track != null) {
                OptionRow(Icons.Filled.SkipNext, "پخش بعدی") {
                    player.playNext(track)
                    message = "به بعد از آهنگ فعلی اضافه شد."
                }
                OptionRow(Icons.Filled.QueueMusic, "افزودن به صف پخش") {
                    player.addToQueue(track)
                    message = "به انتهای صف اضافه شد."
                }
                OptionRow(Icons.Filled.PlaylistAdd, "افزودن به فهرست پخش") {
                    mode = SheetMode.PLAYLISTS
                }
                OptionRow(
                    if (favorites.contains(track.id)) Icons.Filled.Favorite
                    else Icons.Filled.FavoriteBorder,
                    if (favorites.contains(track.id)) "حذف از علاقه‌مندی‌ها"
                    else "افزودن به علاقه‌مندی‌ها"
                ) {
                    library.toggleFavorite(track.id)
                }
            }

            HorizontalDivider(
                color = MaterialTheme.colorScheme.outlineVariant,
                modifier = Modifier.padding(vertical = 6.dp)
            )

            OptionRow(Icons.Filled.Schedule, "زمان‌سنج خواب") { onOpenSleep() }
            OptionRow(Icons.Filled.Speed, "سرعت پخش") { onOpenSpeed() }
            OptionRow(Icons.Filled.Tune, "اکولایزر") { onOpenEq() }
            OptionRow(Icons.Filled.Repeat, "تکرار A-B") { showAb = true }

            if (track != null) {
                OptionRow(Icons.Filled.Lyrics, "متن آهنگ") {
                    showLyrics = true
                }
                OptionRow(Icons.Filled.Bookmarks, "نشانک‌ها") {
                    showMarks = true
                }
                OptionRow(Icons.Filled.Edit, "ویرایش اطلاعات آهنگ") {
                    showEditInfo = true
                }
                OptionRow(Icons.Filled.Image, "تغییر جلد آلبوم") {
                    coverPicker.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                    )
                }
                if (track.customArtwork != null) {
                    OptionRow(Icons.Filled.RestartAlt, "بازگرداندن جلد اصلی") {
                        library.clearCustomArtwork(track.id)
                        coverVersion++
                        message = "جلد اصلی برگشت."
                    }
                }
                OptionRow(Icons.Filled.Send, "ارسال از پلیر") {
                    showShare = true
                }
                OptionRow(Icons.Filled.Share, "هم‌رسانی") {
                    shareMedia(
                        context = context,
                        uri = track.uri,
                        mimeType = track.mimeType.ifBlank { "audio/*" },
                        title = track.title
                    )
                }
                OptionRow(Icons.Filled.Delete, "حذف از گوشی", danger = true) {
                    confirmDelete = true
                }
            }

            OptionRow(Icons.Filled.QueueMusic, "مشاهدهٔ صف پخش") { onOpenQueue() }

            if (track != null) {
                OptionRow(Icons.Filled.RemoveCircleOutline, "حذف از نوبت") {
                    val index = player.currentIndex()
                    if (index >= 0) player.removeQueueItem(index)
                    message = "از صف حذف شد."
                }
            }

            if (message != null) {
                Spacer(Modifier.height(10.dp))
                Text(
                    text = message!!,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
    }

    if (showAb) {
        val ab by player.abRepeat.collectAsState()
        AlertDialog(
            onDismissRequest = { showAb = false },
            title = { Text("تکرار A-B") },
            text = {
                Column {
                    Text(
                        text = "با تعیین نقطهٔ A و بعد نقطهٔ B، پلیر همین بخش را پشت‌سرهم تکرار می‌کند.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = when {
                            ab.active -> "تکرار از ${ir.nava.player.util.formatDuration(ab.a ?: 0L)} تا ${ir.nava.player.util.formatDuration(ab.b ?: 0L)}"
                            ab.started -> "نقطهٔ A: ${ir.nava.player.util.formatDuration(ab.a ?: 0L)} — حالا نقطهٔ B را بگذار"
                            else -> "هنوز نقطه‌ای تعیین نشده"
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(Modifier.height(12.dp))
                    if (!ab.started) {
                        TextButton(onClick = { player.setAbStart() }) { Text("تعیین نقطهٔ A از اینجا") }
                    } else if (!ab.active) {
                        TextButton(onClick = { player.setAbEnd() }) { Text("تعیین نقطهٔ B از اینجا") }
                    }
                    if (ab.started) {
                        TextButton(onClick = {
                            player.clearAbRepeat()
                            showAb = false
                        }) { Text("پاک کردن A-B", color = MaterialTheme.colorScheme.error) }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showAb = false }) { Text("بستن") }
            }
        )
    }

    if (showMarks && track != null) {
        BookmarksSheet(
            track = track,
            player = player,
            version = marksVersion,
            onAdd = {
                player.addBookmark(track.id)
                marksVersion++
            },
            onDelete = { position ->
                player.removeBookmark(track.id, position)
                marksVersion++
            },
            onDismiss = { showMarks = false }
        )
    }

    if (showLyrics && track != null) {
        LyricsHost(
            track = track,
            library = library,
            player = player,
            onDismiss = { showLyrics = false }
        )
    }

    if (showEditInfo && track != null) {
        EditInfoDialog(
            track = track,
            onDismiss = { showEditInfo = false },
            onSave = { title, artist, album ->
                val values = ContentValues().apply {
                    if (title.isNotBlank()) put(MediaStore.Audio.Media.TITLE, title)
                    if (artist.isNotBlank()) put(MediaStore.Audio.Media.ARTIST, artist)
                    if (album.isNotBlank()) put(MediaStore.Audio.Media.ALBUM, album)
                }
                if (values.size() > 0) {
                    saveInfo(values, track.uri)
                    message = "در حال ذخیره…"
                }
                showEditInfo = false
            }
        )
    }

    if (confirmDelete && track != null) {
        DeleteConfirmDialog(
            title = track.title,
            onDismiss = { confirmDelete = false },
            onConfirm = {
                confirmDelete = false
                deleteMedia(track.uri)
            }
        )
    }

    if (showShare && track != null) {
        PlayerShareDialog(
            track = track,
            onDismiss = { showShare = false },
            onOpenRoom = { code -> showShare = false; onOpenRoom(code) }
        )
    }
}

@Composable
private fun OptionRow(
    icon: ImageVector,
    label: String,
    danger: Boolean = false,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable { onClick() }
            .padding(vertical = 11.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Start
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(RoundedCornerShape(11.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerHighest),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (danger) MaterialTheme.colorScheme.error
                else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(19.dp)
            )
        }
        Spacer(Modifier.width(14.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            color = if (danger) MaterialTheme.colorScheme.error
            else MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
private fun EditInfoDialog(
    track: AudioTrack,
    onDismiss: () -> Unit,
    onSave: (title: String, artist: String, album: String) -> Unit
) {
    var title by remember { mutableStateOf(track.title) }
    var artist by remember { mutableStateOf(track.artist) }
    var album by remember { mutableStateOf(track.album) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("ویرایش اطلاعات آهنگ") },
        text = {
            Column {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("عنوان") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = artist,
                    onValueChange = { artist = it },
                    label = { Text("خواننده") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = album,
                    onValueChange = { album = it },
                    label = { Text("آلبوم") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "اندروید ۱۱ و بالاتر برای این تغییر یک تأیید از تو می‌گیرد.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(title, artist, album) }) { Text("ذخیره") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("انصراف") }
        }
    )
}

@Composable
private fun DeleteConfirmDialog(
    title: String,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("حذف از گوشی") },
        text = {
            Text(
                "فایل «$title» از حافظهٔ گوشی حذف می‌شود و قابل بازگشت نیست. مطمئنی؟"
            )
        },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text("حذف", color = MaterialTheme.colorScheme.error)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("انصراف") }
        }
    )
}

/** Saved positions inside one track, with a shortcut to add the current one. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BookmarksSheet(
    track: AudioTrack,
    player: PlayerViewModel,
    version: Int,
    onAdd: () -> Unit,
    onDelete: (Long) -> Unit,
    onDismiss: () -> Unit
) {
    val marks = remember(track.id, version) { player.bookmarks(track.id) }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(),
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp)
        ) {
            Text(
                text = "نشانک‌های «${track.title}»",
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1
            )
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .clickable { onAdd() }
                    .padding(vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Filled.BookmarkAdd,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Spacer(Modifier.width(12.dp))
                Text(
                    text = "ثبت موقعیت فعلی پخش",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            if (marks.isEmpty()) {
                Text(
                    text = "هنوز نشانکی برای این آهنگ ثبت نشده.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                marks.forEach { mark ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable {
                                player.seekTo(mark.positionMs)
                                onDismiss()
                            }
                            .padding(vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = formatMark(mark.positionMs),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Spacer(Modifier.width(12.dp))
                        Text(
                            text = mark.label,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f),
                            maxLines = 1
                        )
                        Text(
                            text = "حذف",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { onDelete(mark.positionMs) }
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
            }
        }
    }
}

private fun formatMark(ms: Long): String {
    val total = ms / 1000
    val minutes = total / 60
    val seconds = total % 60
    return "%d:%02d".format(minutes, seconds)
}
