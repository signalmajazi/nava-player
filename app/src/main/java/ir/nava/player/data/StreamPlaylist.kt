package ir.nava.player.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL

/**
 * Internet-radio links are often handed out as a small playlist file
 * (.pls / .xspf / .m3u) that points at the real stream. Nava fetches that
 * file and plays the first entry, so pasting a radio address just works.
 */
object StreamPlaylist {

    fun isPlaylistFile(url: String): Boolean {
        val path = url.substringBefore('?').substringBefore('#').lowercase()
        return path.endsWith(".pls") || path.endsWith(".xspf") || path.endsWith(".m3u")
    }

    /** Downloads [url] and returns the first stream address inside it. */
    suspend fun resolve(url: String): String? = withContext(Dispatchers.IO) {
        val body = runCatching {
            val connection = (URL(url).openConnection() as HttpURLConnection).apply {
                connectTimeout = 8_000
                readTimeout = 8_000
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", "AvaPlayer")
            }
            try {
                connection.inputStream.bufferedReader().use { it.readText() }
            } finally {
                connection.disconnect()
            }
        }.getOrNull() ?: return@withContext null

        parse(url, body)
    }

    /** Extracts the first entry from an already downloaded playlist body. */
    fun parse(sourceUrl: String, body: String): String? {
        val lower = sourceUrl.lowercase()
        val candidate = when {
            lower.contains(".pls") -> body.lineSequence()
                .map { it.trim() }
                .firstOrNull { it.startsWith("File", ignoreCase = true) && it.contains('=') }
                ?.substringAfter('=')?.trim()

            lower.contains(".xspf") -> Regex("<location>\\s*(.*?)\\s*</location>", RegexOption.DOT_MATCHES_ALL)
                .find(body)?.groupValues?.getOrNull(1)?.trim()

            else -> body.lineSequence()
                .map { it.trim() }
                .firstOrNull { it.isNotEmpty() && !it.startsWith("#") }
        } ?: return null

        val clean = candidate
            .replace("&amp;", "&")
            .removeSuffix("/")
            .trim()
        return if (clean.startsWith("http://") || clean.startsWith("https://")) clean else null
    }
}
