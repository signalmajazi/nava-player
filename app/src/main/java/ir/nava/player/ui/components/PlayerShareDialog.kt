package ir.nava.player.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material.icons.filled.Audiotrack
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Send
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ir.nava.player.data.AccountApi
import ir.nava.player.data.AccountStore
import ir.nava.player.data.AudioTrack
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * «ارسال از پلیر»: takes the song that is playing right now, uploads it once
 * and lets a subscriber either make a 6-digit code for a friend or open a
 * shared room with it. The room can then be continued from the shared-room
 * screen, which is opened through [onOpenRoom].
 */
@Composable
fun PlayerShareDialog(
    track: AudioTrack,
    onDismiss: () -> Unit,
    onOpenRoom: (String) -> Unit
) {
    val context = LocalContext.current
    val store = remember { AccountStore(context) }
    val scope = rememberCoroutineScope()
    val revision = AccountStore.revision
    val loggedIn = remember(revision) { store.loggedIn }
    val subActive = remember(revision) { store.subActive }
    val subExpiresMs = remember(revision) { store.subExpiresAtMs }
    val activeNow = subActive && (subExpiresMs <= 0L || subExpiresMs > System.currentTimeMillis())

    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var uploadedId by remember { mutableStateOf<Int?>(null) }
    var shareCode by remember { mutableStateOf<AccountApi.ApiShareCode?>(null) }
    var roomCode by remember { mutableStateOf<String?>(null) }
    var copyHint by remember { mutableIntStateOf(0) }

    fun copyCode(code: String) {
        runCatching {
            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            cm.setPrimaryClip(ClipData.newPlainText("کد آوا", code))
        }
        copyHint += 1
    }

    fun uploadThen(asRoom: Boolean) {
        if (busy) return
        if (!loggedIn) {
            message = "اول از «آوای من» با شماره موبایلت وارد حساب شو."
            return
        }
        busy = true
        message = null
        copyHint = 0
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val id = uploadedId ?: AccountApi.mediaUpload(
                        token = store.token,
                        resolver = context.contentResolver,
                        uri = track.uri,
                        kind = "audio",
                        title = track.title.take(150),
                        artist = track.artist.take(110),
                        durationMs = track.durationMs
                    ).media.id
                    if (asRoom) {
                        Triple(id, AccountApi.syncCreate(store.token, id), null)
                    } else {
                        Triple(id, null, AccountApi.mediaSend(store.token, id))
                    }
                }
            }
            busy = false
            result.fold(
                onSuccess = { (id, room, share) ->
                    uploadedId = id
                    if (room != null) {
                        roomCode = room.code
                    } else if (share != null) {
                        shareCode = share
                    }
                },
                onFailure = { error ->
                    if ((error as? AccountApi.ApiError)?.status == 401) {
                        store.clear()
                        message = "نشست منقضی شد؛ دوباره وارد شو."
                    } else {
                        message = error.message ?: "ارسال از پلیر ناموفق بود."
                    }
                }
            )
        }
    }

    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text("ارسال از پلیر") },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.primaryContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Audiotrack,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Spacer(Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = track.title,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                        Text(
                            text = track.artist.ifBlank { "آهنگ در حال پخش" },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1
                        )
                    }
                }
                Spacer(Modifier.height(12.dp))

                val code = roomCode ?: shareCode?.code
                if (code != null) {
                    val isRoom = roomCode != null
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = if (isRoom) "اتاق مشترک ساخته شد" else "کد ارسال به دوست",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = code.toCharArray().joinToString(" ") { persianDigit(it).toString() },
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                            letterSpacing = 2.sp
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = if (isRoom) {
                                "کد را برای دوستت بفرست تا وارد اتاق شود. برای هماهنگ‌کردن پخش، اتاق را باز کن."
                            } else {
                                "این کد ${persianDigits(shareCode?.expiresMinutes ?: 30)} دقیقه معتبر است. دوستت از «دریافت با کد» آن را وارد می‌کند."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                        if (copyHint > 0) {
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = "کد کپی شد.",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                } else {
                    if (!activeNow) {
                        Text(
                            text = "ارسال از پلیر و ساختن اتاق مخصوص اعضای اشتراک است؛ از «آوای من» اشتراک بگیر.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(8.dp))
                    }
                    Text(
                        text = "آهنگ در حال پخش اول آپلود می‌شود و بعد می‌توانی آن را با کد برای دوستت بفرستی یا یک اتاق مشترک با آن بسازی.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(10.dp))
                    ShareActionRow(
                        icon = Icons.Filled.Send,
                        title = if (busy) "در حال آماده‌سازی…" else "ارسال به دوست با کد",
                        subtitle = "کد شش‌رقمی برای دریافت در گوشی دوستت",
                        enabled = !busy
                    ) { uploadThen(asRoom = false) }
                    Spacer(Modifier.height(8.dp))
                    ShareActionRow(
                        icon = Icons.Filled.Groups,
                        title = if (busy) "در حال آماده‌سازی…" else "ساختن اتاق مشترک",
                        subtitle = "پخش هم‌زمان این آهنگ با دوستان",
                        enabled = !busy
                    ) { uploadThen(asRoom = true) }
                }

                if (message != null) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = message.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            when {
                roomCode != null -> {
                    TextButton(onClick = {
                        val code = roomCode.orEmpty()
                        onDismiss()
                        onOpenRoom(code)
                    }) { Text("رفتن به اتاق") }
                }
                shareCode != null -> {
                    TextButton(onClick = { copyCode(shareCode?.code.orEmpty()) }) {
                        Icon(
                            imageVector = Icons.Filled.ContentCopy,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text("کپی کد")
                    }
                }
                else -> {
                    TextButton(onClick = onDismiss, enabled = !busy) { Text("بستن") }
                }
            }
        },
        dismissButton = when {
            roomCode != null -> {
                {
                    TextButton(onClick = { copyCode(roomCode.orEmpty()) }) {
                        Icon(
                            imageVector = Icons.Filled.ContentCopy,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text("کپی کد")
                    }
                }
            }
            shareCode != null -> {
                {
                    TextButton(onClick = onDismiss) { Text("بستن") }
                }
            }
            else -> null
        }
    )
}

@Composable
private fun ShareActionRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    enabled: Boolean,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHighest)
            .clickable(enabled = enabled) { onClick() }
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(RoundedCornerShape(11.dp))
                .background(
                    if (enabled) MaterialTheme.colorScheme.primaryContainer
                    else MaterialTheme.colorScheme.surface
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (enabled) MaterialTheme.colorScheme.onPrimaryContainer
                else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp)
            )
        }
        Spacer(Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2
            )
        }
    }
}

private fun persianDigit(ch: Char): Char =
    if (ch in '0'..'9') '۰' + (ch - '0') else ch

private fun persianDigits(input: String): String = buildString {
    for (ch in input) append(persianDigit(ch))
}

private fun persianDigits(value: Int): String = persianDigits(value.toString())
