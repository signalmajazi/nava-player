package ir.nava.player.ui.screens.settings

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.CardGiftcard
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.DataUsage
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.MilitaryTech
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.QueueMusic
import androidx.compose.material.icons.filled.Redeem
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.WorkspacePremium
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ir.nava.player.data.AccountApi
import ir.nava.player.data.AccountStore
import ir.nava.player.ui.components.SettingsGroup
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
 * Accent used on the profile header, crown and medal strip. It follows the
 * app's active Material colour scheme (light/dark, dynamic or custom accent)
 * instead of a hard-coded gold so «آوای من» always matches the rest of the app.
 */
private val ProfileGold: Color
    @Composable get() = MaterialTheme.colorScheme.primary

/**
 * «آوای من»: a profile-style panel with a side menu. From here the user signs
 * in with a phone number and SMS code, sees subscription status and quotas,
 * browses plans as a tidy menu, redeems codes, checks history and opens the
 * subscriber tools (send to friend, shared room, send from the player).
 */
@Composable
fun AccountSettingsScreen(
    onBack: () -> Unit,
    onOpenSend: () -> Unit = {},
    onOpenSync: () -> Unit = {},
    onOpenPlayer: () -> Unit = {},
    onOpenSettings: () -> Unit = {}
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

    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    var tab by remember { mutableIntStateOf(0) }

    var config by remember { mutableStateOf<AccountApi.ApiConfig?>(null) }
    var configError by remember { mutableStateOf<String?>(null) }
    var configLoading by remember { mutableStateOf(true) }
    var quota by remember { mutableStateOf<AccountApi.ApiQuota?>(null) }
    var myMediaCount by remember { mutableIntStateOf(0) }
    var roomsHosted by remember { mutableIntStateOf(0) }
    var roomsJoined by remember { mutableIntStateOf(0) }

    var notice by remember { mutableStateOf<String?>(null) }
    var noticeIsError by remember { mutableStateOf(false) }

    var phoneInput by remember { mutableStateOf("") }
    var codeInput by remember { mutableStateOf("") }
    var step by remember { mutableIntStateOf(0) }
    var busy by remember { mutableStateOf(false) }
    var resendUntil by remember { mutableLongStateOf(0L) }
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }

    var nameInput by remember { mutableStateOf(userName) }
    var savingName by remember { mutableStateOf(false) }
    LaunchedEffect(userName) { nameInput = userName }

    var redeemInput by remember { mutableStateOf("") }
    var redeeming by remember { mutableStateOf(false) }

    var history by remember { mutableStateOf<List<AccountApi.ApiRecord>>(emptyList()) }
    var historyLoading by remember { mutableStateOf(false) }

    var refreshing by remember { mutableStateOf(false) }
    var confirmLogout by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }

    var showEditName by remember { mutableStateOf(false) }
    var showRedeem by remember { mutableStateOf(false) }
    var showHistory by remember { mutableStateOf(false) }
    var selectedPlan by remember { mutableStateOf<AccountApi.ApiPlan?>(null) }
    var showPlans by remember { mutableStateOf(false) }

    fun showNotice(text: String, error: Boolean = false) {
        notice = text
        noticeIsError = error
    }

    fun copyText(label: String, value: String) {
        runCatching {
            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            cm.setPrimaryClip(ClipData.newPlainText(label, value))
        }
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

    fun loadStats() {
        if (!store.loggedIn) return
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val mine = AccountApi.mediaMine(store.token)
                    val rooms = runCatching { AccountApi.syncMine(store.token) }.getOrNull()
                    Triple(mine, rooms, Unit)
                }
            }
            result.onSuccess { (mine, rooms, _) ->
                quota = mine.quota
                myMediaCount = mine.items.size
                if (rooms != null) {
                    roomsHosted = rooms.roomsHosted
                    roomsJoined = rooms.roomsJoined
                }
            }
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
                onSuccess = {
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
            showEditName = false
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
                    showEditName = false
                    showNotice(if (user.name.isBlank()) "نام نمایشی پاک شد." else "نام نمایشی ذخیره شد.")
                },
                onFailure = { error ->
                    if ((error as? AccountApi.ApiError)?.status == 401) {
                        store.clear()
                        showEditName = false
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
            showRedeem = false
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
            loadStats()
        } else {
            quota = null
            myMediaCount = 0
            roomsHosted = 0
            roomsJoined = 0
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

    val leftMs = if (subExpiresMs > 0L) (subExpiresMs - nowMs).coerceAtLeast(0L)
    else subDaysLeft * 86_400_000L + subHoursLeft * 3_600_000L
    val isExpiredNow = subActive && subExpiresMs > 0L && leftMs <= 0L
    val activeNow = subActive && !isExpiredNow
    val daysLeftLive = (leftMs / 86_400_000L).toInt()
    val hoursLeftLive = ((leftMs % 86_400_000L) / 3_600_000L).toInt()
    val minutesLeftLive = ((leftMs % 3_600_000L) / 60_000L).toInt()
    val secondsLeftLive = ((leftMs % 60_000L) / 1000L).toInt()
    val underOneDay = subActive && leftMs in 1..86_399_999L

    fun openSendChecked() {
        when {
            !loggedIn -> showNotice("اول وارد حساب شو.", true)
            !uploadAvailable -> showNotice("ارسال رسانه توسط مدیر موقتاً غیرفعال شده است.", true)
            uploadNeedsSub && !activeNow -> showNotice("ارسال به دوست مخصوص اعضای اشتراک است؛ اول اشتراک بگیر.", true)
            else -> onOpenSend()
        }
    }

    fun openSyncChecked() {
        when {
            !loggedIn -> showNotice("اول وارد حساب شو.", true)
            !syncAvailable -> showNotice("پخش همگام توسط مدیر موقتاً غیرفعال شده است.", true)
            uploadNeedsSub && !activeNow -> showNotice("اتاق مشترک مخصوص اعضای اشتراک است؛ اول اشتراک بگیر.", true)
            else -> onOpenSync()
        }
    }

    fun closeDrawer(then: () -> Unit) {
        scope.launch { drawerState.close() }
        then()
    }

    val buyLabel = when {
        activeStore == "none" -> "خرید از فروشگاه · به‌زودی"
        storeTitle.isNotBlank() -> "خرید از $storeTitle"
        else -> "خرید از فروشگاه"
    }

    fun onBuyPlan(plan: AccountApi.ApiPlan) {
        selectedPlan = null
        when {
            activeStore == "none" -> showNotice(
                "خرید از فروشگاه هنوز فعال نشده و به‌زودی اضافه می‌شود. " +
                    "تا آن زمان می‌توانی با کد فعال‌سازی اشتراک بگیری."
            )
            else -> showNotice(
                "پرداخت درون‌برنامه‌ای $storeTitle برای پلن «${plan.title}» به‌زودی در همین صفحه فعال می‌شود. " +
                    "فعلاً از کد فعال‌سازی استفاده کن."
            )
        }
    }

    ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = {
            ModalDrawerSheet(modifier = Modifier.width(308.dp)) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .navigationBarsPadding()
                        .padding(bottom = 18.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                Brush.verticalGradient(
                                    listOf(ProfileGold.copy(alpha = 0.30f), MaterialTheme.colorScheme.surface)
                                )
                            )
                            .padding(horizontal = 18.dp, vertical = 24.dp)
                    ) {
                        Column {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                AvatarCircle(size = 54.dp, crown = activeNow)
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = if (loggedIn) userName.ifBlank { "کاربر آوا" } else "مهمان آوا",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = if (loggedIn) toPersianDigits(userPhone) else "وارد حساب نشده‌ای",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            Spacer(Modifier.height(12.dp))
                            val chipText = when {
                                activeNow -> "اشتراک فعال · ${remainingLabel(daysLeftLive, hoursLeftLive, minutesLeftLive, secondsLeftLive)}"
                                isExpiredNow -> "اشتراک تمام شد"
                                loggedIn -> "بدون اشتراک"
                                else -> "ورود با شماره موبایل"
                            }
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .background(
                                        if (activeNow) ProfileGold.copy(alpha = 0.22f)
                                        else MaterialTheme.colorScheme.surfaceContainerHighest
                                    )
                                    .padding(horizontal = 12.dp, vertical = 6.dp)
                            ) {
                                Text(
                                    text = chipText,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (activeNow) ProfileGold else MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }

                    DrawerGroup(title = "اشتراک من") {
                        DrawerItem(
                            icon = Icons.Filled.WorkspacePremium,
                            title = "پلن‌های اشتراک",
                            subtitle = "خرید و تمدید اشتراک"
                        ) { closeDrawer { showPlans = true } }
                        DrawerItem(
                            icon = Icons.Filled.Redeem,
                            title = "کد فعال‌سازی",
                            subtitle = "افزودن مدت با کد"
                        ) {
                            closeDrawer {
                                if (loggedIn) showRedeem = true else showNotice("اول وارد حساب شو.", true)
                            }
                        }
                        DrawerItem(
                            icon = Icons.Filled.History,
                            title = "تاریخچهٔ اشتراک",
                            subtitle = "همهٔ اشتراک‌های قبلی"
                        ) {
                            closeDrawer {
                                if (loggedIn) {
                                    showHistory = true
                                    loadHistory()
                                } else showNotice("اول وارد حساب شو.", true)
                            }
                        }
                        if (loggedIn && giftReceived) {
                            DrawerItem(
                                icon = Icons.Filled.CardGiftcard,
                                title = "هدیهٔ آوا",
                                subtitle = giftLabel(giftAmount, giftUnit)
                            ) {
                                closeDrawer { showNotice("هدیهٔ خوش‌آمدگویی: ${giftLabel(giftAmount, giftUnit)} به حسابت اضافه شد.") }
                            }
                        }
                    }

                    DrawerGroup(title = "ویژهٔ اعضای اشتراک") {
                        DrawerItem(
                            icon = Icons.Filled.Send,
                            title = "ارسال به دوست",
                            subtitle = "کد شش‌رقمی برای آهنگ و فیلم",
                            locked = !activeNow
                        ) { closeDrawer { openSendChecked() } }
                        DrawerItem(
                            icon = Icons.Filled.Groups,
                            title = "اتاق مشترک",
                            subtitle = "پخش همگام با دوستان",
                            locked = !activeNow
                        ) { closeDrawer { openSyncChecked() } }
                        DrawerItem(
                            icon = Icons.Filled.PlayCircle,
                            title = "ارسال از پلیر",
                            subtitle = "آهنگِ در حال پخش را بفرست",
                            locked = !activeNow
                        ) {
                            closeDrawer {
                                if (activeNow) onOpenPlayer() else showNotice("ارسال از پلیر مخصوص اعضای اشتراک است؛ اول اشتراک بگیر.", true)
                            }
                        }
                    }

                    DrawerGroup(title = "آوا پلیر") {
                        DrawerItem(
                            icon = Icons.Filled.Settings,
                            title = "تنظیمات آوا پلیر",
                            subtitle = "ظاهر، صدا، اکولایزر، کتابخانه و پخش"
                        ) { closeDrawer { onOpenSettings() } }
                        DrawerItem(
                            icon = Icons.Filled.Tune,
                            title = "قابلیت‌های من",
                            subtitle = "همهٔ امکانات در یک نگاه",
                        ) { closeDrawer { tab = 1 } }
                    }

                    DrawerGroup(title = "حساب") {
                        if (loggedIn) {
                            DrawerItem(
                                icon = Icons.Filled.Edit,
                                title = "ویرایش نام نمایشی",
                                subtitle = userName.ifBlank { "نامی ثبت نشده" }
                            ) { closeDrawer { showEditName = true } }
                            DrawerItem(
                                icon = Icons.Filled.Refresh,
                                title = if (refreshing) "در حال به‌روزرسانی…" else "به‌روزرسانی اطلاعات حساب",
                                subtitle = "بررسی وضعیت اشتراک"
                            ) { closeDrawer { refreshAccount() } }
                            DrawerItem(
                                icon = Icons.AutoMirrored.Filled.Logout,
                                title = "خروج از حساب",
                                danger = true
                            ) { closeDrawer { confirmLogout = true } }
                            DrawerItem(
                                icon = Icons.Filled.DeleteForever,
                                title = "حذف کامل حساب",
                                danger = true
                            ) { closeDrawer { confirmDelete = true } }
                        } else {
                            DrawerItem(
                                icon = Icons.Filled.PhoneAndroid,
                                title = "ورود با شماره موبایل",
                                subtitle = "دیدن اشتراک و دریافت کد"
                            ) { closeDrawer { tab = 0 } }
                        }
                    }
                }
            }
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 6.dp, end = 6.dp, top = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                        contentDescription = "بازگشت",
                        tint = MaterialTheme.colorScheme.onBackground
                    )
                }
                Text(
                    text = "آوای من",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = { scope.launch { drawerState.open() } }) {
                    Icon(
                        imageVector = Icons.Filled.Menu,
                        contentDescription = "منوی آوای من",
                        tint = MaterialTheme.colorScheme.onBackground
                    )
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp)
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

                if (!loggedIn) {
                    /* ---------------- sign in ---------------- */
                    Spacer(Modifier.height(6.dp))
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        AvatarCircle(size = 84.dp, crown = false)
                        Spacer(Modifier.height(10.dp))
                        Text(
                            text = "به آوا پلیر خوش آمدی",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "با شماره موبایلت وارد شو تا اشتراکت را ببینی، با کد فعال‌سازی فعالش کنی و خریدهایت را پیگیری کنی.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(horizontal = 8.dp)
                        )
                    }
                    Spacer(Modifier.height(16.dp))

                    SettingsGroup(title = "ورود با شماره موبایل") {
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
                    Text(
                        text = "پلن‌های اشتراک",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(Modifier.height(8.dp))
                    PlansMenu(
                        plans = config?.plans.orEmpty(),
                        loading = configLoading,
                        error = configError,
                        onRetry = {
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
                        },
                        onPlan = { showNotice("برای خرید اشتراک اول با شماره موبایلت وارد حساب شو.") }
                    )
                } else {
                    /* ---------------- profile hero ---------------- */
                    Spacer(Modifier.height(4.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(26.dp))
                            .background(
                                Brush.verticalGradient(
                                    listOf(
                                        ProfileGold.copy(alpha = 0.24f),
                                        MaterialTheme.colorScheme.surface
                                    )
                                )
                            )
                            .border(1.dp, ProfileGold.copy(alpha = 0.35f), RoundedCornerShape(26.dp))
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            MedalStrip(
                                medals = listOf(
                                    MedalSpec(Icons.Filled.WorkspacePremium, "اشتراک", activeNow, ProfileGold),
                                    MedalSpec(Icons.Filled.CardGiftcard, "هدیه", giftReceived, MaterialTheme.colorScheme.tertiary),
                                    MedalSpec(Icons.Filled.Groups, "اتاق‌ساز", roomsHosted > 0, MaterialTheme.colorScheme.tertiary),
                                    MedalSpec(Icons.Filled.Send, "ارسال‌کننده", myMediaCount > 0, MaterialTheme.colorScheme.tertiary),
                                    MedalSpec(Icons.Filled.Star, "خوش‌آمد", true, ProfileGold),
                                    MedalSpec(Icons.Filled.MilitaryTech, "کاربر آوا", loggedIn, MaterialTheme.colorScheme.secondary)
                                )
                            )
                            Spacer(Modifier.height(14.dp))
                            AvatarCircle(size = 92.dp, crown = activeNow)
                            Spacer(Modifier.height(10.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (activeNow) {
                                    Icon(
                                        imageVector = Icons.Filled.WorkspacePremium,
                                        contentDescription = null,
                                        tint = ProfileGold,
                                        modifier = Modifier.size(19.dp)
                                    )
                                    Spacer(Modifier.width(5.dp))
                                }
                                Text(
                                    text = userName.ifBlank { "کاربر آوا" },
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Text(
                                text = toPersianDigits(userPhone),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(Modifier.height(12.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceEvenly
                            ) {
                                HeroStat(
                                    value = if (activeNow) toPersianDigits(daysLeftLive.toString()) else "—",
                                    label = "روز اشتراک"
                                )
                                HeroStat(
                                    value = toPersianDigits(roomsHosted.toString()),
                                    label = "اتاق ساخته‌شده"
                                )
                                HeroStat(
                                    value = toPersianDigits(myMediaCount.toString()),
                                    label = "رسانهٔ ارسالی"
                                )
                            }
                            Spacer(Modifier.height(12.dp))
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(42.dp)
                                    .clip(RoundedCornerShape(50))
                                    .border(1.dp, ProfileGold, RoundedCornerShape(50))
                                    .clickable { showEditName = true },
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Edit,
                                    contentDescription = null,
                                    tint = ProfileGold,
                                    modifier = Modifier.size(17.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = "ویرایش پروفایل",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = ProfileGold,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(14.dp))

                    /* ---------------- tabs ---------------- */
                    Row(modifier = Modifier.fillMaxWidth()) {
                        listOf("اشتراک من", "ویژهٔ اعضا").forEachIndexed { index, label ->
                            val selected = tab == index
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable { tab = index },
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                    color = if (selected) ProfileGold else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(vertical = 10.dp)
                                )
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth(0.72f)
                                        .height(2.dp)
                                        .background(if (selected) ProfileGold else Color.Transparent)
                                )
                            }
                        }
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                    Spacer(Modifier.height(14.dp))


                    if (tab == 0) {
                        /* ---------------- subscription status ---------------- */
                        val bannerBg = when {
                            !activeNow -> MaterialTheme.colorScheme.surfaceContainerHighest
                            underOneDay -> MaterialTheme.colorScheme.tertiaryContainer
                            else -> ProfileGold.copy(alpha = 0.16f)
                        }
                        val bannerFg = when {
                            !activeNow -> MaterialTheme.colorScheme.onSurfaceVariant
                            underOneDay -> MaterialTheme.colorScheme.onTertiaryContainer
                            else -> ProfileGold
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(20.dp))
                                .background(MaterialTheme.colorScheme.surface)
                                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(20.dp))
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(bannerBg),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = if (activeNow) Icons.Filled.CheckCircle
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
                                        activeNow -> if (underOneDay) "اشتراکت دارد تمام می‌شود" else "اشتراک فعال"
                                        else -> "اشتراک فعالی نداری"
                                    },
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = if (activeNow) {
                                        if (underOneDay) MaterialTheme.colorScheme.onTertiaryContainer
                                        else ProfileGold
                                    } else MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = when {
                                        activeNow ->
                                            "${subPlanTitle.ifBlank { "اشتراک آوا" }} · تا ${formatJalaliDate(subExpiresMs)}"
                                        isExpiredNow -> "برای ادامه، اشتراک را تمدید کن."
                                        else -> "با یکی از پلن‌های زیر یا یک کد فعال‌سازی اشتراک بگیر."
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (activeNow) {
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

                        Spacer(Modifier.height(14.dp))
                        Text(
                            text = "امکانات اشتراک من",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(Modifier.height(8.dp))
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(20.dp))
                                .background(MaterialTheme.colorScheme.surface)
                                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(20.dp))
                                .padding(14.dp)
                        ) {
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
                        }
                        if (!activeNow) {
                            SettingsSectionHint(
                                "این سقف‌ها برای هر پلن از پنل تعیین می‌شود. با اشتراک فعال می‌شوند."
                            )
                        }

                        Spacer(Modifier.height(16.dp))
                        Text(
                            text = "دسترسی سریع",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            QuickTile(
                                icon = Icons.Filled.Send,
                                label = "ارسال به دوست",
                                locked = !(activeNow && uploadAvailable),
                                modifier = Modifier.weight(1f)
                            ) { openSendChecked() }
                            QuickTile(
                                icon = Icons.Filled.Groups,
                                label = "اتاق مشترک",
                                locked = !(activeNow && syncAvailable),
                                modifier = Modifier.weight(1f)
                            ) { openSyncChecked() }
                        }
                        Spacer(Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            QuickTile(
                                icon = Icons.Filled.PlayCircle,
                                label = "پلیر",
                                locked = false,
                                modifier = Modifier.weight(1f)
                            ) { onOpenPlayer() }
                            QuickTile(
                                icon = Icons.Filled.Settings,
                                label = "تنظیمات",
                                locked = false,
                                modifier = Modifier.weight(1f)
                            ) { onOpenSettings() }
                        }

                        if (giftReceived) {
                            Spacer(Modifier.height(14.dp))
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(20.dp))
                                    .background(MaterialTheme.colorScheme.surface)
                                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(20.dp))
                                    .padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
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
                        }

                        Spacer(Modifier.height(18.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = "پلن‌های اشتراک",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = "همه",
                                style = MaterialTheme.typography.labelMedium,
                                color = ProfileGold,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { showPlans = true }
                                    .padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                        PlansMenu(
                            plans = config?.plans.orEmpty(),
                            loading = configLoading,
                            error = configError,
                            onRetry = {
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
                            },
                            onPlan = { selectedPlan = it }
                        )
                        SettingsSectionHint(
                            if (activeStore == "none") {
                                "پرداخت درون‌برنامه‌ای فروشگاه هنوز فعال نشده است؛ قیمت‌ها را از پنل می‌شود تغییر داد."
                            } else {
                                "پرداخت از $storeTitle به‌زودی در همین صفحه فعال می‌شود."
                            }
                        )

                        Spacer(Modifier.height(18.dp))
                        MenuCard {
                            MenuRow(
                                icon = Icons.Filled.Redeem,
                                title = "فعال‌سازی با کد",
                                subtitle = "مدت اشتراک به انتهای اشتراک فعلی اضافه می‌شود",
                                onClick = { showRedeem = true }
                            )
                            MenuDivider()
                            MenuRow(
                                icon = Icons.Filled.History,
                                title = "تاریخچهٔ اشتراک",
                                subtitle = if (history.isEmpty()) "هنوز اشتراکی ثبت نشده" else "${toPersianDigits(history.size.toString())} مورد ثبت شده",
                                onClick = {
                                    showHistory = true
                                    loadHistory()
                                }
                            )
                        }
                    } else {
                        /* ---------------- subscriber extras ---------------- */
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(22.dp))
                                .background(
                                    Brush.verticalGradient(
                                        listOf(
                                            ProfileGold.copy(alpha = 0.22f),
                                            MaterialTheme.colorScheme.surface
                                        )
                                    )
                                )
                                .border(1.dp, ProfileGold.copy(alpha = 0.4f), RoundedCornerShape(22.dp))
                                .padding(16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(
                                imageVector = if (activeNow) Icons.Filled.WorkspacePremium else Icons.Filled.Lock,
                                contentDescription = null,
                                tint = if (activeNow) ProfileGold else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(32.dp)
                            )
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = if (activeNow) "تو عضو ویژهٔ آوا هستی" else "این قابلیت‌ها ویژهٔ اعضای اشتراک است",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center
                            )
                            Text(
                                text = if (activeNow) {
                                    "همهٔ امکانات زیر همین حالا برایت باز است؛ از منوی کناری یا دکمه‌ها استفاده کن."
                                } else {
                                    "با یک اشتراک فعال، همهٔ قابلیت‌های زیر بلافاصله باز می‌شود و تا پایان اشتراک در اختیار توست."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                            if (!activeNow) {
                                Spacer(Modifier.height(12.dp))
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(44.dp)
                                        .clip(RoundedCornerShape(50))
                                        .background(ProfileGold)
                                        .clickable { tab = 0 },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = "فعال‌سازی اشتراک و شروع استفاده",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.onPrimary,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                        Spacer(Modifier.height(14.dp))

                        Text(
                            text = "مزایای اشتراک آوا",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(Modifier.height(8.dp))
                        val perks = buildList {
                            add(
                                Triple(
                                    Icons.Filled.Send,
                                    "ارسال به دوست با کد خودکار",
                                    "هر آهنگ یا فیلم را با کد شش‌رقمی بفرست؛ کد خودکار ساخته می‌شود."
                                )
                            )
                            add(
                                Triple(
                                    Icons.Filled.Groups,
                                    "اتاق همگام برای همه",
                                    "اتاق بساز؛ هر کسی فقط با کد اتاق وصل می‌شود و هم‌زمان گوش می‌دهد."
                                )
                            )
                            add(
                                Triple(
                                    Icons.Filled.CloudUpload,
                                    "آپلود واقعی با پیشرفت زنده",
                                    "درصد، حجم آپلودشده و تعداد فایل‌های مانده را می‌بینی."
                                )
                            )
                            add(
                                Triple(
                                    Icons.Filled.DataUsage,
                                    if (limitMaxUploadMb > 0) "هر فایل تا ${toPersianDigits(limitMaxUploadMb.toString())} مگابایت"
                                    else "حجم فایل نامحدود",
                                    if (limitMonthlyUploadMb > 0) "سهمیهٔ ماهانه تا ${toPersianDigits(limitMonthlyUploadMb.toString())} مگابایت"
                                    else "سهمیهٔ ماهانه نامحدود"
                                )
                            )
                            add(
                                Triple(
                                    Icons.Filled.Devices,
                                    "چند دستگاه هم‌زمان",
                                    if (limitMaxDevices > 0) "تا ${toPersianDigits(limitMaxDevices.toString())} دستگاه"
                                    else "بدون محدودیت دستگاه"
                                )
                            )
                            add(
                                Triple(
                                    Icons.Filled.Bolt,
                                    "سهمیهٔ ویژهٔ هوش مصنوعی",
                                    if (limitAiQuota > 0) "${toPersianDigits(limitAiQuota.toString())} بار در ماه"
                                    else "قابل تنظیم در پلن‌ها"
                                )
                            )
                            add(
                                Triple(
                                    Icons.Filled.Palette,
                                    "پوسته و تنظیمات بیشتر",
                                    "ظاهر، اکولایزر، پخش پس‌زمینه و کنترل‌های کامل آوا پلیر"
                                )
                            )
                            add(
                                Triple(
                                    Icons.Filled.QueueMusic,
                                    "صف چندآهنگی در اتاق مشترک",
                                    "چند آهنگ را با یک اتاق پخش کن؛ «بعدی» و «قبلی» برای همه هم‌زمان جابه‌جا می‌شود."
                                )
                            )
                            add(
                                Triple(
                                    Icons.Filled.CloudOff,
                                    "آپلود بدون قطعی",
                                    "اگر اینترنت وسط آپلود قطع شود، آپلود می‌ایستد و با برگشت اتصال خودکار ادامه می‌یابد."
                                )
                            )
                        }
                        MenuCard {
                            perks.forEachIndexed { index, (icon, title, subtitle) ->
                                if (index > 0) MenuDivider()
                                MenuRow(
                                    icon = icon,
                                    title = title,
                                    subtitle = subtitle,
                                    onClick = {
                                        if (!activeNow) {
                                            tab = 0
                                        } else when (index) {
                                            0 -> openSendChecked()
                                            1 -> openSyncChecked()
                                            2, 8 -> openSendChecked()
                                            7 -> openSyncChecked()
                                            else -> onOpenSettings()
                                        }
                                    }
                                )
                            }
                        }
                        Spacer(Modifier.height(16.dp))

                        Text(
                            text = "ابزارهای ویژهٔ تو",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(Modifier.height(8.dp))
                        MenuCard {
                            MenuRow(
                                icon = Icons.Filled.Send,
                                title = "ارسال به دوست",
                                subtitle = "آهنگ یا فیلم را با کد شش‌رقمی بفرست",
                                onClick = { openSendChecked() }
                            )
                            MenuDivider()
                            MenuRow(
                                icon = Icons.Filled.Groups,
                                title = "اتاق مشترک",
                                subtitle = "اتاق بساز و از کتابخانهٔ برنامه آهنگ یا فیلم انتخاب کن",
                                onClick = { openSyncChecked() }
                            )
                            MenuDivider()
                            MenuRow(
                                icon = Icons.Filled.QueueMusic,
                                title = "اتاق چندآهنگی",
                                subtitle = "صف پخش بساز؛ چند آهنگ پشت سر هم برای همه پخش می‌شود",
                                onClick = { openSyncChecked() }
                            )
                            MenuDivider()
                            MenuRow(
                                icon = Icons.Filled.PlayCircle,
                                title = "ارسال از پلیر",
                                subtitle = "آهنگِ در حال پخش را از منوی پلیر بفرست یا در اتاق بگذار",
                                onClick = { onOpenPlayer() }
                            )
                        }
                        Spacer(Modifier.height(16.dp))

                        Text(
                            text = "تنظیمات آوا پلیر",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(Modifier.height(8.dp))
                        MenuCard {
                            MenuRow(
                                icon = Icons.Filled.Palette,
                                title = "ظاهر و پوسته",
                                subtitle = "تم، رنگ، سبک پخش",
                                onClick = { onOpenSettings() }
                            )
                            MenuDivider()
                            MenuRow(
                                icon = Icons.Filled.GraphicEq,
                                title = "صدا و اکولایزر",
                                subtitle = "اکولایزر، بیس و پهنای صدا",
                                onClick = { onOpenSettings() }
                            )
                            MenuDivider()
                            MenuRow(
                                icon = Icons.Filled.LibraryMusic,
                                title = "کتابخانه و اسکن",
                                subtitle = "آهنگ‌ها، فیلم‌ها و تاریخچه",
                                onClick = { onOpenSettings() }
                            )
                            MenuDivider()
                            MenuRow(
                                icon = Icons.Filled.Tune,
                                title = "همهٔ تنظیمات",
                                subtitle = "پخش، اعلان، حریم خصوصی و بیشتر",
                                onClick = { onOpenSettings() }
                            )
                        }
                        SettingsSectionHint(
                            "در اتاق مشترک، میزبان آهنگ و فیلم‌های کتابخانهٔ آوا را انتخاب می‌کند و برای همهٔ اعضا پخش می‌شود؛ هر کسی با کد اتاق بدون حساب هم می‌تواند همراه شود."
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
        }
    }

    /* ---------------- dialogs ---------------- */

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

    if (showEditName) {
        AlertDialog(
            onDismissRequest = { if (!savingName) showEditName = false },
            title = { Text("ویرایش پروفایل") },
            text = {
                Column {
                    OutlinedTextField(
                        value = nameInput,
                        onValueChange = { nameInput = it.take(60) },
                        label = { Text("نام نمایشی (اختیاری)") },
                        placeholder = { Text("مثلاً محمد") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "این نام کنار رسانه‌هایی که می‌فرستی به دوستت نشان داده می‌شود.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                TextButton(enabled = !savingName, onClick = { saveName() }) {
                    Text(if (savingName) "در حال ذخیره…" else "ذخیره")
                }
            },
            dismissButton = {
                TextButton(enabled = !savingName, onClick = { showEditName = false }) { Text("انصراف") }
            }
        )
    }

    if (showRedeem) {
        AlertDialog(
            onDismissRequest = { if (!redeeming) showRedeem = false },
            title = { Text("فعال‌سازی با کد") },
            text = {
                Column {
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
                }
            },
            confirmButton = {
                TextButton(
                    enabled = !redeeming && redeemInput.isNotBlank(),
                    onClick = { redeem() }
                ) { Text(if (redeeming) "در حال بررسی…" else "فعال‌سازی") }
            },
            dismissButton = {
                TextButton(enabled = !redeeming, onClick = { showRedeem = false }) { Text("بستن") }
            }
        )
    }

    if (showHistory) {
        AlertDialog(
            onDismissRequest = { showHistory = false },
            title = { Text("تاریخچهٔ اشتراک") },
            text = {
                Column(
                    modifier = Modifier
                        .heightIn(max = 380.dp)
                        .verticalScroll(rememberScrollState())
                ) {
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
                            if (index > 0) Spacer(Modifier.height(10.dp))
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
            },
            confirmButton = {
                TextButton(onClick = { showHistory = false }) { Text("بستن") }
            }
        )
    }

    if (showPlans) {
        AlertDialog(
            onDismissRequest = { showPlans = false },
            title = { Text("پلن‌های اشتراک") },
            text = {
                Column(
                    modifier = Modifier
                        .heightIn(max = 420.dp)
                        .verticalScroll(rememberScrollState())
                ) {
                    PlansMenu(
                        plans = config?.plans.orEmpty(),
                        loading = configLoading,
                        error = configError,
                        onRetry = {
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
                        },
                        onPlan = { plan ->
                            showPlans = false
                            selectedPlan = plan
                        }
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { showPlans = false }) { Text("بستن") }
            }
        )
    }

    selectedPlan?.let { plan ->
        AlertDialog(
            onDismissRequest = { selectedPlan = null },
            title = { Text(plan.title) },
            text = {
                Column(
                    modifier = Modifier
                        .heightIn(max = 400.dp)
                        .verticalScroll(rememberScrollState())
                ) {
                    Text(
                        text = "${toPersianDigits(plan.days.toString())} روز دسترسی · ${plan.priceText.ifBlank { "—" }}",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = ProfileGold
                    )
                    if (plan.badge.isNotBlank()) {
                        Spacer(Modifier.height(6.dp))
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
                                Text(text = feature, style = MaterialTheme.typography.bodySmall)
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
                }
            },
            confirmButton = {
                TextButton(onClick = { onBuyPlan(plan) }) { Text(buyLabel) }
            },
            dismissButton = {
                TextButton(onClick = { selectedPlan = null }) { Text("بستن") }
            }
        )
    }
}

/* ======================== pieces ======================== */

private data class MedalSpec(
    val icon: ImageVector,
    val label: String,
    val earned: Boolean,
    val color: Color
)

@Composable
private fun AvatarCircle(size: androidx.compose.ui.unit.Dp, crown: Boolean) {
    Box(modifier = Modifier.size(size)) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primaryContainer)
                .border(2.dp, ProfileGold.copy(alpha = if (crown) 1f else 0.5f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Filled.AccountCircle,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.size(size * 0.72f)
            )
        }
        if (crown) {
            Box(
                modifier = Modifier
                    .size(size * 0.30f)
                    .align(Alignment.BottomEnd)
                    .clip(CircleShape)
                    .background(ProfileGold)
                    .border(2.dp, MaterialTheme.colorScheme.surface, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Filled.WorkspacePremium,
                    contentDescription = "اشتراک فعال",
                    tint = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.size(size * 0.17f)
                )
            }
        }
    }
}

@Composable
private fun MedalStrip(medals: List<MedalSpec>) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.55f))
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 10.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        medals.forEach { medal ->
            Column(
                modifier = Modifier.width(52.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(
                            if (medal.earned) medal.color.copy(alpha = 0.22f)
                            else MaterialTheme.colorScheme.surfaceContainerHighest
                        )
                        .border(
                            1.dp,
                            if (medal.earned) medal.color.copy(alpha = 0.7f)
                            else MaterialTheme.colorScheme.outlineVariant,
                            CircleShape
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = medal.icon,
                        contentDescription = medal.label,
                        tint = if (medal.earned) medal.color
                        else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f),
                        modifier = Modifier.size(19.dp)
                    )
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    text = medal.label,
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                    color = if (medal.earned) MaterialTheme.colorScheme.onSurface
                    else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun HeroStat(value: String, label: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = ProfileGold
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun MenuCard(content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(20.dp)),
        content = content
    )
}

@Composable
private fun MenuDivider() {
    HorizontalDivider(
        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
        modifier = Modifier.padding(horizontal = 16.dp)
    )
}

/** A compact access tile in «آوای من»: icon on top, label below, lock when gated. */
@Composable
private fun QuickTile(
    icon: ImageVector,
    label: String,
    locked: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val tint = if (locked) MaterialTheme.colorScheme.onSurfaceVariant else ProfileGold
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(18.dp))
            .clickable { onClick() }
            .padding(vertical = 12.dp, horizontal = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(tint.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = if (locked) Icons.Filled.Lock else icon,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(20.dp)
            )
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurface,
            fontWeight = FontWeight.Medium,
            maxLines = 1
        )
    }
}

@Composable
private fun MenuRow(
    icon: ImageVector,
    title: String,
    subtitle: String? = null,
    trailing: String? = null,
    locked: Boolean = false,
    danger: Boolean = false,
    onClick: () -> Unit
) {
    val tint = when {
        danger -> MaterialTheme.colorScheme.error
        locked -> MaterialTheme.colorScheme.onSurfaceVariant
        else -> ProfileGold
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(tint.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = if (locked) Icons.Filled.Lock else icon,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(19.dp)
            )
        }
        Spacer(Modifier.width(11.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Medium,
                color = if (danger) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2
                )
            }
        }
        if (!trailing.isNullOrBlank()) {
            Text(
                text = trailing,
                style = MaterialTheme.typography.labelLarge,
                color = ProfileGold,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.width(4.dp))
        }
        Icon(
            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(18.dp)
        )
    }
}

@Composable
private fun PlansMenu(
    plans: List<AccountApi.ApiPlan>,
    loading: Boolean,
    error: String?,
    onRetry: () -> Unit,
    onPlan: (AccountApi.ApiPlan) -> Unit
) {
    when {
        loading && plans.isEmpty() -> {
            Text(
                text = "در حال دریافت پلن‌ها…",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        error != null && plans.isEmpty() -> {
            Column {
                Text(
                    text = error,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "تلاش دوباره",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { onRetry() }
                        .padding(horizontal = 8.dp, vertical = 6.dp)
                )
            }
        }
        plans.isEmpty() -> {
            Text(
                text = "هنوز پلنی برای اشتراک تعریف نشده است.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        else -> {
            MenuCard {
                plans.forEachIndexed { index, plan ->
                    if (index > 0) MenuDivider()
                    val subtitle = buildString {
                        append("${toPersianDigits(plan.days.toString())} روز دسترسی")
                        if (plan.badge.isNotBlank()) append(" · ${plan.badge}")
                    }
                    MenuRow(
                        icon = Icons.Filled.WorkspacePremium,
                        title = plan.title,
                        subtitle = subtitle,
                        trailing = plan.priceText.ifBlank { "—" },
                        onClick = { onPlan(plan) }
                    )
                }
            }
        }
    }
}

@Composable
private fun DrawerGroup(title: String, content: @Composable ColumnScope.() -> Unit) {
    Text(
        text = title,
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 14.dp, bottom = 4.dp)
    )
    Column(content = content)
}

@Composable
private fun DrawerItem(
    icon: ImageVector,
    title: String,
    subtitle: String? = null,
    locked: Boolean = false,
    danger: Boolean = false,
    onClick: () -> Unit
) {
    val tint = when {
        danger -> MaterialTheme.colorScheme.error
        locked -> MaterialTheme.colorScheme.onSurfaceVariant
        else -> ProfileGold
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .padding(horizontal = 18.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(RoundedCornerShape(11.dp))
                .background(tint.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = if (locked) Icons.Filled.Lock else icon,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(18.dp)
            )
        }
        Spacer(Modifier.width(11.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                color = if (danger) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
            }
        }
        Icon(
            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
            modifier = Modifier.size(16.dp)
        )
    }
}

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
private fun InfoRow(
    icon: ImageVector,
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

/* ======================== helpers ======================== */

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
