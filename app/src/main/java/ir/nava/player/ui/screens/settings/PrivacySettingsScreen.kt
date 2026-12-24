package ir.nava.player.ui.screens.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.filled.Cast
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Tag
import androidx.compose.material.icons.filled.Lyrics
import androidx.compose.material.icons.filled.Widgets
import androidx.compose.material.icons.filled.PersonOff
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import ir.nava.player.ui.components.SettingsGroup
import ir.nava.player.ui.components.SettingsPage
import ir.nava.player.ui.components.SettingsSectionHint

/**
 * Privacy page: plain-language summary of what the app does with data, with
 * the full policy one tap away.
 */
@Composable
fun PrivacySettingsScreen(
    onBack: () -> Unit,
    onOpenPolicy: () -> Unit
) {
    SettingsPage(
        title = "حریم خصوصی",
        subtitle = "آوا با اطلاعات تو چه می‌کند",
        onBack = onBack
    ) {
        SettingsGroup(title = "خلاصهٔ ساده") {
            PrivacyPoint(
                icon = Icons.Filled.CloudOff,
                title = "هیچ فایلی فرستاده نمی‌شود",
                body = "آهنگ‌ها و ویدیوها فقط روی گوشی خودت خوانده می‌شوند. آوا سرور ندارد و چیزی آپلود نمی‌کند."
            )
            PrivacyPoint(
                icon = Icons.Filled.PersonOff,
                title = "بدون حساب کاربری",
                body = "برای استفاده نیازی به ثبت‌نام، ایمیل یا شماره تلفن نیست."
            )
            PrivacyPoint(
                icon = Icons.Filled.Storage,
                title = "داده‌ها فقط روی همین گوشی",
                body = "علاقه‌مندی‌ها، پلی‌لیست‌ها، تاریخچه و تنظیمات در حافظهٔ خصوصی برنامه ذخیره می‌شوند."
            )
            PrivacyPoint(
                icon = Icons.Filled.Lock,
                title = "رمز قفل، هش‌شده",
                body = "از رمز چهاررقمی فقط یک هش به‌همراه salt نگه داشته می‌شود؛ خود رمز ذخیره نمی‌شود."
            )
            PrivacyPoint(
                icon = Icons.Filled.Lyrics,
                title = "متن ترانه و آهنگ‌های پنهان",
                body = "متنی که می‌نویسی و فهرست آهنگ‌های پنهان فقط در حافظهٔ خصوصی برنامه روی همین گوشی ذخیره می‌شود."
            )
            PrivacyPoint(
                icon = Icons.Filled.Tag,
                title = "تغییر تگ‌ها",
                body = "تغییر عنوان، خواننده یا شمارهٔ ترک فقط با اجازهٔ خودت و توسط سیستم اندروید روی همان فایل انجام می‌شود؛ فایل جابه‌جا یا کپی نمی‌شود."
            )
            PrivacyPoint(
                icon = Icons.Filled.AutoAwesome,
                title = "هوش مصنوعی اختیاری",
                body = "ترجمه، دوبله و زیرنویس آنلاین فقط با کلید خودت کار می‌کند؛ بدون کلید هیچ‌چیز به بیرون فرستاده نمی‌شود."
            )
            PrivacyPoint(
                icon = Icons.Filled.Link,
                title = "مرورگر لینک",
                body = "آدرس لینکی که خودت وارد می‌کنی فقط برای بررسی نوع فایل و پخش، مستقیم به همان آدرس فرستاده می‌شود. تاریخچهٔ لینک‌ها روی همین گوشی می‌ماند و چیزی به سرور آوا فرستاده نمی‌شود."
            )
            PrivacyPoint(
                icon = Icons.Filled.Cast,
                title = "ارسال به تلویزیون",
                body = "ارسال فیلم به تلویزیون فقط روی شبکهٔ وای‌فای خانه انجام می‌شود؛ آوا برای پیدا کردن تلویزیون یک پیام محلی می‌فرستد و هیچ ارتباطی با اینترنت برقرار نمی‌کند."
            )
            PrivacyPoint(
                icon = Icons.Filled.Widgets,
                title = "ویجت و کاشی تنظیمات",
                body = "ویجت فقط عنوان آهنگ را نشان می‌دهد و کاشی تنظیمات فقط فرمان پخش/توقف می‌فرستد؛ هیچ‌کدام داده‌ای جایی نمی‌فرستند."
            )
        }

        Spacer(Modifier.height(14.dp))

        SettingsGroup(title = "دسترسی‌ها") {
            Text(
                text = "آوا فقط به فایل‌های صوتی و تصویری گوشی دسترسی می‌گیرد تا بتواند کتابخانه را نشان دهد. این دسترسی هر زمان از تنظیمات اندروید قابل لغو است.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            SettingsSectionHint(
                "برای انتشار در مایکت و بازار، متن کامل سیاست حریم خصوصی در صفحهٔ جداگانه آمده است."
            )
        }

        Spacer(Modifier.height(14.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f))
                .clickable { onOpenPolicy() }
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Filled.Description,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(22.dp)
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "سیاست حریم خصوصی",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "متن کامل شرایط و نحوهٔ نگهداری داده‌ها",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Text(
                text = "باز کن",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f))
                    .padding(horizontal = 12.dp, vertical = 8.dp)
            )
        }

        Spacer(Modifier.height(10.dp))
        Text(
            text = "با ادامهٔ استفاده از آوا، با این سیاست موافقی.",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun PrivacyPoint(icon: ImageVector, title: String, body: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier
                .size(34.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primaryContainer)
                .padding(7.dp)
        )
        Spacer(Modifier.width(12.dp))
        Column {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = body,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
