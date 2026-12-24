package ir.nava.player.ui.screens.settings

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.SupportAgent
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import ir.nava.player.BuildConfig
import ir.nava.player.ui.components.SettingsPage
import ir.nava.player.ui.theme.LocalNavaGradient
import ir.nava.player.ui.theme.LocalOnNavaGradient

private const val SUPPORT_BALE = "https://ble.ir/majaziwc"
private const val SUPPORT_EMAIL = "mihanp20@gmail.com"

/**
 * About and support page. Each block is a collapsible dropdown, so the page
 * stays short until the user opens what they need.
 */
@Composable
fun AboutSettingsScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current

    SettingsPage(
        title = "درباره و پشتیبانی",
        subtitle = "آوا پلیر، امکانات و راه ارتباط",
        onBack = onBack
    ) {
        // Hero
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(24.dp))
                .background(LocalNavaGradient.current)
                .padding(18.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(62.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.94f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    painter = androidx.compose.ui.res.painterResource(
                        ir.nava.player.R.drawable.nava_logo
                    ),
                    contentDescription = null,
                    tint = Color.Unspecified,
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                )
            }
            Spacer(Modifier.width(14.dp))
            Column {
                Text(
                    text = "آوا پلیر",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = LocalOnNavaGradient.current
                )
                Text(
                    text = "پخش‌کنندهٔ آهنگ و فیلم برای اندروید",
                    style = MaterialTheme.typography.bodySmall,
                    color = LocalOnNavaGradient.current.copy(alpha = 0.8f)
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "نسخه ${BuildConfig.VERSION_NAME}",
                    style = MaterialTheme.typography.labelSmall,
                    color = LocalOnNavaGradient.current.copy(alpha = 0.7f)
                )
            }
        }

        Spacer(Modifier.height(14.dp))

        DropdownCard(
            icon = Icons.Filled.Info,
            title = "درباره آوا",
            initiallyOpen = true
        ) {
            Text(
                text = "آوا یک پخش‌کنندهٔ سبک و سریع است که روی گوشی خودت کار می‌کند: " +
                    "کتابخانهٔ آهنگ و ویدیو را می‌خواند، با اکولایزر و تایمر خواب پخش می‌کند، " +
                    "متن ترانه را نشان می‌دهد، فیلم‌ها را با زیرنویس و امکانات کامل پخش می‌کند " +
                    "و لینک‌های مستقیم صدا و فیلم را داخل مرورگر خودش باز می‌کند. " +
                    "می‌توانی فیلم را روی تلویزیون خانه هم بفرستی و برای هر سلیقه‌ای یک سبک ظاهری انتخاب کنی. " +
                    "هیچ فایلی از گوشی خارج نمی‌شود.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        Spacer(Modifier.height(10.dp))

        DropdownCard(
            icon = Icons.Filled.Verified,
            title = "امکانات آوا"
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(
                    "پخش همهٔ فرمت‌های صوتی و تصویری، از MP3 و FLAC تا MKV و WebM",
                    "اکولایزر با پریست، بیس و پهنای صدا، به‌همراه محو نرم صدا",
                    "ویرایش آهنگ: برش، فید، سرعت و تبدیل به MP3، M4A یا WAV",
                    "کتابخانه با تب آلبوم، خواننده و پوشه، به‌همراه پنهان کردن آهنگ‌ها",
                    "متن ترانه در خود پلیر: نوشتن، ویرایش، افزودن از فایل و هم‌خوانی خودکار",
                    "پخش بدون قطع شدن هنگام فیلمبرداری با دوربین",
                    "ویرایش تگ آهنگ‌ها (عنوان، شماره ترک، سال، ژانر) و شماره‌گذاری خودکار برای ضبط ماشین",
                    "نشانک در آهنگ، زیر و بمی مستقل از سرعت و محو شدن صدا بین آهنگ‌ها",
                    "پخش رادیوی اینترنتی و پلی‌لیست‌های PLS، XSPF و M3U",
                    "ترجمه و دوبلهٔ زیرنویس و متن ترانه با کلید هوش مصنوعی خودت",
                    "جست‌وجو و دانلود زیرنویس آنلاین از SubSource و SubDL",
                    "پلیر فیلم با زیرنویس خارجی و انکودینگ فارسی، ترک صدا، صف پخش، قفل کودک و حالت شب",
                    "پخش پس‌زمینه، تصویر در تصویر، عکس از فریم و اطلاعات فنی ویدیو",
                    "پنل «امکانات بیشتر» کشویی با تایمر خواب، سرعت، تکرار، آینه، چرخش، زوم و ابزارها",
                    "ارسال فیلم به تلویزیون روی وای‌فای خانه (DLNA) و میان‌بر بازتاب صفحه",
                    "ویرایشگر ویدیو: برش، کیفیت تا ۴K، متن و برچسب، موسیقی زمینه و نسبت تصویر",
                    "مرورگر لینک کامل: بررسی هوشمند لینک، پخش صدا در همان صفحه و پخش فیلم در پلیر داخلی خودش",
                    "پخش مستقیم لینک‌های HLS و DASH و پلی‌لیست‌های رادیویی PLS، XSPF و M3U",
                    "تاریخچهٔ لینک‌ها با جست‌وجو و فیلتر نوع، جست‌وجوی آهنگ و ویدیو در کل گوشی",
                    "پشتیبانی از Android Auto و Android TV با کنترل از راه دور",
                    "شش سبک پخش متحرک: نورانی، وینیل، کاست، CD، مینیمال و نئون، به‌همراه پوستر دی‌جی",
                    "ویجت صفحهٔ خانه و کاشی تنظیمات سریع برای پخش",
                    "ورود و خروج پلی‌لیست با M3U",
                    "قفل برنامه با رمز و اثر انگشت، همراه با قفل خودکار"
                ).forEach { line ->
                    Row {
                        Text(
                            text = "•",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = line,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(10.dp))

        DropdownCard(
            icon = Icons.Filled.SupportAgent,
            title = "پشتیبانی",
            initiallyOpen = true
        ) {
            Text(
                text = "سؤال، پیشنهاد یا مشکلی داری؟ در پیام‌رسان بله یا با ایمیل پیام بده.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(10.dp))

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                SupportButton(
                    icon = Icons.Filled.SupportAgent,
                    label = "پیام‌رسان بله",
                    filled = true,
                    modifier = Modifier.weight(1f),
                    onClick = {
                        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(SUPPORT_BALE))
                        runCatching { context.startActivity(intent) }
                    }
                )
                SupportButton(
                    icon = Icons.Filled.Email,
                    label = "ایمیل",
                    filled = false,
                    modifier = Modifier.weight(1f),
                    onClick = {
                        val intent = Intent(
                            Intent.ACTION_SENDTO,
                            Uri.parse("mailto:$SUPPORT_EMAIL")
                        ).apply {
                            putExtra(Intent.EXTRA_SUBJECT, "پشتیبانی آوا پلیر")
                        }
                        val opened = runCatching {
                            context.startActivity(Intent.createChooser(intent, "ارسال ایمیل"))
                        }.isSuccess
                        if (!opened) {
                            clipboard.setText(AnnotatedString(SUPPORT_EMAIL))
                            Toast.makeText(
                                context,
                                "برنامهٔ ایمیل پیدا نشد؛ نشانی کپی شد",
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                    }
                )
            }
        }

        Spacer(Modifier.height(10.dp))

        DropdownCard(
            icon = Icons.Filled.Info,
            title = "اطلاعات فنی"
        ) {
            InfoLine("نسخهٔ برنامه", BuildConfig.VERSION_NAME)
            InfoLine("حداقل اندروید", "۸٫۰ (API 26)")
        }

        Spacer(Modifier.height(22.dp))
        Text(
            text = "ساخته شده با ❤️ توسط سیگنال مجازی",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.fillMaxWidth(),
            textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun DropdownCard(
    icon: ImageVector,
    title: String,
    initiallyOpen: Boolean = false,
    content: @Composable () -> Unit
) {
    var open by remember { mutableStateOf(initiallyOpen) }
    val rotation by animateFloatAsState(if (open) 180f else 0f, label = "chevron")

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(MaterialTheme.colorScheme.surface)
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .clickable { open = !open }
                .padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(18.dp)
                )
            }
            Spacer(Modifier.width(10.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f)
            )
            Icon(
                imageVector = Icons.Filled.ExpandMore,
                contentDescription = if (open) "بستن" else "باز کردن",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.rotate(rotation)
            )
        }

        AnimatedVisibility(
            visible = open,
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically()
        ) {
            Column(modifier = Modifier.padding(top = 10.dp)) {
                content()
            }
        }
    }
}

@Composable
private fun InfoLine(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 5.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface,
            fontWeight = FontWeight.Medium
        )
    }
}

@Composable
private fun SupportButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    filled: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Row(
        modifier = modifier
            .height(48.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(
                if (filled) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.surfaceContainerHighest
            )
            .clickable { onClick() },
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (filled) MaterialTheme.colorScheme.onPrimary
            else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(18.dp)
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = if (filled) MaterialTheme.colorScheme.onPrimary
            else MaterialTheme.colorScheme.onSurface,
            fontWeight = FontWeight.Bold
        )
    }
}
