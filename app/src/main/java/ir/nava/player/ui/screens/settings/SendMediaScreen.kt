package ir.nava.player.ui.screens.settings

import android.content.Context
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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Audiotrack
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Send
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.AlertDialog
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * «ارسال به دوست»: pick a song or video from the phone, upload it (within the
 * plan's size and monthly quota) and get a 6-digit code. The friend types that
 * code in the «دریافت با کد» tab and the media lands in their inbox to play.
 */
@Composable
fun SendMediaScreen(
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

    var tab by remember { mutableIntStateOf(0) } // 0 = send, 1 = receive
    var notice by remember { mutableStateOf<String?>(null) }
    var noticeError by remember { mutableStateOf(false) }

    var config by remember { mutableStateOf<AccountApi.ApiConfig?>(null) }

    var myMedia by remember { mutableStateOf<List<AccountApi.ApiMedia>>(emptyList()) }
    var quota by remember { mutableStateOf<AccountApi.ApiQuota?>(null) }
    var loadingMine by remember { mutableStateOf(false) }

    var inbox by remember { mutableStateOf<List<AccountApi.ApiMedia>>(emptyList()) }
    var loadingInbox by remember { mutableStateOf(false) }

    // Picked file + upload form.
    var pickedUri by remember { mutableStateOf<Uri?>(null) }
    var pickedName by remember { mutableStateOf("") }
    var pickedSize by remember { mutableStateOf(0L) }
    var pickedKind by remember { mutableStateOf("audio") }
    var titleInput by remember { mutableStateOf("") }
    var artistInput by remember { mutableStateOf("") }
    var uploading by remember { mutableStateOf(false) }

    // Last created 6-digit code.
    var shareCode by remember { mutableStateOf<AccountApi.ApiShareCode?>(null) }
    var creatingCodeFor by remember { mutableStateOf(0) }

    var codeInput by remember { mutableStateOf("") }
    var redeeming by remember { mutableStateOf(false) }
    var redeemingForId by remember { mutableStateOf(0) }
    var nowMs by remember { mutableStateOf(System.currentTimeMillis()) }

    fun showNotice(text: String?, error: Boolean = false) {
        notice = text
        noticeError = error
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
                    shareCode = share
                    nowMs = System.currentTimeMillis()
                    showNotice("کد ارسال ساخته شد؛ به دوستت بگو واردش کند.")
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

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            pickedUri = uri
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
            scope.launch {
                val info = withContext(Dispatchers.IO) { readPickInfo(context, uri) }
                pickedName = info.name
                pickedSize = info.size
                pickedKind = info.kind
                titleInput = info.title
                artistInput = info.artist
                showNotice(null)
            }
        }
    }

    fun upload() {
        val uri = pickedUri ?: return
        if (!store.loggedIn) return
        if (titleInput.isBlank()) {
            showNotice("یک عنوان برای رسانه بنویس.", true)
            return
        }
        uploading = true
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val duration = readDurationMs(context, uri)
                    AccountApi.mediaUpload(
                        token = store.token,
                        resolver = context.contentResolver,
                        uri = uri,
                        kind = pickedKind,
                        title = titleInput.trim().take(150),
                        artist = artistInput.trim().take(110),
                        durationMs = duration
                    )
                }
            }
            uploading = false
            result.fold(
                onSuccess = { up ->
                    pickedUri = null
                    pickedName = ""
                    pickedSize = 0L
                    titleInput = ""
                    artistInput = ""
                    quota = up.quota
                    loadMine()
                    // Immediately make a code so the user can share it right away.
                    shareFor(up.media.id)
                },
                onFailure = { error ->
                    if ((error as? AccountApi.ApiError)?.status == 401) {
                        store.clear()
                        showNotice("نشست منقضی شد؛ دوباره وارد شو.", true)
                    } else {
                        showNotice(error.message ?: "آپلود ناموفق بود.", true)
                    }
                }
            )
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
                    redeemingForId = res.media.id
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
            onOpenPlayer()
        }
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
    LaunchedEffect(shareCode?.code) {
        if (shareCode != null) {
            while (true) {
                nowMs = System.currentTimeMillis()
                delay(1000L)
            }
        }
    }

    val mediaCfg = config?.media
    val uploadAllowed = mediaCfg?.uploadEnabled ?: true
    val requiresSub = mediaCfg?.uploadRequiresSub ?: true

    SettingsPage(
        title = "ارسال به دوست",
        subtitle = "آهنگ یا فیلم بفرست، دوستت با کد شش‌رقمی تحویلش بگیره",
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
                    text = "برای ارسال و دریافت آهنگ و فیلم، اول از «آوای من» با شماره موبایلت وارد حساب شو.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(Modifier.height(14.dp))
        } else {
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
                            text = "سهمیه پس از دریافت اطلاعات نمایش داده می‌شود.",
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
                } else {
                    SettingsGroup(title = "انتخاب آهنگ یا فیلم") {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(MaterialTheme.colorScheme.primaryContainer)
                                .clickable(enabled = !uploading) {
                                    picker.launch(arrayOf("audio/*", "video/*"))
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Filled.CloudUpload,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = if (pickedUri == null) "انتخاب فایل از گوشی" else "انتخاب فایل دیگر",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                        if (pickedUri != null) {
                            Spacer(Modifier.height(10.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = if (pickedKind == "video") Icons.Filled.Movie else Icons.Filled.Audiotrack,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = "${pickedName.ifBlank { "فایل انتخاب‌شده" }} · ${formatSize(pickedSize)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Spacer(Modifier.height(10.dp))
                            OutlinedTextField(
                                value = titleInput,
                                onValueChange = { titleInput = it.take(150) },
                                label = { Text("عنوان") },
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            )
                            Spacer(Modifier.height(8.dp))
                            OutlinedTextField(
                                value = artistInput,
                                onValueChange = { artistInput = it.take(110) },
                                label = { Text("خواننده / توضیح (اختیاری)") },
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            )
                            Spacer(Modifier.height(10.dp))
                            ActionButton(
                                text = if (uploading) "در حال آپلود…" else "آپلود و ساختن کد شش‌رقمی",
                                enabled = !uploading
                            ) { upload() }
                        }
                    }
                    Spacer(Modifier.height(14.dp))
                }

                shareCode?.let { share ->
                    val leftSec = ((share.expiresAtMs - nowMs).coerceAtLeast(0L) / 1000L).toInt()
                    val mm = leftSec / 60
                    val ss = leftSec % 60
                    SettingsGroup(title = "کد ارسال") {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            share.media?.let {
                                Text(
                                    text = it.title,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    textAlign = TextAlign.Center
                                )
                            }
                            Spacer(Modifier.height(10.dp))
                            Text(
                                text = toPersianDigits(share.code).toCharArray().joinToString(" "),
                                style = MaterialTheme.typography.headlineMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary,
                                letterSpacing = 2.sp
                            )
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = if (leftSec > 0)
                                    "این کد ${toPersianDigits(mm.toString())}:${toPersianDigits(ss.toString().padStart(2, '0'))} دقیقهٔ دیگر معتبر است"
                                else "این کد منقضی شد؛ دوباره از فهرست پایین کد بساز",
                                style = MaterialTheme.typography.bodySmall,
                                color = if (leftSec > 0) MaterialTheme.colorScheme.onSurfaceVariant
                                else MaterialTheme.colorScheme.error,
                                textAlign = TextAlign.Center
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = "کد را به دوستت بگو؛ در بخش «دریافت با کد» واردش کند تا رسانه به صندوقش برود.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                    Spacer(Modifier.height(14.dp))
                }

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
                                            text = listOf(item.artist, item.sizeText).filter { it.isNotBlank() }.joinToString(" · "),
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
                                        icon = Icons.Filled.Send,
                                        text = if (creatingCodeFor == item.id) "…" else "ساختن کد",
                                        modifier = Modifier.weight(1f),
                                        enabled = creatingCodeFor == 0
                                    ) { shareFor(item.id) }
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(14.dp))
            } else {
                /* ---------------- receive ---------------- */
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
private fun ActionButton(text: String, enabled: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(46.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(
                if (enabled) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.surfaceContainerHighest
            )
            .clickable(enabled = enabled) { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            color = if (enabled) MaterialTheme.colorScheme.onPrimary
            else MaterialTheme.colorScheme.onSurfaceVariant,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
private fun SmallPillButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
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
            color = if (enabled) fg else MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

/* ======================== helpers ======================== */

private data class PickInfo(
    val name: String,
    val size: Long,
    val kind: String,
    val title: String,
    val artist: String
)

private fun readPickInfo(context: Context, uri: Uri): PickInfo {
    var name = ""
    var size = 0L
    runCatching {
        context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (nameIndex >= 0) name = cursor.getString(nameIndex).orEmpty()
                val sizeIndex = cursor.getColumnIndex(OpenableColumns.SIZE)
                if (sizeIndex >= 0) size = cursor.getLong(sizeIndex)
            }
        }
    }
    if (name.isBlank()) name = uri.lastPathSegment?.substringAfterLast('/')?.substringAfterLast(':').orEmpty()
    val mime = runCatching { context.contentResolver.getType(uri) }.getOrNull().orEmpty()
    var title = ""
    var artist = ""
    var duration = 0L
    runCatching {
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(context, uri)
            title = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE).orEmpty()
            artist = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST).orEmpty()
            duration = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
        } finally {
            runCatching { retriever.release() }
        }
    }
    val nameExt = name.substringAfterLast('.', "").lowercase()
    val videoExt = setOf("mp4", "m4v", "mkv", "webm", "mov", "avi", "ts", "3gp", "flv", "wmv", "mpg", "mpeg")
    val kind = if (mime.startsWith("video") || nameExt in videoExt) "video" else "audio"
    if (title.isBlank()) title = name.substringBeforeLast('.', name)
    return PickInfo(name = name, size = size, kind = kind, title = title.take(150), artist = artist.take(110))
}

private fun readDurationMs(context: Context, uri: Uri): Long {
    return runCatching {
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(context, uri)
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
        } finally {
            runCatching { retriever.release() }
        }
    }.getOrDefault(0L)
}

private fun formatSize(bytes: Long): String = when {
    bytes >= 1073741824L -> "${"%.1f".format(bytes / 1073741824.0)} گیگابایت"
    bytes >= 1048576L -> "${"%.1f".format(bytes / 1048576.0)} مگابایت"
    bytes >= 1024L -> "${bytes / 1024} کیلوبایت"
    else -> "$bytes بایت"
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
