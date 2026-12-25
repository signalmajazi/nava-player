package ir.nava.player.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowForward
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import ir.nava.player.BuildConfig
import ir.nava.player.ui.theme.NavaColors

private data class PolicySection(val title: String, val body: String)

private val sections = listOf(
    PolicySection(
        "۱. اطلاعاتی که جمع‌آوری می‌کنیم",
        "آوا پلیر حساب کاربری ندارد و اطلاعات هویتی (نام، شمارهٔ موبایل، ایمیل) جمع‌آوری نمی‌کند. " +
            "برنامه شناسهٔ تبلیغاتی، مکان یا دفترچه تلفن را نمی‌خواند. در هر اجرا، برای آمار نصب و " +
            "خواندن تنظیمات عمومی، فقط مدل دستگاه، نسخهٔ اندروید، نسخهٔ برنامه و یک شناسهٔ تصادفی " +
            "نصب به سرور ava.signalmajazi.ir فرستاده می‌شود."
    ),
    PolicySection(
        "۲. فایل‌های شما",
        "آهنگ‌ها و ویدیوها فقط از حافظهٔ همین گوشی خوانده می‌شوند. فهرست کتابخانه، " +
            "پلی‌لیست‌ها، علاقه‌مندی‌ها، تاریخچهٔ پخش و موقعیت ادامهٔ پخش فقط داخل خود " +
            "برنامه و روی دستگاه شما ذخیره می‌شوند. هیچ فایلی آپلود یا کپی نمی‌شود."
    ),
    PolicySection(
        "۳. دسترسی‌هایی که می‌گیریم",
        "دسترسی به فایل‌های صوتی و تصویری برای خواندن کتابخانه؛ دسترسی اعلان برای " +
            "کنترل پخش در پس‌زمینه؛ دسترسی اثر انگشت فقط برای باز کردن قفل برنامه. " +
            "هیچ‌کدام از این دسترسی‌ها برای جمع‌آوری اطلاعات استفاده نمی‌شود و می‌توانید " +
            "هر زمان از تنظیمات اندروید آن‌ها را پس بگیرید."
    ),
    PolicySection(
        "۴. اینترنت و مرورگر لینک",
        "برنامه برای خواندن تنظیمات عمومی و آمار نصب به سرور خود آوا وصل می‌شود. اگر صفحهٔ " +
            "«حمایت» از پنل مدیریت فعال باشد، با زدن دکمهٔ آن لینک حمایت در مرورگر باز می‌شود. " +
            "همچنین وقتی خودتان یک لینک مستقیم صوتی یا ویدیویی را در بخش «مرورگر» وارد کنید یا " +
            "پخش اینترنتی (HLS، DASH یا رادیو) را باز کنید، آوا یک درخواست کوتاه (فقط برای خواندن " +
            "نوع و حجم فایل) به همان آدرس واردشده می‌فرستد؛ آدرس لینک‌ها فقط روی همان گوشی ذخیره " +
            "می‌شود و درخواست دیگری در پس‌زمینه ارسال نمی‌شود."
    ),
    PolicySection(
        "۵. قفل برنامه و رمز",
        "اگر قفل برنامه را روشن کنید، رمز چهاررقمی فقط به‌صورت هش‌شده (SHA-256 با نمک) " +
            "روی همین گوشی ذخیره می‌شود. خود رمز ذخیره نمی‌شود و جایی ارسال نمی‌شود. " +
            "تشخیص اثر انگشت توسط سیستم‌عامل اندروید انجام می‌شود و برنامه به تصویر " +
            "اثر انگشت دسترسی ندارد."
    ),
    PolicySection(
        "۶. متن ترانه، آهنگ‌های پنهان و ویجت",
        "متنی که برای آهنگ‌ها می‌نویسی یا از فایل اضافه می‌کنی، و فهرست آهنگ‌هایی که " +
            "از کتابخانه پنهان می‌کنی، فقط در حافظهٔ خصوصی برنامه روی همین گوشی نگه " +
            "داشته می‌شوند. ویجت صفحهٔ خانه فقط عنوان آهنگ در حال پخش را نشان می‌دهد و " +
            "کاشی تنظیمات سریع فقط فرمان پخش یا توقف می‌فرستد؛ هیچ‌کدام اطلاعاتی را به " +
            "جایی ارسال نمی‌کنند."
    ),
    PolicySection(
        "۷. تغییر تگ آهنگ‌ها",
        "اگر عنوان، خواننده، شمارهٔ ترک یا اطلاعات دیگر یک آهنگ را تغییر دهید، این تغییر " +
            "توسط سیستم‌عامل اندروید و فقط پس از تأیید خودتان روی همان فایل اعمال می‌شود. " +
            "برنامه هیچ فایلی را جابه‌جا، کپی یا به جایی ارسال نمی‌کند."
    ),
    PolicySection(
        "۸. هوش مصنوعی و زیرنویس آنلاین (اختیاری)",
        "قابلیت ترجمه، دوبله و جست‌وجوی زیرنویس آنلاین فقط وقتی کار می‌کند که خودتان " +
            "کلید سرویس را در تنظیمات وارد کنید. در این حالت، متن زیرنویس یا ترانه‌ای که " +
            "ترجمه می‌شود و کلید شما فقط به همان سرویس انتخاب‌شده (مثلاً Gemini، " +
            "SubSource یا SubDL) فرستاده می‌شود و آوا در این میان هیچ داده‌ای ذخیره یا " +
            "به جای دیگری نمی‌فرستد. اگر کلید وارد نکنید، این بخش‌ها کاملاً خاموش می‌مانند."
    ),
    PolicySection(
        "۹. ارسال به تلویزیون (DLNA)",
        "اگر فیلمی را روی تلویزیون خانه بفرستید، آوا فقط در شبکهٔ محلی وای‌فای برای پیدا کردن " +
            "تلویزیون یک پیام جست‌وجو می‌فرستد و فیلم را از طریق یک سرور کوچک روی همان شبکهٔ " +
            "محلی برای تلویزیون پخش می‌کند. این بخش به اینترنت نیاز ندارد، فایل از شبکهٔ خانه " +
            "خارج نمی‌شود و پس از پایان پخش سرور محلی بسته می‌شود."
    ),
    PolicySection(
        "۱۰. تبلیغات و خرید درون‌برنامه‌ای",
        "آوا پلیر خرید درون‌برنامه‌ای و ابزار ردیابی ندارد. قابلیت نمایش تبلیغات (تپسل یا " +
            "ادیوری) در برنامه هست ولی به‌صورت پیش‌فرض غیرفعال است و تا وقتی از پنل مدیریت روشن " +
            "نشود هیچ درخواستی به شبکهٔ تبلیغاتی فرستاده نمی‌شود."
    ),
    PolicySection(
        "۱۱. کودکان",
        "برنامه برای همهٔ سنین مناسب است و اطلاعات هویتی یا داده‌ای از کودکان ذخیره یا ارسال نمی‌کند."
    ),
    PolicySection(
        "۱۲. تغییرات این سیاست",
        "اگر در آینده تغییری در نحوهٔ کار برنامه ایجاد شود، این صفحه به‌روزرسانی " +
            "می‌شود و نسخهٔ جدید همراه با به‌روزرسانی برنامه منتشر خواهد شد."
    )
)

@Composable
fun PrivacyPolicyScreen(onBack: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp)
            .padding(bottom = 32.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(
                    imageVector = Icons.Filled.ArrowForward,
                    contentDescription = "بازگشت"
                )
            }
            Text(
                text = "حریم خصوصی",
                style = MaterialTheme.typography.titleLarge
            )
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(22.dp))
                .background(MaterialTheme.colorScheme.primaryContainer)
                .padding(16.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(MaterialTheme.colorScheme.surface),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.Lock,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
                Spacer(Modifier.width(12.dp))
                Column {
                    Text(
                        text = "همه‌چیز روی گوشی شما می‌ماند",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                    Text(
                        text = "تبلیغات پیش‌فرض خاموش است؛ اطلاعات هویتی ارسال نمی‌شود.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
            }
        }

        Spacer(Modifier.height(16.dp))

        sections.forEachIndexed { index, section ->
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(MaterialTheme.colorScheme.surface)
                    .padding(16.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(width = 4.dp, height = 16.dp)
                            .clip(RoundedCornerShape(50))
                            .background(NavaColors.Teal)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = section.title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    text = section.body,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (index != sections.lastIndex) Spacer(Modifier.height(12.dp))
        }

        Spacer(Modifier.height(20.dp))
        Text(
            text = "آخرین به‌روزرسانی: دی ۱۴۰۵ · نسخهٔ ${BuildConfig.VERSION_NAME}",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.fillMaxWidth(),
            textAlign = androidx.compose.ui.text.style.TextAlign.Center
        )
        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center
        ) {
            Text(
                text = "آوا پلیر · AVA Player",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
