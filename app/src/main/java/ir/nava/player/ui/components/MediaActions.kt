package ir.nava.player.ui.components

import android.app.Activity
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/** Opens the system share sheet for a song or video. */
fun shareMedia(context: Context, uri: Uri, mimeType: String, title: String) {
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = mimeType.ifBlank { "*/*" }
        putExtra(Intent.EXTRA_STREAM, uri)
        putExtra(Intent.EXTRA_TITLE, title)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    runCatching {
        context.startActivity(Intent.createChooser(intent, "هم‌رسانی"))
    }
}

/**
 * Returns a function that deletes a media file from the phone.
 *
 * Android 11 and newer requires the user to confirm the deletion through a
 * system dialog, so the call may complete asynchronously. [onResult] tells
 * whether the file was actually removed.
 */
@Composable
fun rememberMediaDeleter(onResult: (Boolean) -> Unit): (Uri) -> Unit {
    val context = LocalContext.current
    val resolver = context.contentResolver
    var pending by remember { mutableStateOf<Uri?>(null) }

    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        val uri = pending
        pending = null
        if (result.resultCode == Activity.RESULT_OK && uri != null) {
            // Some devices report success without deleting; verify.
            val stillThere = runCatching {
                resolver.query(uri, arrayOf(MediaStore.MediaColumns._ID), null, null, null)
                    ?.use { it.count > 0 } ?: false
            }.getOrDefault(false)
            onResult(!stillThere)
        } else {
            onResult(false)
        }
    }

    return { uri: Uri ->
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val request = runCatching {
                MediaStore.createDeleteRequest(resolver, listOf(uri))
            }.getOrNull()
            if (request != null) {
                pending = uri
                launcher.launch(IntentSenderRequest.Builder(request.intentSender).build())
            } else {
                onResult(false)
            }
        } else {
            val removed = runCatching { resolver.delete(uri, null, null) > 0 }
                .getOrDefault(false)
            onResult(removed)
        }
    }
}

/* ---------------- moving files ---------------- */

private data class PendingMove(val uri: Uri, val destination: String)

/**
 * Returns a function that moves a media file to another folder on the phone.
 * The destination is a path relative to the phone storage, for example
 * `Movies` or `Movies/Ava`.
 *
 * Android 11 and newer asks the user to confirm through a system dialog
 * first; Android 10 updates the file straight away when the app is allowed
 * to. Older versions move the file on the storage and tell the media
 * scanner about it. [onResult] tells whether the move actually happened.
 */
@Composable
fun rememberMediaMover(onResult: (Boolean) -> Unit): (Uri, String) -> Unit {
    val context = LocalContext.current
    val resolver = context.contentResolver
    val scope = rememberCoroutineScope()
    var pending by remember { mutableStateOf<PendingMove?>(null) }

    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        val request = pending
        pending = null
        if (result.resultCode == Activity.RESULT_OK && request != null) {
            scope.launch {
                val moved = withContext(Dispatchers.IO) {
                    runCatching { applyMove(context, request.uri, request.destination) }
                        .getOrDefault(false)
                }
                onResult(moved)
            }
        } else {
            onResult(false)
        }
    }

    return mover@{ uri: Uri, destination: String ->
        val clean = normalizeDestination(destination)
        if (clean.isEmpty()) {
            onResult(false)
            return@mover
        }
        when {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.R -> {
                val request = runCatching {
                    MediaStore.createWriteRequest(resolver, listOf(uri))
                }.getOrNull()
                if (request != null) {
                    pending = PendingMove(uri, clean)
                    launcher.launch(IntentSenderRequest.Builder(request.intentSender).build())
                } else {
                    onResult(false)
                }
            }
            Build.VERSION.SDK_INT == Build.VERSION_CODES.Q -> {
                scope.launch {
                    val error = withContext(Dispatchers.IO) {
                        runCatching { applyMove(context, uri, clean) }.exceptionOrNull()
                    }
                    if (error == null) {
                        onResult(true)
                        return@launch
                    }
                    // Android 10 asks for permission through a recoverable
                    // security exception instead of a write request.
                    val sender = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        (error as? android.app.RecoverableSecurityException)
                            ?.userAction?.actionIntent?.intentSender
                    } else {
                        null
                    }
                    if (sender != null) {
                        pending = PendingMove(uri, clean)
                        runCatching {
                            launcher.launch(IntentSenderRequest.Builder(sender).build())
                        }.onFailure { onResult(false) }
                    } else {
                        onResult(false)
                    }
                }
            }
            else -> {
                scope.launch {
                    val moved = withContext(Dispatchers.IO) {
                        legacyMove(context, uri, clean)
                    }
                    onResult(moved)
                }
            }
        }
    }
}

/** Keeps only the relative path parts, e.g. " /Movies//Ava/ " -> "Movies/Ava". */
private fun normalizeDestination(raw: String): String =
    raw.trim().replace('\\', '/').split('/').map { it.trim() }.filter { it.isNotEmpty() }.joinToString("/")

private fun applyMove(context: Context, uri: Uri, destination: String): Boolean {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.RELATIVE_PATH, "$destination/")
        }
        return context.contentResolver.update(uri, values, null, null) > 0
    }
    return legacyMove(context, uri, destination)
}

/** Android 8–9: move the file on the storage and re-scan both paths. */
private fun legacyMove(context: Context, uri: Uri, destination: String): Boolean {
    val resolver = context.contentResolver
    val source = runCatching {
        resolver.query(
            uri, arrayOf(MediaStore.MediaColumns.DATA), null, null, null
        )?.use { c -> if (c.moveToFirst()) c.getString(0) else null }
    }.getOrNull()
    if (source.isNullOrBlank()) return false
    val file = File(source)
    if (!file.exists()) return false
    val root = Environment.getExternalStorageDirectory()
    val targetDir = File(root, destination)
    if (!targetDir.exists() && !targetDir.mkdirs()) return false
    var target = File(targetDir, file.name)
    var counter = 1
    while (target.exists()) {
        val base = file.nameWithoutExtension
        val ext = file.extension
        val name = if (ext.isEmpty()) "$base ($counter)" else "$base ($counter).$ext"
        target = File(targetDir, name)
        counter++
    }
    val moved = runCatching { file.renameTo(target) }.getOrDefault(false)
    if (moved) {
        runCatching {
            MediaScannerConnection.scanFile(
                context,
                arrayOf(file.absolutePath, target.absolutePath),
                null,
                null
            )
        }
    }
    return moved
}

/** One destination offered in the move sheet. */
data class MoveDestination(val label: String, val path: String)

/** Suggested folders: videos go to Movies, songs go to Music, by default. */
fun defaultMoveDestinations(isVideo: Boolean): List<MoveDestination> = if (isVideo) {
    listOf(
        MoveDestination("پوشهٔ Movies (فیلم‌ها)", "Movies"),
        MoveDestination("Movies/Ava", "Movies/Ava"),
        MoveDestination("DCIM (دوربین)", "DCIM"),
        MoveDestination("Download", "Download"),
        MoveDestination("Pictures", "Pictures")
    )
} else {
    listOf(
        MoveDestination("پوشهٔ Music (آهنگ‌ها)", "Music"),
        MoveDestination("Music/Ava", "Music/Ava"),
        MoveDestination("Download", "Download"),
        MoveDestination("Movies", "Movies"),
        MoveDestination("Ringtones", "Ringtones")
    )
}

/**
 * The contents of the move sheet: pick a ready folder or type a custom one.
 * It is drawn inside the existing actions sheet, so no second sheet opens.
 */
@Composable
fun MoveDestinationList(
    isVideo: Boolean,
    title: String,
    onCancel: () -> Unit,
    onMove: (String) -> Unit
) {
    var custom by remember { mutableStateOf("") }
    val destinations = remember(isVideo) { defaultMoveDestinations(isVideo) }
    val kind = if (isVideo) "ویدیو" else "آهنگ"

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "انتقال به پوشه",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = "$kind «$title» به پوشهٔ انتخابی منتقل می‌شود",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
        TextButton(onClick = onCancel) { Text("بازگشت") }
    }

    Spacer(Modifier.height(8.dp))

    destinations.forEach { destination ->
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { onMove(destination.path) }
                .padding(vertical = 12.dp, horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Filled.Folder,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(22.dp)
            )
            Spacer(Modifier.width(14.dp))
            Text(
                text = destination.label,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }

    Spacer(Modifier.height(6.dp))
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    Spacer(Modifier.height(10.dp))

    Text(
        text = "پوشهٔ دلخواه",
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
    Spacer(Modifier.height(6.dp))
    OutlinedTextField(
        value = custom,
        onValueChange = { custom = it },
        singleLine = true,
        placeholder = { Text(if (isVideo) "مثلاً Movies/فیلم‌های من" else "مثلاً Music/آلبوم‌ها") },
        shape = androidx.compose.foundation.shape.RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth()
    )
    Spacer(Modifier.height(6.dp))
    TextButton(
        onClick = { onMove(custom) },
        enabled = normalizeDestination(custom).isNotEmpty()
    ) { Text("انتقال به این پوشه") }
    Spacer(Modifier.height(4.dp))
    Text(
        text = "پوشه می‌تواند داخل Movies، Music، Download، DCIM یا Pictures باشد؛ مثلاً Movies/Ava. در حافظهٔ خود گوشی ساخته می‌شود.",
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}
