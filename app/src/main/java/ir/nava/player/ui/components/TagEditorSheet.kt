package ir.nava.player.ui.components

import android.app.Activity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Numbers
import androidx.compose.material.icons.filled.Tag
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import ir.nava.player.data.AudioTrack
import ir.nava.player.data.TagWriter
import ir.nava.player.ui.LibraryViewModel
import ir.nava.player.ui.video.faDigits
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** What the sheet is for. */
enum class TagMode { EDIT, NUMBER }

/**
 * Edits the tags Android stores for audio files. With several tracks
 * selected, only the fields the user actually fills in are applied to all of
 * them; the rest stay untouched.
 *
 * On Android 11+ the system shows its own confirmation dialog first
 * (createWriteRequest), so a tag change is never silent.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TagEditorSheet(
    tracks: List<AudioTrack>,
    library: LibraryViewModel,
    mode: TagMode = TagMode.EDIT,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    val single = tracks.size == 1
    val first = tracks.firstOrNull()

    var title by remember { mutableStateOf(if (single) first?.title.orEmpty() else "") }
    var artist by remember { mutableStateOf(if (single) first?.artist.orEmpty() else "") }
    var album by remember { mutableStateOf(if (single) first?.album.orEmpty() else "") }
    var trackNumber by remember {
        mutableStateOf(if (single && first?.trackNumber != null) {
            first.trackNumber.takeIf { it > 0 }?.toString().orEmpty()
        } else "")
    }
    var year by remember {
        mutableStateOf(if (single && first != null && first.year > 0) first.year.toString() else "")
    }
    var genre by remember { mutableStateOf(if (single) first?.genre.orEmpty() else "") }
    var startNumber by remember { mutableStateOf("1") }
    var message by remember { mutableStateOf<String?>(null) }
    var pending by remember { mutableStateOf<((Boolean) -> Unit)?>(null) }

    val approvalLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        val action = pending
        pending = null
        action?.invoke(result.resultCode == Activity.RESULT_OK)
    }

    var busy by remember { mutableStateOf(false) }

    /**
     * Runs a tag write. When [tags] is given the edit is also saved inside
     * AVA first, so the new title shows up right away even if the phone
     * refuses to rewrite the file's own tags (Android 11+ files owned by
     * another app, or a scanner that re-reads the old ID3 block).
     */
    fun runWrite(
        uris: List<android.net.Uri>,
        tags: TagWriter.Tags?,
        numberStart: Int? = null
    ) {
        fun start(approved: Boolean) {
            if (busy) return
            if (!approved && tags == null) {
                message = "اجازهٔ تغییر داده نشد"
                return
            }
            // Store the edit inside the app before touching the file.
            if (tags != null) {
                library.saveTagOverrides(uris.map { it.toString() }, tags)
            }
            busy = true
            scope.launch {
                message = "در حال ذخیره…"
                var changed = 0
                var errors: List<String> = emptyList()
                if (tags != null) {
                    if (approved) {
                        var result = runCatching { TagWriter.apply(context, uris, tags) }
                            .getOrDefault(TagWriter.WriteResult(0))
                        if (result.changed == 0) {
                            // The write grant can take a moment to reach MediaProvider.
                            delay(350)
                            result = runCatching { TagWriter.apply(context, uris, tags) }
                                .getOrDefault(result)
                        }
                        changed = result.changed
                        errors = result.errors
                    }
                } else if (numberStart != null) {
                    var count = runCatching {
                        TagWriter.numberSequentially(context, uris, numberStart)
                    }.getOrDefault(0)
                    if (count == 0) {
                        delay(350)
                        count = runCatching {
                            TagWriter.numberSequentially(context, uris, numberStart)
                        }.getOrDefault(0)
                    }
                    changed = count
                }
                library.refresh()
                message = when {
                    tags != null && changed > 0 ->
                        "تگ ${faDigits(changed.toString())} فایل عوض شد"
                    tags != null && !approved ->
                        "تغییر در کتابخانهٔ آوا ذخیره شد (اجازهٔ سیستم برای تغییر خود فایل داده نشد)"
                    tags != null ->
                        "تغییر در کتابخانهٔ آوا ذخیره شد؛ سیستم اجازهٔ تغییر خود فایل را نداد"
                    changed > 0 ->
                        "شمارهٔ ${faDigits(changed.toString())} فایل تنظیم شد"
                    else ->
                        "تغییری اعمال نشد" + if (errors.isNotEmpty()) "؛ ${errors.first()}" else ""
                }
                busy = false
                if (changed > 0 || tags != null) {
                    delay(1_200)
                    onDismiss()
                }
            }
        }

        if (!TagWriter.needsApproval()) {
            start(approved = true)
            return
        }
        val request = runCatching {
            android.provider.MediaStore.createWriteRequest(context.contentResolver, uris)
        }.getOrNull()
        if (request == null) {
            start(approved = true)
            return
        }
        message = null
        pending = { approved -> start(approved) }
        runCatching {
            approvalLauncher.launch(
                IntentSenderRequest.Builder(request.intentSender).build()
            )
        }.onFailure {
            pending = null
            // If the system dialog cannot open, still keep the edit in the app.
            start(approved = true)
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 620.dp)
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = if (mode == TagMode.EDIT) Icons.Filled.Tag
                    else Icons.Filled.Numbers,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Spacer(Modifier.width(8.dp))
                Column {
                    Text(
                        text = when {
                            mode == TagMode.NUMBER -> "شماره‌گذاری خودکار"
                            single -> "ویرایش تگ آهنگ"
                            else -> "ویرایش تگ ${tracks.size} آهنگ"
                        },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = if (single) first?.fileName.orEmpty().ifBlank {
                            "تگ‌ها در خود فایل ذخیره می‌شوند"
                        } else {
                            "فقط فیلدهایی که پر کنی روی همه اعمال می‌شود"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(Modifier.height(14.dp))

            if (mode == TagMode.NUMBER) {
                Text(
                    text = "به ترتیب فعلی فهرست، از شمارهٔ شروع، شمارهٔ ترک می‌دهد. ضبط ماشین و تلویزیون بر اساس همین شماره پخش می‌کنند.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = startNumber,
                    onValueChange = { startNumber = it.filter { c -> c.isDigit() }.take(4) },
                    label = { Text("شمارهٔ شروع") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = {
                        val start = startNumber.toIntOrNull()?.coerceAtLeast(1) ?: 1
                        runWrite(tracks.map { it.uri }, tags = null, numberStart = start)
                    }) { Text("شماره‌گذاری کن") }
                }
            } else {
                TagField("عنوان", title) { title = it }
                TagField("خواننده", artist) { artist = it }
                TagField("آلبوم", album) { album = it }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    TagField(
                        label = "شماره ترک",
                        value = trackNumber,
                        numeric = true,
                        modifier = Modifier.weight(1f)
                    ) { trackNumber = it }
                    TagField(
                        label = "سال",
                        value = year,
                        numeric = true,
                        modifier = Modifier.weight(1f)
                    ) { year = it }
                }
                TagField("ژانر", genre) { genre = it }

                Spacer(Modifier.height(14.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    TextButton(onClick = {
                        val tags = TagWriter.Tags(
                            title = title.ifBlank { if (single) "" else null },
                            artist = artist.ifBlank { if (single) "" else null },
                            album = album.ifBlank { if (single) "" else null },
                            trackNumber = trackNumber.toIntOrNull(),
                            year = year.toIntOrNull(),
                            genre = genre.ifBlank { if (single) "" else null }
                        )
                        if (tags.isEmpty) {
                            message = "چیزی برای ذخیره نیست"
                        } else {
                            runWrite(tracks.map { it.uri }, tags)
                        }
                    }) {
                        Text("ذخیره در فایل")
                    }
                    TextButton(onClick = onDismiss) { Text("انصراف") }
                }
            }

            if (message != null) {
                Spacer(Modifier.height(6.dp))
                Text(
                    text = message!!,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            Spacer(Modifier.height(8.dp))
            Text(
                text = "تغییر تگ فایل را جابه‌جا یا حذف نمی‌کند؛ فقط اطلاعات عنوان، خواننده و شماره را عوض می‌کند.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun TagField(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    numeric: Boolean = false,
    onChange: (String) -> Unit
) {
    OutlinedTextField(
        value = value,
        onValueChange = {
            onChange(if (numeric) it.filter { c -> c.isDigit() }.take(4) else it)
        },
        label = { Text(label) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(
            keyboardType = if (numeric) KeyboardType.Number else KeyboardType.Text
        ),
        shape = RoundedCornerShape(12.dp),
        modifier = modifier
            .fillMaxWidth()
            .padding(bottom = 8.dp)
    )
}
