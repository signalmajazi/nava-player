package ir.nava.player.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * Finds subtitles on SubSource and SubDL using the keys the user pasted in
 * settings. Downloads go straight into the subtitle cache, so the player can
 * load them the same way it loads a file the user picked.
 */
object OnlineSubtitles {

    data class Result(
        val provider: String,
        val title: String,
        val language: String,
        val downloadUrl: String,
        val fileName: String
    )

    class SubtitleException(message: String) : Exception(message)

    /** Searches every enabled provider that has a key. */
    suspend fun search(
        context: Context,
        query: String,
        language: String
    ): List<Result> = withContext(Dispatchers.IO) {
        val store = LibraryStore(context)
        val out = ArrayList<Result>()
        if (query.isBlank()) return@withContext out

        if (store.subsourceEnabled && store.subsourceKey.isNotBlank()) {
            runCatching {
                out += searchSubSource(store.subsourceKey, query, language)
            }
        }
        if (store.subdlEnabled && store.subdlKey.isNotBlank()) {
            runCatching {
                out += searchSubDl(store.subdlKey, query, language)
            }
        }
        out
    }

    /** Downloads [result] into the cache and returns the local file. */
    suspend fun download(context: Context, result: Result): File = withContext(Dispatchers.IO) {
        val bytes = getBytes(result.downloadUrl, result.provider)
        if (bytes.isEmpty()) throw SubtitleException("زیرنویس خالی بود.")
        val dir = File(context.cacheDir, "subtitles").apply { mkdirs() }
        val safeName = result.fileName
            .replace(Regex("[^A-Za-z0-9._-]"), "_")
            .ifBlank { "online.srt" }
        val target = File(dir, "online_${System.currentTimeMillis()}_$safeName")
        target.writeBytes(bytes)
        target
    }

    /* ---------------- providers ---------------- */

    private fun searchSubSource(key: String, query: String, language: String): List<Result> {
        val encoded = URLEncoder.encode(query, "UTF-8")
        val body = getJson(
            "https://api.subsource.net/api/v1/subtitles?query=$encoded&language=$language",
            mapOf("X-API-Key" to key)
        ) ?: return emptyList()
        val data = body.optJSONArray("data") ?: return emptyList()
        val out = ArrayList<Result>()
        for (i in 0 until data.length()) {
            val item = data.optJSONObject(i) ?: continue
            val url = item.optString("downloadUrl").ifBlank {
                item.optString("url")
            }
            if (url.isBlank()) continue
            out += Result(
                provider = "SubSource",
                title = item.optString("title").ifBlank { query },
                language = item.optString("language", language),
                downloadUrl = url,
                fileName = item.optString("fileName").ifBlank { "subsource.srt" }
            )
        }
        return out
    }

    private fun searchSubDl(key: String, query: String, language: String): List<Result> {
        val encoded = URLEncoder.encode(query, "UTF-8")
        val body = getJson(
            "https://api.subdl.com/api/v1/subtitles?api_key=$key&film_name=$encoded&languages=$language",
            emptyMap()
        ) ?: return emptyList()
        val subtitles = body.optJSONArray("subtitles") ?: return emptyList()
        val out = ArrayList<Result>()
        for (i in 0 until subtitles.length()) {
            val item = subtitles.optJSONObject(i) ?: continue
            val path = item.optString("url")
            if (path.isBlank()) continue
            val full = if (path.startsWith("http")) path else "https://dl.subdl.com$path"
            out += Result(
                provider = "SubDL",
                title = item.optString("name").ifBlank { query },
                language = item.optString("language", language),
                downloadUrl = full,
                fileName = item.optString("name").ifBlank { "subdl.srt" } + ".srt"
            )
        }
        return out
    }

    /* ---------------- transport ---------------- */

    private fun getJson(url: String, headers: Map<String, String>): JSONObject? {
        val connection = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 15_000
            readTimeout = 20_000
            setRequestProperty("User-Agent", "AvaPlayer")
            headers.forEach { (name, value) -> setRequestProperty(name, value) }
        }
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

    private fun getBytes(url: String, provider: String): ByteArray {
        val connection = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15_000
            readTimeout = 30_000
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", "AvaPlayer")
        }
        return try {
            if (connection.responseCode !in 200..299) {
                throw SubtitleException("دانلود زیرنویس $provider ناموفق بود.")
            }
            connection.inputStream.use { it.readBytes() }
        } finally {
            connection.disconnect()
        }
    }
}
