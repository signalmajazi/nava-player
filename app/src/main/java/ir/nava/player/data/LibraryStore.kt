package ir.nava.player.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/**
 * Small persistent store for user data that does not belong in MediaStore:
 * favourites, playlists, play history, resume positions and preferences.
 */
class LibraryStore(context: Context) {

    private val prefs =
        context.applicationContext.getSharedPreferences("nava_library", Context.MODE_PRIVATE)

    private val prefsDir = context.applicationContext.filesDir

    // ---------- favourites ----------

    fun favorites(): Set<Long> =
        prefs.getString(KEY_FAVORITES, "")
            .orEmpty()
            .split(',')
            .mapNotNull { it.toLongOrNull() }
            .toSet()

    fun isFavorite(id: Long): Boolean = favorites().contains(id)

    fun toggleFavorite(id: Long): Boolean {
        val current = favorites().toMutableSet()
        val added = if (current.contains(id)) {
            current.remove(id)
            false
        } else {
            current.add(id)
            true
        }
        prefs.edit().putString(KEY_FAVORITES, current.joinToString(",")).apply()
        return added
    }

    // ---------- playlists ----------

    fun playlists(): List<Playlist> {
        val raw = prefs.getString(KEY_PLAYLISTS, null) ?: return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            (0 until array.length()).map { i ->
                val obj = array.getJSONObject(i)
                val ids = obj.optJSONArray("ids") ?: JSONArray()
                Playlist(
                    name = obj.optString("name"),
                    trackIds = (0 until ids.length()).mapNotNull { ids.optLong(it).takeIf { v -> v > 0 } }
                )
            }
        }.getOrDefault(emptyList())
    }

    private fun savePlaylists(list: List<Playlist>) {
        val array = JSONArray()
        list.forEach { playlist ->
            val obj = JSONObject()
            obj.put("name", playlist.name)
            val ids = JSONArray()
            playlist.trackIds.forEach { ids.put(it) }
            obj.put("ids", ids)
            array.put(obj)
        }
        prefs.edit().putString(KEY_PLAYLISTS, array.toString()).apply()
    }

    fun createPlaylist(name: String): Boolean {
        val clean = name.trim()
        if (clean.isEmpty()) return false
        val list = playlists().toMutableList()
        if (list.any { it.name == clean }) return false
        list.add(Playlist(clean, emptyList()))
        savePlaylists(list)
        return true
    }

    fun deletePlaylist(name: String) {
        savePlaylists(playlists().filterNot { it.name == name })
    }

    fun addToPlaylist(name: String, trackId: Long): Boolean {
        val list = playlists().toMutableList()
        val index = list.indexOfFirst { it.name == name }
        if (index < 0) return false
        val playlist = list[index]
        if (playlist.trackIds.contains(trackId)) return false
        list[index] = playlist.copy(trackIds = playlist.trackIds + trackId)
        savePlaylists(list)
        return true
    }

    fun removeFromPlaylist(name: String, trackId: Long) {
        val list = playlists().toMutableList()
        val index = list.indexOfFirst { it.name == name }
        if (index < 0) return
        val playlist = list[index]
        list[index] = playlist.copy(trackIds = playlist.trackIds.filterNot { it == trackId })
        savePlaylists(list)
    }

    // ---------- history ----------

    fun history(): List<Long> =
        prefs.getString(KEY_HISTORY, "")
            .orEmpty()
            .split(',')
            .mapNotNull { it.toLongOrNull() }

    fun recordPlayed(id: Long) {
        val list = history().toMutableList()
        list.remove(id)
        list.add(0, id)
        while (list.size > 40) list.removeAt(list.lastIndex)
        prefs.edit().putString(KEY_HISTORY, list.joinToString(",")).apply()
        bumpPlayCount(id)
    }

    // ---------- play statistics (smart playlists) ----------

    /** How many times each song has been started. */
    fun playCounts(): Map<Long, Int> {
        val raw = prefs.getString(KEY_PLAY_COUNTS, null) ?: return emptyMap()
        return runCatching {
            val obj = JSONObject(raw)
            obj.keys().asSequence().mapNotNull { key ->
                val id = key.toLongOrNull() ?: return@mapNotNull null
                id to obj.optInt(key, 0)
            }.toMap()
        }.getOrDefault(emptyMap())
    }

    private fun bumpPlayCount(id: Long) {
        val counts = playCounts().toMutableMap()
        counts[id] = (counts[id] ?: 0) + 1
        val obj = JSONObject()
        counts.forEach { (trackId, count) -> obj.put(trackId.toString(), count) }
        prefs.edit().putString(KEY_PLAY_COUNTS, obj.toString()).apply()
    }

    /** Most played songs first. Songs never played are left out. */
    fun mostPlayedIds(limit: Int = 60): List<Long> =
        playCounts().entries
            .sortedByDescending { it.value }
            .take(limit)
            .map { it.key }

    /** Play counts for the songs that have been played at least once. */
    fun playCount(id: Long): Int = playCounts()[id] ?: 0

    fun resetPlayCounts() {
        prefs.edit().remove(KEY_PLAY_COUNTS).apply()
    }

    // ---------- per-song equalizer preset ----------

    /** A preset chosen for one specific song, remembered across sessions. */
    fun trackEqPresets(): Map<Long, Int> {
        val raw = prefs.getString(KEY_TRACK_EQ_PRESETS, null) ?: return emptyMap()
        return runCatching {
            val obj = JSONObject(raw)
            obj.keys().asSequence().mapNotNull { key ->
                val id = key.toLongOrNull() ?: return@mapNotNull null
                if (!obj.has(key)) return@mapNotNull null
                id to obj.optInt(key, -1)
            }.filter { it.second >= 0 }.toMap()
        }.getOrDefault(emptyMap())
    }

    fun trackEqPreset(trackId: Long): Int? = trackEqPresets()[trackId]

    fun setTrackEqPreset(trackId: Long, preset: Int?) {
        val map = trackEqPresets().toMutableMap()
        if (preset == null || preset < 0) map.remove(trackId) else map[trackId] = preset
        val obj = JSONObject()
        map.forEach { (id, index) -> obj.put(id.toString(), index) }
        prefs.edit().putString(KEY_TRACK_EQ_PRESETS, obj.toString()).apply()
    }

    fun clearHistory() {
        prefs.edit().putString(KEY_HISTORY, "").apply()
    }

    /** Drops one song from "ادامه شنیدن" without touching the file itself. */
    fun removeFromHistory(id: Long) {
        removeFromHistory(listOf(id))
    }

    /** Drops several songs from "ادامه شنیدن" at once. */
    fun removeFromHistory(ids: Collection<Long>) {
        if (ids.isEmpty()) return
        val list = history().filterNot { it in ids }
        prefs.edit().putString(KEY_HISTORY, list.joinToString(",")).apply()
    }

    // ---------- resume ----------

    fun savePosition(id: Long, positionMs: Long) {
        prefs.edit()
            .putLong("pos_$id", positionMs)
            .apply()
    }

    fun positionFor(id: Long): Long = prefs.getLong("pos_$id", 0L)

    // ---------- direct links (browser) ----------

    private fun linkToJson(entry: LinkEntry): JSONObject =
        JSONObject()
            .put("url", entry.url)
            .put("title", entry.title)
            .put("kind", entry.kind)
            .put("mime", entry.mime.orEmpty())
            .put("size", entry.sizeBytes ?: -1L)

    private fun linkFromJson(obj: JSONObject): LinkEntry? {
        val url = obj.optString("url")
        if (url.isBlank()) return null
        return LinkEntry(
            url = url,
            title = obj.optString("title").ifBlank { url },
            kind = obj.optString("kind", LinkEntry.KIND_VIDEO),
            mime = obj.optString("mime").takeIf { it.isNotBlank() },
            sizeBytes = obj.optLong("size", -1L).takeIf { it > 0L }
        )
    }

    fun recentLinks(): List<LinkEntry> {
        val raw = prefs.getString(KEY_LINKS, null) ?: return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            (0 until array.length()).mapNotNull { i ->
                array.optJSONObject(i)?.let { linkFromJson(it) }
            }
        }.getOrDefault(emptyList())
    }

    fun addRecentLink(entry: LinkEntry) {
        val list = recentLinks().filterNot { it.url == entry.url }.toMutableList()
        list.add(0, entry)
        while (list.size > 30) list.removeAt(list.lastIndex)
        val array = JSONArray()
        list.forEach { array.put(linkToJson(it)) }
        prefs.edit().putString(KEY_LINKS, array.toString()).apply()
    }

    fun removeRecentLink(url: String) {
        val array = JSONArray()
        recentLinks().filterNot { it.url == url }.forEach { array.put(linkToJson(it)) }
        prefs.edit().putString(KEY_LINKS, array.toString()).apply()
    }

    fun clearRecentLinks() {
        prefs.edit().putString(KEY_LINKS, "[]").apply()
    }

    // ---------- saved link playlists ----------

    fun linkPlaylists(): List<LinkPlaylist> {
        val raw = prefs.getString(KEY_LINK_PLAYLISTS, null) ?: return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            (0 until array.length()).mapNotNull { i ->
                val obj = array.optJSONObject(i) ?: return@mapNotNull null
                val name = obj.optString("name").trim()
                if (name.isBlank()) return@mapNotNull null
                val entriesArray = obj.optJSONArray("entries") ?: JSONArray()
                val entries = (0 until entriesArray.length()).mapNotNull { j ->
                    entriesArray.optJSONObject(j)?.let { linkFromJson(it) }
                }
                LinkPlaylist(name, entries)
            }
        }.getOrDefault(emptyList())
    }

    private fun saveLinkPlaylists(list: List<LinkPlaylist>) {
        val array = JSONArray()
        list.forEach { playlist ->
            val entries = JSONArray()
            playlist.entries.forEach { entries.put(linkToJson(it)) }
            array.put(JSONObject().put("name", playlist.name).put("entries", entries))
        }
        prefs.edit().putString(KEY_LINK_PLAYLISTS, array.toString()).apply()
    }

    /** Creates a link playlist, or appends to the one that already has this name. */
    fun addLinkPlaylist(name: String, entries: List<LinkEntry>): Boolean {
        val clean = name.trim()
        if (clean.isEmpty() || entries.isEmpty()) return false
        val list = linkPlaylists().toMutableList()
        val index = list.indexOfFirst { it.name == clean }
        if (index >= 0) {
            val current = list[index]
            val merged = (current.entries + entries).distinctBy { it.url }
            list[index] = current.copy(entries = merged)
        } else {
            list.add(LinkPlaylist(clean, entries.distinctBy { it.url }))
        }
        saveLinkPlaylists(list)
        return true
    }

    fun deleteLinkPlaylist(name: String) {
        saveLinkPlaylists(linkPlaylists().filterNot { it.name == name })
    }

    fun removeLinkPlaylistEntry(name: String, url: String) {
        val list = linkPlaylists().map { playlist ->
            if (playlist.name == name) {
                playlist.copy(entries = playlist.entries.filterNot { it.url == url })
            } else playlist
        }.filterNot { it.entries.isEmpty() }
        saveLinkPlaylists(list)
    }

    // ---------- custom artwork ----------

    /** Absolute path of a cover the user picked for this track, if any. */
    fun customArtworkPath(trackId: Long): String? {
        val path = prefs.getString("cover_$trackId", null) ?: return null
        return if (java.io.File(path).exists()) path else null
    }

    fun setCustomArtworkPath(trackId: Long, path: String?) {
        if (path == null) {
            prefs.edit().remove("cover_$trackId").apply()
        } else {
            prefs.edit().putString("cover_$trackId", path).apply()
        }
    }

    // ---------- custom lyrics ----------

    /** Lyrics the user typed or imported for a track, if any. */
    fun customLyrics(trackId: Long): String? {
        val file = java.io.File(lyricsDir(), "lyric_$trackId.txt")
        if (!file.exists()) return null
        return runCatching { file.readText(Charsets.UTF_8) }
            .getOrNull()
            ?.takeIf { it.isNotBlank() }
    }

    fun setCustomLyrics(trackId: Long, text: String?) {
        val file = java.io.File(lyricsDir(), "lyric_$trackId.txt")
        if (text.isNullOrBlank()) {
            runCatching { file.delete() }
            // A translation without its original text is useless.
            runCatching {
                java.io.File(lyricsDir(), "lyric_${trackId}_translation.txt").delete()
            }
        } else {
            runCatching { file.writeText(text.trim(), Charsets.UTF_8) }
        }
    }

    /** Translation of a song's lyrics, kept apart so the original stays. */
    fun translatedLyrics(trackId: Long): String? {
        val file = java.io.File(lyricsDir(), "lyric_${trackId}_translation.txt")
        if (!file.exists()) return null
        return runCatching { file.readText(Charsets.UTF_8) }
            .getOrNull()
            ?.takeIf { it.isNotBlank() }
    }

    fun setTranslatedLyrics(trackId: Long, text: String?) {
        val file = java.io.File(lyricsDir(), "lyric_${trackId}_translation.txt")
        if (text.isNullOrBlank()) {
            runCatching { file.delete() }
        } else {
            runCatching { file.writeText(text.trim(), Charsets.UTF_8) }
        }
    }

    private fun lyricsDir(): java.io.File =
        java.io.File(prefsDir, "lyrics").apply { mkdirs() }

    // ---------- hidden tracks ----------

    /** Tracks the user hid from the library; they still exist on the phone. */
    fun hiddenTracks(): Set<Long> =
        prefs.getString(KEY_HIDDEN, "")
            .orEmpty()
            .split(',')
            .mapNotNull { it.toLongOrNull() }
            .toSet()

    fun hideTrack(id: Long) {
        val next = hiddenTracks().toMutableSet().apply { add(id) }
        prefs.edit().putString(KEY_HIDDEN, next.joinToString(",")).apply()
    }

    fun unhideTrack(id: Long) {
        val next = hiddenTracks().toMutableSet().apply { remove(id) }
        prefs.edit().putString(KEY_HIDDEN, next.joinToString(",")).apply()
    }

    fun clearHiddenTracks() {
        prefs.edit().putString(KEY_HIDDEN, "").apply()
    }

    // ---------- preferences ----------

    /** Last sort chosen in the song list; kept until the user changes it. */
    var trackSortOrder: SortOrder
        get() = runCatching {
            SortOrder.valueOf(prefs.getString(KEY_SORT, SortOrder.TITLE.name).orEmpty())
        }.getOrDefault(SortOrder.TITLE)
        set(value) = prefs.edit().putString(KEY_SORT, value.name).apply()

    var themeMode: Int
        get() = prefs.getInt(KEY_THEME, THEME_SYSTEM)
        set(value) = prefs.edit().putInt(KEY_THEME, value).apply()

    /** 0 = glass (default), 1 = minimal, 2 = cinematic. */
    var playerStyle: Int
        get() = prefs.getInt(KEY_PLAYER_STYLE, 0)
        set(value) = prefs.edit().putInt(KEY_PLAYER_STYLE, value).apply()

    var exportFormat: String
        get() = prefs.getString(KEY_EXPORT_FORMAT, "mp3").orEmpty().ifBlank { "mp3" }
        set(value) = prefs.edit().putString(KEY_EXPORT_FORMAT, value).apply()

    var exportBitrate: Int
        get() = prefs.getInt(KEY_EXPORT_BITRATE, 192)
        set(value) = prefs.edit().putInt(KEY_EXPORT_BITRATE, value).apply()

    var accentId: String
        get() = prefs.getString(KEY_ACCENT, "blue").orEmpty().ifBlank { "blue" }
        set(value) = prefs.edit().putString(KEY_ACCENT, value).apply()

    var bassStrength: Short
        get() = prefs.getInt(KEY_BASS, 0).toShort()
        set(value) = prefs.edit().putInt(KEY_BASS, value.toInt()).apply()

    var virtualizerStrength: Short
        get() = prefs.getInt(KEY_VIRTUALIZER, 0).toShort()
        set(value) = prefs.edit().putInt(KEY_VIRTUALIZER, value.toInt()).apply()

    var loudnessGainMb: Int
        get() = prefs.getInt(KEY_LOUDNESS, 0)
        set(value) = prefs.edit().putInt(KEY_LOUDNESS, value).apply()

    var equalizerEnabled: Boolean
        get() = prefs.getBoolean(KEY_EQ_ENABLED, false)
        set(value) = prefs.edit().putBoolean(KEY_EQ_ENABLED, value).apply()

    var equalizerPreset: Int
        get() = prefs.getInt(KEY_EQ_PRESET, -1)
        set(value) = prefs.edit().putInt(KEY_EQ_PRESET, value).apply()

    var equalizerBands: String
        get() = prefs.getString(KEY_EQ_BANDS, "").orEmpty()
        set(value) = prefs.edit().putString(KEY_EQ_BANDS, value).apply()

    /** Automatically pick an equalizer preset that matches the current song's genre. */
    var equalizerAutoPreset: Boolean
        get() = prefs.getBoolean(KEY_EQ_AUTO, true)
        set(value) = prefs.edit().putBoolean(KEY_EQ_AUTO, value).apply()

    /** User-made presets, one per line: "name|band:level;band:level". */
    var equalizerCustomPresets: String
        get() = prefs.getString(KEY_EQ_CUSTOM, "").orEmpty()
        set(value) = prefs.edit().putString(KEY_EQ_CUSTOM, value).apply()

    /** Index of the active user-made preset, or -1. */
    var equalizerCustomActive: Int
        get() = prefs.getInt(KEY_EQ_CUSTOM_ACTIVE, -1)
        set(value) = prefs.edit().putInt(KEY_EQ_CUSTOM_ACTIVE, value).apply()

    var sleepTimerMinutes: Int
        get() = prefs.getInt(KEY_SLEEP, 0)
        set(value) = prefs.edit().putInt(KEY_SLEEP, value).apply()

    // ---------- playback behaviour ----------

    /**
     * Keep the music running while a camera app is recording. Android gives
     * the camera a transient audio focus request, which normally pauses
     * every player; Nava ignores that loss while a camera is busy.
     */
    var keepPlayingDuringCamera: Boolean
        get() = prefs.getBoolean(KEY_CAMERA_KEEP, true)
        set(value) = prefs.edit().putBoolean(KEY_CAMERA_KEEP, value).apply()

    /** Ramp the volume down at the end of a track and up at the start. */
    var crossfadeEnabled: Boolean
        get() = prefs.getBoolean(KEY_CROSSFADE, false)
        set(value) = prefs.edit().putBoolean(KEY_CROSSFADE, value).apply()

    var crossfadeMs: Int
        get() = prefs.getInt(KEY_CROSSFADE_MS, 2500)
        set(value) = prefs.edit().putInt(KEY_CROSSFADE_MS, value).apply()

    /** Kept for backward compatibility; silence skipping is no longer used. */
    var skipSilence: Boolean
        get() = prefs.getBoolean(KEY_SKIP_SILENCE, false)
        set(value) = prefs.edit().putBoolean(KEY_SKIP_SILENCE, value).apply()

    /** Reverb / room sound for music: 0 = off, 1..6 = PresetReverb presets. */
    var reverbPreset: Int
        get() = prefs.getInt(KEY_REVERB, 0).coerceIn(0, 6)
        set(value) = prefs.edit().putInt(KEY_REVERB, value.coerceIn(0, 6)).apply()

    /** Pitch multiplier applied to playback, 1.0 = original. */
    var pitch: Float
        get() = prefs.getFloat(KEY_PITCH, 1f).takeIf { it in 0.5f..2f } ?: 1f
        set(value) = prefs.edit().putFloat(KEY_PITCH, value).apply()

    // ---------- bookmarks ----------

    /** A saved position inside a track. */
    data class Bookmark(val trackId: Long, val positionMs: Long, val label: String)

    fun bookmarks(trackId: Long): List<Bookmark> {
        val raw = prefs.getString("marks_$trackId", null) ?: return emptyList()
        return runCatching {
            val array = org.json.JSONArray(raw)
            (0 until array.length()).mapNotNull { i ->
                val obj = array.optJSONObject(i) ?: return@mapNotNull null
                Bookmark(
                    trackId = trackId,
                    positionMs = obj.optLong("pos"),
                    label = obj.optString("label")
                )
            }
        }.getOrDefault(emptyList())
    }

    fun addBookmark(trackId: Long, positionMs: Long, label: String) {
        val list = bookmarks(trackId) + Bookmark(trackId, positionMs, label)
        val array = org.json.JSONArray()
        list.forEach {
            array.put(org.json.JSONObject().put("pos", it.positionMs).put("label", it.label))
        }
        prefs.edit().putString("marks_$trackId", array.toString()).apply()
    }

    fun removeBookmark(trackId: Long, positionMs: Long) {
        val list = bookmarks(trackId).filterNot { it.positionMs == positionMs }
        val array = org.json.JSONArray()
        list.forEach {
            array.put(org.json.JSONObject().put("pos", it.positionMs).put("label", it.label))
        }
        prefs.edit().putString("marks_$trackId", array.toString()).apply()
    }

    // ---------- AI + online subtitles ----------

    /** Gemini (or any OpenAI-compatible) key the user pasted in settings. */
    var aiApiKey: String
        get() = prefs.getString(KEY_AI_KEY, "").orEmpty()
        set(value) = prefs.edit().putString(KEY_AI_KEY, value).apply()

    /** "gemini" or "openai"; both use the same key field. */
    var aiProvider: String
        get() = prefs.getString(KEY_AI_PROVIDER, AI_GEMINI).orEmpty().ifBlank { AI_GEMINI }
        set(value) = prefs.edit().putString(KEY_AI_PROVIDER, value).apply()

    /** Base URL for OpenAI-compatible endpoints, empty means the default. */
    var aiBaseUrl: String
        get() = prefs.getString(KEY_AI_BASE, "").orEmpty()
        set(value) = prefs.edit().putString(KEY_AI_BASE, value).apply()

    var aiModel: String
        get() = prefs.getString(KEY_AI_MODEL, "").orEmpty()
        .ifBlank { if (aiProvider == AI_OPENAI) "gpt-4o-mini" else "gemini-2.0-flash" }
        set(value) = prefs.edit().putString(KEY_AI_MODEL, value).apply()

    /** Language name used for translating subtitles and dubbing lyrics. */
    var aiTargetLanguage: String
        get() = prefs.getString(KEY_AI_LANG, "فارسی").orEmpty().ifBlank { "فارسی" }
        set(value) = prefs.edit().putString(KEY_AI_LANG, value).apply()

    /** Turn the spoken text of a subtitle/lyrics into speech after translating. */
    var aiDubEnabled: Boolean
        get() = prefs.getBoolean(KEY_AI_DUB, false)
        set(value) = prefs.edit().putBoolean(KEY_AI_DUB, value).apply()

    var subsourceKey: String
        get() = prefs.getString(KEY_SUBSOURCE, "").orEmpty()
        set(value) = prefs.edit().putString(KEY_SUBSOURCE, value).apply()

    var subsourceEnabled: Boolean
        get() = prefs.getBoolean(KEY_SUBSOURCE_ON, true)
        set(value) = prefs.edit().putBoolean(KEY_SUBSOURCE_ON, value).apply()

    var subdlKey: String
        get() = prefs.getString(KEY_SUBDL, "").orEmpty()
        set(value) = prefs.edit().putString(KEY_SUBDL, value).apply()

    var subdlEnabled: Boolean
        get() = prefs.getBoolean(KEY_SUBDL_ON, true)
        set(value) = prefs.edit().putBoolean(KEY_SUBDL_ON, value).apply()

    /** Language code used when searching online subtitles, e.g. "fa" or "en". */
    var onlineSubLanguage: String
        get() = prefs.getString(KEY_SUB_LANG, "fa").orEmpty().ifBlank { "fa" }
        set(value) = prefs.edit().putString(KEY_SUB_LANG, value).apply()

    // ---------- video player preferences ----------

    /** Keep the video's audio running when the app goes to the background. */
    var backgroundPlayback: Boolean
        get() = prefs.getBoolean(KEY_BG_PLAY, true)
        set(value) = prefs.edit().putBoolean(KEY_BG_PLAY, value).apply()

    /** Amber overlay + lower brightness for watching in the dark. */
    var nightMode: Boolean
        get() = prefs.getBoolean(KEY_NIGHT_MODE, false)
        set(value) = prefs.edit().putBoolean(KEY_NIGHT_MODE, value).apply()

    /** Loudness boost in the video player, in decibels (0 = off). */
    var videoBoostDb: Int
        get() = prefs.getInt(KEY_VIDEO_BOOST, 0)
        set(value) = prefs.edit().putInt(KEY_VIDEO_BOOST, value).apply()

    /** Step used by the jump buttons and double-tap in the video player. */
    var videoSkipMs: Int
        get() = prefs.getInt(KEY_VIDEO_SKIP, 10_000).coerceIn(2_000, 60_000)
        set(value) = prefs.edit().putInt(KEY_VIDEO_SKIP, value.coerceIn(2_000, 60_000)).apply()

    /** Start the next video in the list automatically when one ends. */
    var videoAutoNext: Boolean
        get() = prefs.getBoolean(KEY_VIDEO_AUTO_NEXT, true)
        set(value) = prefs.edit().putBoolean(KEY_VIDEO_AUTO_NEXT, value).apply()

    /** Last chosen playback speed in the video player (1 = normal). */
    var videoSpeed: Float
        get() = prefs.getFloat(KEY_VIDEO_SPEED, 1f).coerceIn(0.25f, 3f)
        set(value) = prefs.edit().putFloat(KEY_VIDEO_SPEED, value.coerceIn(0.25f, 3f)).apply()

    /** Last aspect-ratio mode picked in the video player (PlayerView resize mode). */
    var videoResizeMode: Int
        get() = prefs.getInt(KEY_VIDEO_RESIZE, 0).let {
            if (it == 0 || it == 3 || it == 4) it else 0
        }
        set(value) = prefs.edit().putInt(KEY_VIDEO_RESIZE, value).apply()

    /** What to do when a video has a saved position: ask, resume or restart. */
    var videoResumeMode: Int
        get() = prefs.getInt(KEY_VIDEO_RESUME, RESUME_ASK).let {
            if (it in RESUME_ASK..RESUME_RESTART) it else RESUME_ASK
        }
        set(value) = prefs.edit().putInt(KEY_VIDEO_RESUME, value.coerceIn(RESUME_ASK, RESUME_RESTART)).apply()

    /** What to do when an audio track has a saved position. */
    var audioResumeMode: Int
        get() = prefs.getInt(KEY_AUDIO_RESUME, RESUME_ASK).let {
            if (it in RESUME_ASK..RESUME_RESTART) it else RESUME_ASK
        }
        set(value) = prefs.edit().putInt(KEY_AUDIO_RESUME, value.coerceIn(RESUME_ASK, RESUME_RESTART)).apply()

    /** Remembered external subtitle for a video, so it reloads next time. */
    fun subtitleFor(videoId: Long): String? =
        prefs.getString("sub_$videoId", null)?.takeIf { it.isNotBlank() }

    fun setSubtitleFor(videoId: Long, uri: String?) {
        if (uri == null) prefs.edit().remove("sub_$videoId").apply()
        else prefs.edit().putString("sub_$videoId", uri).apply()
    }

    /** Charset used to decode the saved subtitle, e.g. windows-1256. */
    fun subtitleCharsetFor(videoId: Long): String =
        prefs.getString("subcs_$videoId", "UTF-8").orEmpty().ifBlank { "UTF-8" }

    fun setSubtitleCharsetFor(videoId: Long, charset: String) {
        prefs.edit().putString("subcs_$videoId", charset).apply()
    }

    // ---------- tag edits ----------

    /**
     * Tag changes the user made, keyed by the track's content URI.
     *
     * They are layered on top of what MediaStore returns when the library is
     * read, so a new title (or artist, album, …) shows up right away and
     * stays after a restart even on phones where the system refuses to
     * rewrite the tags of a file owned by another app.
     */
    fun tagOverrides(): Map<String, TagWriter.Tags> {
        val raw = prefs.getString(KEY_TAG_OVERRIDES, null) ?: return emptyMap()
        return runCatching {
            val obj = JSONObject(raw)
            obj.keys().asSequence().mapNotNull { key ->
                val o = obj.optJSONObject(key) ?: return@mapNotNull null
                key to TagWriter.Tags(
                    title = if (o.has("title")) o.optString("title") else null,
                    artist = if (o.has("artist")) o.optString("artist") else null,
                    album = if (o.has("album")) o.optString("album") else null,
                    trackNumber = if (o.has("trackNumber")) o.optInt("trackNumber") else null,
                    year = if (o.has("year")) o.optInt("year") else null,
                    genre = if (o.has("genre")) o.optString("genre") else null
                )
            }.toMap()
        }.getOrDefault(emptyMap())
    }

    /** Merges [tags] into the saved edit of [uri] and returns the new set. */
    fun mergeTagOverride(uri: String, tags: TagWriter.Tags) {
        val all = tagOverrides().toMutableMap()
        val old = all[uri] ?: TagWriter.Tags()
        all[uri] = TagWriter.Tags(
            title = tags.title ?: old.title,
            artist = tags.artist ?: old.artist,
            album = tags.album ?: old.album,
            trackNumber = tags.trackNumber ?: old.trackNumber,
            year = tags.year ?: old.year,
            genre = tags.genre ?: old.genre
        )
        val root = JSONObject()
        all.forEach { (key, t) ->
            val o = JSONObject()
            t.title?.let { o.put("title", it) }
            t.artist?.let { o.put("artist", it) }
            t.album?.let { o.put("album", it) }
            t.trackNumber?.let { o.put("trackNumber", it) }
            t.year?.let { o.put("year", it) }
            t.genre?.let { o.put("genre", it) }
            root.put(key, o)
        }
        prefs.edit().putString(KEY_TAG_OVERRIDES, root.toString()).apply()
    }

    fun clearTagOverrides() {
        prefs.edit().remove(KEY_TAG_OVERRIDES).apply()
    }

    /** Last track shown, used by the home-screen widget. */
    var lastTitle: String
        get() = prefs.getString(KEY_LAST_TITLE, "").orEmpty()
        set(value) = prefs.edit().putString(KEY_LAST_TITLE, value).apply()

    var lastArtist: String
        get() = prefs.getString(KEY_LAST_ARTIST, "").orEmpty()
        set(value) = prefs.edit().putString(KEY_LAST_ARTIST, value).apply()

    var lastVideoId: Long
        get() = prefs.getLong(KEY_LAST_VIDEO, -1L)
        set(value) = prefs.edit().putLong(KEY_LAST_VIDEO, value).apply()

    companion object {
        const val THEME_SYSTEM = 0
        const val THEME_DARK = 1
        const val THEME_LIGHT = 2

        const val AI_GEMINI = "gemini"
        const val AI_OPENAI = "openai"

        const val RESUME_ASK = 0
        const val RESUME_ALWAYS = 1
        const val RESUME_RESTART = 2

        private const val KEY_FAVORITES = "favorites"
        private const val KEY_PLAYLISTS = "playlists"
        private const val KEY_HISTORY = "history"
        private const val KEY_THEME = "theme"
        private const val KEY_EQ_ENABLED = "eq_enabled"
        private const val KEY_EQ_PRESET = "eq_preset"
        private const val KEY_EQ_BANDS = "eq_bands"
        private const val KEY_SLEEP = "sleep_minutes"
        private const val KEY_LAST_VIDEO = "last_video"
        private const val KEY_LINKS = "recent_links"
        private const val KEY_LINK_PLAYLISTS = "link_playlists"
        private const val KEY_SORT = "track_sort_order"
        private const val KEY_HIDDEN = "hidden_tracks"
        private const val KEY_LAST_TITLE = "last_title"
        private const val KEY_LAST_ARTIST = "last_artist"
        private const val KEY_CAMERA_KEEP = "camera_keep_playing"
        private const val KEY_CROSSFADE = "crossfade_enabled"
        private const val KEY_CROSSFADE_MS = "crossfade_ms"
        private const val KEY_SKIP_SILENCE = "skip_silence"
        private const val KEY_REVERB = "fx_reverb"
        private const val KEY_VIDEO_RESIZE = "video_resize_mode"
        private const val KEY_PITCH = "playback_pitch"
        private const val KEY_BG_PLAY = "video_bg_play"
        private const val KEY_NIGHT_MODE = "video_night_mode"
        private const val KEY_VIDEO_BOOST = "video_boost_db"
        private const val KEY_VIDEO_SKIP = "video_skip_ms"
        private const val KEY_VIDEO_RESUME = "video_resume_mode"
        private const val KEY_VIDEO_AUTO_NEXT = "video_auto_next"
        private const val KEY_VIDEO_SPEED = "video_speed"
        private const val KEY_AUDIO_RESUME = "audio_resume_mode"
        private const val KEY_AI_KEY = "ai_api_key"
        private const val KEY_AI_PROVIDER = "ai_provider"
        private const val KEY_AI_BASE = "ai_base_url"
        private const val KEY_AI_MODEL = "ai_model"
        private const val KEY_AI_LANG = "ai_target_language"
        private const val KEY_AI_DUB = "ai_dub_enabled"
        private const val KEY_SUBSOURCE = "subsource_key"
        private const val KEY_SUBSOURCE_ON = "subsource_enabled"
        private const val KEY_SUBDL = "subdl_key"
        private const val KEY_SUBDL_ON = "subdl_enabled"
        private const val KEY_SUB_LANG = "online_sub_language"
        private const val KEY_ACCENT = "accent_theme"
        private const val KEY_PLAYER_STYLE = "player_style"
        private const val KEY_EXPORT_FORMAT = "export_format"
        private const val KEY_EXPORT_BITRATE = "export_bitrate"
        private const val KEY_BASS = "fx_bass"
        private const val KEY_VIRTUALIZER = "fx_virtualizer"
        private const val KEY_LOUDNESS = "fx_loudness"
        private const val KEY_EQ_AUTO = "eq_auto_preset"
        private const val KEY_EQ_CUSTOM = "eq_custom_presets"
        private const val KEY_EQ_CUSTOM_ACTIVE = "eq_custom_active"
        private const val KEY_PLAY_COUNTS = "play_counts"
        private const val KEY_TRACK_EQ_PRESETS = "track_eq_presets"
        private const val KEY_TAG_OVERRIDES = "tag_overrides"
    }
}
