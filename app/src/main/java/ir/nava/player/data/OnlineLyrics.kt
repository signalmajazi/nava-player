package ir.nava.player.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import kotlin.math.abs

/**
 * Finds lyrics online on LRCLIB (lrclib.net), a free and open lyrics
 * database that needs no key or account. Synced (LRC) lyrics are preferred
 * so the line highlight in the player keeps working; plain text is used
 * when no synced version exists.
 */
object OnlineLyrics {

    data class Result(val text: String, val synced: Boolean, val source: String = "LRCLIB")

    suspend fun fetch(
        title: String,
        artist: String,
        album: String = "",
        durationMs: Long = 0L
    ): Result? = withContext(Dispatchers.IO) {
        val cleanTitle = cleanTitle(title)
        if (cleanTitle.isBlank()) return@withContext null
        val cleanArtist = cleanArtist(artist)

        val queries = buildList {
            if (cleanArtist.isNotBlank()) {
                add("track_name=${enc(cleanTitle)}&artist_name=${enc(cleanArtist)}")
            }
            add("q=${enc(listOf(cleanTitle, cleanArtist).filter { it.isNotBlank() }.joinToString(" "))}")
            if (album.isNotBlank()) {
                add("q=${enc(listOf(cleanTitle, cleanArtist, album).filter { it.isNotBlank() }.joinToString(" "))}")
            }
        }
        for (query in queries) {
            val array = getArray("https://lrclib.net/api/search?$query") ?: continue
            pick(array, durationMs)?.let { return@withContext it }
        }

        // Last try: exact signature lookup with the song length.
        if (cleanArtist.isNotBlank() && durationMs > 0L) {
            val seconds = (durationMs / 1000L).toString()
            val url = "https://lrclib.net/api/get?track_name=${enc(cleanTitle)}" +
                "&artist_name=${enc(cleanArtist)}&duration=$seconds"
            getObject(url)?.let { obj ->
                fromObject(obj)?.let { return@withContext it }
            }
        }
        null
    }

    private fun pick(array: JSONArray, durationMs: Long): Result? {
        var bestSynced: JSONObject? = null
        var bestSyncedDelta = Long.MAX_VALUE
        var bestPlain: JSONObject? = null
        var bestPlainDelta = Long.MAX_VALUE
        for (i in 0 until array.length()) {
            val obj = array.optJSONObject(i) ?: continue
            val synced = obj.optString("syncedLyrics").trim()
            val plain = obj.optString("plainLyrics").trim()
            val duration = (obj.optDouble("duration", 0.0) * 1000.0).toLong()
            val delta = if (durationMs > 0L && duration > 0L) abs(duration - durationMs) else 0L
            if (synced.isNotEmpty() && delta < bestSyncedDelta) {
                bestSynced = obj
                bestSyncedDelta = delta
            } else if (synced.isNotEmpty() && delta == bestSyncedDelta && bestSynced == null) {
                bestSynced = obj
            }
            if (plain.isNotEmpty() && delta < bestPlainDelta) {
                bestPlain = obj
                bestPlainDelta = delta
            }
        }
        // A synced pair whose length is far off is probably another song.
        val syncedOk = bestSynced?.takeIf {
            durationMs <= 0L || abs((it.optDouble("duration", 0.0) * 1000.0).toLong() - durationMs) <= 12_000L
        }
        return syncedOk?.let { fromObject(it) } ?: bestPlain?.let { fromObject(it) }
    }

    private fun fromObject(obj: JSONObject): Result? {
        val synced = obj.optString("syncedLyrics").trim()
        if (synced.isNotEmpty()) return Result(synced, true)
        val plain = obj.optString("plainLyrics").trim()
        if (plain.isNotEmpty()) return Result(plain, false)
        return null
    }

    private fun cleanTitle(raw: String): String =
        raw.replace(Regex("""\.(mp3|m4a|ogg|opus|flac|wav|aac|wma)$""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""\s+"""), " ")
            .trim()

    private fun cleanArtist(raw: String): String {
        val value = raw.replace(Regex("""\s+"""), " ").trim()
        val unknown = listOf("unknown", "unknown artist", "<unknown>", "خواننده ناشناس", "نامشخص", "ناشناس")
        return if (value.isBlank() || unknown.any { it.equals(value, ignoreCase = true) }) "" else value
    }

    private fun enc(value: String): String = URLEncoder.encode(value, "UTF-8")

    private fun open(url: String): HttpURLConnection =
        (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 15_000
            readTimeout = 20_000
            setRequestProperty("User-Agent", "AVA Player (https://ava.signalmajazi.ir)")
            setRequestProperty("Accept", "application/json")
        }

    private fun getArray(url: String): JSONArray? {
        val connection = open(url)
        return try {
            if (connection.responseCode !in 200..299) return null
            val text = connection.inputStream.bufferedReader().use { it.readText() }
            runCatching { JSONArray(text) }.getOrNull()
        } catch (_: Exception) {
            null
        } finally {
            connection.disconnect()
        }
    }

    private fun getObject(url: String): JSONObject? {
        val connection = open(url)
        return try {
            if (connection.responseCode !in 200..299) return null
            val text = connection.inputStream.bufferedReader().use { it.readText() }
            runCatching { JSONObject(text) }.getOrNull()
        } catch (_: Exception) {
            null
        } finally {
            connection.disconnect()
        }
    }
}
