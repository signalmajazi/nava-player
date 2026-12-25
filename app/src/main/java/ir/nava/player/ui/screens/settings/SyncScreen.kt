package ir.nava.player.ui.screens.settings

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Audiotrack
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Podcasts
import androidx.compose.material.icons.filled.QueueMusic
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ir.nava.player.data.AccountApi
import ir.nava.player.data.AccountStore
import ir.nava.player.data.SyncSession
import ir.nava.player.data.UploadCenter
import ir.nava.player.playback.PlayerViewModel
import ir.nava.player.ui.LibraryViewModel
import ir.nava.player.ui.components.ConnectedPlayerDock
import ir.nava.player.ui.components.SettingsGroup
import ir.nava.player.ui.components.SettingsPage
import ir.nava.player.ui.components.SettingsSectionHint
import ir.nava.player.ui.components.UploadProgressCard
import ir.nava.player.ui.components.UploadProgressInfo
import ir.nava.player.ui.video.VideoPlayerActivity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicBoolean

/** One song picked for the multi-song room playlist (local file or already uploaded). */
private data class RoomPick(
    val key: String,
    val mediaId: Int = 0,
    val uri: Uri? = null,
    val kind: String = "audio",
    val title: String,
    val artist: String = "",
    val durationMs: Long = 0L
)

/**
 * «پخش همگام»: the host picks a song or film and gets a 6-digit room code.
 * Friends type the code and their playback follows the host — play, pause and
 * seek stay together for both songs and films.
 */
@Composable
fun SyncScreen(
    player: PlayerViewModel,
    library: LibraryViewModel,
    onBack: () -> Unit,
    onOpenPlayer: () -> Unit,
    initialCode: String = ""
) {
    val context = LocalContext.current
    val store = remember { AccountStore(context) }
    val scope = rememberCoroutineScope()
    val revision = AccountStore.revision
    val loggedIn = remember(revision) { store.loggedIn }
    val subActive = remember(revision) { store.subActive }
    val playState by player.state.collectAsState()
    val localTracks by library.tracks.collectAsState()
    val localVideos by library.videos.collectAsState()

    var notice by remember { mutableStateOf<String?>(null) }
    var noticeError by remember { mutableStateOf(false) }
    var localBusy by remember { mutableStateOf(false) }
    val uploadBusy by UploadCenter.busy.collectAsState()
    val busy = localBusy || uploadBusy

    var roomState by remember { mutableStateOf<AccountApi.ApiRoom?>(SyncSession.room) }
    val room = roomState
    fun setRoom(r: AccountApi.ApiRoom?) {
        roomState = r
        SyncSession.room = r
    }
    var videoCode by remember { mutableStateOf<String?>(null) }
    var videoHost by remember { mutableStateOf(false) }

    var codeInput by remember { mutableStateOf("") }
    var myMedia by remember { mutableStateOf<List<AccountApi.ApiMedia>>(emptyList()) }
    var loadingMedia by remember { mutableStateOf(false) }
    var syncEnabled by remember { mutableStateOf(true) }
    var nowMs by remember { mutableStateOf(System.currentTimeMillis()) }

    // Room creation picker: source tab (app library / uploaded), media kind and search.
    var pickSource by remember { mutableIntStateOf(0) }
    var libraryKind by remember { mutableIntStateOf(0) }
    var libraryQuery by remember { mutableStateOf("") }
    val uploadInfo by UploadCenter.progress.collectAsState()
    // Songs selected to build one multi-song room.
    val roomPicks = remember { mutableStateListOf<RoomPick>() }
    // Prevents the host auto-next from firing twice for the same song.
    var autoNextFor by remember { mutableStateOf("") }
    val guestKey = remember { store.guestKey }
    var sharedCode by remember { mutableStateOf<AccountApi.ApiShareCode?>(null) }
    var recentRooms by remember { mutableStateOf<List<AccountApi.ApiRoomSummary>>(emptyList()) }

    fun showNotice(text: String?, error: Boolean = false) {
        notice = text
        noticeError = error
    }

    fun copyCode(code: String) {
        runCatching {
            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            cm.setPrimaryClip(ClipData.newPlainText("کد آوا", code))
        }
        showNotice("کد ${toPersianDigits(code)} کپی شد.")
    }

    fun loadMedia() {
        if (!store.loggedIn) return
        loadingMedia = true
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val mine = AccountApi.mediaMine(store.token).items
                    val inbox = runCatching { AccountApi.inbox(store.token) }.getOrDefault(emptyList())
                    val seen = HashSet<Int>()
                    (mine + inbox).filter { seen.add(it.id) }
                }
            }
            loadingMedia = false
            result.fold(
                onSuccess = { myMedia = it },
                onFailure = { showNotice(it.message ?: "دریافت فهرست رسانه‌ها ناموفق بود.", true) }
            )
        }
    }

    fun openVideoRoom(r: AccountApi.ApiRoom) {
        val media = r.media ?: return
        videoCode = r.code
        videoHost = r.isHost
        player.pause()
        context.startActivity(
            VideoPlayerActivity.intentForSync(
                context = context,
                url = media.url,
                title = media.title,
                mime = media.mime.ifBlank { null },
                code = r.code,
                isHost = r.isHost
            )
        )
    }

    fun enterRoom(r: AccountApi.ApiRoom) {
        setRoom(r)
        showNotice(if (r.isHost) "اتاق ساخته شد؛ کد را به دوستت بده." else "به اتاق پیوستی؛ پخش با میزبان هماهنگ می‌شود.")
        if (r.isVideo) openVideoRoom(r)
    }

    fun createRoom(mediaId: Int) {
        if (busy) return
        busy = true
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching { AccountApi.syncCreate(store.token, mediaId) }
            }
            busy = false
            result.fold(
                onSuccess = { enterRoom(it) },
                onFailure = { error ->
                    if ((error as? AccountApi.ApiError)?.status == 401) {
                        store.clear()
                        showNotice("نشست منقضی شد؛ دوباره وارد شو.", true)
                    } else {
                        showNotice(error.message ?: "ساختن اتاق ناموفق بود.", true)
                    }
                }
            )
        }
    }

    /** Makes a 6-digit share code for a media the user already uploaded. */
    fun sendExisting(mediaId: Int) {
        if (busy) return
        busy = true
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching { AccountApi.mediaSend(store.token, mediaId) }
            }
            busy = false
            result.fold(
                onSuccess = {
                    sharedCode = it
                    showNotice("کد ${toPersianDigits(it.code)} ساخته شد؛ برای دوستت بفرست.")
                },
                onFailure = { showNotice(it.message ?: "ساختن کد ارسال ناموفق بود.", true) }
            )
        }
    }

    /**
     * Uploads to the app's own library, then either
     * opens a shared room for it or makes a 6-digit code to send to a friend.
     */
    fun publishLocal(
        uri: Uri,
        kind: String,
        title: String,
        artist: String,
        durationMs: Long,
        asRoom: Boolean
    ) {
        if (busy) return
        if (!store.loggedIn) {
            showNotice("اول وارد حساب شو.", true)
            return
        }
        busy = true
        uploadCancel.set(false)
        showNotice(null)
        val pick = RoomPick(key = "local:$uri", uri = uri, kind = kind, title = title, artist = artist, durationMs = durationMs)
        scope.launch {
            val result = uploadRoomPick(pick, 1, 1)
            busy = false
            uploadInfo = null
            result.fold(
                onSuccess = { up ->
                    val follow = withContext(Dispatchers.IO) {
                        runCatching {
                            if (asRoom) {
                                Triple(up.media, AccountApi.syncCreate(store.token, up.media.id), null)
                            } else {
                                // The upload response already carries the automatic 6-digit code.
                                val share = up.share ?: AccountApi.mediaSend(store.token, up.media.id)
                                Triple(up.media, null, share)
                            }
                        }
                    }
                    follow.fold(
                        onSuccess = { (_, createdRoom, share) ->
                            loadMedia()
                            when {
                                createdRoom != null -> enterRoom(createdRoom)
                                share != null -> {
                                    sharedCode = share
                                    showNotice("کد ${toPersianDigits(share.code)} خودکار ساخته شد؛ برای دوستت بفرست.")
                                }
                            }
                        },
                        onFailure = { showNotice(it.message ?: "ساختن اتاق یا کد ناموفق بود.", true) }
                    )
                },
                onFailure = { error ->
                    val code = (error as? AccountApi.ApiError)?.code
                    if (code == "cancelled") {
                        showNotice("آپلود لغو شد.", true)
                    } else if ((error as? AccountApi.ApiError)?.status == 401) {
                        store.clear()
                        showNotice("نشست منقضی شد؛ دوباره وارد شو.", true)
                    } else {
                        showNotice(error.message ?: "آپلود یا ساختن اتاق ناموفق بود.", true)
                    }
                }
            )
        }
    }

    /** Uploads one local file with live speed and network-wait state; never gives up on a drop. */
    suspend fun uploadRoomPick(item: RoomPick, index: Int, totalFiles: Int): Result<AccountApi.ApiUploadResult> {
        val uri = item.uri ?: return Result.failure(
            AccountApi.ApiError("فایل انتخاب‌شده در دسترس نیست.", code = "file_unreadable")
        )
        uploadInfo = UploadProgressInfo(
            title = item.title,
            index = index,
            total = totalFiles,
            sentBytes = 0L,
            totalBytes = 0L
        )
        return withContext(Dispatchers.IO) {
            runCatching {
                var speedBps = 0L
                var lastSent = 0L
                var lastAt = System.currentTimeMillis()
                AccountApi.mediaUpload(
                    token = store.token,
                    resolver = context.contentResolver,
                    uri = uri,
                    kind = item.kind,
                    title = item.title.take(150),
                    artist = item.artist.take(110),
                    durationMs = item.durationMs,
                    onProgress = { sent, totalBytes ->
                        val now = System.currentTimeMillis()
                        val dt = now - lastAt
                        if (dt >= 300L && sent >= lastSent) {
                            val inst = ((sent - lastSent) * 1000L) / dt
                            speedBps = if (speedBps <= 0L) inst else (speedBps * 3 + inst) / 4
                            lastSent = sent
                            lastAt = now
                        }
                        val sp = speedBps
                        handler.post {
                            uploadInfo = uploadInfo?.copy(
                                sentBytes = sent,
                                totalBytes = totalBytes,
                                bytesPerSec = sp
                            )
                        }
                    },
                    isCancelled = { uploadCancel.get() },
                    onWaiting = { msg ->
                        handler.post { uploadInfo = uploadInfo?.copy(waitingMessage = msg) }
                    }
                )
            }
        }
    }

    /**
     * Multi-song room: uploads every picked song (or reuses already uploaded ones)
     * and opens one room whose playlist holds all of them.
     */
    fun publishQueue(items: List<RoomPick>) {
        if (busy || items.isEmpty()) return
        if (!store.loggedIn) {
            showNotice("اول وارد حساب شو.", true)
            return
        }
        busy = true
        uploadCancel.set(false)
        showNotice(null)
        scope.launch {
            val uploaded = ArrayList<Int>()
            val failures = ArrayList<String>()
            var stopped = false
            for ((idx, item) in items.withIndex()) {
                if (uploadCancel.get()) {
                    stopped = true
                    break
                }
                if (item.mediaId > 0) {
                    uploaded.add(item.mediaId)
                    continue
                }
                val res = uploadRoomPick(item, idx + 1, items.size)
                val up = res.getOrNull()
                if (up == null) {
                    val err = res.exceptionOrNull()
                    val code = (err as? AccountApi.ApiError)?.code
                    if (code == "cancelled") {
                        stopped = true
                        break
                    }
                    if ((err as? AccountApi.ApiError)?.status == 401) {
                        store.clear()
                        failures.add("نشست منقضی شد؛ دوباره وارد شو.")
                        stopped = true
                        break
                    }
                    failures.add("«${item.title}»: ${err?.message ?: "آپلود ناموفق بود."}")
                    continue
                }
                uploaded.add(up.media.id)
            }
            busy = false
            uploadInfo = null
            if (uploaded.isEmpty()) {
                showNotice(
                    if (stopped) "آپلود لغو شد."
                    else failures.joinToString("\n").ifBlank { "آپلود ناموفق بود." },
                    true
                )
                return@launch
            }
            val created = withContext(Dispatchers.IO) {
                runCatching { AccountApi.syncCreate(store.token, uploaded.first(), uploaded.drop(1)) }
            }
            created.fold(
                onSuccess = { r ->
                    roomPicks.clear()
                    loadMedia()
                    enterRoom(r)
                    if (failures.isNotEmpty()) {
                        showNotice("اتاق ساخته شد ولی بعضی فایل‌ها آپلود نشدند:\n" + failures.joinToString("\n"), true)
                    }
                },
                onFailure = { e -> showNotice(e.message ?: "ساختن اتاق ناموفق بود.", true) }
            )
        }
    }

    /** Host room playlist controls: add, remove, play, clear. */
    fun queueAction(action: String, queueId: Int? = null, mediaId: Int? = null) {
        val r = room ?: return
        if (!r.isHost) return
        scope.launch {
            val res = withContext(Dispatchers.IO) {
                runCatching { AccountApi.syncQueue(store.token, r.code, action, mediaId = mediaId, queueId = queueId) }
            }
            res.fold(
                onSuccess = { updated ->
                    setRoom(updated)
                    if (action == "play") {
                        val media = updated.media
                        if (media != null && media.url.isNotBlank()) {
                            player.playUrl(media.url, media.title)
                        }
                    }
                },
                onFailure = { showNotice(it.message ?: "تغییر صف اتاق ناموفق بود.", true) }
            )
        }
    }

    /** Host skip to the next/previous song of the room playlist (applies for everyone). */
    fun skipTrack(action: String) {
        val r = room ?: return
        if (!r.isHost) return
        scope.launch {
            val res = withContext(Dispatchers.IO) {
                runCatching { AccountApi.syncUpdate(store.token, r.code, action, playing = true) }
            }
            res.fold(
                onSuccess = { updated ->
                    setRoom(updated)
                    val media = updated.media
                    if (media != null && media.url.isNotBlank()) {
                        player.playUrl(media.url, media.title)
                    }
                },
                onFailure = { showNotice(it.message ?: "تغییر آهنگ ناموفق بود.", true) }
            )
        }
    }

    /** Host adds a song from the phone library to the room playlist (uploads it first). */
    fun addLocalToQueue(item: RoomPick) {
        val r = room ?: return
        if (!r.isHost || busy) return
        busy = true
        uploadCancel.set(false)
        scope.launch {
            val res = uploadRoomPick(item, 1, 1)
            uploadInfo = null
            val up = res.getOrNull()
            if (up == null) {
                busy = false
                val err = res.exceptionOrNull()
                showNotice(
                    if ((err as? AccountApi.ApiError)?.code == "cancelled") "آپلود لغو شد."
                    else (err?.message ?: "آپلود ناموفق بود."),
                    true
                )
                return@launch
            }
            val added = withContext(Dispatchers.IO) {
                runCatching { AccountApi.syncQueue(store.token, r.code, "add", mediaId = up.media.id) }
            }
            busy = false
            added.fold(
                onSuccess = {
                    setRoom(it)
                    loadMedia()
                    showNotice("«${item.title}» به صف اتاق اضافه شد.")
                },
                onFailure = { showNotice(it.message ?: "افزودن به صف ناموفق بود.", true) }
            )
        }
    }

    fun toggleRoomPick(pick: RoomPick) {
        val at = roomPicks.indexOfFirst { it.key == pick.key }
        if (at >= 0) roomPicks.removeAt(at) else roomPicks.add(pick)
    }

    fun loadRecentRooms() {
        if (!store.loggedIn) return
        scope.launch {
            val res = withContext(Dispatchers.IO) {
                runCatching { AccountApi.syncMine(store.token) }
            }
            res.onSuccess { recentRooms = it.rooms }
        }
    }

    fun joinRoom(rawCode: String = codeInput) {
        val code = toEnglishDigits(rawCode).filter { it.isDigit() }
        if (code.length != 6) {
            showNotice("کد شش رقمی اتاق را کامل وارد کن.", true)
            return
        }
        if (busy) return
        busy = true
        val token = store.token.ifBlank { null }
        val key = if (token == null) guestKey else ""
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching { AccountApi.syncJoin(token, code, guestKey = key) }
            }
            busy = false
            result.fold(
                onSuccess = { r ->
                    codeInput = ""
                    enterRoom(r)
                },
                onFailure = { error ->
                    if ((error as? AccountApi.ApiError)?.status == 401 && token != null) {
                        store.clear()
                        showNotice("نشست منقضی شد؛ دوباره وارد شو.", true)
                    } else {
                        showNotice(error.message ?: "ورود به اتاق ناموفق بود.", true)
                    }
                }
            )
        }
    }

    fun leaveRoom() {
        val r = room ?: return
        val token = store.token.ifBlank { null }
        val key = if (token == null) guestKey else ""
        val close = r.isHost
        setRoom(null)
        videoCode = null
        if (r.isHost) {
            runCatching { player.pause() }
        }
        scope.launch {
            withContext(Dispatchers.IO) { AccountApi.syncLeave(token, r.code, close = close, guestKey = key) }
        }
        showNotice(if (close) "اتاق بسته شد." else "از اتاق خارج شدی.")
    }

    LaunchedEffect(Unit) {
        val cfg = withContext(Dispatchers.IO) { runCatching { AccountApi.config() }.getOrNull() }
        cfg?.let { syncEnabled = it.media.syncEnabled }
        if (store.loggedIn) {
            loadMedia()
            loadRecentRooms()
        }
        if (initialCode.length == 6 && syncEnabled) {
            codeInput = initialCode
            joinRoom()
        }
    }

    // Host heartbeat: keep the real position and play/pause of the music player on the server.
    LaunchedEffect(room?.code, room?.isVideo) {
        val r = room ?: return@LaunchedEffect
        if (r.isVideo) return@LaunchedEffect
        if (r.isHost) {
            val token = store.token
            while (isActive) {
                val updated = withContext(Dispatchers.IO) {
                    runCatching {
                        AccountApi.syncUpdate(
                            token = token,
                            code = r.code,
                            action = "state",
                            positionMs = player.currentPosition(),
                            playing = player.state.value.isPlaying
                        )
                    }
                }
                updated.onSuccess { setRoom(it) }
                if (updated.isFailure) {
                    val code = (updated.exceptionOrNull() as? AccountApi.ApiError)?.code
                    if (code == "room_not_found" || code == "unauthorized") break
                }
                // Auto-play the next song of the playlist when the current one ends.
                val liveRoom = room
                val pstate = player.state.value
                val dur = pstate.durationMs
                val pos = player.currentPosition()
                if (liveRoom != null && pstate.hasMedia && dur > 0L && pos >= dur - 500L && liveRoom.queue.size > 1) {
                    val guard = liveRoom.code + ":" + (liveRoom.media?.id ?: 0)
                    if (autoNextFor != guard) {
                        autoNextFor = guard
                        skipTrack("next")
                    }
                }
                delay(1000L)
            }
        }
    }

    // Member: follow the host's room state for a song (signed-in or guest).
    LaunchedEffect(room?.code, room?.isVideo, room?.isHost) {
        val r = room ?: return@LaunchedEffect
        if (r.isHost || r.isVideo) return@LaunchedEffect
        val token = store.token.ifBlank { null }
        val key = if (token == null) guestKey else ""
        var since = r.version
        while (isActive) {
            val res = withContext(Dispatchers.IO) {
                runCatching { AccountApi.syncState(token, r.code, since = since, wait = true, guestKey = key) }
            }
            val fresh = res.getOrNull()
            if (fresh == null) {
                val code = (res.exceptionOrNull() as? AccountApi.ApiError)?.code
                if (code == "room_closed" || code == "room_not_found") {
                    setRoom(null)
                    showNotice("میزبان اتاق را بست.", true)
                    break
                }
                delay(1500L)
                continue
            }
            since = fresh.version
            setRoom(fresh)
            val media = fresh.media
            if (media != null && media.url.isNotBlank()) {
                val wantedId = "link:" + media.url
                if (player.state.value.mediaId != wantedId) {
                    player.playUrl(media.url, media.title)
                }
            }
            val current = player.state.value
            val target = fresh.positionMs
            val drift = target - player.currentPosition()
            if (kotlin.math.abs(drift) > 1200L) {
                player.seekTo(target)
            }
            if (fresh.playing && !current.isPlaying) {
                player.togglePlayPause()
            } else if (!fresh.playing && current.isPlaying) {
                player.togglePlayPause()
            }
            delay(250L)
        }
    }

    // Countdown / refresh helper for the room card.
    LaunchedEffect(room?.code) {
        if (room != null) {
            while (true) {
                nowMs = System.currentTimeMillis()
                delay(1000L)
            }
        }
    }

    // Leaving the screen ends the room for the host and leaves it for members.
    DisposableEffect(Unit) {
        onDispose {
            val r = room
            if (r != null) {
                val token = store.token.ifBlank { null }
                val key = if (token == null) guestKey else ""
                val close = r.isHost
                scope.launch {
                    withContext(Dispatchers.IO) {
                        AccountApi.syncLeave(token, r.code, close = close, guestKey = key)
                    }
                }
            }
        }
    }

    SettingsPage(
        title = "پخش همگام",
        subtitle = "آهنگ یا فیلم را با دوستانت هم‌زمان ببین و بشنو",
        onBack = onBack
    ) {
        ConnectedPlayerDock(
            player = player,
            onOpenPlayer = onOpenPlayer,
            roomLabel = room?.let {
                (if (it.isHost) "میزبان اتاق " else "عضو اتاق ") + toPersianDigits(it.code)
            }
        )
        Spacer(Modifier.height(12.dp))

        if (notice != null) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 10.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(
                        if (noticeError) MaterialTheme.colorScheme.errorContainer
                        else MaterialTheme.colorScheme.primaryContainer
                    )
                    .padding(horizontal = 14.dp, vertical = 10.dp)
            ) {
                Text(
                    text = notice.orEmpty(),
                    style = MaterialTheme.typography.bodySmall,
                    color = if (noticeError) MaterialTheme.colorScheme.onErrorContainer
                    else MaterialTheme.colorScheme.onPrimaryContainer
                )
            }
        }

        if (!syncEnabled) {
            SettingsGroup(title = "پخش همگام") {
                Text(
                    text = "پخش همگام توسط مدیریت موقتاً غیرفعال شده است.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }
            Spacer(Modifier.height(14.dp))
        } else {
            val current = room
            if (current == null) {
                /* ---------------- no room yet ---------------- */
                SettingsGroup(title = "پیوستن به اتاق دوستت") {
                    Text(
                        text = "اگر دوستت یک کد شش‌رقمی اتاق برایت فرستاده، همین‌جا واردش کن تا با هم هم‌زمان ببینید یا بشنوید. " +
                            "برای پیوستن و گوش دادن لازم نیست حساب بسازی؛ فقط کد اتاق را وارد کن.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(
                        value = codeInput,
                        onValueChange = { codeInput = toEnglishDigits(it).filter { ch -> ch.isDigit() }.take(6) },
                        label = { Text("کد شش‌رقمی اتاق") },
                        placeholder = { Text("۱۲۳۴۵۶") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(8.dp))
                    SyncButton(
                        text = if (busy) "در حال پیوستن…" else "پیوستن به اتاق",
                        enabled = !busy && codeInput.length == 6
                    ) { joinRoom() }
                }
                Spacer(Modifier.height(14.dp))

                val openRecent = recentRooms.filter { !it.closed }
                if (openRecent.isNotEmpty()) {
                    SettingsGroup(title = "اتاق‌های اخیر تو") {
                        Text(
                            text = "اتاق‌هایی که خودت ساختی یا عضوش بودی؛ با زدن روی هر کدام دوباره واردش می‌شوی.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(8.dp))
                        openRecent.take(6).forEachIndexed { index, item ->
                            if (index > 0) Spacer(Modifier.height(8.dp))
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                                    .clickable(enabled = !busy) {
                                        codeInput = item.code
                                        joinRoom(item.code)
                                    }
                                    .padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = if (item.isVideo) Icons.Filled.Movie else Icons.Filled.Audiotrack,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = item.title.ifBlank { "اتاق پخش" },
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1
                                    )
                                    Text(
                                        text = listOf(
                                            if (item.isHost) "میزبان: تو" else "عضو اتاق",
                                            "${toPersianDigits(item.memberCount.toString())} عضو"
                                        ).joinToString(" · "),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1
                                    )
                                }
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = toPersianDigits(item.code),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(14.dp))
                }

                if (!loggedIn) {
                    SettingsGroup(title = "ساختن اتاق") {
                        Text(
                            text = "برای میزبانی اتاق پخش همگام اول از «آوای من» وارد حساب شو و اشتراک فعال بگیر. " +
                                "برای مهمان شدن و گوش دادن همراه دوستت لازم نیست حساب داشته باشی؛ کد شش‌رقمی اتاق را همین بالا وارد کن.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(Modifier.height(14.dp))
                } else if (!subActive) {
                    SettingsGroup(title = "ساختن اتاق") {
                        Text(
                            text = "برای میزبانی اتاق پخش همگام اول اشتراک فعال بگیر. اگر عضو اتاق دوستت باشی، بدون اشتراک هم می‌توانی همراهش شوی.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(Modifier.height(14.dp))
                } else {
                    SettingsGroup(title = "ساختن اتاق — رسانه را انتخاب کن") {
                        Text(
                            text = "از آهنگ‌ها و فیلم‌های خود برنامه انتخاب کن؛ رسانه آپلود می‌شود و بعد اتاق با کد شش‌رقمی ساخته می‌شود یا برای دوستت کد ارسال ساخته می‌شود.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(10.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            PickerChip(
                                text = "کتابخانهٔ برنامه",
                                selected = pickSource == 0,
                                modifier = Modifier.weight(1f)
                            ) { pickSource = 0 }
                            PickerChip(
                                text = "رسانه‌های آپلودی",
                                selected = pickSource == 1,
                                modifier = Modifier.weight(1f)
                            ) { pickSource = 1 }
                        }
                        Spacer(Modifier.height(10.dp))

                        uploadInfo?.let { info ->
                            UploadProgressCard(
                                info = info,
                                onCancel = { uploadCancel.set(true) }
                            )
                            Spacer(Modifier.height(10.dp))
                        }

                        if (pickSource == 0) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                PickerChip(
                                    text = "آهنگ‌ها (${toPersianDigits(localTracks.size.toString())})",
                                    selected = libraryKind == 0,
                                    modifier = Modifier.weight(1f)
                                ) { libraryKind = 0 }
                                PickerChip(
                                    text = "فیلم‌ها (${toPersianDigits(localVideos.size.toString())})",
                                    selected = libraryKind == 1,
                                    modifier = Modifier.weight(1f)
                                ) { libraryKind = 1 }
                            }
                            Spacer(Modifier.height(8.dp))
                            OutlinedTextField(
                                value = libraryQuery,
                                onValueChange = { libraryQuery = it.take(60) },
                                label = { Text("جستجو در کتابخانه") },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Filled.Search,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                },
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            )
                            Spacer(Modifier.height(8.dp))

                            val q = libraryQuery.trim()
                            if (libraryKind == 0) {
                                val list = localTracks.filter {
                                    q.isBlank() || it.title.contains(q, true) || it.artist.contains(q, true)
                                }.take(30)
                                if (list.isEmpty()) {
                                    Text(
                                        text = "آهنگی در کتابخانهٔ برنامه پیدا نشد.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                } else {
                                    list.forEachIndexed { index, track ->
                                        if (index > 0) Spacer(Modifier.height(8.dp))
                                        val pick = RoomPick(
                                            key = "track:${track.id}",
                                            uri = track.uri,
                                            kind = "audio",
                                            title = track.title,
                                            artist = track.artist,
                                            durationMs = track.durationMs
                                        )
                                        LibraryPickRow(
                                            icon = Icons.Filled.Audiotrack,
                                            title = track.title,
                                            subtitle = listOf(track.artist, shortDuration(track.durationMs))
                                                .filter { it.isNotBlank() }.joinToString(" · "),
                                            enabled = !busy,
                                            queued = roomPicks.any { it.key == pick.key },
                                            onPlay = { player.playTrack(track) },
                                            onQueue = { toggleRoomPick(pick) },
                                            onRoom = {
                                                publishLocal(
                                                    uri = track.uri,
                                                    kind = "audio",
                                                    title = track.title,
                                                    artist = track.artist,
                                                    durationMs = track.durationMs,
                                                    asRoom = true
                                                )
                                            },
                                            onCode = {
                                                publishLocal(
                                                    uri = track.uri,
                                                    kind = "audio",
                                                    title = track.title,
                                                    artist = track.artist,
                                                    durationMs = track.durationMs,
                                                    asRoom = false
                                                )
                                            }
                                        )
                                    }
                                }
                            } else {
                                val list = localVideos.filter {
                                    q.isBlank() || it.title.contains(q, true)
                                }.take(30)
                                if (list.isEmpty()) {
                                    Text(
                                        text = "فیلمی در کتابخانهٔ برنامه پیدا نشد.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                } else {
                                    list.forEachIndexed { index, video ->
                                        if (index > 0) Spacer(Modifier.height(8.dp))
                                        LibraryPickRow(
                                            icon = Icons.Filled.Movie,
                                            title = video.title,
                                            subtitle = shortDuration(video.durationMs),
                                            enabled = !busy,
                                            onPlay = {
                                                player.pause()
                                                context.startActivity(VideoPlayerActivity.intent(context, video))
                                            },
                                            onRoom = {
                                                publishLocal(
                                                    uri = video.uri,
                                                    kind = "video",
                                                    title = video.title,
                                                    artist = "",
                                                    durationMs = video.durationMs,
                                                    asRoom = true
                                                )
                                            },
                                            onCode = {
                                                publishLocal(
                                                    uri = video.uri,
                                                    kind = "video",
                                                    title = video.title,
                                                    artist = "",
                                                    durationMs = video.durationMs,
                                                    asRoom = false
                                                )
                                            }
                                        )
                                    }
                                }
                            }
                        } else {
                            if (loadingMedia && myMedia.isEmpty()) {
                                Text(
                                    text = "در حال دریافت…",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            } else if (myMedia.isEmpty()) {
                                Text(
                                    text = "هنوز رسانه‌ای برای پخش همگام نداری؛ از تب «کتابخانهٔ برنامه» یک آهنگ یا فیلم انتخاب کن تا آپلود شود.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            } else {
                                myMedia.forEachIndexed { index, item ->
                                    if (index > 0) Spacer(Modifier.height(8.dp))
                                    val pick = RoomPick(
                                        key = "media:${item.id}",
                                        mediaId = item.id,
                                        kind = item.kind,
                                        title = item.title,
                                        artist = item.artist,
                                        durationMs = item.durationMs
                                    )
                                    val playUploaded: (() -> Unit)? = if (item.url.isBlank()) null else {
                                        {
                                            if (item.isVideo) {
                                                player.pause()
                                                context.startActivity(
                                                    VideoPlayerActivity.intentForUrl(
                                                        context, item.url, item.title, item.mime.ifBlank { null }
                                                    )
                                                )
                                            } else {
                                                player.playUrl(item.url, item.title)
                                            }
                                        }
                                    }
                                    LibraryPickRow(
                                        icon = if (item.isVideo) Icons.Filled.Movie else Icons.Filled.Audiotrack,
                                        title = item.title,
                                        subtitle = listOf(
                                            if (item.isVideo) "فیلم" else "آهنگ",
                                            item.sizeText
                                        ).filter { it.isNotBlank() }.joinToString(" · "),
                                        enabled = !busy,
                                        queued = roomPicks.any { it.key == pick.key },
                                        onPlay = playUploaded,
                                        onQueue = if (item.isVideo) null else ({ toggleRoomPick(pick) }),
                                        onRoom = { createRoom(item.id) },
                                        onCode = { sendExisting(item.id) }
                                    )
                                }
                            }
                        }

                        Spacer(Modifier.height(12.dp))
                        Text(
                            text = "اتاق چندآهنگی (صف پخش)",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "با دکمهٔ «به صف» چند آهنگ انتخاب کن تا با یک اتاق، همه پشت سر هم برای همه پخش شوند. " +
                                "داخل اتاق هم می‌توانی آهنگ به صف اضافه کنی.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(8.dp))
                        if (roomPicks.isEmpty()) {
                            Text(
                                text = "هنوز آهنگی به صف اضافه نشده؛ از بالا «به صف» را بزن.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            roomPicks.toList().forEachIndexed { index, p ->
                                if (index > 0) Spacer(Modifier.height(6.dp))
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                                        .padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = toPersianDigits((index + 1).toString()),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.width(20.dp)
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = p.title,
                                            style = MaterialTheme.typography.bodySmall,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1
                                        )
                                        Text(
                                            text = shortDuration(p.durationMs),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Text(
                                        text = "حذف",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.error,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(8.dp))
                                            .clickable(enabled = !busy) { toggleRoomPick(p) }
                                            .padding(horizontal = 6.dp, vertical = 4.dp)
                                    )
                                }
                            }
                            Spacer(Modifier.height(8.dp))
                            SyncButton(
                                text = if (busy) "در حال آپلود…" else "آپلود و ساختن اتاق با ${toPersianDigits(roomPicks.size.toString())} آهنگ",
                                enabled = !busy
                            ) { publishQueue(roomPicks.toList()) }
                        }
                    }
                }
            } else {
                /* ---------------- inside a room ---------------- */
                SettingsGroup(title = if (current.isHost) "اتاق تو (میزبان)" else "اتاق دوستت") {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = if (current.isVideo) Icons.Filled.Movie else Icons.Filled.Audiotrack,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = current.title.ifBlank { current.media?.title.orEmpty().ifBlank { "رسانه" } },
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center
                            )
                        }
                        Spacer(Modifier.height(10.dp))
                        Text(
                            text = "کد اتاق",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = toPersianDigits(current.code).toCharArray().joinToString(" "),
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                            letterSpacing = 2.sp
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = if (current.isHost) "این کد را به دوستت بده تا در بخش «پیوستن به اتاق» واردش کند."
                            else "پخش با میزبان هماهنگ است؛ هر لحظه که او پخش یا مکث کند، برای تو هم همان می‌شود.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                        Spacer(Modifier.height(10.dp))
                        val online = current.members.count { it.online }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Filled.Groups,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = "${toPersianDigits(current.members.size.toString())} عضو · ${toPersianDigits(online.toString())} آنلاین",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (current.members.isNotEmpty()) {
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = current.members.joinToString("، ") { m ->
                                    (if (m.isHost) "میزبان: " else "") + m.name.ifBlank { "کاربر" }
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                        }
                        Spacer(Modifier.height(12.dp))
                        val posSec = (current.positionMs / 1000L).toInt()
                        val durSec = (current.durationMs / 1000L).toInt()
                        Text(
                            text = "${toPersianDigits(posSec.toString())} / ${toPersianDigits(durSec.toString())} ثانیه",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (current.playing) {
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = "در حال پخش",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.Bold
                            )
                        } else {
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = "مکث",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
                Spacer(Modifier.height(14.dp))

                if (current.isVideo) {
                    SettingsGroup(title = "پخش فیلم همگام") {
                        Text(
                            text = "فیلم در پنجرهٔ پخش‌کننده باز می‌شود. آنجا هم پخش و مکث و جابه‌جایی با هماهنگ‌کنندهٔ اتاق یکی می‌ماند.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(10.dp))
                        SyncButton(text = "باز کردن دوبارهٔ پخش‌کنندهٔ فیلم", enabled = true) {
                            openVideoRoom(current)
                        }
                    }
                    Spacer(Modifier.height(14.dp))
                } else if (current.isHost) {
                    SettingsGroup(title = "کنترل پخش (میزبان)") {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            SyncIconButton(
                                icon = Icons.Filled.Forward10,
                                label = "۱۰ ثانیه جلو",
                                modifier = Modifier.weight(1f)
                            ) {
                                val wanted = player.currentPosition() + 10_000L
                                val maxPos = player.state.value.durationMs
                                player.seekTo(if (maxPos > 0L) wanted.coerceAtMost(maxPos) else wanted)
                            }
                            SyncIconButton(
                                icon = if (playState.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                                label = if (playState.isPlaying) "مکث" else "پخش",
                                modifier = Modifier.weight(1f),
                                primary = true
                            ) {
                                val media = current.media
                                val wanted = "link:" + (media?.url.orEmpty())
                                if (media != null && media.url.isNotBlank() && player.state.value.mediaId != wanted) {
                                    player.playUrl(media.url, media.title)
                                } else {
                                    player.togglePlayPause()
                                }
                            }
                            SyncIconButton(
                                icon = Icons.Filled.Replay10,
                                label = "۱۰ ثانیه عقب",
                                modifier = Modifier.weight(1f)
                            ) {
                                player.seekTo((player.currentPosition() - 10_000L).coerceAtLeast(0L))
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            SyncIconButton(
                                icon = Icons.Filled.SkipPrevious,
                                label = "آهنگ قبلی",
                                modifier = Modifier.weight(1f),
                                enabled = current.queue.isNotEmpty()
                            ) { skipTrack("prev") }
                            SyncIconButton(
                                icon = Icons.Filled.SkipNext,
                                label = "آهنگ بعدی",
                                modifier = Modifier.weight(1f),
                                enabled = current.queue.isNotEmpty()
                            ) { skipTrack("next") }
                        }
                        SettingsSectionHint("هر کاری با دکمه‌های پخش‌کننده هم انجام بدهی، برای همهٔ اعضا هم‌زمان اعمال می‌شود. «بعدی» و «قبلی» بین آهنگ‌های صف اتاق جابه‌جا می‌شوند.")
                    }
                    Spacer(Modifier.height(14.dp))
                } else {
                    SettingsGroup(title = "هم‌زمان با میزبان") {
                        Text(
                            text = if (current.playing) "میزبان در حال پخش است؛ تو هم همراه او می‌شنوی."
                            else "میزبان مکث کرده؛ وقتی پخش را ادامه دهد، برای تو هم ادامه پیدا می‌کند.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(8.dp))
                        SyncButton(text = "باز کردن پخش‌کننده", enabled = true) { onOpenPlayer() }
                    }
                    Spacer(Modifier.height(14.dp))
                }

                if (!current.isVideo) {
                    uploadInfo?.let { info ->
                        UploadProgressCard(
                            info = info,
                            onCancel = { uploadCancel.set(true) }
                        )
                        Spacer(Modifier.height(10.dp))
                    }
                    if (current.queue.isNotEmpty()) {
                        SettingsGroup(title = "صف آهنگ‌های اتاق (${toPersianDigits(current.queue.size.toString())})") {
                            current.queue.forEachIndexed { index, q ->
                                if (index > 0) Spacer(Modifier.height(6.dp))
                                val playingThis = index == current.queueIndex
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(
                                            if (playingThis) MaterialTheme.colorScheme.primaryContainer
                                            else MaterialTheme.colorScheme.surfaceContainerHighest
                                        )
                                        .clickable(enabled = current.isHost) { queueAction("play", queueId = q.id) }
                                        .padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = if (playingThis) Icons.Filled.QueueMusic else Icons.Filled.Audiotrack,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = q.title.ifBlank { "آهنگ" },
                                            style = MaterialTheme.typography.bodySmall,
                                            fontWeight = if (playingThis) FontWeight.Bold else FontWeight.Normal,
                                            color = if (playingThis) MaterialTheme.colorScheme.onPrimaryContainer
                                            else MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1
                                        )
                                        Text(
                                            text = (if (playingThis) "در حال پخش · " else "") + shortDuration(q.durationMs),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    if (current.isHost) {
                                        Text(
                                            text = "حذف",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.error,
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(8.dp))
                                                .clickable { queueAction("remove", queueId = q.id) }
                                                .padding(horizontal = 6.dp, vertical = 4.dp)
                                        )
                                    }
                                }
                            }
                            if (current.isHost) {
                                Spacer(Modifier.height(6.dp))
                                SettingsSectionHint("روی هر آهنگ بزن تا برای همه پخش شود. «بعدی» و «قبلی» هم بین همین صف می‌چرخند.")
                            }
                        }
                        Spacer(Modifier.height(14.dp))
                    }

                    if (current.isHost) {
                        SettingsGroup(title = "افزودن آهنگ به صف اتاق") {
                            Text(
                                text = "از آهنگ‌های آپلودی خودت یا کتابخانهٔ برنامه انتخاب کن؛ آپلود می‌شود و به صف اتاق اضافه می‌شود.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(Modifier.height(8.dp))
                            val songs = myMedia.filter { !it.isVideo }.take(12)
                            if (songs.isEmpty() && localTracks.isEmpty()) {
                                Text(
                                    text = "آهنگی برای افزودن پیدا نشد؛ اول از کتابخانهٔ گوشی اسکن کن.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            songs.forEachIndexed { index, item ->
                                if (index > 0) Spacer(Modifier.height(6.dp))
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                                        .padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Audiotrack,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = item.title,
                                        style = MaterialTheme.typography.bodySmall,
                                        maxLines = 1,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Text(
                                        text = "افزودن",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(8.dp))
                                            .clickable(enabled = !busy && current.queue.size < 50) {
                                                queueAction("add", mediaId = item.id)
                                            }
                                            .padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                            }
                            if (localTracks.isNotEmpty()) {
                                Spacer(Modifier.height(10.dp))
                                Text(
                                    text = "از کتابخانهٔ برنامه (اول آپلود می‌شود)",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Spacer(Modifier.height(6.dp))
                                localTracks.take(10).forEachIndexed { index, track ->
                                    if (index > 0) Spacer(Modifier.height(6.dp))
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                                            .padding(horizontal = 10.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = track.title,
                                                style = MaterialTheme.typography.bodySmall,
                                                maxLines = 1
                                            )
                                            Text(
                                                text = listOf(track.artist, shortDuration(track.durationMs))
                                                    .filter { it.isNotBlank() }.joinToString(" · "),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1
                                            )
                                        }
                                        Text(
                                            text = "آپلود و افزودن",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(8.dp))
                                                .clickable(enabled = !busy) {
                                                    addLocalToQueue(
                                                        RoomPick(
                                                            key = "track:${track.id}",
                                                            uri = track.uri,
                                                            kind = "audio",
                                                            title = track.title,
                                                            artist = track.artist,
                                                            durationMs = track.durationMs
                                                        )
                                                    )
                                                }
                                                .padding(horizontal = 8.dp, vertical = 4.dp)
                                        )
                                    }
                                }
                            }
                        }
                        Spacer(Modifier.height(14.dp))
                    }
                }

                SettingsGroup(title = "اتاق") {
                    SyncButton(
                        text = if (current.isHost) "بستن اتاق و پایان برای همه" else "خروج از اتاق",
                        enabled = true,
                        danger = true
                    ) { leaveRoom() }
                }
            }
        }
    }

    sharedCode?.let { share ->
        AlertDialog(
            onDismissRequest = { sharedCode = null },
            title = { Text("کد ارسال به دوست") },
            text = {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = toPersianDigits(share.code).toCharArray().joinToString(" "),
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                        letterSpacing = 2.sp
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "این کد ${toPersianDigits(share.expiresMinutes.toString())} دقیقه معتبر است. دوستت از «دریافت با کد» آن را وارد می‌کند.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { copyCode(share.code) }) {
                    Icon(
                        imageVector = Icons.Filled.ContentCopy,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text("کپی کد")
                }
            },
            dismissButton = {
                TextButton(onClick = { sharedCode = null }) { Text("بستن") }
            }
        )
    }
}

/* ======================== pieces ======================== */

@Composable
private fun PickerChip(
    text: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(
                if (selected) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.surfaceContainerHighest
            )
            .clickable { onClick() }
            .padding(horizontal = 10.dp, vertical = 9.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
            color = if (selected) MaterialTheme.colorScheme.onPrimary
            else MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1
        )
    }
}

@Composable
private fun LibraryPickRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    enabled: Boolean,
    onRoom: () -> Unit,
    onCode: () -> Unit,
    onPlay: (() -> Unit)? = null,
    queued: Boolean = false,
    onQueue: (() -> Unit)? = null
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(
                if (queued) MaterialTheme.colorScheme.primaryContainer
                else MaterialTheme.colorScheme.surfaceContainerHighest
            )
            .padding(12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp)
            )
            Spacer(Modifier.width(8.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1
                )
                if (subtitle.isNotBlank()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                }
            }
            if (onPlay != null) {
                Spacer(Modifier.width(6.dp))
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(MaterialTheme.colorScheme.surface)
                        .clickable { onPlay() },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.PlayArrow,
                        contentDescription = "پخش",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            if (onQueue != null) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .background(
                            if (queued) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.tertiaryContainer
                        )
                        .clickable(enabled = enabled) { onQueue() }
                        .padding(horizontal = 6.dp, vertical = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (queued) "در صف ✓" else "به صف",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (queued) MaterialTheme.colorScheme.onPrimary
                        else MaterialTheme.colorScheme.onTertiaryContainer,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                }
            }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(10.dp))
                    .background(
                        if (enabled) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.surfaceContainerHighest
                    )
                    .clickable(enabled = enabled) { onRoom() }
                    .padding(horizontal = 6.dp, vertical = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "اتاق",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (enabled) MaterialTheme.colorScheme.onPrimary
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = FontWeight.Bold
                )
            }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(10.dp))
                    .background(
                        if (enabled) MaterialTheme.colorScheme.secondaryContainer
                        else MaterialTheme.colorScheme.surfaceContainerHighest
                    )
                    .clickable(enabled = enabled) { onCode() }
                    .padding(horizontal = 6.dp, vertical = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "کد ارسال",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (enabled) MaterialTheme.colorScheme.onSecondaryContainer
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

/** Short m:ss label for a track or film, in Persian digits. */
private fun shortDuration(ms: Long): String {
    if (ms <= 0L) return ""
    val totalSec = ms / 1000L
    val min = totalSec / 60
    val sec = totalSec % 60
    return toPersianDigits(String.format(java.util.Locale.US, "%d:%02d", min, sec))
}


@Composable
private fun SyncButton(
    text: String,
    enabled: Boolean,
    danger: Boolean = false,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(46.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(
                when {
                    !enabled -> MaterialTheme.colorScheme.surfaceContainerHighest
                    danger -> MaterialTheme.colorScheme.errorContainer
                    else -> MaterialTheme.colorScheme.primary
                }
            )
            .clickable(enabled = enabled) { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            color = when {
                !enabled -> MaterialTheme.colorScheme.onSurfaceVariant
                danger -> MaterialTheme.colorScheme.onErrorContainer
                else -> MaterialTheme.colorScheme.onPrimary
            },
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
private fun SyncIconButton(
    icon: ImageVector,
    label: String,
    modifier: Modifier = Modifier,
    primary: Boolean = false,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(
                when {
                    !enabled -> MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.5f)
                    primary -> MaterialTheme.colorScheme.primary
                    else -> MaterialTheme.colorScheme.surfaceContainerHighest
                }
            )
            .clickable(enabled = enabled) { onClick() }
            .padding(vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = when {
                !enabled -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                primary -> MaterialTheme.colorScheme.onPrimary
                else -> MaterialTheme.colorScheme.primary
            },
            modifier = Modifier.size(24.dp)
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = when {
                !enabled -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                primary -> MaterialTheme.colorScheme.onPrimary
                else -> MaterialTheme.colorScheme.onSurfaceVariant
            }
        )
    }
}

private fun toEnglishDigits(input: String): String = buildString {
    for (ch in input) {
        val d = when (ch) {
            in '۰'..'۹' -> ch - '۰'
            in '٠'..'٩' -> ch - '٠'
            else -> -1
        }
        if (d in 0..9) append(('0' + d)) else append(ch)
    }
}

private fun toPersianDigits(input: String): String = buildString {
    for (ch in input) {
        if (ch in '0'..'9') append(('۰' + (ch - '0'))) else append(ch)
    }
}
