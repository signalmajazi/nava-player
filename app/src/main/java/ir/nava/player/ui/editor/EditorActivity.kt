package ir.nava.player.ui.editor

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.MediaStore
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.lifecycle.lifecycleScope
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import ir.nava.player.audio.AudioJob
import ir.nava.player.audio.AudioLab
import ir.nava.player.audio.AudioTool
import ir.nava.player.audio.OutputFormat
import ir.nava.player.data.AudioTrack
import ir.nava.player.data.LibraryStore
import ir.nava.player.data.MediaStoreSource
import ir.nava.player.ui.theme.NavaTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Hosts one audio tool from the editor hub. The tool screen picks its own
 * audio file, builds an [AudioJob] and this activity runs it off the main
 * thread, then publishes the result into Music/Ava.
 */
class EditorActivity : ComponentActivity() {

    private lateinit var exo: ExoPlayer
    private val exporting = androidx.compose.runtime.mutableStateOf(false)
    private val progress = androidx.compose.runtime.mutableStateOf(0f)
    private val statusMessage = androidx.compose.runtime.mutableStateOf<String?>(null)
    private val exportDone = androidx.compose.runtime.mutableStateOf(false)

    private val tool: AudioTool by lazy {
        AudioTool.fromId(intent.getStringExtra(EXTRA_TOOL))
    }

    private val libraryTracks = androidx.compose.runtime.mutableStateOf<List<AudioTrack>>(emptyList())

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        exo = ExoPlayer.Builder(this)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                    .setUsage(C.USAGE_MEDIA)
                    .build(),
                true
            )
            .build()

        lifecycleScope.launch {
            val list = runCatching { MediaStoreSource.loadAudio(applicationContext) }
                .getOrDefault(emptyList())
            libraryTracks.value = list
        }

        setContent {
            val store = LibraryStore(this)
            NavaTheme(
                themeMode = store.themeMode,
                accentId = store.accentId
            ) {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    AudioToolScreen(
                        tool = tool,
                        initialFormat = OutputFormat.fromId(store.exportFormat),
                        initialBitrate = store.exportBitrate,
                        exporting = exporting.value,
                        progress = progress.value,
                        statusMessage = statusMessage.value,
                        exportDone = exportDone.value,
                        exo = exo,
                        libraryTracks = libraryTracks.value,
                        initialUri = intent.getStringExtra(EXTRA_TRACK_URI)
                            ?.let(Uri::parse),
                        initialName = intent.getStringExtra(EXTRA_TRACK_TITLE) ?: "",
                        initialDurationMs = intent.getLongExtra(EXTRA_TRACK_DURATION, 0L),
                        onBack = { if (!exporting.value) finish() },
                        onLoadPreview = { uri -> loadPreview(uri) },
                        onExport = { job -> startJob(job) },
                        onSaveRecording = { file -> saveRecording(file) }
                    )
                }
            }
        }
    }

    private fun loadPreview(uri: Uri) {
        runCatching {
            exo.setMediaItem(MediaItem.fromUri(uri))
            exo.prepare()
        }
    }

    override fun onPause() {
        super.onPause()
        runCatching { exo.pause() }
    }

    override fun onDestroy() {
        runCatching { exo.release() }
        super.onDestroy()
    }

    private fun startJob(job: AudioJob) {
        if (exporting.value) return
        exporting.value = true
        window.addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        LibraryStore(this).exportFormat = job.format.id
        LibraryStore(this).exportBitrate = job.bitrateKbps
        progress.value = 0f
        statusMessage.value = null
        exportDone.value = false
        runCatching { exo.pause() }

        lifecycleScope.launch {
            val result = AudioLab.process(this@EditorActivity, job) { p ->
                progress.value = p
            }
            if (result.isSuccess) {
                val files = result.getOrDefault(emptyList())
                val saved = withContext(Dispatchers.IO) {
                    files.mapNotNull { file -> publish(file, job.format) }
                }
                if (saved.isNotEmpty()) {
                    statusMessage.value = if (files.size > 1) {
                        "${saved.size} بخش ساخته و ذخیره شد: Music/Ava"
                    } else {
                        "فایل ${job.format.label} ذخیره شد: Music/Ava"
                    }
                    exportDone.value = true
                    setResult(RESULT_OK)
                } else {
                    statusMessage.value = "فایل ساخته شد اما در کتابخانه ثبت نشد."
                    exportDone.value = true
                }
            } else {
                statusMessage.value =
                    "ویرایش انجام نشد: ${result.exceptionOrNull()?.message ?: "خطای ناشناخته"}"
            }
            exporting.value = false
            progress.value = 0f
            window.clearFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    /** Saves a finished microphone recording (a WAV in the cache) to Music/Ava. */
    private fun saveRecording(file: File) {
        if (exporting.value) return
        exporting.value = true
        statusMessage.value = null
        exportDone.value = false
        lifecycleScope.launch {
            val uri = withContext(Dispatchers.IO) { publish(file, OutputFormat.WAV) }
            if (uri != null) {
                statusMessage.value = "ضبط ذخیره شد: Music/Ava"
                exportDone.value = true
                setResult(RESULT_OK)
            } else {
                statusMessage.value = "ضبط ساخته شد اما ذخیره نشد."
            }
            exporting.value = false
            runCatching { file.delete() }
        }
    }

    private fun publish(tempFile: File, format: OutputFormat): Uri? {
        val displayName = tempFile.name
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Audio.Media.DISPLAY_NAME, displayName)
                put(MediaStore.Audio.Media.MIME_TYPE, format.mimeType)
                put(MediaStore.Audio.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MUSIC}/Ava")
                put(MediaStore.Audio.Media.IS_PENDING, 1)
            }
            val collection = MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            val uri = contentResolver.insert(collection, values) ?: return null
            runCatching {
                contentResolver.openOutputStream(uri)?.use { out ->
                    tempFile.inputStream().use { it.copyTo(out) }
                }
                values.clear()
                values.put(MediaStore.Audio.Media.IS_PENDING, 0)
                contentResolver.update(uri, values, null, null)
            }.onFailure {
                runCatching { contentResolver.delete(uri, null, null) }
                return null
            }
            runCatching { tempFile.delete() }
            return uri
        }

        return runCatching {
            val dir = File(
                Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MUSIC),
                "Ava"
            )
            dir.mkdirs()
            val dest = File(dir, displayName)
            tempFile.copyTo(dest, overwrite = true)
            MediaScannerConnection.scanFile(
                this,
                arrayOf(dest.absolutePath),
                arrayOf(format.mimeType),
                null
            )
            tempFile.delete()
            Uri.fromFile(dest)
        }.getOrNull()
    }

    companion object {
        private const val EXTRA_TOOL = "extra_tool"
        private const val EXTRA_TRACK_URI = "extra_track_uri"
        private const val EXTRA_TRACK_TITLE = "extra_track_title"
        private const val EXTRA_TRACK_DURATION = "extra_track_duration"

        fun toolIntent(
            context: Context,
            tool: AudioTool,
            track: AudioTrack? = null
        ): Intent =
            Intent(context, EditorActivity::class.java).apply {
                putExtra(EXTRA_TOOL, tool.id)
                if (track != null) {
                    putExtra(EXTRA_TRACK_URI, track.uri.toString())
                    putExtra(EXTRA_TRACK_TITLE, track.title)
                    putExtra(EXTRA_TRACK_DURATION, track.durationMs)
                }
            }
    }
}
