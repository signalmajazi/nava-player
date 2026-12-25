package ir.nava.player.ui

import android.app.Application
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import ir.nava.player.data.AudioTrack
import ir.nava.player.data.LibraryStore
import ir.nava.player.data.LinkEntry
import ir.nava.player.data.LinkPlaylist
import ir.nava.player.data.MediaStoreSource
import ir.nava.player.data.Playlist
import ir.nava.player.data.SortOrder
import ir.nava.player.data.VideoItem
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

class LibraryViewModel(app: Application) : AndroidViewModel(app) {

    private val context = app.applicationContext
    val store = LibraryStore(context)

    private val _tracks = MutableStateFlow<List<AudioTrack>>(emptyList())

    /** Everything MediaStore returned, including tracks hidden by the user. */
    private val _allTracks = MutableStateFlow<List<AudioTrack>>(emptyList())

    /** What the library shows: hidden tracks are filtered out. */
    val tracks: StateFlow<List<AudioTrack>> = _tracks.asStateFlow()

    private val _videos = MutableStateFlow<List<VideoItem>>(emptyList())
    val videos: StateFlow<List<VideoItem>> = _videos.asStateFlow()

    private val _loading = MutableStateFlow(false)
    val loading: StateFlow<Boolean> = _loading.asStateFlow()

    private val _loaded = MutableStateFlow(false)
    val loaded: StateFlow<Boolean> = _loaded.asStateFlow()

    private val _favorites = MutableStateFlow<Set<Long>>(emptySet())
    val favorites: StateFlow<Set<Long>> = _favorites.asStateFlow()

    private val _playlists = MutableStateFlow<List<Playlist>>(emptyList())
    val playlists: StateFlow<List<Playlist>> = _playlists.asStateFlow()

    private val _history = MutableStateFlow<List<Long>>(emptyList())
    val history: StateFlow<List<Long>> = _history.asStateFlow()

    private val _playCounts = MutableStateFlow<Map<Long, Int>>(emptyMap())
    val playCounts: StateFlow<Map<Long, Int>> = _playCounts.asStateFlow()

    private val _themeMode = MutableStateFlow(store.themeMode)
    val themeMode: StateFlow<Int> = _themeMode.asStateFlow()

    private val _accentId = MutableStateFlow(store.accentId)
    val accentId: StateFlow<String> = _accentId.asStateFlow()

    private val _playerStyle = MutableStateFlow(store.playerStyle)
    val playerStyle: StateFlow<Int> = _playerStyle.asStateFlow()

    private val _tagTick = MutableStateFlow(0)

    /** Bumped after a tag edit so the player refreshes the playing song's title. */
    val tagTick: StateFlow<Int> = _tagTick.asStateFlow()

    /** Remembers a tag edit in the app and reloads the library right away. */
    fun saveTagOverrides(uris: List<String>, tags: ir.nava.player.data.TagWriter.Tags) {
        uris.forEach { store.mergeTagOverride(it, tags) }
        _tagTick.value = _tagTick.value + 1
        refresh()
    }

    private val _links = MutableStateFlow(store.recentLinks())
    val links: StateFlow<List<LinkEntry>> = _links.asStateFlow()

    private val _linkPlaylists = MutableStateFlow(store.linkPlaylists())
    val linkPlaylists: StateFlow<List<LinkPlaylist>> = _linkPlaylists.asStateFlow()

    private val _sortOrder = MutableStateFlow(store.trackSortOrder)
    val sortOrder: StateFlow<SortOrder> = _sortOrder.asStateFlow()

    init {
        reloadUserData()
        viewModelScope.launch {
            playedTick.collect { reloadUserData() }
        }
    }

    companion object {
        /**
         * Bumped by the player whenever a song starts, so the "ادامه شنیدن"
         * row and smart playlists refresh without reopening the app.
         */
        val playedTick = MutableStateFlow(0)

        fun notifyPlayed() {
            playedTick.value = playedTick.value + 1
        }
    }

    fun refresh() {
        if (_loading.value) return
        viewModelScope.launch {
            _loading.value = true
            val audio = runCatching { MediaStoreSource.loadAudio(context) }
                .getOrDefault(emptyList())
                .map { track ->
                    track.copy(customArtwork = store.customArtworkPath(track.id))
                }
            val video = runCatching { MediaStoreSource.loadVideo(context) }.getOrDefault(emptyList())
            _allTracks.value = audio
            _tracks.value = audio.filterNot { store.hiddenTracks().contains(it.id) }
            _videos.value = video
            _loading.value = false
            _loaded.value = true
            reloadUserData()
        }
    }

    fun reloadUserData() {
        _favorites.value = store.favorites()
        _playlists.value = store.playlists()
        _history.value = store.history()
        _playCounts.value = store.playCounts()
        _links.value = store.recentLinks()
        _linkPlaylists.value = store.linkPlaylists()
        _sortOrder.value = store.trackSortOrder
    }

    fun setSortOrder(order: SortOrder) {
        store.trackSortOrder = order
        _sortOrder.value = order
    }

    fun addLink(entry: LinkEntry) {
        store.addRecentLink(entry)
        _links.value = store.recentLinks()
    }

    fun removeLink(url: String) {
        store.removeRecentLink(url)
        _links.value = store.recentLinks()
    }

    fun clearLinks() {
        store.clearRecentLinks()
        _links.value = store.recentLinks()
    }

    fun addLinkPlaylist(name: String, entries: List<LinkEntry>): Boolean {
        val ok = store.addLinkPlaylist(name, entries)
        if (ok) _linkPlaylists.value = store.linkPlaylists()
        return ok
    }

    fun deleteLinkPlaylist(name: String) {
        store.deleteLinkPlaylist(name)
        _linkPlaylists.value = store.linkPlaylists()
    }

    fun removeLinkPlaylistEntry(name: String, url: String) {
        store.removeLinkPlaylistEntry(name, url)
        _linkPlaylists.value = store.linkPlaylists()
    }

    fun toggleFavorite(id: Long) {
        store.toggleFavorite(id)
        _favorites.value = store.favorites()
    }

    fun createPlaylist(name: String): Boolean {
        val ok = store.createPlaylist(name)
        if (ok) _playlists.value = store.playlists()
        return ok
    }

    fun deletePlaylist(name: String) {
        store.deletePlaylist(name)
        _playlists.value = store.playlists()
    }

    fun addToPlaylist(name: String, trackId: Long): Boolean {
        val ok = store.addToPlaylist(name, trackId)
        if (ok) _playlists.value = store.playlists()
        return ok
    }

    fun removeFromPlaylist(name: String, trackId: Long) {
        store.removeFromPlaylist(name, trackId)
        _playlists.value = store.playlists()
    }

    fun clearHistory() {
        store.clearHistory()
        _history.value = store.history()
    }

    /** Clears the «بیشترین پخش» numbers without touching the play history. */
    fun resetPlayCounts() {
        store.resetPlayCounts()
        _playCounts.value = store.playCounts()
    }

    fun removeFromHistory(trackId: Long) {
        store.removeFromHistory(trackId)
        _history.value = store.history()
    }

    /** Removes several songs from the history list at once. */
    fun removeFromHistory(trackIds: Collection<Long>) {
        if (trackIds.isEmpty()) return
        store.removeFromHistory(trackIds)
        _history.value = store.history()
    }

    fun setTheme(mode: Int) {
        store.themeMode = mode
        _themeMode.value = mode
    }

    fun setPlayerStyle(style: Int) {
        store.playerStyle = style
        _playerStyle.value = style
    }

    fun setAccent(id: String) {
        store.accentId = id
        _accentId.value = id
    }

    /**
     * Copies the picked image into app storage, shrinks it to a sane size and
     * makes it the track's cover.
     */
    fun setCustomArtwork(trackId: Long, source: Uri) {
        viewModelScope.launch {
            val path = withContext(Dispatchers.IO) {
                runCatching {
                    val dir = File(context.filesDir, "covers").apply { mkdirs() }
                    val target = File(dir, "cover_$trackId.jpg")
                    val bitmap = context.contentResolver.openInputStream(source)?.use { input ->
                        BitmapFactory.decodeStream(input)
                    } ?: return@runCatching null
                    val scaled = scaleDown(bitmap, 800)
                    target.outputStream().use { out ->
                        scaled.compress(Bitmap.CompressFormat.JPEG, 90, out)
                    }
                    if (scaled !== bitmap) bitmap.recycle()
                    scaled.recycle()
                    target.absolutePath
                }.getOrNull()
            }
            if (path != null) {
                store.setCustomArtworkPath(trackId, path)
                updateTrack(trackId) { it.copy(customArtwork = path) }
            }
        }
    }

    fun clearCustomArtwork(trackId: Long) {
        store.customArtworkPath(trackId)?.let { old ->
            runCatching { File(old).delete() }
        }
        store.setCustomArtworkPath(trackId, null)
        updateTrack(trackId) { it.copy(customArtwork = null) }
    }

    private fun updateTrack(trackId: Long, transform: (AudioTrack) -> AudioTrack) {
        _allTracks.value = _allTracks.value.map {
            if (it.id == trackId) transform(it) else it
        }
        _tracks.value = _allTracks.value.filterNot { store.hiddenTracks().contains(it.id) }
    }

    // ---------- lyrics ----------

    /** Custom lyrics win over the text embedded in the file. */
    fun lyricsFor(track: AudioTrack): String? = store.customLyrics(track.id)

    fun saveLyrics(trackId: Long, text: String?) {
        store.setCustomLyrics(trackId, text)
    }

    /** The saved translation of the song's lyrics, shown under each line. */
    fun translatedLyricsFor(track: AudioTrack): String? = store.translatedLyrics(track.id)

    fun saveTranslatedLyrics(trackId: Long, text: String?) {
        store.setTranslatedLyrics(trackId, text)
    }

    // ---------- hidden tracks ----------

    fun hiddenTracks(): List<AudioTrack> {
        val hidden = store.hiddenTracks()
        return _allTracks.value.filter { hidden.contains(it.id) }
    }

    fun hideTrack(trackId: Long) {
        store.hideTrack(trackId)
        _tracks.value = _allTracks.value.filterNot { store.hiddenTracks().contains(it.id) }
    }

    fun unhideTrack(trackId: Long) {
        store.unhideTrack(trackId)
        _tracks.value = _allTracks.value.filterNot { store.hiddenTracks().contains(it.id) }
    }

    fun clearHiddenTracks() {
        store.clearHiddenTracks()
        _tracks.value = _allTracks.value
    }

    private fun scaleDown(bitmap: Bitmap, maxSide: Int): Bitmap {
        val longest = maxOf(bitmap.width, bitmap.height)
        if (longest <= maxSide) return bitmap
        val ratio = maxSide.toFloat() / longest
        return Bitmap.createScaledBitmap(
            bitmap,
            (bitmap.width * ratio).toInt().coerceAtLeast(1),
            (bitmap.height * ratio).toInt().coerceAtLeast(1),
            true
        )
    }

    fun favoriteTracks(): List<AudioTrack> {
        val favs = _favorites.value
        return _tracks.value.filter { favs.contains(it.id) }
    }

    fun historyTracks(): List<AudioTrack> {
        val map = _tracks.value.associateBy { it.id }
        return _history.value.mapNotNull { map[it] }
    }

    /** Songs sorted by how many times they were played. */
    fun mostPlayedTracks(limit: Int = 10): List<AudioTrack> {
        val map = _tracks.value.associateBy { it.id }
        return _playCounts.value.entries
            .sortedWith(compareByDescending<Map.Entry<Long, Int>> { it.value }
                .thenBy { it.key })
            .mapNotNull { map[it.key] }
            .take(limit)
    }

    /** Songs added to the phone most recently. */
    fun newestTracks(limit: Int = 10): List<AudioTrack> =
        _tracks.value.sortedByDescending { it.dateAdded }.take(limit)

    fun playlistTracks(playlist: Playlist): List<AudioTrack> {
        val map = _tracks.value.associateBy { it.id }
        return playlist.trackIds.mapNotNull { map[it] }
    }

    // ---------- M3U import / export ----------

    /** Standard M3U text for a playlist, one absolute path per line. */
    fun exportM3u(playlist: Playlist): String {
        val builder = StringBuilder("#EXTM3U\n")
        playlistTracks(playlist).forEach { track ->
            val seconds = (track.durationMs / 1000L).coerceAtLeast(0L)
            builder.append("#EXTINF:$seconds,${track.artist} - ${track.title}\n")
            builder.append(track.uri.toString()).append('\n')
        }
        return builder.toString()
    }

    /**
     * Creates a playlist from M3U text. Entries are matched by their URI, or
     * by the file name at the end of the path, which is what most exported
     * lists contain. Returns how many tracks were matched.
     */
    fun importM3u(name: String, text: String): Int {
        val clean = name.trim().ifBlank { "پلی‌لیست واردشده" }
        if (!store.createPlaylist(clean)) return 0
        val library = _tracks.value
        var added = 0
        text.lineSequence().forEach { raw ->
            val line = raw.trim()
            if (line.isEmpty() || line.startsWith("#")) return@forEach
            val file = line.substringAfterLast('/').substringAfterLast('\\')
            val match = library.firstOrNull { track ->
                track.uri.toString() == line ||
                    (file.isNotBlank() && track.uri.toString().endsWith(file))
            }
            if (match != null && store.addToPlaylist(clean, match.id)) added++
        }
        _playlists.value = store.playlists()
        return added
    }
}
