package ir.nava.player.ui.screens.settings

import android.content.Context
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
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Podcasts
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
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
import ir.nava.player.ui.components.SettingsGroup
import ir.nava.player.ui.components.SettingsPage
import ir.nava.player.ui.components.SettingsSectionHint
import ir.nava.player.ui.video.VideoPlayerActivity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * «پخش همگام»: the host picks a song or film and gets a 6-digit room code.
 * Friends type the code and their playback follows the host — play, pause and
 * seek stay together for both songs and films.
 */
@Composable
fun SyncScreen(
    player: PlayerViewModel,
    onBack: () -> Unit,
    onOpenPlayer: () -> Unit
) {
    val context = LocalContext.current
    val store = remember { AccountStore(context) }
    val scope = rememberCoroutineScope()
    val revision = AccountStore.revision
    val loggedIn = remember(revision) { store.loggedIn }
    val subActive = remember(revision) { store.subActive }
    val playState by player.state.collectAsState()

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

    fun showNotice(text: String?, error: Boolean = false) {
        notice = text
        noticeError = error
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

    fun joinRoom() {
        val code = toEnglishDigits(codeInput).filter { it.isDigit() }
        if (code.length != 6) {
            showNotice("کد شش رقمی اتاق را کامل وارد کن.", true)
            return
        }
        if (busy) return
        busy = true
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching { AccountApi.syncJoin(store.token, code) }
            }
            busy = false
            result.fold(
                onSuccess = { r ->
                    codeInput = ""
                    enterRoom(r)
                },
                onFailure = { error ->
                    if ((error as? AccountApi.ApiError)?.status == 401) {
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
        val token = store.token
        val close = r.isHost
        room = null
        videoCode = null
        if (r.isHost) {
            runCatching { player.pause() }
        }
        scope.launch {
            withContext(Dispatchers.IO) { AccountApi.syncLeave(token, r.code, close = close) }
        }
        showNotice(if (close) "اتاق بسته شد." else "از اتاق خارج شدی.")
    }

    LaunchedEffect(Unit) {
        if (store.loggedIn) {
            val cfg = withContext(Dispatchers.IO) { runCatching { AccountApi.config() }.getOrNull() }
            cfg?.let { syncEnabled = it.media.syncEnabled }
            loadMedia()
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

    // Member: follow the host's room state for a song.
    LaunchedEffect(room?.code, room?.isVideo, room?.isHost) {
        val r = room ?: return@LaunchedEffect
        if (r.isHost || r.isVideo) return@LaunchedEffect
        val token = store.token
        var since = r.version
        while (isActive) {
            val res = withContext(Dispatchers.IO) {
                runCatching { AccountApi.syncState(token, r.code, since = since, wait = true) }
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
            if (r != null && store.token.isNotBlank()) {
                val token = store.token
                val close = r.isHost
                scope.launch {
                    withContext(Dispatchers.IO) { AccountApi.syncLeave(token, r.code, close = close) }
                }
            }
        }
    }

    SettingsPage(
        title = "پخش همگام",
        subtitle = "آهنگ یا فیلم را با دوستانت هم‌زمان ببین و بشنو",
        onBack = onBack
    ) {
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

        if (!loggedIn) {
            SettingsGroup(title = "ورود لازم است") {
                Text(
                    text = "برای ساختن اتاق پخش همگام یا پیوستن به آن، اول از «آوای من» با شماره موبایلت وارد حساب شو.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(Modifier.height(14.dp))
        } else if (!syncEnabled) {
            SettingsGroup(title = "پخش همگام") {
                Text(
                    text = "پخش همگام توسط مدیریت موقتاً غیرفعال شده است.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }
        } else {
            val current = room
            if (current == null) {
                /* ---------------- no room yet ---------------- */
                SettingsGroup(title = "پیوستن به اتاق دوستت") {
                    Text(
                        text = "اگر دوستت یک کد شش‌رقمی اتاق برایت فرستاده، همین‌جا واردش کن تا با هم هم‌زمان ببینید یا بشنوید.",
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

                if (!subActive) {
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
                            text = "یکی از آهنگ‌ها یا فیلم‌هایی که فرستاده‌ای یا برایت فرستاده‌اند را انتخاب کن؛ کد شش‌رقمی اتاق ساخته می‌شود.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(10.dp))
                        if (loadingMedia && myMedia.isEmpty()) {
                            Text(
                                text = "در حال دریافت…",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else if (myMedia.isEmpty()) {
                            Text(
                                text = "هنوز رسانه‌ای برای پخش همگام نداری؛ اول از «ارسال به دوست» یک آهنگ یا فیلم آپلود کن.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            myMedia.forEachIndexed { index, item ->
                                if (index > 0) Spacer(Modifier.height(8.dp))
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(MaterialTheme.colorScheme.surfaceContainerHighest)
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
                                            text = item.title,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = listOf(
                                                if (item.isVideo) "فیلم" else "آهنگ",
                                                item.sizeText
                                            ).filter { it.isNotBlank() }.joinToString(" · "),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Spacer(Modifier.width(8.dp))
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(MaterialTheme.colorScheme.primary)
                                            .clickable(enabled = !busy) { createRoom(item.id) }
                                            .padding(horizontal = 12.dp, vertical = 8.dp)
                                    ) {
                                        Text(
                                            text = "ساختن اتاق",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onPrimary,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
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
                                val next = (player.currentPosition() + 10_000L)
                                    .coerceAtMost(if (player.state.value.durationMs > 0) player.state.value.durationMs else next)
                                player.seekTo(next)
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
}

/* ======================== pieces ======================== */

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
