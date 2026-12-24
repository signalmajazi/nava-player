package ir.nava.player.playback

import android.content.Context
import android.media.audiofx.BassBoost
import android.media.audiofx.Equalizer
import android.media.audiofx.LoudnessEnhancer
import android.media.audiofx.Virtualizer
import androidx.media3.common.C
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.analytics.AnalyticsListener
import ir.nava.player.data.LibraryStore
import java.util.concurrent.CopyOnWriteArraySet

/**
 * Wraps the platform 10-band equalizer around the player's audio session.
 * Settings survive app restarts and are re-applied whenever the session changes.
 *
 * The panel can subscribe with [addListener] so it follows the playing song
 * and every change immediately, instead of polling.
 */
object EqualizerController {

    data class Band(val index: Short, val centerHz: Int, val level: Short)

    data class EqState(
        val available: Boolean = false,
        val enabled: Boolean = false,
        val presetIndex: Int = -1,
        val presetNames: List<String> = emptyList(),
        val bands: List<Band> = emptyList(),
        val minLevel: Short = -1500,
        val maxLevel: Short = 1500,
        val bassStrength: Short = 0,
        val virtualizerStrength: Short = 0,
        val loudnessGainMb: Int = 0,
        val bassSupported: Boolean = false,
        val virtualizerSupported: Boolean = false,
        val loudnessSupported: Boolean = false,
        val autoEnabled: Boolean = true,
        val autoGenre: String = "",
        val autoPresetName: String? = null,
        val customPresets: List<String> = emptyList(),
        val activeCustomIndex: Int = -1,
        val currentTrackId: Long? = null,
        val trackPresetIndex: Int? = null,
        val currentTrackTitle: String = ""
    )

    data class CustomPreset(val name: String, val bands: List<Pair<Short, Short>>)

    private var store: LibraryStore? = null
    private var equalizer: Equalizer? = null
    private var bassBoost: BassBoost? = null
    private var virtualizer: Virtualizer? = null
    private var loudness: LoudnessEnhancer? = null
    private var player: ExoPlayer? = null
    private var analyticsListener: AnalyticsListener? = null
    private var currentGenre: String? = null
    /** Track whose sound is playing now, used for the per-song preset. */
    private var currentTrack: Long? = null
    private var currentTitle: String = ""
    /** True once the user picked a preset or moved a band for the current track. */
    private var manualOverride = false

    private val listeners = CopyOnWriteArraySet<() -> Unit>()

    /** Registers a listener that is called after any change (song, preset, bands…). */
    fun addListener(listener: () -> Unit) {
        listeners.add(listener)
    }

    fun removeListener(listener: () -> Unit) {
        listeners.remove(listener)
    }

    private fun notifyChanged() {
        listeners.forEach { listener -> runCatching { listener() } }
    }

    fun init(context: Context) {
        store = LibraryStore(context.applicationContext)
    }

    fun attach(exoPlayer: ExoPlayer) {
        if (player === exoPlayer && equalizer != null) return
        detach()
        player = exoPlayer
        val listener = object : AnalyticsListener {
            override fun onAudioSessionIdChanged(
                eventTime: AnalyticsListener.EventTime,
                audioSessionId: Int
            ) {
                if (audioSessionId != C.AUDIO_SESSION_ID_UNSET && audioSessionId != 0) {
                    bind(audioSessionId)
                }
            }
        }
        analyticsListener = listener
        exoPlayer.addAnalyticsListener(listener)
        val session = exoPlayer.audioSessionId
        if (session != C.AUDIO_SESSION_ID_UNSET && session != 0) bind(session)
    }

    fun detach() {
        analyticsListener?.let { player?.removeAnalyticsListener(it) }
        analyticsListener = null
        player = null
        release()
        notifyChanged()
    }

    private fun bind(sessionId: Int) {
        release()
        runCatching {
            val eq = Equalizer(0, sessionId)
            equalizer = eq
            applyStored(eq)
            applyAutoPreset()
        }
        runCatching { bassBoost = BassBoost(0, sessionId).also { applyBass(it) } }
        runCatching { virtualizer = Virtualizer(0, sessionId).also { applyVirtualizer(it) } }
        runCatching { loudness = LoudnessEnhancer(sessionId).also { applyLoudness(it) } }
        notifyChanged()
    }

    private fun applyStored(eq: Equalizer) {
        val prefs = store ?: return
        runCatching {
            eq.enabled = false
            val preset = prefs.equalizerPreset
            if (preset >= 0 && preset < eq.numberOfPresets.toInt()) {
                eq.usePreset(preset.toShort())
            } else {
                prefs.equalizerBands.split(';').forEach { entry ->
                    val parts = entry.split(':')
                    if (parts.size == 2) {
                        val band = parts[0].toShortOrNull()
                        val level = parts[1].toShortOrNull()
                        if (band != null && level != null && band.toInt() < eq.numberOfBands.toInt()) {
                            eq.setBandLevel(band, level)
                        }
                    }
                }
            }
            eq.enabled = prefs.equalizerEnabled
        }
    }

    private fun applyBass(boost: BassBoost) {
        val prefs = store ?: return
        runCatching {
            boost.setStrength(prefs.bassStrength)
            boost.enabled = prefs.bassStrength > 0
        }
    }

    private fun applyVirtualizer(effect: Virtualizer) {
        val prefs = store ?: return
        runCatching {
            effect.setStrength(prefs.virtualizerStrength)
            effect.enabled = prefs.virtualizerStrength > 0
        }
    }

    private fun applyLoudness(enhancer: LoudnessEnhancer) {
        val prefs = store ?: return
        runCatching {
            enhancer.setTargetGain(prefs.loudnessGainMb)
            enhancer.enabled = prefs.loudnessGainMb > 0
        }
    }

    fun setBassStrength(value: Short) {
        store?.bassStrength = value
        bassBoost?.let { applyBass(it) }
        notifyChanged()
    }

    fun setVirtualizerStrength(value: Short) {
        store?.virtualizerStrength = value
        virtualizer?.let { applyVirtualizer(it) }
        notifyChanged()
    }

    fun setLoudnessGain(gainMb: Int) {
        store?.loudnessGainMb = gainMb
        loudness?.let { applyLoudness(it) }
        notifyChanged()
    }

    /** Puts the equalizer and every extra effect back to neutral. */
    fun resetAll() {
        val prefs = store
        runCatching {
            equalizer?.let { eq ->
                eq.enabled = false
                for (i in 0 until eq.numberOfBands.toInt()) {
                    eq.setBandLevel(i.toShort(), 0)
                }
            }
        }
        manualOverride = true
        prefs?.equalizerBands = ""
        prefs?.equalizerPreset = -1
        prefs?.equalizerCustomActive = -1
        setBassStrength(0)
        setVirtualizerStrength(0)
        setLoudnessGain(0)
        notifyChanged()
    }

    private fun release() {
        runCatching { equalizer?.release() }
        runCatching { bassBoost?.release() }
        runCatching { virtualizer?.release() }
        runCatching { loudness?.release() }
        equalizer = null
        bassBoost = null
        virtualizer = null
        loudness = null
    }

    fun setEnabled(enabled: Boolean) {
        store?.equalizerEnabled = enabled
        runCatching { equalizer?.enabled = enabled }
        notifyChanged()
    }

    fun setPreset(index: Int) {
        val prefs = store ?: return
        val eq = equalizer ?: return
        runCatching {
            manualOverride = true
            prefs.equalizerPreset = index
            prefs.equalizerCustomActive = -1
            eq.usePreset(index.toShort())
            persistBands(eq)
            enableWithChange()
        }
        notifyChanged()
    }

    fun setBandLevel(bandIndex: Short, level: Short) {
        val prefs = store ?: return
        val eq = equalizer ?: return
        runCatching {
            manualOverride = true
            eq.setBandLevel(bandIndex, level)
            prefs.equalizerPreset = -1
            prefs.equalizerCustomActive = -1
            persistBands(eq)
            enableWithChange()
        }
        notifyChanged()
    }

    /** Touching a preset or a band turns the equalizer on so the change is heard. */
    private fun enableWithChange() {
        val prefs = store ?: return
        if (!prefs.equalizerEnabled) {
            prefs.equalizerEnabled = true
            runCatching { equalizer?.enabled = true }
        }
    }

    private fun persistBands(eq: Equalizer) {
        val prefs = store ?: return
        val text = (0 until eq.numberOfBands.toInt()).joinToString(";") { i ->
            val band = i.toShort()
            "$band:${eq.getBandLevel(band)}"
        }
        prefs.equalizerBands = text
    }

    /* ---------------- automatic preset per song ---------------- */

    /**
     * Called whenever the playing track changes. The genre comes from the
     * track tags; when automatic mode is on the matching preset is selected.
     * A manual pick stays until the next track starts.
     */
    fun onTrackChanged(genre: String?, trackId: Long? = null, title: String? = null) {
        currentGenre = genre?.trim()?.takeIf { it.isNotEmpty() }
        currentTrack = trackId
        currentTitle = title.orEmpty()
        manualOverride = false
        // A preset saved for this exact song wins over the genre preset.
        val perTrack = trackId?.let { store?.trackEqPreset(it) }
        val eq = equalizer
        if (perTrack != null && eq != null) {
            runCatching {
                if (perTrack in 0 until eq.numberOfPresets.toInt()) {
                    applyTrackPreset(eq, perTrack)
                    notifyChanged()
                    return
                }
            }
        }
        applyAutoPreset()
        notifyChanged()
    }

    private fun applyTrackPreset(eq: Equalizer, index: Int) {
        val prefs = store ?: return
        runCatching {
            manualOverride = true
            prefs.equalizerPreset = index
            prefs.equalizerCustomActive = -1
            eq.usePreset(index.toShort())
            persistBands(eq)
        }
    }

    /** Saves (or clears, with null) the preset remembered for one song. */
    fun setTrackPreset(trackId: Long, presetIndex: Int?) {
        val prefs = store ?: return
        prefs.setTrackEqPreset(trackId, presetIndex)
        // Apply right away when that song is the one playing.
        if (trackId == currentTrack) {
            val eq = equalizer
            if (presetIndex != null && eq != null &&
                presetIndex in 0 until eq.numberOfPresets.toInt()
            ) {
                applyTrackPreset(eq, presetIndex)
            } else if (presetIndex == null) {
                manualOverride = false
                applyAutoPreset()
            }
        }
        notifyChanged()
    }

    fun setAutoPresetEnabled(enabled: Boolean) {
        store?.equalizerAutoPreset = enabled
        if (enabled) {
            manualOverride = false
            applyAutoPreset()
        }
        notifyChanged()
    }

    private fun applyAutoPreset() {
        val prefs = store ?: return
        if (!prefs.equalizerAutoPreset) return
        if (manualOverride) return
        val eq = equalizer ?: return
        runCatching {
            val names = (0 until eq.numberOfPresets.toInt()).map { i ->
                persianPreset(eq.getPresetName(i.toShort()))
            }
            val index = presetIndexForGenre(currentGenre, names)
            if (index >= 0) {
                prefs.equalizerPreset = index
                prefs.equalizerCustomActive = -1
                eq.usePreset(index.toShort())
                persistBands(eq)
            }
        }
    }

    /** Maps a genre tag to one of the equalizer's own presets. */
    private fun presetIndexForGenre(genre: String?, names: List<String>): Int {
        if (names.isEmpty()) return -1
        val g = genre?.lowercase()?.trim().orEmpty()
        val wanted = when {
            g.isEmpty() -> null
            listOf("metal", "متال", "heavy").any { g.contains(it) } -> "متال"
            listOf("hip-hop", "hip hop", "hiphop", "rap", "رپ", "هیپ").any { g.contains(it) } -> "هیپ‌هاپ"
            listOf("rock", "راک").any { g.contains(it) } -> "راک"
            listOf("pop", "پاپ").any { g.contains(it) } -> "پاپ"
            listOf("jazz", "جاز").any { g.contains(it) } -> "جاز"
            listOf("classical", "کلاسیک").any { g.contains(it) } -> "کلاسیک"
            listOf("dance", "electronic", "edm", "techno", "house", "دنس", "الکترونیک").any { g.contains(it) } -> "دنس"
            listOf("folk", "traditional", "persian", "iranian", "سنتی", "فولک", "ایرانی").any { g.contains(it) } -> "فولک"
            listOf("vocal", "آواز", "وکال").any { g.contains(it) } -> "وکال"
            listOf("bass", "dubstep", "trap", "بیس").any { g.contains(it) } -> "بیس‌بوست"
            listOf("treble", "تربل").any { g.contains(it) } -> "تربل‌بوست"
            else -> null
        }
        val target = wanted ?: "عادی"
        names.indexOf(target).let { if (it >= 0) return it }
        return names.indexOf("تخت")
    }

    /* ---------------- user-made presets ---------------- */

    fun customPresets(): List<CustomPreset> {
        val raw = store?.equalizerCustomPresets.orEmpty()
        if (raw.isBlank()) return emptyList()
        return raw.split('\n').mapNotNull { line ->
            val sep = line.indexOf('|')
            if (sep <= 0) return@mapNotNull null
            val name = line.substring(0, sep).trim()
            if (name.isEmpty()) return@mapNotNull null
            val bands = line.substring(sep + 1).split(';').mapNotNull { entry ->
                val parts = entry.split(':')
                if (parts.size != 2) return@mapNotNull null
                val band = parts[0].toShortOrNull()
                val level = parts[1].toShortOrNull()
                if (band == null || level == null) null else band to level
            }
            CustomPreset(name, bands)
        }
    }

    private fun encodeCustom(presets: List<CustomPreset>): String = presets.joinToString("\n") { p ->
        p.name + "|" + p.bands.joinToString(";") { "${it.first}:${it.second}" }
    }

    /** Saves the current band levels under [rawName]; returns true on success. */
    fun saveCustomPreset(rawName: String): Boolean {
        val eq = equalizer ?: return false
        val prefs = store ?: return false
        val name = rawName.trim()
            .replace("|", " ")
            .replace("\n", " ")
            .take(24)
        if (name.isEmpty()) return false
        val bands = runCatching {
            (0 until eq.numberOfBands.toInt()).map { i ->
                val band = i.toShort()
                band to eq.getBandLevel(band)
            }
        }.getOrNull() ?: return false
        val others = customPresets().filterNot { it.name == name }
        val list = others + CustomPreset(name, bands)
        manualOverride = true
        prefs.equalizerCustomPresets = encodeCustom(list)
        prefs.equalizerPreset = -1
        prefs.equalizerCustomActive = list.indexOfFirst { it.name == name }
        notifyChanged()
        return true
    }

    fun applyCustomPreset(index: Int) {
        val prefs = store ?: return
        val eq = equalizer ?: return
        val preset = customPresets().getOrNull(index) ?: return
        runCatching {
            manualOverride = true
            val bandCount = eq.numberOfBands.toInt()
            preset.bands.forEach { (band, level) ->
                if (band.toInt() in 0 until bandCount) eq.setBandLevel(band, level)
            }
            prefs.equalizerPreset = -1
            prefs.equalizerCustomActive = index
            persistBands(eq)
            enableWithChange()
        }
        notifyChanged()
    }

    fun deleteCustomPreset(index: Int) {
        val prefs = store ?: return
        val list = customPresets().toMutableList()
        if (index !in list.indices) return
        list.removeAt(index)
        prefs.equalizerCustomPresets = encodeCustom(list)
        val active = prefs.equalizerCustomActive
        prefs.equalizerCustomActive = when {
            active == index -> -1
            active > index -> active - 1
            else -> active
        }
        notifyChanged()
    }

    fun snapshot(): EqState {
        val eq = equalizer
        val prefs = store
        val customNames = customPresets().map { it.name }
        if (eq == null) {
            return EqState(
                available = false,
                enabled = prefs?.equalizerEnabled ?: false,
                bassStrength = prefs?.bassStrength ?: 0,
                virtualizerStrength = prefs?.virtualizerStrength ?: 0,
                loudnessGainMb = prefs?.loudnessGainMb ?: 0,
                autoEnabled = prefs?.equalizerAutoPreset ?: true,
                autoGenre = currentGenre.orEmpty(),
                customPresets = customNames,
                activeCustomIndex = prefs?.equalizerCustomActive ?: -1,
                currentTrackId = currentTrack,
                trackPresetIndex = currentTrack?.let { prefs?.trackEqPreset(it) },
                currentTrackTitle = currentTitle
            )
        }
        return runCatching {
            val range = eq.bandLevelRange
            val bands = (0 until eq.numberOfBands.toInt()).map { i ->
                val band = i.toShort()
                Band(
                    index = band,
                    centerHz = eq.getCenterFreq(band) / 1000,
                    level = eq.getBandLevel(band)
                )
            }
            val presets = (0 until eq.numberOfPresets.toInt()).map { i ->
                persianPreset(eq.getPresetName(i.toShort()))
            }
            val autoEnabled = prefs?.equalizerAutoPreset ?: true
            val autoIndex = if (autoEnabled) presetIndexForGenre(currentGenre, presets) else -1
            EqState(
                available = true,
                enabled = eq.enabled,
                presetIndex = prefs?.equalizerPreset ?: -1,
                presetNames = presets,
                bands = bands,
                minLevel = range[0],
                maxLevel = range[1],
                bassStrength = prefs?.bassStrength ?: 0,
                virtualizerStrength = prefs?.virtualizerStrength ?: 0,
                loudnessGainMb = prefs?.loudnessGainMb ?: 0,
                bassSupported = bassBoost != null,
                virtualizerSupported = virtualizer != null,
                loudnessSupported = loudness != null,
                autoEnabled = autoEnabled,
                autoGenre = currentGenre.orEmpty(),
                autoPresetName = if (autoIndex >= 0) presets.getOrNull(autoIndex) else null,
                customPresets = customNames,
                activeCustomIndex = prefs?.equalizerCustomActive ?: -1,
                currentTrackId = currentTrack,
                trackPresetIndex = currentTrack?.let { prefs?.trackEqPreset(it) },
                currentTrackTitle = currentTitle
            )
        }.getOrElse { EqState(available = false, enabled = prefs?.equalizerEnabled ?: false) }
    }

    private fun persianPreset(raw: String): String = when (raw.lowercase()) {
        "normal" -> "عادی"
        "classical" -> "کلاسیک"
        "dance" -> "دنس"
        "flat" -> "تخت"
        "folk" -> "فولک"
        "heavy metal" -> "متال"
        "hip hop" -> "هیپ‌هاپ"
        "jazz" -> "جاز"
        "pop" -> "پاپ"
        "rock" -> "راک"
        "vocal" -> "وکال"
        "bass boost" -> "بیس‌بوست"
        "treble boost" -> "تربل‌بوست"
        else -> raw
    }
}
