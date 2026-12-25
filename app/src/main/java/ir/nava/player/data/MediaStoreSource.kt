package ir.nava.player.data

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Reads the device media library through MediaStore.
 *
 * The scan covers the whole phone: every folder on the internal storage and
 * every memory card (and USB drive), with no folder left out. Files whose
 * type the phone does not recognise as audio/video are still found by their
 * file extension.
 * Everything stays on the phone; nothing is uploaded anywhere.
 */
object MediaStoreSource {

    /** Audio files the media scanner may have stored as "just a file". */
    private val audioExtensions = listOf(
        "mp3", "m4a", "m4b", "aac", "flac", "wav", "ogg", "oga", "opus", "amr",
        "wma", "mka", "weba", "ape", "wv", "aiff", "aif", "ac3", "dts", "mpc"
    )

    /** Video files, including formats many phones do not classify as video. */
    private val videoExtensions = listOf(
        "mp4", "m4v", "mkv", "webm", "avi", "mov", "flv", "f4v", "ts", "m2ts", "mts",
        "3gp", "3g2", "ogv", "wmv", "asf", "rmvb", "rm", "vob", "mpg", "mpeg", "m2v",
        "divx", "dat", "mxf", "dv", "wtv"
    )

    /**
     * External storage volumes in a stable order: the phone's own storage
     * first, then memory cards / USB drives sorted by name.
     */
    fun volumes(context: Context): List<String> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return listOf("external")
        val names = runCatching { MediaStore.getExternalVolumeNames(context) }
            .getOrDefault(emptySet())
        return names
            .sortedWith(
                compareBy(
                    { it != MediaStore.VOLUME_EXTERNAL_PRIMARY },
                    { it }
                )
            )
            .ifEmpty { listOf(MediaStore.VOLUME_EXTERNAL_PRIMARY) }
    }

    /**
     * Keeps ids from different volumes apart, so the same numeric id on an
     * SD card and on the internal storage never collide in playlists,
     * favourites or the player queue. The first volume keeps the raw id.
     */
    private fun idOffset(volumeIndex: Int): Long =
        if (volumeIndex <= 0) 0L else volumeIndex.toLong() shl 40

    @Suppress("DEPRECATION")
    suspend fun loadAudio(context: Context): List<AudioTrack> = withContext(Dispatchers.IO) {
        val out = ArrayList<AudioTrack>()
        val seen = HashSet<Long>()
        volumes(context).forEachIndexed { index, volume ->
            loadAudioFromVolume(context, volume, index, out, seen)
            loadUntypedAudio(context, volume, index, out, seen)
        }
        applyTagOverrides(context, out)
        out.sortWith(compareBy({ it.title.lowercase() }, { it.artist.lowercase() }))
        out
    }

    /**
     * Layers the tag edits the user made inside AVA over the scanned rows.
     * Without this a file whose tags the system will not rewrite (Android
     * 11+ files owned by another app, or a scanner that re-reads the old
     * ID3 tag) would keep showing its old title forever.
     */
    private fun applyTagOverrides(context: Context, tracks: MutableList<AudioTrack>) {
        val overrides = runCatching { LibraryStore(context).tagOverrides() }
            .getOrDefault(emptyMap())
        if (overrides.isEmpty()) return
        for (i in tracks.indices) {
            val edited = overrides[tracks[i].uri.toString()] ?: continue
            val track = tracks[i]
            tracks[i] = track.copy(
                title = edited.title?.let { if (it.isBlank()) "بدون عنوان" else it } ?: track.title,
                artist = edited.artist?.let {
                    if (it.isBlank() || it == "<unknown>") "خواننده ناشناس" else it
                } ?: track.artist,
                album = edited.album?.let {
                    if (it.isBlank() || it == "<unknown>") "آلبوم ناشناس" else it
                } ?: track.album,
                trackNumber = edited.trackNumber ?: track.trackNumber,
                year = edited.year ?: track.year,
                genre = edited.genre ?: track.genre
            )
        }
    }

    @Suppress("DEPRECATION")
    private fun loadAudioFromVolume(
        context: Context,
        volume: String,
        volumeIndex: Int,
        out: MutableList<AudioTrack>,
        seen: MutableSet<Long>
    ) {
        val collection: Uri =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                MediaStore.Audio.Media.getContentUri(volume)
            } else {
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
            }

        val projection = arrayListOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.ALBUM,
            MediaStore.Audio.Media.ALBUM_ID,
            MediaStore.Audio.Media.DURATION,
            MediaStore.Audio.Media.DATE_ADDED,
            MediaStore.Audio.Media.MIME_TYPE,
            MediaStore.Audio.Media.TRACK,
            MediaStore.Audio.Media.YEAR,
            MediaStore.Audio.Media.DISPLAY_NAME
        )
        // The GENRE column only exists from Android 11; asking for it on an
        // older device makes the whole query fail.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            projection.add(MediaStore.Audio.Media.GENRE)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            projection.add(MediaStore.Audio.Media.RELATIVE_PATH)
        } else {
            projection.add(MediaStore.Audio.Media.DATA)
        }

        val offset = idOffset(volumeIndex)
        runCatching {
            context.contentResolver.query(
                collection, projection.toTypedArray(), null, null,
                "${MediaStore.Audio.Media.TITLE} COLLATE NOCASE ASC"
            )?.use { c ->
                val idCol = c.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
                val titleCol = c.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
                val artistCol = c.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
                val albumCol = c.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM)
                val albumIdCol = c.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM_ID)
                val durCol = c.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
                val dateCol = c.getColumnIndexOrThrow(MediaStore.Audio.Media.DATE_ADDED)
                val mimeCol = c.getColumnIndexOrThrow(MediaStore.Audio.Media.MIME_TYPE)
                val trackCol = c.getColumnIndex(MediaStore.Audio.Media.TRACK)
                val yearCol = c.getColumnIndex(MediaStore.Audio.Media.YEAR)
                val genreCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    c.getColumnIndex(MediaStore.Audio.Media.GENRE)
                } else {
                    -1
                }
                val nameCol = c.getColumnIndex(MediaStore.Audio.Media.DISPLAY_NAME)
                val pathCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    c.getColumnIndex(MediaStore.Audio.Media.RELATIVE_PATH)
                } else {
                    c.getColumnIndex(MediaStore.Audio.Media.DATA)
                }

                while (c.moveToNext()) {
                    val rawId = c.getLong(idCol)
                    val id = rawId + offset
                    if (!seen.add(id)) continue
                    val title = c.getString(titleCol)?.trim().orEmpty()
                    val artist = c.getString(artistCol)?.trim().orEmpty()
                    val album = c.getString(albumCol)?.trim().orEmpty()
                    val rawFolder = if (pathCol >= 0) c.getString(pathCol) else null

                    out.add(
                        AudioTrack(
                            id = id,
                            uri = ContentUris.withAppendedId(collection, rawId),
                            title = if (title.isEmpty()) "بدون عنوان" else title,
                            artist = if (artist.isEmpty() || artist == "<unknown>") "خواننده ناشناس" else artist,
                            album = if (album.isEmpty() || album == "<unknown>") "آلبوم ناشناس" else album,
                            albumId = c.getLong(albumIdCol),
                            durationMs = c.getLong(durCol).coerceAtLeast(0L),
                            folder = folderName(rawFolder),
                            dateAdded = c.getLong(dateCol) * 1000L,
                            mimeType = c.getString(mimeCol).orEmpty(),
                            // MediaStore packs disc and track as disc*1000+track.
                            trackNumber = if (trackCol >= 0) c.getInt(trackCol) % 1000 else 0,
                            year = if (yearCol >= 0) c.getInt(yearCol) else 0,
                            genre = if (genreCol >= 0) c.getString(genreCol)?.trim().orEmpty()
                            else "",
                            fileName = if (nameCol >= 0) c.getString(nameCol).orEmpty() else ""
                        )
                    )
                }
            }
        }
    }

    /**
     * Audio files that the media scanner stored as plain files (WMA, APE,
     * AC3 and the like). They are found by file extension, the same way
     * videos are.
     */
    @Suppress("DEPRECATION")
    private fun loadUntypedAudio(
        context: Context,
        volume: String,
        volumeIndex: Int,
        out: MutableList<AudioTrack>,
        seen: MutableSet<Long>
    ) {
        val collection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            MediaStore.Files.getContentUri(volume)
        } else {
            MediaStore.Files.getContentUri("external")
        }
        val projection = arrayListOf(
            MediaStore.Files.FileColumns._ID,
            MediaStore.Files.FileColumns.DISPLAY_NAME,
            MediaStore.Files.FileColumns.DATE_ADDED
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            projection.add(MediaStore.Files.FileColumns.RELATIVE_PATH)
            projection.add(MediaStore.Files.FileColumns.DURATION)
            projection.add(MediaStore.Files.FileColumns.MIME_TYPE)
        } else {
            projection.add(MediaStore.Files.FileColumns.DATA)
        }

        val selection = audioExtensions.joinToString(" OR ") {
            "${MediaStore.Files.FileColumns.DISPLAY_NAME} LIKE ?"
        }
        val args = audioExtensions.map { "%.$it" }.toTypedArray()
        val offset = idOffset(volumeIndex)

        runCatching {
            context.contentResolver.query(
                collection, projection.toTypedArray(), selection, args,
                "${MediaStore.Files.FileColumns.DATE_ADDED} DESC"
            )?.use { c ->
                val idCol = c.getColumnIndexOrThrow(MediaStore.Files.FileColumns._ID)
                val nameCol = c.getColumnIndexOrThrow(MediaStore.Files.FileColumns.DISPLAY_NAME)
                val dateCol = c.getColumnIndexOrThrow(MediaStore.Files.FileColumns.DATE_ADDED)
                val pathCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    c.getColumnIndex(MediaStore.Files.FileColumns.RELATIVE_PATH)
                } else {
                    c.getColumnIndex(MediaStore.Files.FileColumns.DATA)
                }
                val durCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    c.getColumnIndex(MediaStore.Files.FileColumns.DURATION)
                } else {
                    -1
                }
                val mimeCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    c.getColumnIndex(MediaStore.Files.FileColumns.MIME_TYPE)
                } else {
                    -1
                }

                while (c.moveToNext()) {
                    val rawId = c.getLong(idCol)
                    val id = rawId + offset
                    if (!seen.add(id)) continue
                    val fileName = c.getString(nameCol)?.trim().orEmpty()
                    if (fileName.isEmpty()) continue
                    val title = fileName.substringBeforeLast('.').ifBlank { fileName }
                    out.add(
                        AudioTrack(
                            id = id,
                            uri = ContentUris.withAppendedId(collection, rawId),
                            title = title,
                            artist = "خواننده ناشناس",
                            album = "آلبوم ناشناس",
                            albumId = 0L,
                            durationMs = if (durCol >= 0) c.getLong(durCol).coerceAtLeast(0L) else 0L,
                            folder = folderName(if (pathCol >= 0) c.getString(pathCol) else null),
                            dateAdded = c.getLong(dateCol) * 1000L,
                            mimeType = if (mimeCol >= 0) c.getString(mimeCol).orEmpty() else "",
                            fileName = fileName
                        )
                    )
                }
            }
        }
    }

    @Suppress("DEPRECATION")
    suspend fun loadVideo(context: Context): List<VideoItem> = withContext(Dispatchers.IO) {
        val out = ArrayList<VideoItem>()
        val seen = HashSet<Long>()
        volumes(context).forEachIndexed { index, volume ->
            loadVideoFromVolume(context, volume, index, out, seen)
            loadUntypedVideos(context, volume, index, out, seen)
        }
        out.sortByDescending { it.dateAdded }
        out
    }

    @Suppress("DEPRECATION")
    private fun loadVideoFromVolume(
        context: Context,
        volume: String,
        volumeIndex: Int,
        out: MutableList<VideoItem>,
        seen: MutableSet<Long>
    ) {
        val collection: Uri =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                MediaStore.Video.Media.getContentUri(volume)
            } else {
                MediaStore.Video.Media.EXTERNAL_CONTENT_URI
            }

        val projection = arrayListOf(
            MediaStore.Video.Media._ID,
            MediaStore.Video.Media.TITLE,
            MediaStore.Video.Media.DURATION,
            MediaStore.Video.Media.SIZE,
            MediaStore.Video.Media.DATE_ADDED
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            projection.add(MediaStore.Video.Media.RELATIVE_PATH)
        } else {
            projection.add(MediaStore.Video.Media.DATA)
        }
        val offset = idOffset(volumeIndex)

        runCatching {
            context.contentResolver.query(
                collection, projection.toTypedArray(), null, null,
                "${MediaStore.Video.Media.DATE_ADDED} DESC"
            )?.use { c ->
                val idCol = c.getColumnIndexOrThrow(MediaStore.Video.Media._ID)
                val titleCol = c.getColumnIndexOrThrow(MediaStore.Video.Media.TITLE)
                val durCol = c.getColumnIndexOrThrow(MediaStore.Video.Media.DURATION)
                val sizeCol = c.getColumnIndexOrThrow(MediaStore.Video.Media.SIZE)
                val dateCol = c.getColumnIndexOrThrow(MediaStore.Video.Media.DATE_ADDED)
                val pathCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    c.getColumnIndex(MediaStore.Video.Media.RELATIVE_PATH)
                } else {
                    c.getColumnIndex(MediaStore.Video.Media.DATA)
                }

                while (c.moveToNext()) {
                    val rawId = c.getLong(idCol)
                    val id = rawId + offset
                    if (!seen.add(id)) continue
                    val rawTitle = c.getString(titleCol)?.trim().orEmpty()
                    val title = if (rawTitle.isEmpty()) "ویدیوی بدون نام" else rawTitle
                    out.add(
                        VideoItem(
                            id = id,
                            uri = ContentUris.withAppendedId(collection, rawId),
                            title = title,
                            durationMs = c.getLong(durCol),
                            sizeBytes = c.getLong(sizeCol),
                            folder = folderName(if (pathCol >= 0) c.getString(pathCol) else null),
                            dateAdded = c.getLong(dateCol) * 1000L
                        )
                    )
                }
            }
        }
    }

    /**
     * Finds video files the media scanner filed as "just a file", by name.
     * Failures are silent: on some Android versions this table is restricted.
     */
    @Suppress("DEPRECATION")
    private fun loadUntypedVideos(
        context: Context,
        volume: String,
        volumeIndex: Int,
        out: MutableList<VideoItem>,
        seen: MutableSet<Long>
    ) {
        val collection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            MediaStore.Files.getContentUri(volume)
        } else {
            MediaStore.Files.getContentUri("external")
        }
        val projection = arrayListOf(
            MediaStore.Files.FileColumns._ID,
            MediaStore.Files.FileColumns.DISPLAY_NAME,
            MediaStore.Files.FileColumns.SIZE,
            MediaStore.Files.FileColumns.DATE_ADDED
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            projection.add(MediaStore.Files.FileColumns.RELATIVE_PATH)
            projection.add(MediaStore.Files.FileColumns.DURATION)
        } else {
            projection.add(MediaStore.Files.FileColumns.DATA)
        }

        val selection = videoExtensions.joinToString(" OR ") {
            "${MediaStore.Files.FileColumns.DISPLAY_NAME} LIKE ?"
        }
        val args = videoExtensions.map { "%.$it" }.toTypedArray()
        val offset = idOffset(volumeIndex)

        runCatching {
            context.contentResolver.query(
                collection, projection.toTypedArray(), selection, args,
                "${MediaStore.Files.FileColumns.DATE_ADDED} DESC"
            )?.use { c ->
                val idCol = c.getColumnIndexOrThrow(MediaStore.Files.FileColumns._ID)
                val nameCol = c.getColumnIndexOrThrow(MediaStore.Files.FileColumns.DISPLAY_NAME)
                val sizeCol = c.getColumnIndexOrThrow(MediaStore.Files.FileColumns.SIZE)
                val dateCol = c.getColumnIndexOrThrow(MediaStore.Files.FileColumns.DATE_ADDED)
                val pathCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    c.getColumnIndex(MediaStore.Files.FileColumns.RELATIVE_PATH)
                } else {
                    c.getColumnIndex(MediaStore.Files.FileColumns.DATA)
                }
                val durCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    c.getColumnIndex(MediaStore.Files.FileColumns.DURATION)
                } else {
                    -1
                }

                while (c.moveToNext()) {
                    val rawId = c.getLong(idCol)
                    val id = rawId + offset
                    if (!seen.add(id)) continue
                    val fileName = c.getString(nameCol)?.trim().orEmpty()
                    if (fileName.isEmpty()) continue
                    val title = fileName.substringBeforeLast('.').ifBlank { fileName }
                    out.add(
                        VideoItem(
                            id = id,
                            uri = ContentUris.withAppendedId(collection, rawId),
                            title = title,
                            durationMs = if (durCol >= 0) c.getLong(durCol) else 0L,
                            sizeBytes = c.getLong(sizeCol),
                            folder = folderName(if (pathCol >= 0) c.getString(pathCol) else null),
                            dateAdded = c.getLong(dateCol) * 1000L
                        )
                    )
                }
            }
        }
    }

    /**
     * Short folder name shown on cards and used for folder filter chips.
     * On Android 10+ the source is RELATIVE_PATH (e.g. "Movies/Ghasadak/"),
     * on older versions it is the full file path.
     */
    private fun folderName(raw: String?): String {
        if (raw.isNullOrBlank()) return "سایر"
        val trimmed = raw.trimEnd('/')
        val name = if (trimmed.startsWith("/")) {
            // Full file path: the folder is the parent directory.
            runCatching { File(trimmed).parentFile?.name }.getOrNull()
        } else {
            trimmed.substringAfterLast('/', trimmed)
        }
        return name?.takeIf { it.isNotBlank() } ?: "سایر"
    }
}
