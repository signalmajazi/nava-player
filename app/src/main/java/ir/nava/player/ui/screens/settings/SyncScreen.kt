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
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Send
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
    var busy by remember { mutableStateOf(false) }

    var room by remember { mutableStateOf<AccountApi.ApiRoom?>(null) }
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
    val handler = remember { Handler(Looper.getMainLooper()) }
    var uploadInfo by remember { mutableStateOf<UploadProgressInfo?>(null) }
    val uploadCancel = remember { AtomicBoolean(false) }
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
        room = r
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
     * Uploads a song or film picked from the app's own library, then either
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
        uploadInfo = UploadProgressInfo(title = title, index = 1, total = 1, sentBytes = 0L, totalBytes = 0L)
        showNotice(null)
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val up = AccountApi.mediaUpload(
                        token = store.token,
                        resolver = context.contentResolver,
                        uri = uri,
                        kind = kind,
                        title = title.take(150),
                        artist = artist.take(110),
                        durationMs = durationMs,
                        onProgress = { sent, total ->
                            handler.post {
                                uploadInfo = uploadInfo?.copy(sentBytes = sent, totalBytes = total)
                            }
                        },
                        isCancelled = { uploadCancel.get() }
                    )
                    if (asRoom) {
                        Triple(up.media, AccountApi.syncCreate(store.token, up.media.id), null)
                    } else {
                        // The upload response already carries the automatic 6-digit code.
                        val share = up.share ?: AccountApi.mediaSend(store.token, up.media.id)
                        Triple(up.media, null, share)
                    }
                }
            }
            busy = false
            uploadInfo = null
            result.fold(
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
        room = null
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
                updated.onSuccess { room = it }
                if (updated.isFailure) {
                    val code = (updated.exceptionOrNull() as? AccountApi.ApiError)?.code
                    if (code == "room_not_found" || code == "unauthorized") break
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
                    room = null
                    showNotice("میزبان اتاق را بست.", true)
                    break
                }
                delay(1500L)
                continue
            }
            since = fresh.version
            room = fresh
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
                                        LibraryPickRow(
                                            icon = Icons.Filled.Audiotrack,
                                            title = track.title,
                                            subtitle = listOf(track.artist, shortDuration(track.durationMs))
                                                .filter { it.isNotBlank() }.joinToString(" · "),
                                            enabled = !busy,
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
                                    LibraryPickRow(
                                        icon = if (item.isVideo) Icons.Filled.Movie else Icons.Filled.Audiotrack,
                                        title = item.title,
                                        subtitle = listOf(
                                            if (item.isVideo) "فیلم" else "آهنگ",
                                            item.sizeText
                                        ).filter { it.isNotBlank() }.joinToString(" · "),
                                        enabled = !busy,
                                        onRoom = { createRoom(item.id) },
                                        onCode = { sendExisting(item.id) }
                                    )
                                }
                            }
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
                        SettingsSectionHint("هر کاری با دکمه‌های پخش‌کننده هم انجام بدهی، برای همهٔ اعضا هم‌زمان اعمال می‌شود.")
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
    onCode: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHighest)
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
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
        Spacer(Modifier.width(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(
                        if (enabled) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.surfaceContainerHighest
                    )
                    .clickable(enabled = enabled) { onRoom() }
                    .padding(horizontal = 9.dp, vertical = 8.dp)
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
                    .clip(RoundedCornerShape(10.dp))
                    .background(
                        if (enabled) MaterialTheme.colorScheme.secondaryContainer
                        else MaterialTheme.colorScheme.surfaceContainerHighest
                    )
                    .clickable(enabled = enabled) { onCode() }
                    .padding(horizontal = 9.dp, vertical = 8.dp)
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
    onClick: () -> Unit
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(
                if (primary) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.surfaceContainerHighest
            )
            .clickable { onClick() }
            .padding(vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = if (primary) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(24.dp)
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = if (primary) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant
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
