package ir.nava.player.data

import android.net.Uri

/** A song found on the device. */
data class AudioTrack(
    val id: Long,
    val uri: Uri,
    val title: String,
    val artist: String,
    val album: String,
    val albumId: Long,
    val durationMs: Long,
    val folder: String,
    val dateAdded: Long,
    val mimeType: String,
    /** Track number from the file tag; 0 when the file has none. */
    val trackNumber: Int = 0,
    /** Release year from the tag; 0 when unknown. */
    val year: Int = 0,
    val genre: String = "",
    val fileName: String = "",
    /** Path of a cover the user picked, which wins over the album artwork. */
    val customArtwork: String? = null
) {
    val artworkUri: Uri
        get() {
            customArtwork?.let { return Uri.parse("file://$it") }
            // A song with no real album must not borrow the "unknown album"
            // picture, which MediaStore can fill from some other file.
            val unknownAlbum = album.isBlank() ||
                album == "آلبوم ناشناس" ||
                album.equals("<unknown>", ignoreCase = true)
            if (albumId <= 0L || unknownAlbum) return Uri.EMPTY
            return Uri.parse("content://media/external/audio/albumart/$albumId")
        }
}

/** A video found on the device. */
data class VideoItem(
    val id: Long,
    val uri: Uri,
    val title: String,
    val durationMs: Long,
    val sizeBytes: Long,
    val folder: String,
    val dateAdded: Long
)

/** One of the user's playlists. */
data class Playlist(
    val name: String,
    val trackIds: List<Long>
)

enum class SortOrder(val label: String) {
    TITLE("عنوان"),
    ARTIST("خواننده"),
    ALBUM("آلبوم"),
    TRACK("شماره ترک"),
    YEAR("سال"),
    GENRE("ژانر"),
    FILE_NAME("نام فایل"),
    NEWEST("تازه‌ترین"),
    DURATION("مدت زمان")
}

/** A saved list of internet links played back-to-back in the built-in players. */
data class LinkPlaylist(
    val name: String,
    val entries: List<LinkEntry>
)

/** A direct media link the user typed in the built-in browser. */
data class LinkEntry(
    val url: String,
    val title: String,
    val kind: String,
    val mime: String? = null,
    val sizeBytes: Long? = null
) {
    val isAudio: Boolean get() = kind == KIND_AUDIO

    val kindLabel: String
        get() = when (kind) {
            KIND_AUDIO -> "صدا"
            KIND_HLS -> "HLS"
            KIND_DASH -> "DASH"
            else -> "ویدیو"
        }

    companion object {
        const val KIND_AUDIO = "audio"
        const val KIND_VIDEO = "video"
        const val KIND_HLS = "hls"
        const val KIND_DASH = "dash"

        private val audioExtensions = setOf(
            "mp3", "m4a", "aac", "flac", "wav", "ogg", "oga", "opus", "amr", "wma", "mka", "weba"
        )

        private val videoExtensions = setOf(
            "mp4", "m4v", "mkv", "webm", "mov", "avi", "3gp", "3g2", "ts", "m2ts", "mts",
            "flv", "mpg", "mpeg", "wmv", "ogv", "rmvb", "divx"
        )

        private val streamExtensions = setOf("m3u8", "mpd", "ism", "isml")

        fun extensionOf(rawUrl: String): String {
            val path = rawUrl.substringBefore('?').substringBefore('#').lowercase()
            return path.substringAfterLast('.', "").takeIf { path.contains('.') }.orEmpty()
        }

        /** True when the URL path ends in an extension Nava recognises. */
        fun hasKnownExtension(rawUrl: String): Boolean {
            val ext = extensionOf(rawUrl)
            return ext in audioExtensions || ext in videoExtensions || ext in streamExtensions
        }

        /** Adds https:// when someone types "example.com/song.mp3" without a scheme. */
        fun withScheme(raw: String): String {
            val trimmed = raw.trim()
            if (trimmed.startsWith("http://", ignoreCase = true) ||
                trimmed.startsWith("https://", ignoreCase = true)
            ) return trimmed
            return if (trimmed.isNotEmpty() && !trimmed.contains(' ')) "https://$trimmed" else trimmed
        }

        fun detectKind(rawUrl: String): String {
            val path = rawUrl.substringBefore('?').substringBefore('#').lowercase()
            val ext = path.substringAfterLast('.', "")
            return when {
                ext == "m3u8" || path.contains(".m3u8") -> KIND_HLS
                ext == "mpd" || path.contains(".mpd") -> KIND_DASH
                ext in audioExtensions -> KIND_AUDIO
                else -> KIND_VIDEO
            }
        }

        fun titleFor(rawUrl: String): String {
            val path = rawUrl.substringBefore('?').substringBefore('#')
            val name = path.substringAfterLast('/').trim()
            val clean = java.net.URLDecoder.decode(name, "UTF-8").ifBlank { rawUrl }
            return clean
        }
    }
}
