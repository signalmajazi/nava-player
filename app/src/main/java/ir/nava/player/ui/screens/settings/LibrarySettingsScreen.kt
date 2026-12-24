package ir.nava.player.ui.screens.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.PlaylistAdd
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.foundation.text.KeyboardOptions
import ir.nava.player.security.AppLock
import ir.nava.player.ui.LibraryViewModel
import ir.nava.player.ui.components.SettingsGroup
import ir.nava.player.ui.components.SettingsPage
import ir.nava.player.ui.components.SettingsSectionHint

/**
 * Library page: counts, rescanning and clearing the play history or the
 * saved browser links.
 */
@Composable
fun LibrarySettingsScreen(
    library: LibraryViewModel,
    onBack: () -> Unit
) {
    val tracks by library.tracks.collectAsState()
    val videos by library.videos.collectAsState()
    val loading by library.loading.collectAsState()
    val favorites by library.favorites.collectAsState()
    val playlists by library.playlists.collectAsState()
    val links by library.links.collectAsState()
    val playCounts by library.playCounts.collectAsState()

    var confirmHistory by remember { mutableStateOf(false) }
    var confirmLinks by remember { mutableStateOf(false) }
    var importMessage by remember { mutableStateOf<String?>(null) }

    var hidden by remember { mutableStateOf(library.hiddenTracks()) }
    var showHidden by remember { mutableStateOf(false) }
    var askPin by remember { mutableStateOf(false) }
    var pin by remember { mutableStateOf("") }
    var pinError by remember { mutableStateOf<String?>(null) }

    val context = LocalContext.current
    val lock = remember { AppLock(context) }

    fun openHidden() {
        hidden = library.hiddenTracks()
        if (lock.hasPin) {
            pin = ""
            pinError = null
            askPin = true
        } else {
            showHidden = true
        }
    }

    val importLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val text = runCatching {
            context.contentResolver.openInputStream(uri)?.use {
                it.readBytes().toString(Charsets.UTF_8)
            }
        }.getOrNull()
        if (text == null) {
            importMessage = "خواندن فایل ممکن نشد"
        } else {
            val base = "پلی‌لیست M3U"
            var name = base
            var counter = 2
            while (playlists.any { it.name == name }) {
                name = "$base $counter"
                counter++
            }
            val added = library.importM3u(name, text)
            importMessage = if (added > 0) {
                "پلی‌لیست با $added آهنگ ساخته شد"
            } else {
                "آهنگی از این فایل در کتابخانه پیدا نشد"
            }
        }
    }

    SettingsPage(
        title = "کتابخانه",
        subtitle = "آهنگ‌ها، ویدیوها و داده‌های پخش",
        onBack = onBack
    ) {
        SettingsGroup(title = "وضعیت کتابخانه") {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StatTile(
                    icon = Icons.Filled.MusicNote,
                    value = "${tracks.size}",
                    label = "آهنگ",
                    modifier = Modifier.weight(1f)
                )
                StatTile(
                    icon = Icons.Filled.VideoLibrary,
                    value = "${videos.size}",
                    label = "ویدیو",
                    modifier = Modifier.weight(1f)
                )
            }
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StatTile(
                    icon = Icons.Filled.History,
                    value = "${favorites.size}",
                    label = "علاقه‌مندی",
                    modifier = Modifier.weight(1f)
                )
                StatTile(
                    icon = Icons.Filled.Link,
                    value = "${playlists.size}",
                    label = "پلی‌لیست",
                    modifier = Modifier.weight(1f)
                )
            }
            SettingsSectionHint(
                "آوا فقط فایل‌های رسانه‌ای گوشی را می‌خواند و چیزی را جابه‌جا یا حذف نمی‌کند."
            )
        }

        Spacer(Modifier.height(14.dp))

        SettingsGroup(title = "آهنگ‌های پنهان") {
            ActionTile(
                icon = Icons.Filled.VisibilityOff,
                title = "آهنگ‌های پنهان (${hidden.size})",
                subtitle = "آهنگ‌هایی که از کتابخانه پنهان کرده‌ای؛ فایل‌ها روی گوشی می‌مانند",
                onClick = { openHidden() }
            )
            SettingsSectionHint(
                "برای پنهان کردن، در منوی هر آهنگ «پنهان کردن از کتابخانه» را بزن. اگر رمز برنامه فعال باشد، دیدن این فهرست هم رمز می‌خواهد."
            )
        }

        Spacer(Modifier.height(14.dp))

        SettingsGroup(title = "پلی‌لیست M3U") {
            ActionTile(
                icon = Icons.Filled.PlaylistAdd,
                title = "وارد کردن پلی‌لیست از فایل M3U",
                subtitle = "فایل .m3u را انتخاب کن؛ آهنگ‌های موجود به یک پلی‌لیست تازه اضافه می‌شوند",
                onClick = { importLauncher.launch(arrayOf("audio/x-mpegurl", "text/plain", "*/*")) }
            )
            if (importMessage != null) {
                Text(
                    text = importMessage!!,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(start = 4.dp, top = 4.dp)
                )
            }
            SettingsSectionHint(
                "برای خروجی گرفتن، در صفحهٔ هر پلی‌لیست دکمهٔ هم‌رسانی را بزن."
            )
        }

        Spacer(Modifier.height(14.dp))

        SettingsGroup(title = "به‌روزرسانی") {
            ActionTile(
                icon = Icons.Filled.Refresh,
                title = if (loading) "در حال اسکن کتابخانه…" else "اسکن دوباره کتابخانه",
                subtitle = "اگر آهنگ یا ویدیوی تازه‌ای به گوشی اضافه کردی",
                enabled = !loading,
                onClick = { library.refresh() }
            )
        }

        Spacer(Modifier.height(14.dp))

        SettingsGroup(title = "پاک کردن داده‌ها") {
            ActionTile(
                icon = Icons.Filled.History,
                title = "پاک کردن تاریخچهٔ پخش",
                subtitle = "لیست «ادامه شنیدن» در صفحهٔ خانه خالی می‌شود",
                danger = true,
                onClick = { confirmHistory = true }
            )
            ActionTile(
                icon = Icons.Filled.RestartAlt,
                title = "پاک کردن شمارش «بیشترین پخش»",
                subtitle = "بخش بیشترین پخش در صفحهٔ خانه از نو حساب می‌شود",
                danger = true,
                enabled = playCounts.isNotEmpty(),
                onClick = { library.resetPlayCounts() }
            )
            ActionTile(
                icon = Icons.Filled.Link,
                title = "پاک کردن لینک‌های مرورگر",
                subtitle = if (links.isEmpty()) "لینکی ذخیره نشده"
                else "${links.size} لینک ذخیره‌شده",
                danger = true,
                enabled = links.isNotEmpty(),
                onClick = { confirmLinks = true }
            )
            ActionTile(
                icon = Icons.Filled.DeleteSweep,
                title = "پاک کردن همهٔ لینک‌ها و تاریخچه",
                subtitle = "هر دو مورد بالا با هم پاک می‌شوند",
                danger = true,
                onClick = {
                    library.clearHistory()
                    library.clearLinks()
                }
            )
        }
    }

    if (askPin) {
        AlertDialog(
            onDismissRequest = { askPin = false },
            title = { Text("دیدن آهنگ‌های پنهان") },
            text = {
                Column {
                    Text(
                        text = "رمز چهاررقمی برنامه را وارد کن.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = pin,
                        onValueChange = {
                            pin = it.filter { c -> c.isDigit() }.take(4)
                            pinError = null
                        },
                        label = { Text("رمز") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (pinError != null) {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = pinError!!,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val remaining = lock.lockoutRemaining()
                    when {
                        remaining > 0 -> {
                            pinError = "برای تلاش دوباره ${remaining / 1000 + 1} ثانیه صبر کن"
                        }
                        pin.length == 4 && lock.verifyPin(pin) -> {
                            lock.resetFailures()
                            askPin = false
                            hidden = library.hiddenTracks()
                            showHidden = true
                        }
                        else -> {
                            val blocked = lock.recordFailure()
                            pinError = if (blocked) {
                                "پنج بار اشتباه شد؛ ۳۰ ثانیه صبر کن"
                            } else {
                                "رمز درست نیست"
                            }
                        }
                    }
                }) { Text("باز کن") }
            },
            dismissButton = {
                TextButton(onClick = { askPin = false }) { Text("انصراف") }
            }
        )
    }

    if (showHidden) {
        AlertDialog(
            onDismissRequest = { showHidden = false },
            title = { Text("آهنگ‌های پنهان") },
            text = {
                Column {
                    if (hidden.isEmpty()) {
                        Text(
                            text = "آهنگ پنهانی نداری.",
                            style = MaterialTheme.typography.bodyMedium
                        )
                    } else {
                        hidden.take(12).forEach { track ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = track.title,
                                        style = MaterialTheme.typography.titleSmall,
                                        maxLines = 1
                                    )
                                    Text(
                                        text = track.artist,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1
                                    )
                                }
                                TextButton(onClick = {
                                    library.unhideTrack(track.id)
                                    hidden = library.hiddenTracks()
                                }) { Text("نمایش") }
                            }
                        }
                        if (hidden.size > 12) {
                            Text(
                                text = "و ${hidden.size - 12} آهنگ دیگر",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            },
            confirmButton = {
                if (hidden.isNotEmpty()) {
                    TextButton(onClick = {
                        library.clearHiddenTracks()
                        hidden = emptyList()
                        showHidden = false
                    }) { Text("نمایش همه") }
                } else {
                    TextButton(onClick = { showHidden = false }) { Text("باشه") }
                }
            },
            dismissButton = {
                TextButton(onClick = { showHidden = false }) { Text("بستن") }
            }
        )
    }

    if (confirmHistory) {
        ConfirmDialog(
            title = "تاریخچهٔ پخش پاک شود؟",
            message = "فقط لیست اخیر پاک می‌شود؛ فایل‌های گوشی دست‌نخورده می‌مانند.",
            onConfirm = {
                library.clearHistory()
                confirmHistory = false
            },
            onDismiss = { confirmHistory = false }
        )
    }

    if (confirmLinks) {
        ConfirmDialog(
            title = "لینک‌های ذخیره‌شده پاک شوند؟",
            message = "همهٔ لینک‌های مرورگر از لیست حذف می‌شوند.",
            onConfirm = {
                library.clearLinks()
                confirmLinks = false
            },
            onDismiss = { confirmLinks = false }
        )
    }
}

@Composable
private fun StatTile(
    icon: ImageVector,
    value: String,
    label: String,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHighest)
            .padding(vertical = 12.dp, horizontal = 12.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(18.dp)
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun ActionTile(
    icon: ImageVector,
    title: String,
    subtitle: String,
    enabled: Boolean = true,
    danger: Boolean = false,
    onClick: () -> Unit
) {
    val tint = when {
        !enabled -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
        danger -> MaterialTheme.colorScheme.error
        else -> MaterialTheme.colorScheme.onSurface
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(enabled = enabled) { onClick() }
            .padding(vertical = 10.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(20.dp)
        )
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = MaterialTheme.typography.titleSmall, color = tint)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
internal fun ConfirmDialog(
    title: String,
    message: String,
    confirmLabel: String = "پاک کن",
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(message, style = MaterialTheme.typography.bodyMedium) },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(confirmLabel, color = MaterialTheme.colorScheme.error)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("انصراف") }
        }
    )
}
