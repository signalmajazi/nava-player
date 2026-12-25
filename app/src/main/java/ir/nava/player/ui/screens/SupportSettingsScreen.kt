package ir.nava.player.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import ir.nava.player.data.RemoteConfig
import ir.nava.player.ui.components.SettingsPage
import ir.nava.player.ui.components.SettingsSectionHint

/**
 * «صفحهٔ حمایت» — title, text, button label and donation link all come from
 * the admin panel. The entry only appears in Settings while the panel has it
 * enabled, so the page never shows a dead button.
 */
@Composable
fun SupportSettingsScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val remote by RemoteConfig.config.collectAsState()
    val donate = remote?.donate

    LaunchedEffect(Unit) {
        if (remote == null) RemoteConfig.refresh()
    }

    val link = donate?.link.orEmpty().trim()
    val canOpen = link.startsWith("http://", ignoreCase = true) ||
        link.startsWith("https://", ignoreCase = true)

    SettingsPage(
        title = donate?.title?.takeIf { it.isNotBlank() } ?: "حمایت از آوا پلیر",
        subtitle = "صفحهٔ حمایت و دونیت",
        onBack = onBack
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(22.dp))
                .background(MaterialTheme.colorScheme.surface)
                .padding(18.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(
                imageVector = Icons.Filled.Favorite,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(4.dp)
            )
            Spacer(Modifier.height(10.dp))
            Text(
                text = donate?.text?.takeIf { it.isNotBlank() }
                    ?: "اگر آوا پلیر برایت مفید بوده، می‌توانی از ادامهٔ توسعه‌اش حمایت کنی.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(18.dp))
            if (donate?.enabled == true && canOpen) {
                Button(
                    onClick = {
                        runCatching {
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(link)))
                        }
                    },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = donate.button.takeIf { it.isNotBlank() } ?: "حمایت می‌کنم",
                        fontWeight = FontWeight.Bold
                    )
                }
            } else {
                Text(
                    text = "صفحهٔ حمایت در حال حاضر فعال نیست.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        SettingsSectionHint(
            "مبلغ و روش پرداخت در صفحه‌ای که باز می‌شود مشخص است. این بخش از پنل مدیریت کنترل می‌شود."
        )
    }
}
