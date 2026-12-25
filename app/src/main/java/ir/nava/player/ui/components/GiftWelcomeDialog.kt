package ir.nava.player.ui.components

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import ir.nava.player.data.AccountApi
import ir.nava.player.data.AccountStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Shows the admin-configured welcome-gift celebration once after the gift is
 * granted (first sign-in). The content (title, text, image, link) comes from
 * the panel, so it can be changed there at any time.
 */
@Composable
fun GiftWelcomeHost() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val store = remember { AccountStore(context) }
    val revision = AccountStore.revision
    val pending = remember(revision) { store.loggedIn && store.giftPopupPending }
    var dismissed by remember { mutableStateOf(false) }

    LaunchedEffect(pending) {
        if (!pending) dismissed = false
    }

    if (!pending || dismissed) return

    val title = store.giftPopupTitle.ifBlank { "تبریک می‌گیم!" }
    val text = store.giftPopupText
    val image = store.giftPopupImage
    val link = store.giftPopupLink
    val linkLabel = store.giftPopupLinkLabel.ifBlank { "بیشتر بدانید" }

    fun close() {
        dismissed = true
        val token = store.token
        store.clearGiftPopup()
        if (token.isNotBlank()) {
            scope.launch {
                val gift = withContext(Dispatchers.IO) {
                    runCatching { AccountApi.giftSeen(token) }.getOrNull()
                }
                // Marked as seen on the server; keep the local flags in sync.
                gift?.let { store.saveGift(it) }
            }
        }
    }

    AlertDialog(
        onDismissRequest = { close() },
        containerColor = MaterialTheme.colorScheme.surface,
        title = {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
            ) {
                if (image.isNotBlank()) {
                    AsyncImage(
                        model = image,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(170.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                    )
                    Spacer(Modifier.height(14.dp))
                }
                if (text.isNotBlank()) {
                    Text(
                        text = text,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 4.dp)
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { close() }) {
                Text("باشه، ممنون", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = if (link.isNotBlank()) {
            {
                TextButton(onClick = {
                    runCatching {
                        val uri = Uri.parse(link)
                        val intent = if (uri.scheme.isNullOrBlank()) {
                            Intent(Intent.ACTION_VIEW, Uri.parse("https://$link"))
                        } else {
                            Intent(Intent.ACTION_VIEW, uri)
                        }
                        context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    }
                }) { Text(linkLabel) }
            }
        } else null
    )
}
