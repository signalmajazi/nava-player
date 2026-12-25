package ir.nava.player.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLDecoder

/**
 * Looks at a link before playing it. A direct audio/video file answers with
 * a media content type; an HLS/DASH stream answers with its playlist type;
 * an ordinary web page answers with text/html. Links are often shortened or
 * redirected and have no file extension, so checking the real answer makes
 * playback reliable instead of guessing from the address.
 *
 * Only the address the user typed is requested, with a one-byte range, and
 * nothing about it is stored or sent anywhere else.
 */
object LinkProbe {

    const val KIND_HTML = "html"
    const val KIND_ERROR = "error"

    data class Result(
        val kind: String,
        val finalUrl: String,
        val mime: String?,
        val title: String?,
        val sizeBytes: Long?,
        val httpCode: Int
    )

    private const val MAX_REDIRECTS = 5

    /** Returns null when the server could not be reached at all. */
    suspend fun probe(rawUrl: String): Result? = withContext(Dispatchers.IO) {
        var current = rawUrl
        for (hop in 0..MAX_REDIRECTS) {
            var connection: HttpURLConnection? = null
            try {
                connection = (URL(current).openConnection() as HttpURLConnection).apply {
                    instanceFollowRedirects = false
                    connectTimeout = 7_000
                    readTimeout = 7_000
                    requestMethod = "GET"
                    setRequestProperty("Range", "bytes=0-0")
                    setRequestProperty("Accept", "*/*")
                    setRequestProperty("User-Agent", "AvaPlayer")
                }
                val code = connection.responseCode
                if (code in 300..399) {
                    val location = connection.getHeaderField("Location")
                    if (location != null && hop < MAX_REDIRECTS) {
                        current = URL(URL(current), location).toString()
                        continue
                    }
                }
                val contentType = connection.contentType
                    ?.substringBefore(';')
                    ?.trim()
                    ?.lowercase()
                    .orEmpty()
                val finalUrl = connection.url?.toString() ?: current
                val disposition = connection.getHeaderField("Content-Disposition")
                // A range request answers 206 with "Content-Length: 1" and the
                // real file size in Content-Range: "bytes 0-0/123456".
                val totalFromRange = Regex("/\\s*(\\d+)\\s*$")
                    .find(connection.getHeaderField("Content-Range").orEmpty())
                    ?.groupValues?.getOrNull(1)?.toLongOrNull()
                val length = (totalFromRange ?: connection.contentLengthLong).takeIf { it > 0L }
                val kind = when {
                    code >= 400 -> KIND_ERROR
                    contentType.contains("text/html") || contentType.contains("xhtml") -> KIND_HTML
                    contentType.contains("mpegurl") || contentType.contains("m3u8") -> LinkEntry.KIND_HLS
                    contentType.contains("dash+xml") -> LinkEntry.KIND_DASH
                    contentType.startsWith("audio/") -> LinkEntry.KIND_AUDIO
                    contentType.startsWith("video/") -> LinkEntry.KIND_VIDEO
                    LinkEntry.hasKnownExtension(finalUrl) -> LinkEntry.detectKind(finalUrl)
                    else -> LinkEntry.KIND_VIDEO
                }
                return@withContext Result(
                    kind = kind,
                    finalUrl = finalUrl,
                    mime = mimeFor(contentType, finalUrl),
                    title = titleFrom(disposition, finalUrl),
                    sizeBytes = if (kind == LinkEntry.KIND_HLS || kind == LinkEntry.KIND_DASH) null else length,
                    httpCode = code
                )
            } catch (_: Exception) {
                return@withContext null
            } finally {
                connection?.disconnect()
            }
        }
        null
    }

    private fun mimeFor(contentType: String, finalUrl: String): String? {
        if (contentType.startsWith("audio/") || contentType.startsWith("video/")) {
            return contentType
        }
        val kind = when {
            contentType.contains("mpegurl") || contentType.contains("m3u8") -> LinkEntry.KIND_HLS
            contentType.contains("dash+xml") -> LinkEntry.KIND_DASH
            else -> LinkEntry.detectKind(finalUrl)
        }
        return when (kind) {
            LinkEntry.KIND_HLS -> "application/x-mpegURL"
            LinkEntry.KIND_DASH -> "application/dash+xml"
            else -> null
        }
    }

    private fun titleFrom(disposition: String?, finalUrl: String): String? {
        if (!disposition.isNullOrBlank()) {
            val star = Regex("filename\\*\\s*=\\s*([^']*)'[^']*'([^;]+)", RegexOption.IGNORE_CASE)
                .find(disposition)?.groupValues?.getOrNull(2)
            val plain = Regex("filename\\s*=\\s*\"?([^\";]+)\"?", RegexOption.IGNORE_CASE)
                .find(disposition)?.groupValues?.getOrNull(1)
            val raw = (star ?: plain)?.trim()?.trim('"')
            if (!raw.isNullOrBlank()) {
                val decoded = runCatching { URLDecoder.decode(raw, "UTF-8") }.getOrDefault(raw)
                if (decoded.isNotBlank()) return decoded
            }
        }
        return LinkEntry.titleFor(finalUrl).takeIf { it.isNotBlank() && it != finalUrl }
    }
}
