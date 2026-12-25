package ir.nava.player.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.QueueMusic
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import ir.nava.player.data.AudioTrack
import ir.nava.player.data.Playlist
import ir.nava.player.data.VideoItem
import ir.nava.player.playback.PlayerViewModel
import ir.nava.player.ui.LibraryViewModel
import ir.nava.player.ui.components.AlbumArt
import ir.nava.player.ui.components.EmptyState
import ir.nava.player.ui.components.CountPill
import ir.nava.player.ui.components.SheetOptionRow
import ir.nava.player.ui.components.SheetTitle
import ir.nava.player.ui.components.SectionHeader
import ir.nava.player.ui.components.TrackActionsHost
import ir.nava.player.ui.components.TrackRow
import ir.nava.player.ui.components.VideoActionsHost
import ir.nava.player.ui.components.VideoCard
import ir.nava.player.ui.theme.LocalNavaGradient
import ir.nava.player.ui.theme.LocalOnNavaGradient
import ir.nava.player.ui.theme.NavaColors
import ir.nava.player.ui.video.faDigits

@Composable
fun HomeScreen(
    library: LibraryViewModel,
    player: PlayerViewModel,
    onOpenPlayer: () -> Unit,
    onOpenVideo: (VideoItem, List<VideoItem>) -> Unit,
    onOpenPlaylist: (String) -> Unit,
    onGoSongs: () -> Unit,
    onGoVideos: () -> Unit,
    onGoBrowser: () -> Unit = {}
) {
    val tracks by library.tracks.collectAsState()
    val videos by library.videos.collectAsState()
    val favorites by library.favorites.collectAsState()
    val playlists by library.playlists.collectAsState()
    val loaded by library.loaded.collectAsState()
    val loading by library.loading.collectAsState()
    val playerState by player.state.collectAsState()

    val historyIds by library.history.collectAsState()

    val history = remember(tracks, historyIds) { library.historyTracks().take(10) }
    val favTracks = remember(tracks, favorites) { library.favoriteTracks().take(5) }
    val recentVideos = remember(videos) { videos.take(8) }
    val playCounts by library.playCounts.collectAsState()
    val mostPlayed = remember(tracks, playCounts) { library.mostPlayedTracks(6) }
    val newestTracks = remember(tracks) { library.newestTracks(6) }

    var optionsTrack by remember { mutableStateOf<AudioTrack?>(null) }
    var showCreatePlaylist by remember { mutableStateOf(false) }
    var showPlaylistPicker by remember { mutableStateOf(false) }
    var optionsVideo by remember { mutableStateOf<VideoItem?>(null) }
    var removeCandidate by remember { mutableStateOf<AudioTrack?>(null) }
    var newPlaylistName by remember { mutableStateOf("") }

    // Multi-select for the "ادامه شنیدن" row so several songs can be
    // removed from history in one go.
    var historySelecting by remember { mutableStateOf(false) }
    var selectedHistory by remember { mutableStateOf<Set<Long>>(emptySet()) }
    var confirmBulkHistoryDelete by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .padding(top = 2.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                CountPill(text = "${faDigits(tracks.size.toString())} آهنگ")
                Spacer(Modifier.width(6.dp))
                CountPill(text = "${faDigits(videos.size.toString())} ویدیو")
                Spacer(Modifier.weight(1f))
                if (favTracks.isNotEmpty()) {
                    CountPill(text = "${faDigits(favorites.size.toString())} علاقه‌مندی")
                }
            }
        }

        if (tracks.isNotEmpty()) {
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .background(LocalNavaGradient.current)
                        .clickable {
                            player.setShuffle(true)
                            player.playTracks(tracks.shuffled(), 0)
                            onOpenPlayer()
                        }
                        .padding(horizontal = 16.dp, vertical = 15.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(LocalOnNavaGradient.current.copy(alpha = 0.18f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Shuffle,
                                contentDescription = null,
                                tint = LocalOnNavaGradient.current
                            )
                        }
                        Spacer(Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "پخش تصادفی کتابخانه",
                                style = MaterialTheme.typography.titleMedium,
                                color = LocalOnNavaGradient.current,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "${faDigits(tracks.size.toString())} آهنگ · همین حالا شروع کن",
                                style = MaterialTheme.typography.bodySmall,
                                color = LocalOnNavaGradient.current.copy(alpha = 0.78f)
                            )
                        }
                        Icon(
                            imageVector = Icons.Filled.PlayArrow,
                            contentDescription = null,
                            tint = LocalOnNavaGradient.current,
                            modifier = Modifier.size(28.dp)
                        )
                    }
                }
            }
        }

        if (history.isNotEmpty()) {
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 8.dp, top = 2.dp, bottom = 0.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "ادامه شنیدن",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f)
                    )
                    if (historySelecting) {
                        val selectedCount = history.count { it.id in selectedHistory }
                        val allSelected = selectedCount == history.size
                        TextButton(onClick = {
                            selectedHistory = if (allSelected) emptySet() else history.map { it.id }.toSet()
                        }) {
                            Text(if (allSelected) "هیچ‌کدام" else "انتخاب همه")
                        }
                    } else {
                        if (history.size >= 2) {
                            IconButton(onClick = {
                                historySelecting = true
                                selectedHistory = emptySet()
                            }) {
                                Icon(
                                    imageVector = Icons.Filled.Checklist,
                                    contentDescription = "انتخاب چندتایی برای حذف",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        TextButton(onClick = {
                            player.playTracks(history, 0)
                            onOpenPlayer()
                        }) { Text("پخش همه") }
                    }
                }
            }
            if (historySelecting) {
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp)
                            .padding(bottom = 2.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "با زدن روی هر آهنگ انتخابش کن",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = {
                            historySelecting = false
                            selectedHistory = emptySet()
                        }) { Text("لغو") }
                        androidx.compose.material3.Button(
                            onClick = { confirmBulkHistoryDelete = true },
                            enabled = selectedHistory.isNotEmpty()
                        ) {
                            Text("حذف (${faDigits(selectedHistory.size.toString())})")
                        }
                    }
                }
            }
            item {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    itemsIndexed(history, key = { _, t -> "hist_${t.id}" }) { index, track ->
                        val isSelected = track.id in selectedHistory
                        Column(
                            modifier = Modifier
                                .width(124.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .combinedClickable(
                                    onClick = {
                                        if (historySelecting) {
                                            selectedHistory = if (isSelected) selectedHistory - track.id
                                            else selectedHistory + track.id
                                        } else {
                                            player.playTracks(history, index)
                                            onOpenPlayer()
                                        }
                                    },
                                    onLongClick = {
                                        if (historySelecting) {
                                            selectedHistory = if (isSelected) selectedHistory - track.id
                                            else selectedHistory + track.id
                                        } else {
                                            historySelecting = true
                                            selectedHistory = setOf(track.id)
                                        }
                                    }
                                )
                        ) {
                            Box {
                                AlbumArt(track.artworkUri.toString(), size = 124.dp, corner = 16.dp)
                                if (historySelecting) {
                                    Box(
                                        modifier = Modifier
                                            .padding(6.dp)
                                            .size(30.dp)
                                            .clip(CircleShape)
                                            .background(
                                                if (isSelected) MaterialTheme.colorScheme.primary
                                                else Color.Black.copy(alpha = 0.55f)
                                            ),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = if (isSelected) Icons.Filled.CheckCircle
                                            else Icons.Filled.RadioButtonUnchecked,
                                            contentDescription = if (isSelected) "انتخاب شده" else "انتخاب نشده",
                                            tint = if (isSelected) MaterialTheme.colorScheme.onPrimary else Color.White,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                } else {
                                    // One tap removes the song from this row; the
                                    // audio file itself is left untouched.
                                    Box(
                                        modifier = Modifier
                                            .padding(6.dp)
                                            .size(28.dp)
                                            .clip(CircleShape)
                                            .background(Color.Black.copy(alpha = 0.55f))
                                            .clickable { removeCandidate = track },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Delete,
                                            contentDescription = "حذف از ادامه شنیدن",
                                            tint = Color.White,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                            }
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = track.title,
                                style = MaterialTheme.typography.titleSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = track.artist,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }

        item {
            SectionHeader(
                title = "پلی‌لیست‌ها",
                action = "پلی‌لیست جدید",
                onAction = {
                    newPlaylistName = ""
                    showCreatePlaylist = true
                },
                modifier = Modifier.padding(start = 16.dp, end = 12.dp, top = 8.dp, bottom = 4.dp)
            )
        }
        item {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                item {
                    Column(
                        modifier = Modifier
                            .width(112.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .clickable {
                                newPlaylistName = ""
                                showCreatePlaylist = true
                            }
                    ) {
                        Box(
                            modifier = Modifier
                                .size(112.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Add,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = "ساختن پلی‌لیست",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                items(playlists, key = { it.name }) { playlist ->
                    PlaylistCard(playlist = playlist, onClick = { onOpenPlaylist(playlist.name) })
                }
            }
        }

        if (favTracks.isNotEmpty()) {
            item {
                SectionHeader(
                    title = "علاقه‌مندی‌ها",
                    modifier = Modifier.padding(start = 16.dp, end = 12.dp, top = 8.dp, bottom = 2.dp)
                )
            }
            itemsIndexed(favTracks, key = { _, t -> "fav_${t.id}" }) { index, track ->
                TrackRow(
                    track = track,
                    isFavorite = true,
                    isCurrent = playerState.mediaId == track.id.toString(),
                    isPlaying = playerState.isPlaying,
                    onClick = {
                        player.playTracks(favTracks, index)
                        onOpenPlayer()
                    },
                    onLongClick = { optionsTrack = track },
                    onMore = { optionsTrack = track },
                    modifier = Modifier.padding(horizontal = 8.dp)
                )
            }
        }

        if (newestTracks.isNotEmpty()) {
            item {
                SectionHeader(
                    title = "تازه‌افزوده‌شده",
                    action = "پخش همه",
                    onAction = {
                        player.playTracks(newestTracks, 0)
                        onOpenPlayer()
                    },
                    modifier = Modifier.padding(start = 16.dp, end = 12.dp, top = 8.dp, bottom = 2.dp)
                )
            }
            itemsIndexed(newestTracks, key = { _, t -> "new_${t.id}" }) { index, track ->
                TrackRow(
                    track = track,
                    isFavorite = favorites.contains(track.id),
                    isCurrent = playerState.mediaId == track.id.toString(),
                    isPlaying = playerState.isPlaying,
                    onClick = {
                        player.playTracks(newestTracks, index)
                        onOpenPlayer()
                    },
                    onLongClick = { optionsTrack = track },
                    onMore = { optionsTrack = track },
                    modifier = Modifier.padding(horizontal = 8.dp)
                )
            }
        }

        if (mostPlayed.isNotEmpty()) {
            item {
                SectionHeader(
                    title = "بیشترین پخش",
                    action = "پخش همه",
                    onAction = {
                        player.playTracks(mostPlayed, 0)
                        onOpenPlayer()
                    },
                    modifier = Modifier.padding(start = 16.dp, end = 12.dp, top = 8.dp, bottom = 2.dp)
                )
            }
            itemsIndexed(mostPlayed, key = { _, t -> "most_${t.id}" }) { index, track ->
                TrackRow(
                    track = track,
                    isFavorite = favorites.contains(track.id),
                    isCurrent = playerState.mediaId == track.id.toString(),
                    isPlaying = playerState.isPlaying,
                    onClick = {
                        player.playTracks(mostPlayed, index)
                        onOpenPlayer()
                    },
                    onLongClick = { optionsTrack = track },
                    onMore = { optionsTrack = track },
                    modifier = Modifier.padding(horizontal = 8.dp)
                )
            }
        }

        if (recentVideos.isNotEmpty()) {
            item {
                SectionHeader(
                    title = "ویدیوها",
                    action = "همه",
                    onAction = onGoVideos,
                    modifier = Modifier.padding(start = 16.dp, end = 12.dp, top = 8.dp, bottom = 2.dp)
                )
            }
            item {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(recentVideos, key = { it.id }) { video ->
                        VideoCard(
                            video = video,
                            onClick = { onOpenVideo(video, recentVideos) },
                            onMore = { optionsVideo = video },
                            modifier = Modifier.width(210.dp)
                        )
                    }
                }
            }
        }

        if (loaded && tracks.isEmpty() && videos.isEmpty() && !loading) {
            item {
                EmptyState(
                    icon = Icons.Filled.MusicNote,
                    title = "کتابخانه خالی است",
                    subtitle = "آهنگ یا ویدیویی روی گوشی پیدا نشد. فایل‌ها را در پوشه Music یا Movies بگذار و دوباره تلاش کن.",
                    actionText = "اسکن دوباره",
                    onAction = { library.refresh() }
                )
            }
        }

        if (tracks.isEmpty() && videos.isEmpty() && !loaded) {
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "در حال خواندن کتابخانه…",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 16.dp, top = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                QuickTile(
                    title = "همه آهنگ‌ها",
                    count = faDigits(tracks.size.toString()),
                    icon = Icons.Filled.MusicNote,
                    onClick = onGoSongs,
                    modifier = Modifier.weight(1f)
                )
                QuickTile(
                    title = "همه ویدیوها",
                    count = faDigits(videos.size.toString()),
                    icon = Icons.Filled.VideoLibrary,
                    onClick = onGoVideos,
                    modifier = Modifier.weight(1f)
                )
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 16.dp, top = 8.dp)
                    .padding(bottom = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                QuickTile(
                    title = "پخش از لینک",
                    count = "مرورگر",
                    icon = Icons.Filled.Public,
                    onClick = onGoBrowser,
                    modifier = Modifier.weight(1f)
                )
                QuickTile(
                    title = "پلی‌لیست‌ها",
                    count = faDigits(playlists.size.toString()),
                    icon = Icons.Filled.QueueMusic,
                    onClick = { showPlaylistPicker = true },
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }

    optionsTrack?.let { track ->
        TrackActionsHost(
            track = track,
            library = library,
            player = player,
            onDismiss = { optionsTrack = null },
            onOpenPlayer = onOpenPlayer,
        )
    }

    optionsVideo?.let { video ->
        VideoActionsHost(
            video = video,
            library = library,
            onDismiss = { optionsVideo = null },
            onPlay = { video -> onOpenVideo(video, recentVideos) }
        )
    }

    removeCandidate?.let { track ->
        AlertDialog(
            onDismissRequest = { removeCandidate = null },
            title = { Text("حذف از ادامه شنیدن") },
            text = {
                Text("«${track.title}» از فهرست ادامه شنیدن پاک شود؟ خود فایل آهنگ حذف نمی‌شود.")
            },
            confirmButton = {
                TextButton(onClick = {
                    library.removeFromHistory(track.id)
                    removeCandidate = null
                }) { Text("حذف") }
            },
            dismissButton = {
                TextButton(onClick = { removeCandidate = null }) { Text("انصراف") }
            }
        )
    }

    if (confirmBulkHistoryDelete) {
        AlertDialog(
            onDismissRequest = { confirmBulkHistoryDelete = false },
            title = { Text("حذف از ادامه شنیدن") },
            text = {
                Text(
                    "«${faDigits(selectedHistory.size.toString())}» آهنگ از فهرست ادامه شنیدن پاک شود؟ خود فایل‌های آهنگ حذف نمی‌شوند."
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    library.removeFromHistory(selectedHistory)
                    confirmBulkHistoryDelete = false
                    historySelecting = false
                    selectedHistory = emptySet()
                }) { Text("حذف") }
            },
            dismissButton = {
                TextButton(onClick = { confirmBulkHistoryDelete = false }) { Text("انصراف") }
            }
        )
    }

    if (showPlaylistPicker) {
        androidx.compose.material3.ModalBottomSheet(
            onDismissRequest = { showPlaylistPicker = false },
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 24.dp)
            ) {
                SheetTitle(title = "پلی‌لیست‌ها")
                if (playlists.isEmpty()) {
                    Text(
                        text = "هنوز پلی‌لیستی نساخته‌ای.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(8.dp))
                }
                playlists.forEach { playlist ->
                    SheetOptionRow(
                        label = playlist.name,
                        selected = false,
                        trailing = "${playlist.trackIds.size} آهنگ",
                        onClick = {
                            showPlaylistPicker = false
                            onOpenPlaylist(playlist.name)
                        }
                    )
                }
                Spacer(Modifier.height(8.dp))
                SheetOptionRow(
                    label = "ساختن پلی‌لیست جدید",
                    selected = false,
                    onClick = {
                        showPlaylistPicker = false
                        newPlaylistName = ""
                        showCreatePlaylist = true
                    }
                )
            }
        }
    }

    if (showCreatePlaylist) {
        AlertDialog(
            onDismissRequest = { showCreatePlaylist = false },
            title = { Text("پلی‌لیست جدید") },
            text = {
                OutlinedTextField(
                    value = newPlaylistName,
                    onValueChange = { newPlaylistName = it },
                    label = { Text("نام پلی‌لیست") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val name = newPlaylistName.trim()
                    if (name.isNotEmpty()) library.createPlaylist(name)
                    showCreatePlaylist = false
                }) { Text("ساختن") }
            },
            dismissButton = {
                TextButton(onClick = { showCreatePlaylist = false }) { Text("انصراف") }
            }
        )
    }
}

@Composable
private fun PlaylistCard(playlist: Playlist, onClick: () -> Unit) {
    Column(
        modifier = Modifier
            .width(120.dp)
            .clip(RoundedCornerShape(16.dp))
            .clickable { onClick() }
    ) {
        Box(
            modifier = Modifier
                .size(120.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(
                    Brush.linearGradient(
                        listOf(Color(0xFF2A2140), Color(0xFF123240))
                    )
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Filled.MusicNote,
                contentDescription = null,
                tint = NavaColors.Violet,
                modifier = Modifier.size(32.dp)
            )
        }
        Spacer(Modifier.height(8.dp))
        Text(
            text = playlist.name,
            style = MaterialTheme.typography.titleSmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = "${playlist.trackIds.size} آهنگ",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun QuickTile(
    title: String,
    count: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .clickable { onClick() }
            .padding(horizontal = 14.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(22.dp)
        )
        Spacer(Modifier.width(10.dp))
        Column {
            Text(text = title, style = MaterialTheme.typography.titleSmall)
            Text(
                text = "$count مورد",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
