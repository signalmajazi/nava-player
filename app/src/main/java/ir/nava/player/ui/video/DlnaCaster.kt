package ir.nava.player.ui.video

import android.content.Context
import android.net.Uri
import android.net.wifi.WifiManager
import android.provider.OpenableColumns
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.io.InputStream
import java.io.OutputStream
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.HttpURLConnection
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketTimeoutException
import java.net.URI
import java.net.URL

/**
 * Sends the video to a smart TV on the same Wi-Fi without any cloud service.
 *
 * 1. TVs and media boxes that speak DLNA/UPnP answer a local SSDP search.
 * 2. The phone opens a small HTTP server on the local network for this one
 *    file (with byte-range support, so seeking works on the TV).
 * 3. The phone tells the TV's AVTransport service to play that address.
 *
 * Everything stays inside the home network; nothing is uploaded anywhere.
 * For TV models that do not speak DLNA, Android's own "Cast screen / Smart
 * View" entry is offered separately.
 */
internal data class DlnaDevice(
    val name: String,
    val controlUrl: String
)

internal object DlnaCaster {

    private const val AVT_SERVICE = "urn:schemas-upnp-org:service:AVTransport:1"

    /** Finds DLNA media renderers (smart TVs, media boxes) on the local network. */
    suspend fun discover(context: Context, timeoutMs: Long = 4_000L): List<DlnaDevice> =
        withContext(Dispatchers.IO) {
            val wifi = context.applicationContext
                .getSystemService(Context.WIFI_SERVICE) as? WifiManager
            var lock: WifiManager.MulticastLock? = null
            try {
                lock = wifi?.createMulticastLock("nava-dlna")?.apply {
                    setReferenceCounted(false)
                    runCatching { acquire() }
                }
            } catch (_: Throwable) {
                lock = null
            }
            val socket = try {
                DatagramSocket()
            } catch (_: Throwable) {
                runCatching { lock?.release() }
                return@withContext emptyList()
            }
            try {
                socket.soTimeout = 900
                val message = "M-SEARCH * HTTP/1.1\r\n" +
                    "HOST: 239.255.255.250:1900\r\n" +
                    "MAN: \"ssdp:discover\"\r\n" +
                    "MX: 2\r\n" +
                    "ST: urn:schemas-upnp-org:device:MediaRenderer:1\r\n\r\n"
                val data = message.toByteArray(Charsets.UTF_8)
                val group = InetAddress.getByName("239.255.255.250")
                repeat(2) {
                    runCatching { socket.send(DatagramPacket(data, data.size, group, 1900)) }
                }
                val locations = LinkedHashSet<String>()
                val deadline = System.currentTimeMillis() + timeoutMs
                val buffer = ByteArray(2048)
                while (System.currentTimeMillis() < deadline) {
                    try {
                        val response = DatagramPacket(buffer, buffer.size)
                        socket.receive(response)
                        val text = String(response.data, 0, response.length, Charsets.UTF_8)
                        val location = text.lineSequence()
                            .firstOrNull { it.startsWith("LOCATION:", ignoreCase = true) }
                            ?.substringAfter(':')
                            ?.trim()
                        if (!location.isNullOrBlank() && location.startsWith("http")) {
                            locations.add(location)
                        }
                    } catch (_: SocketTimeoutException) {
                        // keep listening until the deadline
                    } catch (_: Throwable) {
                        break
                    }
                }
                locations.mapNotNull { describe(it) }
                    .distinctBy { it.controlUrl }
                    .take(12)
            } finally {
                runCatching { socket.close() }
                runCatching { lock?.release() }
            }
        }

    private fun describe(location: String): DlnaDevice? = runCatching {
        val xml = httpGet(location)
        val name = Regex("<friendlyName>(.*?)</friendlyName>", RegexOption.DOT_MATCHES_ALL)
            .find(xml)?.groupValues?.get(1)?.let { unescape(it).trim() }?.takeIf { it.isNotEmpty() }
            ?: "تلویزیون"
        val avtBlock = Regex("<service>(.*?)</service>", RegexOption.DOT_MATCHES_ALL)
            .findAll(xml)
            .map { it.groupValues[1] }
            .firstOrNull { it.contains("AVTransport") }
            ?: return@runCatching null
        val control = Regex("<controlURL>(.*?)</controlURL>", RegexOption.DOT_MATCHES_ALL)
            .find(avtBlock)?.groupValues?.get(1)?.let { unescape(it).trim() }
            ?.takeIf { it.isNotEmpty() }
            ?: return@runCatching null
        val resolved = URI(location).resolve(control).toString()
        DlnaDevice(name, resolved)
    }.getOrNull()

    private fun httpGet(url: String): String {
        val connection = URL(url).openConnection() as HttpURLConnection
        connection.connectTimeout = 2_500
        connection.readTimeout = 2_500
        connection.requestMethod = "GET"
        return connection.inputStream.use { it.readBytes().toString(Charsets.UTF_8) }
    }

    /** Starts playback of [mediaUrl] on [device]. */
    suspend fun play(device: DlnaDevice, mediaUrl: String, title: String): Boolean =
        withContext(Dispatchers.IO) {
            val safeTitle = xmlEscape(title.ifBlank { "Ava" })
            val safeUrl = xmlEscape(mediaUrl)
            val didl = "<DIDL-Lite xmlns=\"urn:schemas-upnp-org:metadata-1-0/DIDL-Lite/\" " +
                "xmlns:dc=\"http://purl.org/dc/elements/1.1/\" " +
                "xmlns:upnp=\"urn:schemas-upnp-org:metadata-1-0/upnp/\">" +
                "<item id=\"0\" parentID=\"-1\" restricted=\"1\">" +
                "<dc:title>$safeTitle</dc:title>" +
                "<upnp:class>object.item.videoItem</upnp:class>" +
                "<res protocolInfo=\"http-get:*:video/mp4:*\">$safeUrl</res>" +
                "</item></DIDL-Lite>"
            val setUri = soap(
                device.controlUrl,
                "SetAVTransportURI",
                "<InstanceID>0</InstanceID>" +
                    "<CurrentURI>$safeUrl</CurrentURI>" +
                    "<CurrentURIMetaData>${xmlEscape(didl)}</CurrentURIMetaData>"
            )
            if (!setUri) return@withContext false
            soap(
                device.controlUrl,
                "Play",
                "<InstanceID>0</InstanceID><Speed>1</Speed>"
            )
        }

    suspend fun stop(device: DlnaDevice): Boolean = withContext(Dispatchers.IO) {
        soap(device.controlUrl, "Stop", "<InstanceID>0</InstanceID>")
    }

    private fun soap(controlUrl: String, action: String, body: String): Boolean = runCatching {
        val envelope = "<?xml version=\"1.0\" encoding=\"utf-8\"?>" +
            "<s:Envelope xmlns:s=\"http://schemas.xmlsoap.org/soap/envelope/\" " +
            "s:encodingStyle=\"http://schemas.xmlsoap.org/soap/encoding/\">" +
            "<s:Body><u:$action xmlns:u=\"$AVT_SERVICE\">$body</u:$action></s:Body></s:Envelope>"
        val connection = URL(controlUrl).openConnection() as HttpURLConnection
        connection.connectTimeout = 4_000
        connection.readTimeout = 4_000
        connection.requestMethod = "POST"
        connection.doOutput = true
        connection.setRequestProperty("Content-Type", "text/xml; charset=\"utf-8\"")
        connection.setRequestProperty("SOAPACTION", "\"$AVT_SERVICE#$action\"")
        val bytes = envelope.toByteArray(Charsets.UTF_8)
        connection.setFixedLengthStreamingMode(bytes.size)
        connection.outputStream.use { it.write(bytes) }
        val code = connection.responseCode
        runCatching { connection.errorStream?.close() }
        code in 200..299
    }.getOrDefault(false)

    private fun xmlEscape(text: String): String = text
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
        .replace("'", "&apos;")

    private fun unescape(text: String): String = text
        .replace("&amp;", "&")
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace("&quot;", "\"")
        .replace("&apos;", "'")
}

/** The phone's Wi-Fi address, so the TV can reach the local stream server. */
internal fun localWifiAddress(): String? = runCatching {
    val interfaces = NetworkInterface.getNetworkInterfaces()
    var fallback: String? = null
    while (interfaces.hasMoreElements()) {
        val iface = interfaces.nextElement()
        if (!iface.isUp || iface.isLoopback) continue
        for (address in iface.inetAddresses) {
            if (address is Inet4Address && !address.isLoopbackAddress && address.isSiteLocalAddress) {
                val ip = address.hostAddress ?: continue
                val name = iface.name.lowercase()
                if (name.startsWith("wlan") || name.startsWith("wifi") || name.startsWith("ap") ||
                    name.startsWith("eth")
                ) {
                    return@runCatching ip
                }
                if (fallback == null) fallback = ip
            }
        }
    }
    fallback
}.getOrNull()

/**
 * Tiny HTTP server that serves the single video being cast, with byte ranges
 * so the TV can seek. It only listens on the local network while casting.
 */
internal class LocalMediaServer(
    private val context: Context,
    private val uri: Uri
) {
    private var serverSocket: ServerSocket? = null
    private var worker: Thread? = null
    @Volatile
    private var running = false
    var port: Int = 0
        private set

    fun start(): Int? {
        if (running && port > 0) return port
        val socket = runCatching { ServerSocket() }.getOrNull() ?: return null
        runCatching { socket.reuseAddress = true }
        runCatching { socket.bind(InetSocketAddress("0.0.0.0", 0)) }.onFailure {
            runCatching { socket.close() }
            return null
        }
        serverSocket = socket
        port = socket.localPort
        running = true
        worker = Thread({ acceptLoop(socket) }, "nava-cast-http").apply {
            isDaemon = true
            start()
        }
        return port
    }

    fun stop() {
        running = false
        runCatching { serverSocket?.close() }
        serverSocket = null
        port = 0
    }

    private fun acceptLoop(socket: ServerSocket) {
        while (running) {
            val client = runCatching { socket.accept() }.getOrNull() ?: break
            runCatching { client.soTimeout = 8_000 }
            runCatching { handle(client) }
            runCatching { client.close() }
        }
    }

    private fun handle(client: Socket) {
        val input = BufferedInputStream(client.getInputStream())
        val headerBytes = ArrayList<Byte>()
        var matched = 0
        // Read the request head until the blank line.
        while (headerBytes.size < 16_384) {
            val b = input.read()
            if (b < 0) break
            headerBytes.add(b.toByte())
            matched = when {
                (matched == 0 || matched == 2) && b == '\r'.code -> matched + 1
                (matched == 1 || matched == 3) && b == '\n'.code -> matched + 1
                else -> if (b == '\r'.code) 1 else 0
            }
            if (matched == 4) break
        }
        val head = String(headerBytes.toByteArray(), Charsets.ISO_8859_1)
        val lines = head.split("\r\n")
        val requestLine = lines.firstOrNull().orEmpty()
        val isHead = requestLine.startsWith("HEAD ", ignoreCase = true)
        val path = requestLine.split(' ').getOrNull(1).orEmpty()
        if (path.isNotEmpty() && path != "/" && path != "/video") {
            writeResponseHead(client.getOutputStream(), "HTTP/1.1 404 Not Found", emptyList(), 0)
            return
        }
        val rangeHeader = lines.firstOrNull { it.startsWith("Range:", ignoreCase = true) }
            ?.substringAfter(':')?.trim()
        val total = contentSize()
        val mime = runCatching { context.contentResolver.getType(uri) }.getOrNull() ?: "video/mp4"

        var start = 0L
        var end = if (total > 0) total - 1 else -1L
        var partial = false
        if (rangeHeader != null && total > 0) {
            val spec = rangeHeader.removePrefix("bytes=").substringBefore(',').trim()
            val parts = spec.split('-')
            val first = parts.getOrNull(0)?.toLongOrNull()
            val second = parts.getOrNull(1)?.toLongOrNull()
            if (first != null) {
                start = first.coerceIn(0L, total - 1)
                if (second != null) end = second.coerceIn(start, total - 1)
                partial = true
            } else if (second != null) {
                // Suffix range: last N bytes.
                start = (total - second).coerceIn(0L, total - 1)
                partial = true
            }
        }
        val length = if (end >= start) end - start + 1 else -1L
        val headers = ArrayList<Pair<String, String>>().apply {
            add("Content-Type" to mime)
            add("Accept-Ranges" to "bytes")
            add("Connection" to "close")
            add("Access-Control-Allow-Origin" to "*")
            if (total > 0) add("Content-Length" to length.toString())
            if (partial) add("Content-Range" to "bytes $start-$end/$total")
        }
        val out = client.getOutputStream()
        val status = if (partial) "HTTP/1.1 206 Partial Content" else "HTTP/1.1 200 OK"
        writeResponseHead(out, status, headers, null)
        if (isHead) return
        val stream = runCatching { context.contentResolver.openInputStream(uri) }.getOrNull() ?: return
        stream.use { copyRange(it, out, start, length) }
    }

    private fun writeResponseHead(
        out: OutputStream,
        status: String,
        headers: List<Pair<String, String>>,
        ignored: Long?
    ) {
        val builder = StringBuilder()
        builder.append(status).append("\r\n")
        headers.forEach { (k, v) -> builder.append(k).append(": ").append(v).append("\r\n") }
        builder.append("\r\n")
        out.write(builder.toString().toByteArray(Charsets.ISO_8859_1))
        out.flush()
    }

    private fun copyRange(stream: InputStream, out: OutputStream, start: Long, length: Long) {
        var skipped = 0L
        while (skipped < start) {
            val n = stream.skip(start - skipped)
            if (n <= 0) break
            skipped += n
        }
        val buffer = ByteArray(64 * 1024)
        var remaining = length
        while (true) {
            val want = if (remaining >= 0) minOf(buffer.size.toLong(), remaining).toInt()
            else buffer.size
            if (want <= 0) break
            val read = runCatching { stream.read(buffer, 0, want) }.getOrDefault(-1)
            if (read <= 0) break
            out.write(buffer, 0, read)
            if (remaining >= 0) remaining -= read
        }
        runCatching { out.flush() }
    }

    private fun contentSize(): Long {
        val resolver = context.contentResolver
        // Content URIs expose their size through OpenableColumns.
        runCatching {
            resolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val index = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (index >= 0 && !cursor.isNull(index)) {
                        val size = cursor.getLong(index)
                        if (size > 0) return size
                    }
                }
            }
        }
        if (uri.scheme == "file") {
            runCatching {
                val length = uri.path?.let { java.io.File(it).length() } ?: 0L
                if (length > 0) return length
            }
        }
        runCatching {
            resolver.openAssetFileDescriptor(uri, "r")?.use { fd ->
                if (fd.length > 0) return fd.length
            }
        }
        return -1L
    }
}
