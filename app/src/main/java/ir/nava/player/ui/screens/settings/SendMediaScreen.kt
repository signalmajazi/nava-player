package ir.nava.player.ui.screens.settings

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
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
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Send
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ir.nava.player.data.AccountApi
import ir.nava.player.data.AccountStore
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
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicBoolean

/** One song or film chosen from the AVA player library for sending. */
private data class PickedItem(
    val key: String,
    val uri: Uri,
    val kind: String,
    val title: String,
    val artist: String,
    val durationMs: Long,
    val sizeBytes: Long
)

/**
 * «ارسال به دوست»: the AVA player sits at the top, connected to the app's
 * player. Songs and films are picked only from the AVA player's own library
 * (never images), uploaded with a live progress card, and a 6-digit code is
 * made automatically for every uploaded file.
 */
@Composable
fun SendMediaScreen(
    player: PlayerViewModel,
    library: LibraryViewModel,
    onBack: () -> Unit,
    onOpenPlayer: () -> Unit,
    onOpenSync: (String) -> Unit = {}
) {
    val context = LocalContext.current
    val store = remember { AccountStore(context) }
    val scope = rememberCoroutineScope()
    val revision = AccountStore.revision
    val loggedIn = remember(revision) { store.loggedIn }
    val subActive = remember(revision) { store.subActive }
    val localTracks by library.tracks.collectAsState()
    val localVideos by library.videos.collectAsState()

    var tab by remember { mutableIntStateOf(0) } // 0 = send, 1 = receive
    var notice by remember { mutableStateOf<String?>(null) }
    var noticeError by remember { mutableStateOf(false) }

    var config by remember { mutableStateOf<AccountApi.ApiConfig?>(null) }

    val mediaCfg = config?.media
    val uploadAllowed = mediaCfg?.uploadEnabled ?: true
    val requiresSub = mediaCfg?.uploadRequiresSub ?: true
    val canUpload = loggedIn && uploadAllowed && !(requiresSub && !subActive)

    var myMedia by remember { mutableStateOf<List<AccountApi.ApiMedia>>(emptyList()) }
    var quota by remember { mutableStateOf<AccountApi.ApiQuota?>(null) }
    var loadingMine by remember { mutableStateOf(false) }

    var inbox by remember { mutableStateOf<List<AccountApi.ApiMedia>>(emptyList()) }
    var loadingInbox by remember { mutableStateOf(false) }

    // Library picker.
    var pickSource by remember { mutableIntStateOf(0) } // 0 songs, 1 films, 2 uploaded
    var libraryQuery by remember { mutableStateOf("") }
    val picked = remember { mutableStateListOf<PickedItem>() }

    // Upload progress + auto-made codes. Uploads run in UploadCenter so leaving
    // the screen or opening the full player never stops them.
    val uploadInfo by UploadCenter.progress.collectAsState()
    val sending by UploadCenter.busy.collectAsState()
    val screenAlive = remember { AtomicBoolean(true) }
    DisposableEffect(Unit) {
        onDispose { screenAlive.set(false) }
    }
    var makingRoomFor by remember { mutableStateOf(0) }
    val generatedCodes = remember { mutableStateListOf<AccountApi.ApiShareCode>() }
    var creatingCodeFor by remember { mutableStateOf(0) }

    var codeInput by remember { mutableStateOf("") }
    var redeeming by remember { mutableStateOf(false) }
    var nowMs by remember { mutableStateOf(System.currentTimeMillis()) }

    fun showNotice(text: String?, error: Boolean = false) {
        notice = text
        noticeError = error
    }

    fun copyText(text: String, label: String = "کپی شد.") {
        runCatching {
            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            cm.setPrimaryClip(ClipData.newPlainText("کد آوا", text))
            showNotice(label)
        }
    }

    fun loadMine() {
        if (!store.loggedIn) return
        loadingMine = true
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching { AccountApi.mediaMine(store.token) }
            }
            loadingMine = false
            result.fold(
                onSuccess = {
                    myMedia = it.items
                    quota = it.quota
                },
                onFailure = { showNotice(it.message ?: "دریافت رسانه‌هایت ناموفق بود.", true) }
            )
        }
    }

    fun loadInbox() {
        if (!store.loggedIn) return
        loadingInbox = true
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching { AccountApi.inbox(store.token) }
            }
            loadingInbox = false
            result.fold(
                onSuccess = { inbox = it },
                onFailure = { showNotice(it.message ?: "دریافت صندوق ورودی ناموفق بود.", true) }
            )
        }
    }

    fun addCode(share: AccountApi.ApiShareCode) {
        generatedCodes.removeAll { it.code == share.code }
        generatedCodes.add(0, share)
        nowMs = System.currentTimeMillis()
    }

    /** Makes a 6-digit send code for a media the user already uploaded. */
    fun shareFor(mediaId: Int) {
        if (creatingCodeFor != 0) return
        creatingCodeFor = mediaId
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching { AccountApi.mediaSend(store.token, mediaId) }
            }
            creatingCodeFor = 0
            result.fold(
                onSuccess = { share ->
                    addCode(share)
                    showNotice("کد ${toPersianDigits(share.code)} خودکار ساخته شد؛ به دوستت بده.")
                },
                onFailure = { error ->
                    if ((error as? AccountApi.ApiError)?.status == 401) {
                        store.clear()
                        showNotice("نشست منقضی شد؛ دوباره وارد شو.", true)
                    } else {
                        showNotice(error.message ?: "ساختن کد ارسال ناموفق بود.", true)
                    }
                }
            )
        }
    }

    /** Opens an existing uploaded media as a room for everyone with the code. */
    fun roomForExisting(mediaId: Int) {
        if (makingRoomFor != 0) return
        makingRoomFor = mediaId
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching { AccountApi.syncCreate(store.token, mediaId) }
            }
            makingRoomFor = 0
            result.fold(
                onSuccess = { room ->
                    showNotice("اتاق ساخته شد؛ کد ${toPersianDigits(room.code)} را به دوستت بده.")
                    onOpenSync(room.code)
                },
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

    /**
     * Uploads every picked song/film one after another, showing live bytes and
     * how many files are left. Each upload makes its own code automatically;
     * with [asRoom] (single item) it opens a shared room instead.
     */
    fun uploadPicked(items: List<PickedItem>, asRoom: Boolean) {
        if (sending || makingRoomFor != 0) return
        if (!store.loggedIn) {
            showNotice("برای ارسال و ساختن کد، اول از «آوای من» وارد حساب شو.", true)
            return
        }
        if (items.isEmpty()) return
        if (requiresSub && !subActive) {
            showNotice("برای ارسال رسانه اول اشتراک فعال بگیر.", true)
            return
        }
        UploadCenter.cancel.set(false)
        showNotice(null)
        UploadCenter.start {
            var okCount = 0
            val failures = ArrayList<String>()
            var createdRoom: AccountApi.ApiRoom? = null
            var stop = false
            for ((idx, item) in items.withIndex()) {
                if (UploadCenter.cancel.get()) {
                    stop = true
                    break
                }
                var speedBps = 0L
                var lastSent = 0L
                var lastAt = System.currentTimeMillis()
                UploadCenter.setProgress(
                    UploadProgressInfo(
                        title = item.title,
                        index = idx + 1,
                        total = items.size,
                        sentBytes = 0L,
                        totalBytes = item.sizeBytes
                    )
                )
                val result = withContext(Dispatchers.IO) {
                    runCatching {
                        AccountApi.mediaUpload(
                            token = store.token,
                            resolver = context.contentResolver,
                            uri = item.uri,
                            kind = item.kind,
                            title = item.title.take(150),
                            artist = item.artist.take(110),
                            durationMs = item.durationMs,
                            onProgress = { sent, total ->
                                val now = System.currentTimeMillis()
                                val dt = now - lastAt
                                if (dt >= 300L && sent >= lastSent) {
                                    val inst = ((sent - lastSent) * 1000L) / dt
                                    speedBps = if (speedBps <= 0L) inst else (speedBps * 3 + inst) / 4
                                    lastSent = sent
                                    lastAt = now
                                }
                                UploadCenter.patchBytes(sent, total, speedBps)
                            },
                            isCancelled = { UploadCenter.cancel.get() },
                            onWaiting = { msg -> UploadCenter.patchWaiting(msg) }
                        )
                    }
                }
                val up = result.getOrNull()
                if (up == null) {
                    val error = result.exceptionOrNull()
                    val code = (error as? AccountApi.ApiError)?.code
                    if (code == "cancelled") {
                        stop = true
                        break
                    }
                    if ((error as? AccountApi.ApiError)?.status == 401) {
                        store.clear()
                        failures.add("نشست منقضی شد؛ دوباره وارد شو.")
                        stop = true
                        break
                    }
                    failures.add("«${item.title}»: ${error?.message ?: "آپلود ناموفق بود."}")
                    continue
                }
                okCount++
                quota = up.quota
                if (asRoom) {
                    val roomResult = withContext(Dispatchers.IO) {
                        runCatching { AccountApi.syncCreate(store.token, up.media.id) }
                    }
                    roomResult.fold(
                        onSuccess = { createdRoom = it },
                        onFailure = { failures.add(it.message ?: "ساختن اتاق ناموفق بود.") }
                    )
                } else {
                    val share = up.share ?: withContext(Dispatchers.IO) {
                        runCatching { AccountApi.mediaSend(store.token, up.media.id) }.getOrNull()
                    }
                    if (share != null) {
                        addCode(share)
                    } else {
                        failures.add("«${item.title}» آپلود شد ولی ساختن کد ناموفق بود.")
                    }
                }
            }
            if (okCount > 0) {
                picked.clear()
                loadMine()
            }
            if (!screenAlive.get()) return@start
            val room = createdRoom
            when {
                room != null -> {
                    showNotice("اتاق با کد ${toPersianDigits(room.code)} ساخته شد؛ دوستت با همین کد وارد می‌شود.")
                    onOpenSync(room.code)
                }
                stop -> showNotice(if (okCount > 0) "آپلود متوقف شد؛ $okCount فایل انجام شد." else "آپلود لغو شد.", okCount == 0)
                failures.isNotEmpty() -> showNotice(failures.joinToString("\n"), true)
                okCount > 0 -> showNotice(
                    if (okCount == 1) "آپلود تمام شد و کد شش‌رقمی خودکار ساخته شد."
                    else "آپلود تمام شد؛ برای هر $okCount فایل کد شش‌رقمی خودکار ساخته شد."
                )
            }
        }
    }

    fun redeem() {
        val code = toEnglishDigits(codeInput).filter { it.isDigit() }
        if (code.length != 6) {
            showNotice("کد شش رقمی را کامل وارد کن.", true)
            return
        }
        redeeming = true
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching { AccountApi.mediaRedeem(store.token, code) }
            }
            redeeming = false
            result.fold(
                onSuccess = { res ->
                    codeInput = ""
                    loadInbox()
                    showNotice("رسانه از طرف ${res.fromName.ifBlank { "دوستت" }} دریافت شد و به صندوقت اضافه شد.")
                },
                onFailure = { error ->
                    if ((error as? AccountApi.ApiError)?.status == 401) {
                        store.clear()
                        showNotice("نشست منقضی شد؛ دوباره وارد شو.", true)
                    } else {
                        showNotice(error.message ?: "این کد پذیرفته نشد.", true)
                    }
                }
            )
        }
    }

    fun removeInbox(item: AccountApi.ApiMedia) {
        scope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching { AccountApi.inboxDelete(store.token, item.inboxId) }.isSuccess
            }
            if (ok) {
                inbox = inbox.filterNot { it.inboxId == item.inboxId }
            } else {
                showNotice("حذف از صندوق ناموفق بود.", true)
            }
        }
    }

    fun play(item: AccountApi.ApiMedia) {
        if (item.url.isBlank()) {
            showNotice("لینک این رسانه در دسترس نیست.", true)
            return
        }
        if (item.isVideo) {
            player.pause()
            context.startActivity(
                VideoPlayerActivity.intentForUrl(context, item.url, item.title, item.mime.ifBlank { null })
            )
        } else {
            player.playUrl(item.url, item.title)
        }
    }

    /** Plays a picked library item straight in the AVA player, even while uploading. */
    fun playPicked(item: PickedItem) {
        if (item.kind == "video") {
            val video = localVideos.firstOrNull { "video:${it.id}" == item.key }
            player.pause()
            if (video != null) {
                context.startActivity(VideoPlayerActivity.intent(context, video))
            } else {
                context.startActivity(
                    VideoPlayerActivity.intentForUrl(context, item.uri.toString(), item.title, null)
                )
            }
        } else {
            val track = localTracks.firstOrNull { "track:${it.id}" == item.key }
            if (track != null) player.playTrack(track)
            else player.playUrl(item.uri.toString(), item.title)
        }
    }

    fun togglePick(item: PickedItem) {
        val existing = picked.indexOfFirst { it.key == item.key }
        if (existing >= 0) picked.removeAt(existing) else picked.add(item)
    }

    LaunchedEffect(Unit) {
        val result = withContext(Dispatchers.IO) { runCatching { AccountApi.config() } }
        result.onSuccess { config = it }
    }
    LaunchedEffect(loggedIn) {
        if (loggedIn) {
            loadMine()
            loadInbox()
        }
    }
    LaunchedEffect(generatedCodes.size) {
        if (generatedCodes.isNotEmpty()) {
            while (true) {
                nowMs = System.currentTimeMillis()
                delay(1000L)
            }
        }
    }

    SettingsPage(
        title = "ارسال به دوست",
        subtitle = "پلیر آوا همین‌جاست؛ آهنگ یا فیلم را انتخاب کن، کد شش‌رقمی خودکار ساخته می‌شود",
        onBack = onBack
    ) {
        ConnectedPlayerDock(player = player, onOpenPlayer = onOpenPlayer)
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

        // Tabs
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                .padding(4.dp)
        ) {
            listOf("ارسال با کد", "دریافت با کد").forEachIndexed { index, label ->
                val selected = tab == index
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(40.dp)
                        .clip(RoundedCornerShape(11.dp))
                        .background(
                            if (selected) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.surfaceContainerHighest
                        )
                        .clickable { tab = index },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelLarge,
                        color = if (selected) MaterialTheme.colorScheme.onPrimary
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
                    )
                }
            }
        }
        Spacer(Modifier.height(14.dp))

        if (tab == 0) {
            /* ---------------- send ---------------- */
            // Upload/send comes first, right under the player, so the user sees it
            // immediately without scrolling.
            uploadInfo?.let { info ->
                UploadProgressCard(
                    info = info,
                    onCancel = { UploadCenter.cancel.set(true) }
                )
                Spacer(Modifier.height(12.dp))
            }
            if (canUpload) {
                SettingsGroup(title = "ارسال و آپلود") {
                    if (picked.isEmpty() && !sending) {
                        Text(
                            text = "از کتابخانهٔ پایین آهنگ یا فیلم انتخاب کن؛ همین‌جا دکمهٔ آپلود ظاهر می‌شود و پیشرفت با درصد، مگابایت و سرعت نشان داده می‌شود.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        Text(
                            text = if (sending) "در حال آپلود است؛ اگر اینترنت قطع شود متوقف نمی‌شود و خودکار ادامه می‌یابد."
                            else "برای هر فایل جداگانه آپلود می‌شود و کد شش‌رقمی خودکار می‌گیرد. برای ساختن اتاق فقط یک مورد انتخاب کن.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(8.dp))
                        picked.toList().forEachIndexed { index, item ->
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
                                    imageVector = if (item.kind == "video") Icons.Filled.Movie else Icons.Filled.Audiotrack,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = item.title,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = listOf(
                                            if (item.kind == "video") "فیلم" else "آهنگ",
                                            item.artist,
                                            shortDuration(item.durationMs)
                                        ).filter { it.isNotBlank() }.joinToString(" · "),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .size(32.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(MaterialTheme.colorScheme.surface)
                                        .clickable { playPicked(item) },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.PlayArrow,
                                        contentDescription = "پخش همین آهنگ",
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    text = "حذف",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.error,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable(enabled = !sending) { togglePick(item) }
                                        .padding(horizontal = 8.dp, vertical = 6.dp)
                                )
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                        ActionButton(
                            text = if (sending) "در حال آپلود…" else "آپلود و ساختن کد خودکار (${toPersianDigits(picked.size.toString())})",
                            enabled = !sending
                        ) { uploadPicked(picked.toList(), asRoom = false) }
                        if (picked.size == 1) {
                            Spacer(Modifier.height(8.dp))
                            ActionButton(
                                text = if (sending) "در حال ساختن اتاق…" else "ساختن اتاق و گرفتن کد اتاق",
                                enabled = !sending,
                                secondary = true
                            ) { uploadPicked(picked.toList(), asRoom = true) }
                        }
                        if (sending) {
                            Spacer(Modifier.height(8.dp))
                            ActionButton(
                                text = "لغو آپلود",
                                enabled = true,
                                secondary = true
                            ) { UploadCenter.cancel.set(true) }
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "پاک کردن انتخاب‌ها",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable(enabled = !sending) { picked.clear() }
                                .padding(vertical = 6.dp),
                            textAlign = TextAlign.Center
                        )
                    }
                }
                Spacer(Modifier.height(14.dp))
            }

            SettingsGroup(title = "سهمیهٔ ارسال") {
                val q = quota
                if (q != null && q.limitBytes > 0L) {
                    val fraction = (q.usedBytes.toFloat() / q.limitBytes.toFloat()).coerceIn(0f, 1f)
                    LinearProgressIndicator(
                        progress = { fraction },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .clip(RoundedCornerShape(50))
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "استفاده‌شده: ${q.usedText} از ${q.limitText} این ماه",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else if (q != null) {
                    Text(
                        text = "استفاده‌شده این ماه: ${q.usedText} · سهمیه: نامحدود",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    Text(
                        text = if (loggedIn) "سهمیه پس از دریافت اطلاعات نمایش داده می‌شود."
                        else "برای دیدن سهمیه از «آوای من» وارد حساب شو.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                val maxMb = store.limitMaxUploadMb
                if (maxMb > 0) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "حداکثر حجم هر فایل در پلن تو: ${toPersianDigits(maxMb.toString())} مگابایت",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Spacer(Modifier.height(14.dp))

            if (!uploadAllowed) {
                SettingsGroup(title = "ارسال رسانه") {
                    Text(
                        text = "ارسال رسانه توسط مدیریت موقتاً غیرفعال شده است.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
                Spacer(Modifier.height(14.dp))
            } else if (!loggedIn) {
                SettingsGroup(title = "ورود لازم است") {
                    Text(
                        text = "برای ارسال آهنگ و فیلم و گرفتن کد شش‌رقمی، اول از «آوای من» با شماره موبایلت وارد حساب شو. " +
                            "پلیر بالا همین حالا به آهنگ‌های گوشی وصل است و می‌توانی گوش بدهی.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(Modifier.height(14.dp))
            } else if (requiresSub && !subActive) {
                SettingsGroup(title = "اشتراک لازم است") {
                    Text(
                        text = "برای ارسال آهنگ و فیلم به دوستانت اول اشتراک فعال بگیر. " +
                            "از «آوای من» یکی از پلن‌ها را انتخاب کن یا کد فعال‌سازی وارد کن.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(Modifier.height(14.dp))
            }

            /* ---------------- auto-made codes ---------------- */
            if (generatedCodes.isNotEmpty()) {
                SettingsGroup(title = "کدهای ساخته‌شده (${toPersianDigits(generatedCodes.size.toString())})") {
                    Text(
                        text = "کدها خودکار ساخته شدند؛ هر کدام را برای دوستت بفرست تا در «دریافت با کد» وارد کند.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(8.dp))
                    generatedCodes.forEachIndexed { index, share ->
                        if (index > 0) Spacer(Modifier.height(8.dp))
                        val leftSec = ((share.expiresAtMs - nowMs).coerceAtLeast(0L) / 1000L).toInt()
                        val mm = leftSec / 60
                        val ss = leftSec % 60
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .background(MaterialTheme.colorScheme.primaryContainer)
                                .padding(12.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            share.media?.let {
                                Text(
                                    text = it.title,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = toPersianDigits(share.code).toCharArray().joinToString(" "),
                                style = MaterialTheme.typography.headlineMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary,
                                letterSpacing = 2.sp
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = if (leftSec > 0)
                                    "معتبر تا ${toPersianDigits(mm.toString())}:${toPersianDigits(ss.toString().padStart(2, '0'))} دقیقهٔ دیگر"
                                else "منقضی شد",
                                style = MaterialTheme.typography.bodySmall,
                                color = if (leftSec > 0) MaterialTheme.colorScheme.onPrimaryContainer
                                else MaterialTheme.colorScheme.error
                            )
                            Spacer(Modifier.height(8.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                SmallPillButton(
                                    icon = Icons.Filled.ContentCopy,
                                    text = "کپی کد",
                                    modifier = Modifier.weight(1f)
                                ) { copyText(share.code, "کد ${toPersianDigits(share.code)} کپی شد.") }
                                SmallPillButton(
                                    icon = Icons.Filled.Delete,
                                    text = "بستن",
                                    modifier = Modifier.weight(1f),
                                    danger = true
                                ) { generatedCodes.remove(share) }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(14.dp))
            }

            /* ---------------- picker from AVA library ---------------- */
            if (canUpload) {
                SettingsGroup(title = "انتخاب از کتابخانهٔ آوا پلیر") {
                    Text(
                        text = "فقط آهنگ‌ها و فیلم‌های خود پلیر آوا را می‌شود فرستاد یا در اتاق گذاشت؛ عکس فرستاده نمی‌شود.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(10.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        PickerChip(
                            text = "آهنگ‌ها (${toPersianDigits(localTracks.size.toString())})",
                            selected = pickSource == 0,
                            modifier = Modifier.weight(1f)
                        ) { pickSource = 0 }
                        PickerChip(
                            text = "فیلم‌ها (${toPersianDigits(localVideos.size.toString())})",
                            selected = pickSource == 1,
                            modifier = Modifier.weight(1f)
                        ) { pickSource = 1 }
                        PickerChip(
                            text = "آپلودی‌ها",
                            selected = pickSource == 2,
                            modifier = Modifier.weight(1f)
                        ) { pickSource = 2 }
                    }
                    Spacer(Modifier.height(8.dp))

                    if (pickSource != 2) {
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
                    }

                    val q = libraryQuery.trim()
                    when (pickSource) {
                        0 -> {
                            val list = localTracks.filter {
                                q.isBlank() || it.title.contains(q, true) || it.artist.contains(q, true)
                            }.take(50)
                            if (list.isEmpty()) {
                                SettingsSectionHint("آهنگی در کتابخانهٔ آوا پلیر پیدا نشد؛ اول از بخش کتابخانه گوشی را اسکن کن.")
                            } else {
                                list.forEachIndexed { index, track ->
                                    if (index > 0) Spacer(Modifier.height(8.dp))
                                    val item = PickedItem(
                                        key = "track:${track.id}",
                                        uri = track.uri,
                                        kind = "audio",
                                        title = track.title,
                                        artist = track.artist,
                                        durationMs = track.durationMs,
                                        sizeBytes = 0L
                                    )
                                    val isPicked = picked.any { it.key == item.key }
                                    PickableRow(
                                        icon = Icons.Filled.Audiotrack,
                                        title = track.title,
                                        subtitle = listOf(track.artist, shortDuration(track.durationMs))
                                            .filter { it.isNotBlank() }.joinToString(" · "),
                                        picked = isPicked,
                                        enabled = !sending,
                                        onToggle = { togglePick(item) },
                                        onPlay = { player.playTrack(track) }
                                    )
                                }
                            }
                        }
                        1 -> {
                            val list = localVideos.filter {
                                q.isBlank() || it.title.contains(q, true)
                            }.take(50)
                            if (list.isEmpty()) {
                                SettingsSectionHint("فیلمی در کتابخانهٔ آوا پلیر پیدا نشد؛ اول از بخش کتابخانه گوشی را اسکن کن.")
                            } else {
                                list.forEachIndexed { index, video ->
                                    if (index > 0) Spacer(Modifier.height(8.dp))
                                    val item = PickedItem(
                                        key = "video:${video.id}",
                                        uri = video.uri,
                                        kind = "video",
                                        title = video.title,
                                        artist = "",
                                        durationMs = video.durationMs,
                                        sizeBytes = video.sizeBytes
                                    )
                                    val isPicked = picked.any { it.key == item.key }
                                    PickableRow(
                                        icon = Icons.Filled.Movie,
                                        title = video.title,
                                        subtitle = shortDuration(video.durationMs),
                                        picked = isPicked,
                                        enabled = !sending,
                                        onToggle = { togglePick(item) },
                                        onPlay = {
                                            player.pause()
                                            context.startActivity(VideoPlayerActivity.intent(context, video))
                                        }
                                    )
                                }
                            }
                        }
                        else -> {
                            if (loadingMine && myMedia.isEmpty()) {
                                Text(
                                    text = "در حال دریافت…",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            } else if (myMedia.isEmpty()) {
                                SettingsSectionHint("هنوز رسانه‌ای آپلود نکرده‌ای؛ از آهنگ‌ها یا فیلم‌های پلیر انتخاب کن.")
                            } else {
                                myMedia.forEachIndexed { index, item ->
                                    if (index > 0) Spacer(Modifier.height(8.dp))
                                    UploadedMediaRow(
                                        item = item,
                                        busy = sending || makingRoomFor != 0 || creatingCodeFor != 0,
                                        creatingCode = creatingCodeFor == item.id,
                                        makingRoom = makingRoomFor == item.id,
                                        onPlay = { play(item) },
                                        onCode = { shareFor(item.id) },
                                        onRoom = { roomForExisting(item.id) }
                                    )
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
            }

            /* ---------------- my uploaded media ---------------- */
            if (loggedIn) {
                SettingsGroup(title = "رسانه‌های من") {
                    if (loadingMine && myMedia.isEmpty()) {
                        Text(
                            text = "در حال دریافت…",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else if (myMedia.isEmpty()) {
                        Text(
                            text = "هنوز رسانه‌ای آپلود نکرده‌ای.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        myMedia.forEachIndexed { index, item ->
                            if (index > 0) Spacer(Modifier.height(8.dp))
                            UploadedMediaRow(
                                item = item,
                                busy = sending || makingRoomFor != 0 || creatingCodeFor != 0,
                                creatingCode = creatingCodeFor == item.id,
                                makingRoom = makingRoomFor == item.id,
                                onPlay = { play(item) },
                                onCode = { shareFor(item.id) },
                                onRoom = { roomForExisting(item.id) }
                            )
                        }
                    }
                }
                Spacer(Modifier.height(14.dp))
            }
        } else {
            /* ---------------- receive ---------------- */
            if (!loggedIn) {
                SettingsGroup(title = "ورود لازم است") {
                    Text(
                        text = "برای دریافت رسانه با کد شش‌رقمی، اول از «آوای من» وارد حساب شو.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(Modifier.height(14.dp))
            } else {
                SettingsGroup(title = "وارد کردن کد شش‌رقمی") {
                    Text(
                        text = "هر وقت دوستت برایت کد فرستاد، همین‌جا واردش کن تا آهنگ یا فیلم به صندوقت اضافه شود.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(
                        value = codeInput,
                        onValueChange = { codeInput = toEnglishDigits(it).filter { ch -> ch.isDigit() }.take(6) },
                        label = { Text("کد شش‌رقمی") },
                        placeholder = { Text("۱۲۳۴۵۶") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(8.dp))
                    ActionButton(
                        text = if (redeeming) "در حال بررسی…" else "دریافت رسانه",
                        enabled = !redeeming && codeInput.length == 6
                    ) { redeem() }
                    SettingsSectionHint("هر کد فقط یک‌بار و تا ${toPersianDigits((mediaCfg?.shareCodeMinutes ?: 30).toString())} دقیقه معتبر است.")
                }
                Spacer(Modifier.height(14.dp))

                SettingsGroup(title = "صندوق ورودی من") {
                    if (loadingInbox && inbox.isEmpty()) {
                        Text(
                            text = "در حال دریافت…",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else if (inbox.isEmpty()) {
                        Text(
                            text = "هنوز چیزی برایت نفرستاده‌اند.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        inbox.forEachIndexed { index, item ->
                            if (index > 0) Spacer(Modifier.height(8.dp))
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                                    .padding(12.dp)
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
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
                                                if (item.fromName.isNotBlank()) "از طرف ${item.fromName}" else "",
                                                item.sizeText
                                            ).filter { it.isNotBlank() }.joinToString(" · "),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                Spacer(Modifier.height(8.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    SmallPillButton(
                                        icon = Icons.Filled.PlayArrow,
                                        text = "پخش",
                                        modifier = Modifier.weight(1f)
                                    ) { play(item) }
                                    SmallPillButton(
                                        icon = Icons.Filled.Delete,
                                        text = "حذف",
                                        modifier = Modifier.weight(1f),
                                        danger = true
                                    ) { removeInbox(item) }
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(14.dp))
            }
        }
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
            .padding(horizontal = 8.dp, vertical = 9.dp),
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

/** A library song/film row with a tick box to pick it and a play button for the dock. */
@Composable
private fun PickableRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    picked: Boolean,
    enabled: Boolean,
    onToggle: () -> Unit,
    onPlay: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(
                if (picked) MaterialTheme.colorScheme.primaryContainer
                else MaterialTheme.colorScheme.surfaceContainerHighest
            )
            .clickable(enabled = enabled) { onToggle() }
            .padding(horizontal = 10.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = if (picked) Icons.Filled.CheckCircle else Icons.Filled.RadioButtonUnchecked,
            contentDescription = if (picked) "انتخاب شد" else "انتخاب",
            tint = if (picked) MaterialTheme.colorScheme.primary
            else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(22.dp)
        )
        Spacer(Modifier.width(8.dp))
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(18.dp)
        )
        Spacer(Modifier.width(8.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (subtitle.isNotBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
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
                contentDescription = "پخش در پلیر آوا",
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

/** An uploaded media row with play, send-code and room actions. */
@Composable
private fun UploadedMediaRow(
    item: AccountApi.ApiMedia,
    busy: Boolean,
    creatingCode: Boolean,
    makingRoom: Boolean,
    onPlay: () -> Unit,
    onCode: () -> Unit,
    onRoom: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHighest)
            .padding(12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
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
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = listOf(
                        if (item.isVideo) "فیلم" else "آهنگ",
                        item.artist,
                        item.sizeText
                    ).filter { it.isNotBlank() }.joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            SmallPillButton(
                icon = Icons.Filled.PlayArrow,
                text = "پخش",
                modifier = Modifier.weight(1f)
            ) { onPlay() }
            SmallPillButton(
                icon = Icons.Filled.Send,
                text = if (creatingCode) "…" else "کد ارسال",
                modifier = Modifier.weight(1f),
                enabled = !busy
            ) { onCode() }
            SmallPillButton(
                icon = Icons.Filled.Groups,
                text = if (makingRoom) "…" else "اتاق",
                modifier = Modifier.weight(1f),
                enabled = !busy
            ) { onRoom() }
        }
    }
}

@Composable
private fun ActionButton(
    text: String,
    enabled: Boolean,
    secondary: Boolean = false,
    onClick: () -> Unit
) {
    val bg = when {
        !enabled -> MaterialTheme.colorScheme.surfaceContainerHighest
        secondary -> MaterialTheme.colorScheme.secondaryContainer
        else -> MaterialTheme.colorScheme.primary
    }
    val fg = when {
        !enabled -> MaterialTheme.colorScheme.onSurfaceVariant
        secondary -> MaterialTheme.colorScheme.onSecondaryContainer
        else -> MaterialTheme.colorScheme.onPrimary
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(46.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(bg)
            .clickable(enabled = enabled) { onClick() },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = if (secondary) Icons.Filled.Groups else Icons.Filled.CloudUpload,
            contentDescription = null,
            tint = fg,
            modifier = Modifier.size(20.dp)
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            color = fg,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
private fun SmallPillButton(
    icon: ImageVector,
    text: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    danger: Boolean = false,
    onClick: () -> Unit
) {
    val bg = when {
        danger -> MaterialTheme.colorScheme.errorContainer
        else -> MaterialTheme.colorScheme.primaryContainer
    }
    val fg = when {
        danger -> MaterialTheme.colorScheme.onErrorContainer
        else -> MaterialTheme.colorScheme.onPrimaryContainer
    }
    Row(
        modifier = modifier
            .height(38.dp)
            .clip(RoundedCornerShape(11.dp))
            .background(if (enabled) bg else MaterialTheme.colorScheme.surfaceContainerHigh)
            .clickable(enabled = enabled) { onClick() },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (enabled) fg else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(18.dp)
        )
        Spacer(Modifier.width(4.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            color = if (enabled) fg else MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1
        )
    }
}

/* ======================== helpers ======================== */

private fun shortDuration(ms: Long): String {
    if (ms <= 0L) return ""
    val totalSec = ms / 1000L
    val min = totalSec / 60
    val sec = totalSec % 60
    return toPersianDigits(String.format(java.util.Locale.US, "%d:%02d", min, sec))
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
