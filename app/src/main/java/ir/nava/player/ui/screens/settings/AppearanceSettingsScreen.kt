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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.SettingsBrightness
import androidx.compose.material.icons.filled.Style
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import ir.nava.player.data.LibraryStore
import ir.nava.player.ui.LibraryViewModel
import ir.nava.player.ui.components.SettingsGroup
import ir.nava.player.ui.components.SettingsNavRow
import ir.nava.player.ui.components.SettingsPage
import ir.nava.player.ui.components.SettingsSectionHint
import ir.nava.player.ui.theme.NavaAccents
import ir.nava.player.ui.theme.PlayerStyle
import ir.nava.player.ui.theme.onGradientColor

/**
 * Appearance page: light/dark/system theme, accent colour and player skin.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AppearanceSettingsScreen(
    library: LibraryViewModel,
    onBack: () -> Unit,
    onOpenPlayerStyles: () -> Unit
) {
    val themeMode by library.themeMode.collectAsState()
    val accentId by library.accentId.collectAsState()
    val styleId by library.playerStyle.collectAsState()
    val style = PlayerStyle.fromId(styleId)

    SettingsPage(
        title = "ظاهر برنامه",
        subtitle = "تم، رنگ و سبک پخش را از این‌جا عوض کن",
        onBack = onBack
    ) {
        SettingsGroup(title = "تم برنامه") {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                ThemeOption(
                    icon = Icons.Filled.SettingsBrightness,
                    label = "سیستم",
                    selected = themeMode == LibraryStore.THEME_SYSTEM,
                    modifier = Modifier.weight(1f),
                    onClick = { library.setTheme(LibraryStore.THEME_SYSTEM) }
                )
                ThemeOption(
                    icon = Icons.Filled.LightMode,
                    label = "روشن",
                    selected = themeMode == LibraryStore.THEME_LIGHT,
                    modifier = Modifier.weight(1f),
                    onClick = { library.setTheme(LibraryStore.THEME_LIGHT) }
                )
                ThemeOption(
                    icon = Icons.Filled.DarkMode,
                    label = "تیره",
                    selected = themeMode == LibraryStore.THEME_DARK,
                    modifier = Modifier.weight(1f),
                    onClick = { library.setTheme(LibraryStore.THEME_DARK) }
                )
            }
            SettingsSectionHint(
                "در حالت سیستم، آوا با تنظیم روشن/تیرهٔ گوشی هماهنگ می‌شود."
            )
        }

        Spacer(Modifier.height(14.dp))

        SettingsGroup(title = "رنگ برنامه") {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                NavaAccents.forEach { accent ->
                    val selected = accent.id == accentId
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(
                            modifier = Modifier
                                .size(if (selected) 46.dp else 42.dp)
                                .clip(CircleShape)
                                .background(
                                    Brush.linearGradient(
                                        listOf(accent.primary, accent.secondary)
                                    )
                                )
                                .clickable { library.setAccent(accent.id) },
                            contentAlignment = Alignment.Center
                        ) {
                            if (selected) {
                                Icon(
                                    imageVector = Icons.Filled.Check,
                                    contentDescription = accent.name,
                                    tint = onGradientColor(accent.primary),
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = accent.name,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (selected) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
                        )
                    }
                }
            }
            SettingsSectionHint(
                "رنگ انتخاب‌شده روی دکمه‌ها، نوار پخش و آیکون‌ها اعمال می‌شود."
            )
        }

        Spacer(Modifier.height(14.dp))

        SettingsGroup(title = "سبک پخش") {
            SettingsNavRow(
                icon = Icons.Filled.Style,
                title = style.label,
                subtitle = style.description,
                trailingText = "تغییر",
                onClick = onOpenPlayerStyles
            )
            SettingsSectionHint(
                "چهار سبک آماده است: نورانی، وینیل، نوار کاست و CD. در گالری، پیش‌نمایش زندهٔ هر سبک را ببین و همان را اعمال کن."
            )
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
                imageVector = Icons.Filled.Palette,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp)
            )
            Spacer(Modifier.width(10.dp))
            Text(
                text = "همهٔ این تنظیمات فقط روی همین گوشی ذخیره می‌شوند.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun ThemeOption(
    icon: ImageVector,
    label: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(
                if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                else MaterialTheme.colorScheme.surfaceContainerHighest
            )
            .clickable { onClick() }
            .padding(vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (selected) MaterialTheme.colorScheme.primary
            else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(24.dp)
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = if (selected) MaterialTheme.colorScheme.primary
            else MaterialTheme.colorScheme.onSurface,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
        )
    }
}
