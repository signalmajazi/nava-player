package ir.nava.player.ui.screens.settings

import android.content.Intent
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.CardGiftcard
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.DataUsage
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Redeem
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.WorkspacePremium
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import ir.nava.player.data.AccountApi
import ir.nava.player.data.AccountStore
import ir.nava.player.ui.components.SettingsActionPill
import ir.nava.player.ui.components.SettingsGroup
import ir.nava.player.ui.components.SettingsPage
import ir.nava.player.ui.components.SettingsSectionHint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone


/**
 * «آوای من»: phone-number sign in with SMS code, profile, subscription
 * status, plans, redeem codes, purchase history, sign out and account
 * deletion. Nothing from the phone's library is ever sent to the server.
 */
@Composable
fun AccountSettingsScreen(
    onBack: () -> Unit,
    onOpenSend: () -> Unit = {},
    onOpenSync: () -> Unit = {}
) {
    val context = LocalContext.current
    val store = remember { AccountStore(context) }
    val scope = rememberCoroutineScope()

    val revision = AccountStore.revision
    val loggedIn = remember(revision) { store.loggedIn }
    val userPhone = remember(revision) { store.phone }
    val userName = remember(revision) { store.name }
    val subActive = remember(revision) { store.subActive }
    val subPlanTitle = remember(revision) { store.subPlanTitle }
    val subExpiresMs = remember(revision) { store.subExpiresAtMs }
    val subDaysLeft = remember(revision) { store.subDaysLeft }
    val subHoursLeft = remember(revision) { store.subHoursLeft }
    val giftReceived = remember(revision) { store.giftReceived }
    val giftAmount = remember(revision) { store.giftAmount }
    val giftUnit = remember(revision) { store.giftUnit }
    val giftReceivedAt = remember(revision) { store.giftReceivedAt }
    val limitMaxUploadMb = remember(revision) { store.limitMaxUploadMb }
    val limitMonthlyUploadMb = remember(revision) { store.limitMonthlyUploadMb }
    val limitMaxDevices = remember(revision) { store.limitMaxDevices }
    val limitAiQuota = remember(revision) { store.limitAiQuota }

    var config by remember { mutableStateOf<AccountApi.ApiConfig?>(null) }
    var configError by remember { mutableStateOf<String?>(null) }
    var configLoading by remember { mutableStateOf(true) }
    var quota by remember { mutableStateOf<AccountApi.ApiQuota?>(null) }

    var notice by remember { mutableStateOf<String?>(null) }
    var noticeIsError by remember { mutableStateOf(false) }

    var phoneInput by remember { mutableStateOf("") }
    var codeInput by remember { mutableStateOf("") }
    var step by remember { mutableIntStateOf(0) }
    var busy by remember { mutableStateOf(false) }
    var resendUntil by remember { mutableStateOf(0L) }
    var nowMs by remember { mutableStateOf(System.currentTimeMillis()) }

    var nameInput by remember { mutableStateOf(userName) }
    var savingName by remember { mutableStateOf(false) }
    // Only follows the server name when it actually changes, so a refresh in the
    // background never wipes what the user is typing right now.
    LaunchedEffect(userName) { nameInput = userName }

    var redeemInput by remember { mutableStateOf("") }
    var redeeming by remember { mutableStateOf(false) }

    var history by remember { mutableStateOf<List<AccountApi.ApiRecord>>(emptyList()) }
    var historyLoading by remember { mutableStateOf(false) }

    var refreshing by remember { mutableStateOf(false) }
    var confirmLogout by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }

    fun showNotice(text: String, error: Boolean = false) {
        notice = text
        noticeIsError = error
    }

    fun loadHistory() {
        if (!store.loggedIn) return
        historyLoading = true
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching { AccountApi.history(store.token) }
            }
            historyLoading = false
            result.onSuccess { history = it }
        }
    }

    fun loadQuota() {
        if (!store.loggedIn) return
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching { AccountApi.mediaMine(store.token).quota }
            }
            result.onSuccess { quota = it }
        }
    }

    fun refreshAccount(silent: Boolean = false) {
        if (!store.loggedIn) return
        refreshing = true
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching { AccountApi.me(store.token) }
            }
            refreshing = false
            result.fold(
                onSuccess = { account ->
                    store.saveAccount(account)
                    if (!silent) showNotice("اطلاعات حسابت به‌روز شد.")
                },
                onFailure = { error ->
                    val apiError = error as? AccountApi.ApiError
                    if (apiError?.status == 401) {
                        store.clear()
                        showNotice("نشست منقضی شد؛ دوباره وارد شو.", true)
                    } else if (!silent) {
                        showNotice(error.message ?: "به‌روزرسانی ناموفق بود.", true)
                    }
                }
            )
        }
    }

    fun sendCode() {
        val normalized = normalizePhone(phoneInput)
        if (normalized == null) {
            showNotice("شمارهٔ موبایل را درست وارد کن؛ مثل ۰۹۱۲۳۴۵۶۷۸۹.", true)
            return
        }
        phoneInput = normalized
        busy = true
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching { AccountApi.requestCode(normalized) }
            }
            busy = false
            result.fold(
                onSuccess = { seconds ->
                    step = 1
                    codeInput = ""
                    resendUntil = System.currentTimeMillis() + 60_000L
                    showNotice("کد تأیید به شمارهٔ ${toPersianDigits(normalized)} پیامک شد.")
                },
                onFailure = { showNotice(it.message ?: "ارسال کد ناموفق بود.", true) }
            )
        }
    }

    fun verifyCode() {
        val normalized = normalizePhone(phoneInput)
        if (normalized == null) {
            step = 0
            showNotice("شمارهٔ موبایل را دوباره وارد کن.", true)
            return
        }
        val code = toEnglishDigits(codeInput).filter { it.isDigit() }
        if (code.length < 4) {
            showNotice("کد تأیید را کامل وارد کن.", true)
            return
        }
        busy = true
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching { AccountApi.verifyCode(normalized, code) }
            }
            busy = false
            result.fold(
                onSuccess = { login ->
                    store.saveLogin(login.token, login.account)
                    step = 0
                    phoneInput = ""
                    codeInput = ""
                    val who = login.account.user.name.ifBlank { toPersianDigits(login.account.user.phone) }
                    showNotice("خوش آمدی، $who!")
                    loadHistory()
                },
                onFailure = { showNotice(it.message ?: "تأیید کد ناموفق بود.", true) }
            )
        }
    }

    fun saveName() {
        val clean = nameInput.trim().replace(Regex("\\s+"), " ").take(60)
        if (clean == store.name) {
            showNotice("نام نمایشی تغییری نکرد.")
            return
        }
        savingName = true
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching { AccountApi.updateName(store.token, clean) }
            }
            savingName = false
            result.fold(
                onSuccess = { user ->
                    store.saveUser(user)
                    nameInput = user.name
                    showNotice(if (user.name.isBlank()) "نام نمایشی پاک شد." else "نام نمایشی ذخیره شد.")
                },
                onFailure = { error ->
                    if ((error as? AccountApi.ApiError)?.status == 401) {
                        store.clear()
                        showNotice("نشست منقضی شد؛ دوباره وارد شو.", true)
                    } else {
                        showNotice(error.message ?: "ذخیرهٔ نام ناموفق بود.", true)
                    }
                }
            )
        }
    }

    fun redeem() {
        val code = redeemInput.trim().uppercase()
        if (code.isEmpty()) {
            showNotice("کد فعال‌سازی را وارد کن.", true)
            return
        }
        redeeming = true
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching { AccountApi.redeem(store.token, code) }
            }
            redeeming = false
            result.fold(
                onSuccess = { sub ->
                    store.saveSubscription(sub)
                    redeemInput = ""
                    showNotice("اشتراک فعال شد؛ ${sub.daysLeft} روز باقی مانده.")
                    loadHistory()
                },
                onFailure = { error ->
                    if ((error as? AccountApi.ApiError)?.status == 401) {
                        store.clear()
                        showNotice("نشست منقضی شد؛ دوباره وارد شو.", true)
                    } else {
                        showNotice(error.message ?: "این کد فعال‌سازی پذیرفته نشد.", true)
                    }
                }
            )
        }
    }

    fun doLogout() {
        val token = store.token
        scope.launch {
            withContext(Dispatchers.IO) { AccountApi.logout(token) }
        }
        store.clear()
        history = emptyList()
        step = 0
        showNotice("از حساب خارج شدی.")
    }

    fun doDelete() {
        busy = true
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching { AccountApi.deleteAccount(store.token) }
            }
            busy = false
            result.fold(
                onSuccess = {
                    store.clear()
                    history = emptyList()
                    step = 0
                    showNotice("حساب و اشتراکت حذف شد.")
                },
                onFailure = { error ->
                    if ((error as? AccountApi.ApiError)?.status == 401) {
                        store.clear()
                        showNotice("حساب دیگر روی سرور نبود؛ از حسابت خارج شدی.")
                    } else {
                        showNotice(error.message ?: "حذف حساب ناموفق بود.", true)
                    }
                }
            )
        }
    }

    // Load server config (plans, billing, support) once, and refresh the
    // account + history whenever someone is signed in.
    LaunchedEffect(Unit) {
        configLoading = true
        val result = withContext(Dispatchers.IO) { runCatching { AccountApi.config() } }
        result.fold(
            onSuccess = { config = it; configError = null },
            onFailure = { configError = it.message ?: "دریافت اطلاعات پلن‌ها ناموفق بود." }
        )
        configLoading = false
    }
    LaunchedEffect(loggedIn) {
        if (loggedIn) {
            refreshAccount(silent = true)
            loadHistory()
            loadQuota()
        } else {
            quota = null
        }
    }
    LaunchedEffect(step, resendUntil) {
        if (step == 1) {
            while (true) {
                nowMs = System.currentTimeMillis()
                delay(1000L)
            }
        }
    }
    // Live countdown: every second when less than two days remain so the
    // "hours left" banner is exact, once a minute otherwise.
    LaunchedEffect(loggedIn, subActive, subExpiresMs) {
        nowMs = System.currentTimeMillis()
        if (!loggedIn || !subActive || subExpiresMs <= 0L) return@LaunchedEffect
        while (true) {
            val left = subExpiresMs - System.currentTimeMillis()
            delay(if (left in 0..(2L * 86_400_000L)) 1000L else 60_000L)
            nowMs = System.currentTimeMillis()
        }
    }

    val activeStore = config?.billing?.activeStore ?: "none"
    val storeTitle = when (activeStore) {
        "myket" -> "مایکت"
        "bazaar" -> "بازار"
        else -> ""
    }
    val mediaCfg = config?.media
    val uploadAvailable = mediaCfg?.uploadEnabled ?: true
    val syncAvailable = mediaCfg?.syncEnabled ?: true
    val uploadNeedsSub = mediaCfg?.uploadRequiresSub ?: true

    // Remaining subscription time, counted down live from the expiry moment.
    val leftMs = if (subExpiresMs > 0L) (subExpiresMs - nowMs).coerceAtLeast(0L)
    else subDaysLeft * 86_400_000L + subHoursLeft * 3_600_000L
    val isExpiredNow = subActive && subExpiresMs > 0L && leftMs <= 0L
    val daysLeftLive = (leftMs / 86_400_000L).toInt()
    val hoursLeftLive = ((leftMs % 86_400_000L) / 3_600_000L).toInt()
    val minutesLeftLive = ((leftMs % 3_600_000L) / 60_000L).toInt()
    val secondsLeftLive = ((leftMs % 60_000L) / 1000L).toInt()
    val underOneDay = subActive && leftMs in 1..86_399_999L

    SettingsPage(
        title = "آوای من",
        subtitle = "حساب، اشتراک و پلن‌های آوا",
        onBack = onBack
    ) {
        if (notice != null) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 10.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(
                        if (noticeIsError) MaterialTheme.colorScheme.errorContainer
                        else MaterialTheme.colorScheme.primaryContainer
                    )
                    .padding(horizontal = 14.dp, vertical = 10.dp)
            ) {
                Text(
                    text = notice.orEmpty(),
                    style = MaterialTheme.typography.bodySmall,
                    color = if (noticeIsError) MaterialTheme.colorScheme.onErrorContainer
                    else MaterialTheme.colorScheme.onPrimaryContainer
                )
            }
        }

        /* ---------------- sign in ---------------- */
        if (!loggedIn) {
            SettingsGroup(title = "ورود با شماره موبایل") {
                Text(
                    text = "با شماره موبایلت وارد شو تا اشتراکت را ببینی، با کد فعال‌سازی فعالش کنی " +
                        "و خریدهایت را پیگیری کنی. ثبت‌نام جداگانه ندارد؛ اولین ورود حساب را می‌سازد.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = phoneInput,
                    onValueChange = { phoneInput = toEnglishDigits(it).filter { ch -> ch.isDigit() }.take(11) },
                    label = { Text("شمارهٔ موبایل") },
                    placeholder = { Text("۰۹۱۲۳۴۵۶۷۸۹") },
                    singleLine = true,
                    enabled = step == 0 && !busy,
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Filled.PhoneAndroid,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                    },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                if (step == 1) {
                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(
                        value = codeInput,
                        onValueChange = { codeInput = toEnglishDigits(it).filter { ch -> ch.isDigit() }.take(6) },
                        label = { Text("کد تأیید پیامک‌شده") },
                        placeholder = { Text("۶ رقمی") },
                        singleLine = true,
                        enabled = !busy,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(6.dp))
                    val remaining = ((resendUntil - nowMs).coerceAtLeast(0L) / 1000L).toInt()
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "کد را به شمارهٔ ${toPersianDigits(phoneInput)} فرستادیم",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = if (remaining > 0) "ارسال دوباره (${toPersianDigits(remaining.toString())})"
                            else "ارسال دوباره کد",
                            style = MaterialTheme.typography.labelLarge,
                            color = if (remaining > 0 || busy) MaterialTheme.colorScheme.onSurfaceVariant
                            else MaterialTheme.colorScheme.primary,
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .clickable(enabled = remaining == 0 && !busy) { sendCode() }
                                .padding(horizontal = 8.dp, vertical = 6.dp)
                        )
                    }
                }

                Spacer(Modifier.height(12.dp))
                if (step == 0) {
                    PrimaryButton(
                        text = if (busy) "در حال ارسال…" else "دریافت کد تأیید",
                        enabled = !busy
                    ) { sendCode() }
                } else {
                    PrimaryButton(
                        text = if (busy) "در حال بررسی…" else "تأیید و ورود",
                        enabled = !busy
                    ) { verifyCode() }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "تغییر شماره",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .clickable(enabled = !busy) {
                                step = 0
                                codeInput = ""
                            }
                            .padding(horizontal = 8.dp, vertical = 6.dp)
                    )
                }

                if (config?.smsEnabled == false) {
                    SettingsSectionHint(
                        "ورود پیامکی هنوز روی سرور فعال نشده است. اگر کد آزمایشی برایت تعیین شده، همان را وارد کن."
                    )
                }
            }
            Spacer(Modifier.height(14.dp))
        }

        /* ---------------- account ---------------- */
        if (loggedIn) {
            SettingsGroup(title = "حساب من") {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(52.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primaryContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.AccountCircle,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(34.dp)
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = userName.ifBlank { "کاربر آوا" },
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = toPersianDigits(userPhone),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .clickable(enabled = !refreshing) { refreshAccount() }
                            .padding(horizontal = 8.dp, vertical = 6.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Filled.Refresh,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(17.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = if (refreshing) "…" else "به‌روزرسانی",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }

                Spacer(Modifier.height(14.dp))
                OutlinedTextField(
                    value = nameInput,
                    onValueChange = { nameInput = it.take(60) },
                    label = { Text("نام نمایشی (اختیاری)") },
                    placeholder = { Text("مثلاً محمد") },
                    singleLine = true,
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Filled.Edit,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                    },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                PrimaryButton(
                    text = if (savingName) "در حال ذخیره…" else "ذخیرهٔ نام",
                    enabled = !savingName
                ) { saveName() }
            }
            Spacer(Modifier.height(14.dp))
        }

        /* ---------------- subscription status ---------------- */
        SettingsGroup(title = "اشتراک من") {
            if (!loggedIn) {
                Text(
                    text = "برای دیدن وضعیت اشتراکت اول وارد حساب شو.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                val bannerBg = when {
                    !subActive || isExpiredNow -> MaterialTheme.colorScheme.surfaceContainerHighest
                    underOneDay -> MaterialTheme.colorScheme.tertiaryContainer
                    else -> MaterialTheme.colorScheme.primaryContainer
                }
                val bannerFg = when {
                    !subActive || isExpiredNow -> MaterialTheme.colorScheme.onSurfaceVariant
                    underOneDay -> MaterialTheme.colorScheme.onTertiaryContainer
                    else -> MaterialTheme.colorScheme.onPrimaryContainer
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(bannerBg),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (subActive && !isExpiredNow) Icons.Filled.CheckCircle
                            else Icons.Filled.WorkspacePremium,
                            contentDescription = null,
                            tint = bannerFg,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = when {
                                isExpiredNow -> "اشتراکت همین حالا تمام شد"
                                subActive -> if (underOneDay) "اشتراکت دارد تمام می‌شود" else "اشتراک فعال"
                                else -> "اشتراک فعالی نداری"
                            },
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = if (subActive && !isExpiredNow) {
                                if (underOneDay) MaterialTheme.colorScheme.onTertiaryContainer
                                else MaterialTheme.colorScheme.primary
                            } else MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = when {
                                subActive && !isExpiredNow ->
                                    "${subPlanTitle.ifBlank { "اشتراک آوا" }} · تا ${formatJalaliDate(subExpiresMs)}"
                                subActive && isExpiredNow ->
                                    "برای ادامه، اشتراک را تمدید کن."
                                else ->
                                    "با یکی از پلن‌های زیر یا یک کد فعال‌سازی اشتراک بگیر."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (loggedIn && subActive && !isExpiredNow) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(bannerBg)
                                .padding(horizontal = 10.dp, vertical = 5.dp)
                        ) {
                            Text(
                                text = remainingLabel(
                                    daysLeftLive, hoursLeftLive, minutesLeftLive, secondsLeftLive
                                ),
                                style = MaterialTheme.typography.labelSmall,
                                color = bannerFg,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }
                if (underOneDay) {
                    SettingsSectionHint(
                        "کمتر از یک روز از اشتراکت مانده؛ با خرید پلن جدید یا کد فعال‌سازی، مدت باقی‌مانده حفظ و به آن اضافه می‌شود."
                    )
                }
            }
        }

        Spacer(Modifier.height(14.dp))

        /* ---------------- welcome gift ---------------- */
        if (loggedIn && giftReceived) {
            SettingsGroup(title = "هدیهٔ آوا") {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.secondaryContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.CardGiftcard,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.size(21.dp)
                        )
                    }
                    Spacer(Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = giftLabel(giftAmount, giftUnit),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = if (giftReceivedAt.isNotBlank()) {
                                "هدیهٔ خوش‌آمدگویی · ${formatJalaliDate(parseServerDateToMs(giftReceivedAt))}"
                            } else {
                                "هدیهٔ خوش‌آمدگویی آوا"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                SettingsSectionHint("این هدیه به حساب تو اضافه شد و در دریافت اشتراک‌ها ثبت است.")
            }
            Spacer(Modifier.height(14.dp))
        }

        /* ---------------- subscription features ---------------- */
        if (loggedIn) {
            SettingsGroup(title = "امکانات اشتراک من") {
                InfoRow(
                    icon = Icons.Filled.DataUsage,
                    title = "حجم هر فایل",
                    value = if (limitMaxUploadMb > 0) "تا ${toPersianDigits(limitMaxUploadMb.toString())} مگابایت"
                    else "نامحدود"
                )
                Spacer(Modifier.height(8.dp))
                val q = quota
                InfoRow(
                    icon = Icons.Filled.CloudUpload,
                    title = "حجم ارسال این ماه",
                    value = if (q != null && q.limitBytes > 0L) {
                        "${q.usedText} از ${q.limitText}"
                    } else if (limitMonthlyUploadMb > 0) {
                        "تا ${toPersianDigits(limitMonthlyUploadMb.toString())} مگابایت در ماه"
                    } else "نامحدود"
                )
                Spacer(Modifier.height(8.dp))
                InfoRow(
                    icon = Icons.Filled.Devices,
                    title = "دستگاه‌های همزمان",
                    value = if (limitMaxDevices > 0) "${toPersianDigits(limitMaxDevices.toString())} دستگاه"
                    else "نامحدود"
                )
                Spacer(Modifier.height(8.dp))
                InfoRow(
                    icon = Icons.Filled.WorkspacePremium,
                    title = "سهمیهٔ هوش مصنوعی",
                    value = if (limitAiQuota > 0) "${toPersianDigits(limitAiQuota.toString())} بار در ماه"
                    else "بدون سهمیه"
                )
                if (!subActive || isExpiredNow) {
                    SettingsSectionHint(
                        "این سقف‌ها برای هر پلن از پنل تعیین می‌شود. با اشتراک فعال می‌شوند."
                    )
                }
            }
            Spacer(Modifier.height(14.dp))

            SettingsGroup(title = "ارسال و پخش مشترک") {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(14.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                            .clickable {
                                when {
                                    !loggedIn -> showNotice("اول وارد حساب شو.", true)
                                    !uploadAvailable ->
                                        showNotice("ارسال رسانه توسط مدیر موقتاً غیرفعال شده است.", true)
                                    uploadNeedsSub && (!subActive || isExpiredNow) ->
                                        showNotice("ارسال به دوست مخصوص اعضای اشتراک است؛ اول اشتراک بگیر.", true)
                                    else -> onOpenSend()
                                }
                            }
                            .padding(horizontal = 12.dp, vertical = 12.dp)
                    ) {
                        Column {
                            Icon(
                                imageVector = Icons.Filled.Send,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(22.dp)
                            )
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = "ارسال به دوست",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "کد ۶ رقمی بساز و به دوستت بده",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Spacer(Modifier.width(10.dp))
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(14.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                            .clickable {
                                when {
                                    !loggedIn -> showNotice("اول وارد حساب شو.", true)
                                    !syncAvailable ->
                                        showNotice("پخش همگام توسط مدیر موقتاً غیرفعال شده است.", true)
                                    uploadNeedsSub && (!subActive || isExpiredNow) ->
                                        showNotice("پخش همگام مخصوص اعضای اشتراک است؛ اول اشتراک بگیر.", true)
                                    else -> onOpenSync()
                                }
                            }
                            .padding(horizontal = 12.dp, vertical = 12.dp)
                    ) {
                        Column {
                            Icon(
                                imageVector = Icons.Filled.Groups,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(22.dp)
                            )
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = "پخش همگام",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "آهنگ و فیلم را با دوستت همزمان ببینید",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
                SettingsSectionHint(
                    "دریافت با کد و اتاق‌های همگام برای آهنگ و فیلم هر دو کار می‌کند؛ کد را با دوستت به اشتراک بگذار."
                )
            }

            Spacer(Modifier.height(14.dp))
        }

        /* ---------------- plans ---------------- */
        SettingsGroup(title = "پلن‌های اشتراک") {
            when {
                configLoading -> {
                    Text(
                        text = "در حال دریافت پلن‌ها…",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                configError != null && (config?.plans.isNullOrEmpty()) -> {
                    Text(
                        text = configError.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "تلاش دوباره",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .clickable {
                                configError = null
                                configLoading = true
                                scope.launch {
                                    val result = withContext(Dispatchers.IO) { runCatching { AccountApi.config() } }
                                    result.fold(
                                        onSuccess = { config = it },
                                        onFailure = { configError = it.message ?: "دریافت پلن‌ها ناموفق بود." }
                                    )
                                    configLoading = false
                                }
                            }
                            .padding(horizontal = 8.dp, vertical = 6.dp)
                    )
                }
                config?.plans.isNullOrEmpty() -> {
                    Text(
                        text = "هنوز پلنی برای اشتراک تعریف نشده است.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                else -> {
                    val plans = config?.plans.orEmpty()
                    plans.forEachIndexed { index, plan ->
                        if (index > 0) Spacer(Modifier.height(8.dp))
                        PlanCard(
                            plan = plan,
                            storeTitle = storeTitle,
                            activeStore = activeStore,
                            onBuy = {
                                if (activeStore == "none") {
                                    showNotice(
                                        "خرید از فروشگاه هنوز فعال نشده و به‌زودی اضافه می‌شود. " +
                                            "تا آن زمان می‌توانی با کد فعال‌سازی اشتراک بگیری."
                                    )
                                } else {
                                    showNotice(
                                        "خرید درون‌برنامه‌ای از $storeTitle در نسخهٔ بعدی فعال می‌شود. " +
                                            "فعلاً از کد فعال‌سازی استفاده کن."
                                    )
                                }
                            }
                        )
                    }
                    SettingsSectionHint(
                        if (activeStore == "none") {
                            "پرداخت درون‌برنامه‌ای فروشگاه هنوز فعال نشده است؛ قیمت‌ها را از پنل می‌شود تغییر داد."
                        } else {
                            "پرداخت از $storeTitle به‌زودی در همین صفحه فعال می‌شود."
                        }
                    )
                }
            }
        }

        Spacer(Modifier.height(14.dp))

        /* ---------------- redeem code ---------------- */
        if (loggedIn) {
            SettingsGroup(title = "فعال‌سازی با کد") {
                Text(
                    text = "اگر کد فعال‌سازی داری، همین‌جا واردش کن؛ مدت اشتراک به انتهای اشتراک فعلی‌ات اضافه می‌شود.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = redeemInput,
                    onValueChange = { redeemInput = it.uppercase().take(40) },
                    label = { Text("کد فعال‌سازی") },
                    placeholder = { Text("AVA-XXXX-XXXX") },
                    singleLine = true,
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Filled.Redeem,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                    },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                PrimaryButton(
                    text = if (redeeming) "در حال بررسی…" else "فعال‌سازی اشتراک",
                    enabled = !redeeming && redeemInput.isNotBlank()
                ) { redeem() }
            }
            Spacer(Modifier.height(14.dp))
        }

        /* ---------------- history ---------------- */
        if (loggedIn) {
            SettingsGroup(title = "تاریخچهٔ اشتراک") {
                if (historyLoading && history.isEmpty()) {
                    Text(
                        text = "در حال دریافت تاریخچه…",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else if (history.isEmpty()) {
                    Text(
                        text = "هنوز اشتراکی برایت ثبت نشده است.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    history.forEachIndexed { index, item ->
                        if (index > 0) Spacer(Modifier.height(8.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(MaterialTheme.colorScheme.primaryContainer),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.History,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${item.planTitle.ifBlank { "اشتراک" }} · ${toPersianDigits(item.days.toString())} روز",
                                    style = MaterialTheme.typography.titleSmall
                                )
                                Text(
                                    text = "${sourceLabel(item.source)} · از ${formatJalaliDate(parseServerDateToMs(item.startsAt))}" +
                                        " تا ${formatJalaliDate(parseServerDateToMs(item.expiresAt))}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
        }

        /* ---------------- session actions ---------------- */
        if (loggedIn) {
            Spacer(Modifier.height(14.dp))
            SettingsGroup(title = "خروج و حذف حساب") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SettingsActionPill(
                        icon = Icons.AutoMirrored.Filled.Logout,
                        label = "خروج از حساب",
                        modifier = Modifier.fillMaxWidth()
                    ) { confirmLogout = true }
                    SettingsActionPill(
                        icon = Icons.Filled.DeleteForever,
                        label = "حذف کامل حساب و اشتراک",
                        modifier = Modifier.fillMaxWidth(),
                        danger = true
                    ) { confirmDelete = true }
                }
                SettingsSectionHint(
                    "خروج فقط این گوشی را از حسابت جدا می‌کند. حذف حساب برای همیشه شماره، نام، اشتراک و تاریخچه را پاک می‌کند."
                )
            }
        }

        Spacer(Modifier.height(18.dp))
        Text(
            text = "اشتراک آوا برای پشتیبانی از توسعهٔ برنامه است.",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.fillMaxWidth(),
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(6.dp))
    }

    if (confirmLogout) {
        AlertDialog(
            onDismissRequest = { confirmLogout = false },
            title = { Text("خروج از حساب؟") },
            text = { Text("برای دیدن اشتراک و کد فعال‌سازی دوباره با شماره موبایل وارد شو.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmLogout = false
                    doLogout()
                }) { Text("خروج") }
            },
            dismissButton = {
                TextButton(onClick = { confirmLogout = false }) { Text("انصراف") }
            }
        )
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("حذف کامل حساب؟") },
            text = {
                Text("شماره، نام، اشتراک باقی‌مانده و تاریخچهٔ خریدهایت برای همیشه پاک می‌شود و برگشت‌پذیر نیست.")
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    doDelete()
                }) { Text("حذف حساب", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) { Text("انصراف") }
            }
        )
    }
}

/* ======================== pieces ======================== */

@Composable
private fun PrimaryButton(
    text: String,
    enabled: Boolean,
    onClick: () -> Unit
) {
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
private fun PlanCard(
    plan: AccountApi.ApiPlan,
    storeTitle: String,
    activeStore: String,
    onBuy: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHighest)
            .padding(14.dp)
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
                    imageVector = Icons.Filled.WorkspacePremium,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(20.dp)
                )
            }
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = plan.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "${toPersianDigits(plan.days.toString())} روز دسترسی",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (plan.badge.isNotBlank()) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(MaterialTheme.colorScheme.secondaryContainer)
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                ) {
                    Text(
                        text = plan.badge,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        fontWeight = FontWeight.Bold
                    )
                }
                Spacer(Modifier.width(6.dp))
            }
            Text(
                text = plan.priceText.ifBlank { "—" },
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
        }
        if (plan.description.isNotBlank()) {
            Spacer(Modifier.height(8.dp))
            Text(
                text = plan.description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (plan.features.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            plan.features.forEach { feature ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Filled.CheckCircle,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = feature,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                Spacer(Modifier.height(3.dp))
            }
        }
        val limits = buildList {
            if (plan.maxUploadMb > 0) add("هر فایل تا ${toPersianDigits(plan.maxUploadMb.toString())} مگابایت")
            if (plan.monthlyUploadMb > 0) add("${toPersianDigits(plan.monthlyUploadMb.toString())} مگابایت در ماه")
            if (plan.maxDevices > 0) add("${toPersianDigits(plan.maxDevices.toString())} دستگاه")
            if (plan.aiQuota > 0) add("${toPersianDigits(plan.aiQuota.toString())} سهمیهٔ هوش مصنوعی")
            if (plan.giftEligible) add("شامل هدیهٔ خوش‌آمدگویی")
        }
        if (limits.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            Text(
                text = limits.joinToString(" · "),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(Modifier.height(10.dp))
        val label = when {
            activeStore == "none" -> "خرید از فروشگاه · به‌زودی"
            storeTitle.isNotBlank() -> "خرید از $storeTitle"
            else -> "خرید از فروشگاه"
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(40.dp)
                .clip(RoundedCornerShape(11.dp))
                .background(
                    if (activeStore == "none") MaterialTheme.colorScheme.surfaceContainerHigh
                    else MaterialTheme.colorScheme.primary
                )
                .clickable { onBuy() },
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = if (activeStore == "none") MaterialTheme.colorScheme.onSurfaceVariant
                else MaterialTheme.colorScheme.onPrimary
            )
        }
    }
}

/* ======================== helpers ======================== */

@Composable
private fun InfoRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    value: String
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(32.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.size(17.dp)
            )
        }
        Spacer(Modifier.width(10.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(1f)
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontWeight = FontWeight.Medium
        )
    }
}

/** Short countdown text: days when far away, hours/minutes/seconds when close. */
private fun remainingLabel(days: Int, hours: Int, minutes: Int, seconds: Int): String = when {
    days >= 1 -> "${toPersianDigits(days.toString())} روز مانده"
    hours >= 1 -> "${toPersianDigits(hours.toString())} ساعت و ${toPersianDigits(minutes.toString())} دقیقه مانده"
    minutes >= 1 -> "${toPersianDigits(minutes.toString())} دقیقه مانده"
    else -> "${toPersianDigits(seconds.coerceAtLeast(0).toString())} ثانیه مانده"
}

private fun giftLabel(amount: Int, unit: String): String {
    val n = toPersianDigits(amount.toString())
    return when (unit) {
        "days" -> "$n روز هدیه"
        "minutes" -> "$n دقیقه هدیه"
        else -> "$n ساعت هدیه"
    }
}

private fun sourceLabel(source: String): String = when (source) {
    "redeem" -> "کد فعال‌سازی"
    "myket" -> "خرید از مایکت"
    "bazaar" -> "خرید از بازار"
    "admin" -> "هدیهٔ پشتیبانی"
    "" -> "اشتراک"
    else -> source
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

private fun normalizePhone(raw: String): String? {
    var digits = toEnglishDigits(raw).filter { it.isDigit() }
    if (digits.startsWith("0098")) {
        digits = "0" + digits.drop(4)
    } else if (digits.startsWith("98") && digits.length == 12) {
        digits = "0" + digits.drop(2)
    } else if (digits.startsWith("9") && digits.length == 10) {
        digits = "0$digits"
    }
    return if (Regex("^09\\d{9}$").matches(digits)) digits else null
}

private fun parseServerDateToMs(text: String): Long {
    if (text.isBlank()) return 0L
    return runCatching {
        val format = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)
        format.timeZone = TimeZone.getTimeZone("UTC")
        format.parse(text)?.time ?: 0L
    }.getOrDefault(0L)
}

/** Converts a UTC epoch to the Persian (Jalali) calendar date shown in the UI. */
private fun formatJalaliDate(epochMs: Long): String {
    if (epochMs <= 0L) return "—"
    val cal = Calendar.getInstance().apply { time = Date(epochMs) }
    val gy = cal.get(Calendar.YEAR)
    val gm = cal.get(Calendar.MONTH) + 1
    val gd = cal.get(Calendar.DAY_OF_MONTH)

    val gDaysInMonth = intArrayOf(0, 31, 59, 90, 120, 151, 181, 212, 243, 273, 304, 334)
    var jy = if (gy > 1600) 979 else 0
    val gy2 = if (gm > 2) gy + 1 else gy
    var days = 365 * gy + (gy2 + 3) / 4 - (gy2 + 99) / 100 + (gy2 + 399) / 400 - 80 +
        gd + gDaysInMonth[gm - 1]
    jy += 33 * (days / 12053)
    days %= 12053
    jy += 4 * (days / 1461)
    days %= 1461
    if (days > 365) {
        jy += (days - 1) / 365
        days = (days - 1) % 365
    }
    val jm = if (days < 186) 1 + days / 31 else 7 + (days - 186) / 30
    val jd = 1 + if (days < 186) days % 31 else (days - 186) % 30
    return toPersianDigits(String.format(Locale.US, "%04d/%02d/%02d", jy, jm, jd))
}
