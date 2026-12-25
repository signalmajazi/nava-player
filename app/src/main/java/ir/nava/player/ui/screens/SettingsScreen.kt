package ir.nava.player.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PrivacyTip
import androidx.compose.material.icons.filled.Send
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import ir.nava.player.BuildConfig
import ir.nava.player.data.AccountStore
import ir.nava.player.data.LibraryStore
import ir.nava.player.security.AppLock
import ir.nava.player.ui.LibraryViewModel
import ir.nava.player.ui.components.SettingsGroup
import ir.nava.player.ui.components.SettingsNavRow
import ir.nava.player.ui.theme.PlayerStyle

/**
 * Settings hub. Every area lives on its own page, so appearance, sound,
 * security, privacy, the library and support never crowd each other.
 */
@Composable
fun SettingsScreen(
    library: LibraryViewModel,
    onOpenAccount: () -> Unit = {},
    onOpenEditor: () -> Unit = {},
    onOpenAppearance: () -> Unit = {},
    onOpenAudio: () -> Unit = {},
    onOpenLibrary: () -> Unit = {},
    onOpenSecurity: () -> Unit = {},
    onOpenPrivacy: () -> Unit = {},
    onOpenAbout: () -> Unit = {},
    onOpenAi: () -> Unit = {},
    onOpenSend: () -> Unit = {},
    onOpenSync: () -> Unit = {},
    onOpenStyles: () -> Unit = {}
) {
    val context = LocalContext.current
    val themeMode by library.themeMode.collectAsState()
    val accentId by library.accentId.collectAsState()
    val playerStyleId by library.playerStyle.collectAsState()
    val tracks by library.tracks.collectAsState()
    val videos by library.videos.collectAsState()

    val lock = remember { AppLock(context) }
    val lockEnabled = lock.isEnabled
    val biometric = lock.biometricEnabled

    val accountStore = remember { AccountStore(context) }
    val accountRevision = AccountStore.revision
    val accountSubtitle = remember(accountRevision) {
        when {
            !accountStore.loggedIn -> "ورود با شماره موبایل، اشتراک و کد فعال‌سازی"
            accountStore.subActive ->
                "اشتراک فعال · ${accountStore.subDaysLeft.coerceAtLeast(0)} روز مانده"
            else -> "وارد شده با ${accountStore.phone} · اشتراک فعالی ندارد"
        }
    }
    val accountTrailing = remember(accountRevision) {
        when {
            !accountStore.loggedIn -> "ورود"
            accountStore.subActive -> "فعال"
            else -> "بدون اشتراک"
        }
    }

    val themeLabel = when (themeMode) {
        LibraryStore.THEME_DARK -> "تیره"
        LibraryStore.THEME_LIGHT -> "روشن"
        else -> "هماهنگ با سیستم"
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .navigationBarsPadding()
            .padding(horizontal = 20.dp)
            .padding(bottom = 28.dp)
    ) {
        Spacer(Modifier.height(6.dp))
        Text(
            text = "تنظیمات",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onBackground
        )
        Text(
            text = "هر بخش صفحهٔ جداگانهٔ خودش را دارد",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Spacer(Modifier.height(16.dp))

        // Small app banner
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(22.dp))
                .background(
                    Brush.linearGradient(
                        listOf(
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
                            MaterialTheme.colorScheme.secondary.copy(alpha = 0.10f)
                        )
                    )
                )
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(androidx.compose.ui.graphics.Color(0xFFF4F7FF)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    painter = androidx.compose.ui.res.painterResource(
                        ir.nava.player.R.drawable.nava_logo
                    ),
                    contentDescription = null,
                    tint = androidx.compose.ui.graphics.Color.Unspecified,
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                )
            }
            Spacer(Modifier.width(12.dp))
            Column {
                Text(
                    text = "آوا پلیر",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "نسخه ${BuildConfig.VERSION_NAME} · ${tracks.size} آهنگ و ${videos.size} ویدیو",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        Spacer(Modifier.height(16.dp))
        // «آوای من» sits above every other menu entry so the account
        // and subscription are always one tap away.
        SettingsGroup(title = "آوای من") {
            SettingsNavRow(
                icon = Icons.Filled.AccountCircle,
                title = "حساب و اشتراک من",
                subtitle = accountSubtitle,
                trailingText = accountTrailing,
                onClick = onOpenAccount
            )
        }

        Spacer(Modifier.height(16.dp))
        SettingsGroup(title = "دوستان و اتاق") {
            SettingsNavRow(
                icon = Icons.Filled.Send,
                title = "ارسال به دوست",
                subtitle = "فرستادن آهنگ و فیلم با کد شش‌رقمی خودکار",
                onClick = onOpenSend
            )
            SettingsNavRow(
                icon = Icons.Filled.Groups,
                title = "اتاق هم‌گام",
                subtitle = "پخش هم‌زمان آهنگ و فیلم با دوستان",
                onClick = onOpenSync
            )
        }

        Spacer(Modifier.height(16.dp))
        SettingsGroup(title = "ویرایشگر") {
            SettingsNavRow(
                icon = Icons.Filled.Edit,
                title = "ویرایش آهنگ و ویدیو",
                subtitle = "برش، ادغام، میکس، ضبط صدا، تغییر صدا و ویرایش ویدیو",
                onClick = onOpenEditor
            )
        }

        Spacer(Modifier.height(16.dp))
        SettingsGroup(title = "شخصی‌سازی") {
            SettingsNavRow(
                icon = Icons.Filled.Palette,
                title = "ظاهر برنامه",
                subtitle = "تم $themeLabel · رنگ و سبک پخش",
                onClick = onOpenAppearance
            )
            SettingsNavRow(
                icon = Icons.Filled.GraphicEq,
                title = "صدا و اکولایزر",
                subtitle = "اکولایزر، بیس و پهنای صدا",
                onClick = onOpenAudio
            )
            SettingsNavRow(
                icon = Icons.Filled.LibraryMusic,
                title = "کتابخانه",
                subtitle = "اسکن دوباره، تاریخچه و لینک‌ها",
                onClick = onOpenLibrary
            )
            SettingsNavRow(
                icon = Icons.Filled.Palette,
                title = "سبک پخش",
                subtitle = "سبک فعلی: ${PlayerStyle.fromId(playerStyleId).label}",
                onClick = onOpenStyles
            )
            SettingsNavRow(
                icon = Icons.Filled.AutoAwesome,
                title = "هوش مصنوعی و زیرنویس",
                subtitle = "ترجمه، دوبله و زیرنویس آنلاین با کلید خودت",
                onClick = onOpenAi
            )
        }

        Spacer(Modifier.height(14.dp))
        SettingsGroup(title = "امنیت و حریم خصوصی") {
            SettingsNavRow(
                icon = Icons.Filled.Lock,
                title = "قفل و امنیت",
                subtitle = if (lockEnabled) {
                    if (biometric) "فعال · رمز و اثر انگشت" else "فعال · فقط رمز"
                } else {
                    "غیرفعال · برنامه بدون قفل باز می‌شود"
                },
                trailingText = if (lockEnabled) "فعال" else "خاموش",
                onClick = onOpenSecurity
            )
            SettingsNavRow(
                icon = Icons.Filled.PrivacyTip,
                title = "حریم خصوصی",
                subtitle = "سیاست حریم خصوصی و داده‌های برنامه",
                onClick = onOpenPrivacy
            )
        }

        Spacer(Modifier.height(14.dp))
        SettingsGroup(title = "درباره") {
            SettingsNavRow(
                icon = Icons.Filled.Info,
                title = "درباره و پشتیبانی",
                subtitle = "امکانات آوا، راه‌های ارتباط و پشتیبانی",
                onClick = onOpenAbout
            )
        }

        Spacer(Modifier.height(22.dp))
        Text(
            text = "سبک پخش فعلی: ${PlayerStyle.fromId(playerStyleId).label}",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.fillMaxWidth(),
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = "ساخته شده با ❤️ توسط سیگنال مجازی",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.fillMaxWidth(),
            textAlign = TextAlign.Center
        )
    }
}
