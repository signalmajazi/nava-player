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
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PrivacyTip
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import ir.nava.player.BuildConfig
import ir.nava.player.data.LibraryStore
import ir.nava.player.data.RemoteConfig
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
    onOpenEditor: () -> Unit = {},
    onOpenAppearance: () -> Unit = {},
    onOpenAudio: () -> Unit = {},
    onOpenLibrary: () -> Unit = {},
    onOpenSecurity: () -> Unit = {},
    onOpenPrivacy: () -> Unit = {},
    onOpenAbout: () -> Unit = {},
    onOpenAi: () -> Unit = {},
    onOpenSupport: () -> Unit = {},
    onOpenStyles: () -> Unit = {}
) {
    val context = LocalContext.current
    val themeMode by library.themeMode.collectAsState()
    val playerStyleId by library.playerStyle.collectAsState()
    val tracks by library.tracks.collectAsState()
    val videos by library.videos.collectAsState()
    val remote by RemoteConfig.config.collectAsState()
    val donate = remote?.donate

    val lock = remember { AppLock(context) }
    val lockEnabled = lock.isEnabled
    val biometric = lock.biometricEnabled

    var query by remember { mutableStateOf("") }
    // A simple keyword filter over the settings sections: typing «اکولایزر»
    // or «قفل» leaves only the matching cards on screen.
    fun hit(vararg words: String): Boolean {
        val q = query.trim()
        if (q.isEmpty()) return true
        return words.any { it.contains(q, ignoreCase = true) }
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

        Spacer(Modifier.height(12.dp))

        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            singleLine = true,
            shape = RoundedCornerShape(18.dp),
            leadingIcon = {
                Icon(Icons.Filled.Search, contentDescription = null)
            },
            placeholder = { Text("جست‌وجوی تنظیمات…") },
            modifier = Modifier.fillMaxWidth()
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
        if (hit("ویرایشگر", "ویرایش", "برش", "ادغام", "میکس", "ضبط", "ویدیو", "صدا")) {
        SettingsGroup(title = "ساخت و ویرایش آهنگ و ویدیو") {
            SettingsNavRow(
                icon = Icons.Filled.Edit,
                title = "ویرایشگر رسانه",
                subtitle = "برش، ادغام، میکس، ضبط صدا، تغییر صدا و ویرایش ویدیو",
                onClick = onOpenEditor
            )
        }
        }

        if (hit("ظاهر", "قالب", "تم", "رنگ", "پس‌زمینه", "چیدمان", "سبک پخش", "استایل")) {
        Spacer(Modifier.height(14.dp))
        SettingsGroup(title = "ظاهر، رنگ و سبک پخش") {
            SettingsNavRow(
                icon = Icons.Filled.Palette,
                title = "ظاهر و قالب برنامه",
                subtitle = "تم $themeLabel · رنگ، پس‌زمینه و چیدمان",
                onClick = onOpenAppearance
            )
            SettingsNavRow(
                icon = Icons.Filled.Palette,
                title = "سبک پخش",
                subtitle = "سبک فعلی: ${PlayerStyle.fromId(playerStyleId).label}",
                onClick = onOpenStyles
            )
        }
        }

        if (hit("صدا", "اکولایزر", "بیس", "باس", "پهنای صدا", "محو", "سیستم پخش")) {
        Spacer(Modifier.height(14.dp))
        SettingsGroup(title = "صدا، اکولایزر و سیستم پخش") {
            SettingsNavRow(
                icon = Icons.Filled.GraphicEq,
                title = "صدا و اکولایزر",
                subtitle = "اکولایزر، بیس، پهنای صدا، محو شدن و پخش در حین فیلم‌برداری",
                onClick = onOpenAudio
            )
        }
        }

        if (hit("کتابخانه", "اسکن", "پوشه", "تاریخچه", "لینک", "نشانی", "فایل")) {
        Spacer(Modifier.height(14.dp))
        SettingsGroup(title = "کتابخانه، اسکن و نشانی‌ها") {
            SettingsNavRow(
                icon = Icons.Filled.LibraryMusic,
                title = "کتابخانه و فایل‌ها",
                subtitle = "اسکن دوباره، پوشه‌ها، تاریخچه و لینک‌ها",
                onClick = onOpenLibrary
            )
        }
        }

        if (hit("هوش مصنوعی", "ترجمه", "دوبله", "متن ترانه", "زیرنویس", "آنلاین")) {
        Spacer(Modifier.height(14.dp))
        SettingsGroup(title = "هوش مصنوعی، ترجمه و زیرنویس") {
            SettingsNavRow(
                icon = Icons.Filled.AutoAwesome,
                title = "هوش مصنوعی و زیرنویس",
                subtitle = "ترجمه، دوبله، متن ترانه و زیرنویس آنلاین با کلید خودت",
                onClick = onOpenAi
            )
        }
        }

        if (hit("قفل", "امنیت", "رمز", "اثر انگشت", "حریم خصوصی", "داده")) {
        Spacer(Modifier.height(14.dp))
        SettingsGroup(title = "قفل، امنیت و حریم خصوصی") {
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
        }

        if (hit("حمایت", "دونیت", "پشتیبانی", "درباره", "ارتباط", "آوا")) {
        Spacer(Modifier.height(14.dp))
        SettingsGroup(title = "حمایت، پشتیبانی و دربارهٔ برنامه") {
            if (donate?.enabled == true) {
                SettingsNavRow(
                    icon = Icons.Filled.Favorite,
                    title = donate.title.ifBlank { "حمایت از آوا پلیر" },
                    subtitle = donate.text.ifBlank { "صفحهٔ حمایت و دونیت" },
                    trailingText = donate.button.ifBlank { "حمایت" },
                    onClick = onOpenSupport
                )
            }
            SettingsNavRow(
                icon = Icons.Filled.Info,
                title = "درباره و پشتیبانی",
                subtitle = "امکانات آوا، راه‌های ارتباط و پشتیبانی",
                onClick = onOpenAbout
            )
        }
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
