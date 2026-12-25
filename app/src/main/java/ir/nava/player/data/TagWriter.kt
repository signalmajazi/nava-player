package ir.nava.player.data

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Writes tags back into the media files through MediaStore.
 *
 * The values are the ones Android exposes for every audio row, so the change
 * also shows up in other players and in the system file browser. On Android
 * 11+ the system asks the user for permission once per batch; nothing is
 * written silently.
 *
 * Some phones (and files created by other apps) still refuse a direct row
 * update even after that permission. Every write therefore tries the item
 * URI, the "external" alias of the primary volume and a collection update
 * with an id selection before it reports failure, and the app keeps its own
 * copy of the edited tags so the change is never lost.
 */
object TagWriter {

    data class Tags(
        val title: String? = null,
        val artist: String? = null,
        val album: String? = null,
        val trackNumber: Int? = null,
        val year: Int? = null,
        val genre: String? = null
    ) {
        val isEmpty: Boolean
            get() = title == null && artist == null && album == null &&
                trackNumber == null && year == null && genre == null
    }

    /** How many rows changed and, if any failed, why. */
    data class WriteResult(
        val changed: Int,
        val errors: List<String> = emptyList()
    ) {
        val ok: Boolean get() = changed > 0
    }

    fun values(tags: Tags): ContentValues {
        val values = ContentValues()
        tags.title?.let { values.put(MediaStore.Audio.Media.TITLE, it) }
        tags.artist?.let { values.put(MediaStore.Audio.Media.ARTIST, it) }
        tags.album?.let { values.put(MediaStore.Audio.Media.ALBUM, it) }
        tags.trackNumber?.let { values.put(MediaStore.Audio.Media.TRACK, it) }
        tags.year?.let { values.put(MediaStore.Audio.Media.YEAR, it) }
        // The GENRE column only exists from Android 11; putting it in an
        // update on older phones makes the whole row fail, so tags would
        // silently not be saved there.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            tags.genre?.let { values.put(MediaStore.Audio.Media.GENRE, it) }
        }
        return values
    }

    /** Applies [tags] to every uri in [uris]. */
    suspend fun apply(
        context: Context,
        uris: List<Uri>,
        tags: Tags
    ): WriteResult = withContext(Dispatchers.IO) {
        val values = values(tags)
        if (values.size() == 0) return@withContext WriteResult(0)
        var changed = 0
        val errors = ArrayList<String>()
        uris.forEach { uri ->
            val (ok, error) = updateOne(context, uri, values)
            if (ok) changed++ else if (error != null) errors.add(error)
        }
        WriteResult(changed, errors)
    }

    /**
     * Applies [values] to one row. Returns true on success, or false with the
     * last platform error so the sheet can explain what happened.
     */
    private fun updateOne(
        context: Context,
        uri: Uri,
        values: ContentValues
    ): Pair<Boolean, String?> {
        var lastError: String? = null
        fun attempt(target: Uri, selection: String?, args: Array<String>?): Boolean {
            return try {
                context.contentResolver.update(target, values, selection, args) > 0
            } catch (t: Throwable) {
                lastError = t.javaClass.simpleName + (t.message?.let { ": $it" } ?: "")
                false
            }
        }

        if (attempt(uri, null, null)) return true to null

        val segments = uri.pathSegments
        val targets = ArrayList<Uri>(2)
        targets.add(uri)
        // The primary volume is scanned as content://media/external_primary/...
        // but some MediaProvider versions only accept the canonical
        // content://media/external/... form for a write.
        if (segments.size >= 2 && segments[0] == "external_primary") {
            val alias = uri.buildUpon()
                .path((listOf("external") + segments.drop(1)).joinToString("/"))
                .build()
            targets.add(alias)
        }

        for (target in targets) {
            val segs = target.pathSegments
            if (segs.size < 2) continue
            val id = segs.last()
            val collection = target.buildUpon()
                .path(segs.dropLast(1).joinToString("/"))
                .clearQuery()
                .build()
            if (attempt(collection, "${MediaStore.MediaColumns._ID}=?", arrayOf(id))) {
                return true to null
            }
        }
        return false to lastError
    }

    /**
     * Gives each uri a consecutive track number starting at [start], so
     * car stereos and TVs that sort by track tag play them in this order.
     */
    suspend fun numberSequentially(
        context: Context,
        uris: List<Uri>,
        start: Int = 1
    ): Int = withContext(Dispatchers.IO) {
        var changed = 0
        uris.forEachIndexed { index, uri ->
            val values = ContentValues().apply {
                put(MediaStore.Audio.Media.TRACK, start + index)
            }
            val (ok, _) = updateOne(context, uri, values)
            if (ok) changed++
        }
        changed
    }

    /** True when the platform requires the user to approve the write first. */
    fun needsApproval(): Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R
}
