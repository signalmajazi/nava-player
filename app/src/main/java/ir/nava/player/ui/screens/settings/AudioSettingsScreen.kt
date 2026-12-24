package ir.nava.player.ui.screens.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.Waves
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.SurroundSound
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import ir.nava.player.ui.components.EqualizerPanel
import ir.nava.player.data.LibraryStore
import ir.nava.player.playback.EqualizerController
import ir.nava.player.ui.components.SettingsGroup
import ir.nava.player.ui.components.SettingsPage
import ir.nava.player.ui.components.SettingsSectionHint
import ir.nava.player.ui.components.SettingsSwitchRow

/**
 * Sound page: equalizer presets, manual bands, bass and loudness.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AudioSettingsScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val store = remember { LibraryStore(context) }
    var cameraKeep by remember { mutableStateOf(store.keepPlayingDuringCamera) }
    var crossfade by remember { mutableStateOf(store.crossfadeEnabled) }
    var crossfadeMs by remember { mutableIntStateOf(store.crossfadeMs) }
    var skipSilence by remember { mutableStateOf(store.skipSilence) }
    var reverb by remember { mutableIntStateOf(store.reverbPreset) }

    SettingsPage(
        title = "صدا و اکولایزر",
        subtitle = "صدای پخش را به سلیقهٔ خودت تنظیم کن",
        onBack = onBack
    ) {
        SettingsGroup(title = "پخش در حین فیلمبرداری") {
            SettingsSwitchRow(
                icon = Icons.Filled.Videocam,
                title = "آهنگ هنگام فیلمبرداری قطع نشود",
                subtitle = "وقتی دوربین را روشن می‌کنی، پخش ادامه پیدا می‌کند تا فیلم با موسیقی گرفته شود",
                checked = cameraKeep,
                onCheckedChange = {
                    cameraKeep = it
                    store.keepPlayingDuringCamera = it
                }
            )
            SettingsSectionHint(
                "اکثر پلیرها با باز شدن دوربین متوقف می‌شوند، چون دوربین موقتاً کنترل صدا را می‌گیرد. با این گزینه، آوا آن وقفه را نادیده می‌گیرد. تماس تلفنی یا باز شدن یک پلیر دیگر همچنان پخش را متوقف می‌کند."
            )
        }

        Spacer(Modifier.height(14.dp))

        SettingsGroup(title = "انتقال بین آهنگ‌ها") {
            SettingsSwitchRow(
                icon = Icons.Filled.Waves,
                title = "محو شدن صدا در پایان آهنگ",
                subtitle = "صدای آهنگ در ثانیه‌های آخر کم می‌شود و آهنگ بعدی نرم بالا می‌آید",
                checked = crossfade,
                onCheckedChange = {
                    crossfade = it
                    store.crossfadeEnabled = it
                }
            )
            if (crossfade) {
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "مدت محو شدن",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(6.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(1500 to "۱٫۵ ثانیه", 2500 to "۲٫۵ ثانیه", 4000 to "۴ ثانیه")
                        .forEach { (ms, label) ->
                            FilterChip(
                                selected = crossfadeMs == ms,
                                onClick = {
                                    crossfadeMs = ms
                                    store.crossfadeMs = ms
                                },
                                label = { Text(label) }
                            )
                        }
                }
            }
        }

        Spacer(Modifier.height(14.dp))

        SettingsGroup(title = "سکوت و فضای صدا") {
            SettingsSwitchRow(
                icon = Icons.Filled.FastForward,
                title = "رد کردن سکوت",
                subtitle = "فاصله‌های بی‌صدا بین بخش‌های آهنگ سریع رد می‌شوند؛ مثل همین قابلیت در MX Player",
                checked = skipSilence,
                onCheckedChange = {
                    skipSilence = it
                    store.skipSilence = it
                }
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = "فضای صدا (اکو و سالن)",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(6.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(
                    0 to "خاموش",
                    1 to "اتاق کوچک",
                    2 to "اتاق متوسط",
                    3 to "اتاق بزرگ",
                    4 to "سالن متوسط",
                    5 to "سالن بزرگ",
                    6 to "صفحه"
                ).forEach { (id, label) ->
                    FilterChip(
                        selected = reverb == id,
                        onClick = {
                            reverb = id
                            EqualizerController.setReverbPreset(id)
                        },
                        label = { Text(label) }
                    )
                }
            }
        }

        Spacer(Modifier.height(14.dp))

        SettingsGroup(title = "اکولایزر") {
            EqualizerPanel(showHeader = false)
        }

        Spacer(Modifier.height(14.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f))
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Filled.Info,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp)
            )
            Spacer(Modifier.width(10.dp))
            Column {
                Text(
                    text = "اکولایزر فقط روی آهنگ‌ها اثر دارد",
                    style = MaterialTheme.typography.titleSmall
                )
                Text(
                    text = "تنظیمات ذخیره می‌شوند و دفعهٔ بعد هم باقی می‌مانند. اگر تغییری شنیده نشد، پخش را یک لحظه متوقف و دوباره شروع کن.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        Spacer(Modifier.height(14.dp))

        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = Icons.Filled.GraphicEq,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(16.dp)
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = "اکولایزر روی بلندگو یا هندزفری همان لحظه اعمال می‌شود.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
