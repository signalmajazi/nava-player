package ir.nava.player.ui.screens.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import ir.nava.player.ai.AiTranslator
import ir.nava.player.data.LibraryStore
import ir.nava.player.ui.components.SettingsGroup
import ir.nava.player.ui.components.SettingsPage
import ir.nava.player.ui.components.SettingsSectionHint
import ir.nava.player.ui.components.SettingsSwitchRow
import kotlinx.coroutines.launch

private val languages = listOf(
    "فارسی", "English", "العربية", "Türkçe", "Kurdî", "Azərbaycan", "Deutsch", "Français"
)

private val subtitleLanguages = listOf(
    "fa" to "فارسی",
    "en" to "انگلیسی",
    "ar" to "عربی",
    "tr" to "ترکی",
    "ku" to "کردی",
    "az" to "آذری"
)

/**
 * The page from the reference player: the user connects their own AI key
 * for translation and dubbing, and their own SubSource / SubDL keys for
 * online subtitles. Nava never ships a key of its own.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AiSettingsScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val store = remember { LibraryStore(context) }
    val scope = rememberCoroutineScope()

    var apiKey by remember { mutableStateOf(store.aiApiKey) }
    var provider by remember { mutableStateOf(store.aiProvider) }
    var baseUrl by remember { mutableStateOf(store.aiBaseUrl) }
    var model by remember { mutableStateOf(store.aiModel) }
    var language by remember { mutableStateOf(store.aiTargetLanguage) }
    var dub by remember { mutableStateOf(store.aiDubEnabled) }
    var showKey by remember { mutableStateOf(false) }

    var subsourceKey by remember { mutableStateOf(store.subsourceKey) }
    var subsourceOn by remember { mutableStateOf(store.subsourceEnabled) }
    var subdlKey by remember { mutableStateOf(store.subdlKey) }
    var subdlOn by remember { mutableStateOf(store.subdlEnabled) }
    var subLanguage by remember { mutableStateOf(store.onlineSubLanguage) }

    var message by remember { mutableStateOf<String?>(null) }
    var testing by remember { mutableStateOf(false) }

    SettingsPage(
        title = "هوش مصنوعی و زیرنویس",
        subtitle = "با کلید خودت: ترجمه، دوبله و زیرنویس آنلاین",
        onBack = onBack
    ) {
        SettingsGroup(title = "کلید هوش مصنوعی") {
            Text(
                text = "کلید Gemini یا سرویس سازگار با OpenAI را این‌جا بگذار تا زیرنویس و متن ترانه " +
                    "به زبان دلخواهت ترجمه شود. کلید فقط روی همین گوشی ذخیره می‌شود و " +
                    "آوا هیچ کلیدی از طرف خودش ندارد.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(10.dp))

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = provider == LibraryStore.AI_GEMINI,
                    onClick = {
                        provider = LibraryStore.AI_GEMINI
                        store.aiProvider = provider
                        model = store.aiModel
                    },
                    label = { Text("Gemini") }
                )
                FilterChip(
                    selected = provider == LibraryStore.AI_OPENAI,
                    onClick = {
                        provider = LibraryStore.AI_OPENAI
                        store.aiProvider = provider
                        model = store.aiModel
                    },
                    label = { Text("OpenAI / سازگار") }
                )
            }

            Spacer(Modifier.height(10.dp))
            SecretField(
                label = "کلید API",
                value = apiKey,
                visible = showKey,
                onToggleVisible = { showKey = !showKey },
                onValueChange = { apiKey = it }
            )

            if (provider == LibraryStore.AI_OPENAI) {
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = baseUrl,
                    onValueChange = { baseUrl = it },
                    label = { Text("آدرس سرویس (اختیاری)") },
                    placeholder = { Text("https://api.openai.com/v1") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
            }

            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = model,
                onValueChange = { model = it },
                label = { Text("مدل") },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(44.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.primary)
                        .clickable {
                            store.aiApiKey = apiKey.trim()
                            store.aiProvider = provider
                            store.aiBaseUrl = baseUrl.trim()
                            store.aiModel = model.trim()
                            store.aiTargetLanguage = language
                            store.aiDubEnabled = dub
                            message = if (apiKey.isBlank()) "کلید حذف شد" else "کلید ذخیره شد"
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "ذخیره",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onPrimary,
                        fontWeight = FontWeight.Bold
                    )
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(44.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                        .clickable(enabled = apiKey.isNotBlank() && !testing) {
                            store.aiApiKey = apiKey.trim()
                            store.aiProvider = provider
                            store.aiBaseUrl = baseUrl.trim()
                            store.aiModel = model.trim()
                            testing = true
                            message = null
                            scope.launch {
                                val result = runCatching {
                                    AiTranslator.translateText(context, "Hello", language)
                                }
                                testing = false
                                message = result.fold(
                                    onSuccess = { "کلید سالم است ✓" },
                                    onFailure = { it.message ?: "آزمایش ناموفق بود" }
                                )
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (testing) "در حال آزمایش…" else "آزمایش کلید",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(Modifier.height(12.dp))
            Text(
                text = "زبان مقصد ترجمه",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(Modifier.height(6.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                languages.forEach { item ->
                    FilterChip(
                        selected = language == item,
                        onClick = {
                            language = item
                            store.aiTargetLanguage = item
                        },
                        label = { Text(item) }
                    )
                }
            }

            Spacer(Modifier.height(6.dp))
            SettingsSwitchRow(
                icon = Icons.Filled.AutoAwesome,
                title = "دوبلهٔ متن ترجمه‌شده",
                subtitle = "متن ترانه یا زیرنویس ترجمه‌شده با صدای گوشی خوانده می‌شود",
                checked = dub,
                onCheckedChange = {
                    dub = it
                    store.aiDubEnabled = it
                }
            )
        }

        if (message != null) {
            Spacer(Modifier.height(8.dp))
            Text(
                text = message!!,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary
            )
        }

        Spacer(Modifier.height(14.dp))

        SettingsGroup(title = "زیرنویس‌های آنلاین") {
            Text(
                text = "برای جست‌وجوی زیرنویس داخل پلیر فیلم، کلید یکی از این سرویس‌ها را وارد کن. " +
                    "هر کدام فعال باشد در نتایج می‌آید.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(Modifier.height(10.dp))
            Text(
                text = "زبان زیرنویس",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(Modifier.height(6.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                subtitleLanguages.forEach { (code, label) ->
                    FilterChip(
                        selected = subLanguage == code,
                        onClick = {
                            subLanguage = code
                            store.onlineSubLanguage = code
                        },
                        label = { Text(label) }
                    )
                }
            }

            Spacer(Modifier.height(14.dp))
            ProviderBlock(
                title = "SubSource",
                hint = "در subsource.net ثبت‌نام کن، سپس Profile → Generate API key را بزن و این‌جا بگذار.",
                enabled = subsourceOn,
                onEnabledChange = {
                    subsourceOn = it
                    store.subsourceEnabled = it
                },
                key = subsourceKey,
                onKeyChange = { subsourceKey = it },
                onSave = {
                    store.subsourceKey = subsourceKey.trim()
                    message = "کلید SubSource ذخیره شد"
                }
            )

            Spacer(Modifier.height(14.dp))
            ProviderBlock(
                title = "SubDL",
                hint = "در subdl.com حساب بساز، بخش API را باز کن و کلید را این‌جا بگذار.",
                enabled = subdlOn,
                onEnabledChange = {
                    subdlOn = it
                    store.subdlEnabled = it
                },
                key = subdlKey,
                onKeyChange = { subdlKey = it },
                onSave = {
                    store.subdlKey = subdlKey.trim()
                    message = "کلید SubDL ذخیره شد"
                }
            )

            SettingsSectionHint(
                "کلیدها در حافظهٔ خصوصی برنامه روی همین گوشی ذخیره می‌شوند و فقط برای همین درخواست‌ها به همان سرویس فرستاده می‌شوند."
            )
        }
    }
}

@Composable
private fun ProviderBlock(
    title: String,
    hint: String,
    enabled: Boolean,
    onEnabledChange: (Boolean) -> Unit,
    key: String,
    onKeyChange: (String) -> Unit,
    onSave: () -> Unit
) {
    var visible by remember { mutableStateOf(false) }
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
                    .size(32.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Filled.Subtitles,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(17.dp)
                )
            }
            Spacer(Modifier.width(8.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f)
            )
            androidx.compose.material3.Switch(checked = enabled, onCheckedChange = onEnabledChange)
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = hint,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(8.dp))
        SecretField(
            label = "کلید API",
            value = key,
            visible = visible,
            onToggleVisible = { visible = !visible },
            onValueChange = onKeyChange
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = "ذخیره",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier
                .clip(RoundedCornerShape(10.dp))
                .clickable { onSave() }
                .padding(horizontal = 8.dp, vertical = 6.dp)
        )
    }
}

@Composable
private fun SecretField(
    label: String,
    value: String,
    visible: Boolean,
    onToggleVisible: () -> Unit,
    onValueChange: (String) -> Unit
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        singleLine = true,
        leadingIcon = {
            Icon(
                imageVector = if (value.isBlank()) Icons.Filled.Key else Icons.Filled.Check,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
        },
        trailingIcon = {
            IconButton(onClick = onToggleVisible) {
                Icon(
                    imageVector = if (visible) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                    contentDescription = if (visible) "پنهان کردن" else "نمایش",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        visualTransformation = if (visible) VisualTransformation.None
        else PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text),
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth()
    )
}
