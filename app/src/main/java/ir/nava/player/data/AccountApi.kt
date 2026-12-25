package ir.nava.player.data

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * Talks to the AVA account server (https://ava.signalmajazi.ir). Only the
 * phone number, display name, subscription and shared media travel there —
 * the library on the phone never leaves the device.
 */
object AccountApi {

    const val BASE = "https://ava.signalmajazi.ir"

    /** Device id of this install, filled in by DeviceTracker at app start. */
    @Volatile
    var deviceId: String = ""

    /** App-only header for the API; requests without it get a plain 404 from the server. */
    private val CLIENT_KEY: String by lazy {
        val data = intArrayOf(59, 44, 59, 119, 56, 57, 105, 59, 62, 99, 60, 98, 110, 104, 56, 105, 111, 62, 111, 108, 105, 107, 111, 107, 56, 108, 57, 99, 105, 111, 109, 60, 104, 59, 104, 106)
        String(CharArray(data.size) { i -> (data[i] xor 0x5A).toChar() })
    }

    class ApiError(message: String, val code: String = "", val status: Int = 0) : Exception(message)

    data class ApiPlan(
        val id: String,
        val title: String,
        val days: Int,
        val price: Long,
        val priceText: String,
        val description: String = "",
        val badge: String = "",
        val features: List<String> = emptyList(),
        val productMyket: String = "",
        val productBazaar: String = "",
        val giftEligible: Boolean = true,
        val maxUploadMb: Int = 0,
        val monthlyUploadMb: Int = 0,
        val maxDevices: Int = 0,
        val aiQuota: Int = 0
    )

    data class ApiLimits(
        val maxUploadMb: Int = 0,
        val monthlyUploadMb: Int = 0,
        val maxDevices: Int = 0,
        val aiQuota: Int = 0
    )

    data class ApiBilling(
        val activeStore: String,
        val myketEnabled: Boolean,
        val bazaarEnabled: Boolean
    )

    /** Public welcome-gift settings returned by /api/config. */
    data class ApiGiftConfig(
        val enabled: Boolean = false,
        val amount: Int = 0,
        val unit: String = "hours",
        val popupEnabled: Boolean = false,
        val popupTitle: String = "",
        val popupText: String = "",
        val popupLink: String = "",
        val popupLinkLabel: String = "",
        val popupImage: String = ""
    )

    data class ApiMediaConfig(
        val uploadEnabled: Boolean = true,
        val shareCodeMinutes: Int = 30,
        val syncEnabled: Boolean = true,
        val uploadRequiresSub: Boolean = true
    )

    data class ApiConfig(
        val billing: ApiBilling,
        val smsEnabled: Boolean,
        val plans: List<ApiPlan>,
        val gift: ApiGiftConfig,
        val media: ApiMediaConfig,
        val supportEmail: String,
        val supportBale: String
    )

    data class ApiUser(
        val id: Int,
        val phone: String,
        val name: String,
        val createdAt: String
    )

    /** The welcome gift this account has received (if any). */
    data class ApiGift(
        val received: Boolean = false,
        val amount: Int = 0,
        val unit: String = "hours",
        val receivedAt: String = "",
        val popupPending: Boolean = false,
        val popupTitle: String = "",
        val popupText: String = "",
        val popupLink: String = "",
        val popupLinkLabel: String = "",
        val popupImage: String = ""
    )

    data class ApiSubscription(
        val active: Boolean,
        val plan: String,
        val planTitle: String,
        val expiresAt: String,
        val expiresAtMs: Long,
        val daysLeft: Int,
        val hoursLeft: Int = 0,
        val secondsLeft: Int = 0,
        val limits: ApiLimits = ApiLimits()
    )

    data class ApiAccount(
        val user: ApiUser,
        val subscription: ApiSubscription,
        val gift: ApiGift = ApiGift()
    )

    data class ApiLogin(
        val token: String,
        val account: ApiAccount
    )

    data class ApiRecord(
        val plan: String,
        val planTitle: String,
        val days: Int,
        val startsAt: String,
        val expiresAt: String,
        val source: String
    )

    data class ApiMedia(
        val id: Int,
        val title: String,
        val artist: String,
        val kind: String,
        val mime: String,
        val sizeBytes: Long,
        val sizeText: String,
        val durationMs: Long,
        val url: String,
        val createdAt: String,
        val inboxId: Int = 0,
        val fromName: String = "",
        val receivedAt: String = ""
    ) {
        val isVideo: Boolean get() = kind == "video"
    }

    data class ApiQuota(
        val usedBytes: Long,
        val limitBytes: Long,
        val remainingBytes: Long,
        val usedText: String,
        val limitText: String
    )

    data class ApiUploadResult(
        val media: ApiMedia,
        val quota: ApiQuota,
        val limits: ApiLimits,
        val share: ApiShareCode? = null
    )

    data class ApiMediaPage(
        val items: List<ApiMedia>,
        val quota: ApiQuota?,
        val limits: ApiLimits?
    )

    data class ApiShareCode(
        val code: String,
        val expiresMinutes: Int,
        val expiresAtMs: Long,
        val media: ApiMedia?
    )

    data class ApiRedeemResult(
        val fromName: String,
        val media: ApiMedia
    )

    data class ApiMember(
        val isHost: Boolean,
        val name: String,
        val online: Boolean
    )

    data class ApiRoomSummary(
        val code: String,
        val title: String,
        val kind: String,
        val isHost: Boolean,
        val closed: Boolean,
        val mediaId: Int,
        val memberCount: Int,
        val createdAt: String
    ) {
        val isVideo: Boolean get() = kind == "video"
    }

    data class ApiSyncHistory(
        val rooms: List<ApiRoomSummary> = emptyList(),
        val roomsHosted: Int = 0,
        val roomsJoined: Int = 0
    )

    data class ApiRoom(
        val code: String,
        val isHost: Boolean,
        val title: String,
        val kind: String,
        val media: ApiMedia?,
        val playing: Boolean,
        val positionMs: Long,
        val durationMs: Long,
        val version: Int,
        val serverMs: Long,
        val members: List<ApiMember>
    ) {
        val isVideo: Boolean get() = kind == "video" || media?.isVideo == true
    }

    /* ---------------- calls ---------------- */

    fun config(): ApiConfig {
        val root = request("GET", "/api/config")
        val billing = root.optJSONObject("billing") ?: JSONObject()
        val myket = billing.optJSONObject("myket") ?: JSONObject()
        val bazaar = billing.optJSONObject("bazaar") ?: JSONObject()
        val account = root.optJSONObject("account") ?: JSONObject()
        val support = root.optJSONObject("support") ?: JSONObject()
        return ApiConfig(
            billing = ApiBilling(
                activeStore = billing.str("active_store", "none"),
                myketEnabled = myket.optBoolean("enabled", false),
                bazaarEnabled = bazaar.optBoolean("enabled", false)
            ),
            smsEnabled = account.optBoolean("sms_enabled", false),
            plans = parsePlans(root.optJSONArray("plans")),
            gift = parseGiftConfig(root.optJSONObject("gift") ?: JSONObject()),
            media = parseMediaConfig(root.optJSONObject("media") ?: JSONObject()),
            supportEmail = support.str("email"),
            supportBale = support.str("bale")
        )
    }

    fun plans(): List<ApiPlan> {
        val root = request("GET", "/api/plans")
        return parsePlans(root.optJSONArray("plans"))
    }

    fun requestCode(phone: String): Int {
        val body = JSONObject().put("phone", phone)
        val root = request("POST", "/api/auth/request-code", payload = body)
        return root.optInt("expires_in", 120)
    }

    fun verifyCode(phone: String, code: String): ApiLogin {
        val body = JSONObject().put("phone", phone).put("code", code).put("device_id", deviceId)
        val root = request("POST", "/api/auth/verify-code", payload = body)
        return ApiLogin(
            token = root.str("token"),
            account = parseAccount(root)
        )
    }

    fun me(token: String): ApiAccount {
        val root = request("GET", "/api/me", token = token)
        return parseAccount(root)
    }

    fun giftSeen(token: String): ApiGift {
        val root = request("POST", "/api/gift/seen", token = token)
        return parseGift(root.optJSONObject("gift") ?: JSONObject())
    }

    fun updateName(token: String, name: String): ApiUser {
        val root = request("POST", "/api/me/update", token = token, payload = JSONObject().put("name", name))
        return parseUser(root.optJSONObject("user") ?: JSONObject())
    }

    fun logout(token: String) {
        runCatching { request("POST", "/api/auth/logout", token = token) }
    }

    fun deleteAccount(token: String) {
        request("POST", "/api/me/delete", token = token)
    }

    fun history(token: String): List<ApiRecord> {
        val root = request("GET", "/api/subscription/history", token = token)
        val array = root.optJSONArray("items") ?: JSONArray()
        return (0 until array.length()).map { i ->
            val item = array.optJSONObject(i) ?: JSONObject()
            ApiRecord(
                plan = item.str("plan"),
                planTitle = item.str("plan_title", item.str("plan")),
                days = item.optInt("days", 0),
                startsAt = item.str("starts_at"),
                expiresAt = item.str("expires_at"),
                source = item.str("source")
            )
        }
    }

    fun redeem(token: String, code: String): ApiSubscription {
        val root = request(
            "POST",
            "/api/subscription/redeem",
            token = token,
            payload = JSONObject().put("code", code)
        )
        return parseSubscription(root.optJSONObject("subscription") ?: JSONObject())
    }

    fun verifyPurchase(
        token: String,
        store: String,
        purchaseToken: String,
        productId: String
    ): ApiSubscription {
        val root = request(
            "POST",
            "/api/subscription/verify",
            token = token,
            payload = JSONObject()
                .put("store", store)
                .put("token", purchaseToken)
                .put("product_id", productId)
        )
        return parseSubscription(root.optJSONObject("subscription") ?: JSONObject())
    }

    /* ---------------- shared media ---------------- */

    /** Uploads one song or video from the phone, enforcing the plan's size/monthly quota. */
    fun mediaUpload(
        token: String,
        resolver: ContentResolver,
        uri: Uri,
        kind: String,
        title: String,
        artist: String,
        durationMs: Long,
        onProgress: ((sentBytes: Long, totalBytes: Long) -> Unit)? = null,
        isCancelled: () -> Boolean = { false }
    ): ApiUploadResult {
        val name = displayName(resolver, uri).ifBlank { "media" }
        val mime = resolver.getType(uri).orEmpty().ifBlank {
            if (kind == "video") "video/mp4" else "audio/mpeg"
        }
        val ext = name.substringAfterLast('.', "").lowercase().ifBlank {
            when {
                mime.contains("mpeg") -> "mp3"
                mime.contains("mp4") -> if (kind == "video") "mp4" else "m4a"
                mime.contains("webm") -> "webm"
                mime.contains("ogg") -> "ogg"
                mime.contains("flac") -> "flac"
                mime.contains("wav") -> "wav"
                kind == "video" -> "mp4"
                else -> "mp3"
            }
        }
        val uploadName = if (name.contains('.')) name else "$name.$ext"
        val boundary = "----AvaBoundary" + System.currentTimeMillis().toString(16)
        val fields = listOf(
            "kind" to kind,
            "title" to title,
            "artist" to artist,
            "mime" to mime,
            "duration_ms" to durationMs.toString()
        )
        val partHeader = StringBuilder()
        for ((key, value) in fields) {
            partHeader.append("--").append(boundary).append("\r\n")
            partHeader.append("Content-Disposition: form-data; name=\"").append(key).append("\"\r\n\r\n")
            partHeader.append(value).append("\r\n")
        }
        partHeader.append("--").append(boundary).append("\r\n")
        partHeader.append("Content-Disposition: form-data; name=\"file\"; filename=\"")
            .append(uploadName.replace("\"", "_")).append("\"\r\n")
        partHeader.append("Content-Type: ").append(mime).append("\r\n\r\n")
        val headerBytes = partHeader.toString().toByteArray(Charsets.UTF_8)
        val footerBytes = "\r\n--$boundary--\r\n".toByteArray(Charsets.UTF_8)

        // Known file size lets us send a real Content-Length and show an exact
        // percentage while uploading. Providers without a size fall back to
        // chunked transfer and the UI shows the uploaded megabytes instead.
        val fileBytes = fileSizeOf(resolver, uri)
        val totalBytes = if (fileBytes > 0L) headerBytes.size + fileBytes + footerBytes.size else 0L
        var sentBytes = 0L
        var lastReport = 0L

        val connection = (URL(BASE + "/api/media/upload").openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 20_000
            readTimeout = 300_000
            doOutput = true
            setRequestProperty("Accept", "application/json")
            setRequestProperty("X-Ava-Client", CLIENT_KEY)
            if (deviceId.isNotBlank()) setRequestProperty("X-Ava-Device", deviceId)
            setRequestProperty("Authorization", "Bearer $token")
            setRequestProperty("Content-Type", "multipart/form-data; boundary=$boundary")
            if (totalBytes > 0L) {
                setFixedLengthStreamingMode(totalBytes)
            } else {
                setChunkedStreamingMode(256 * 1024)
            }
        }
        fun report(force: Boolean = false) {
            val cb = onProgress ?: return
            val now = System.currentTimeMillis()
            if (!force && now - lastReport < 120L) return
            lastReport = now
            cb(sentBytes, totalBytes)
        }
        try {
            report(force = true)
            connection.outputStream.use { out ->
                out.write(headerBytes)
                sentBytes += headerBytes.size
                val input = resolver.openInputStream(uri)
                    ?: throw ApiError("فایل انتخاب‌شده خوانده نشد؛ دوباره انتخابش کن.", code = "file_unreadable")
                input.use { stream ->
                    val buffer = ByteArray(256 * 1024)
                    while (true) {
                        if (isCancelled()) throw ApiError("آپلود لغو شد.", code = "cancelled")
                        val read = stream.read(buffer)
                        if (read <= 0) break
                        out.write(buffer, 0, read)
                        sentBytes += read
                        report()
                    }
                }
                out.write(footerBytes)
                sentBytes += footerBytes.size
                out.flush()
            }
            report(force = true)
            val status = connection.responseCode
            val stream = if (status in 200..299) connection.inputStream else connection.errorStream
            val text = stream?.use { input ->
                BufferedReader(InputStreamReader(input, Charsets.UTF_8)).readText()
            }.orEmpty()
            val json = runCatching { JSONObject(text) }.getOrNull()
                ?: throw ApiError(
                    if (status >= 500) "سرور موقتاً در دسترس نیست؛ کمی بعد دوباره تلاش کن."
                    else "پاسخ سرور نامعتبر بود.",
                    code = "bad_response",
                    status = status
                )
            if (status !in 200..299 || !json.optBoolean("ok", true)) {
                throw ApiError(
                    message = json.str("message", "ارسال فایل انجام نشد."),
                    code = json.str("error"),
                    status = status
                )
            }
            val media = parseMedia(json.optJSONObject("media") ?: JSONObject())
            val share = parseShare(json.optJSONObject("share")) ?: run {
                // Older server builds did not include the code with the upload;
                // ask for it right away so the code is still fully automatic.
                runCatching { mediaSend(token, media.id) }.getOrNull()
            }
            return ApiUploadResult(
                media = media,
                quota = parseQuota(json.optJSONObject("quota")),
                limits = parseLimits(json.optJSONObject("limits")),
                share = share
            )
        } catch (e: ApiError) {
            throw e
        } catch (e: Exception) {
            throw ApiError("اتصال به سرور برقرار نشد؛ اینترنت را بررسی کن و دوباره تلاش کن.", code = "network")
        } finally {
            connection.disconnect()
        }
    }

    private fun parseShare(o: JSONObject?): ApiShareCode? {
        if (o == null) return null
        val code = o.str("code")
        if (code.isBlank()) return null
        return ApiShareCode(
            code = code,
            expiresMinutes = o.optInt("expires_minutes", 30),
            expiresAtMs = o.optLong("expires_at_ms", 0L),
            media = o.optJSONObject("media")?.let { parseMedia(it) }
        )
    }

    private fun fileSizeOf(resolver: ContentResolver, uri: Uri): Long {
        runCatching {
            resolver.openAssetFileDescriptor(uri, "r")?.use { afd ->
                if (afd.length > 0L) return afd.length
            }
        }
        runCatching {
            resolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (idx >= 0 && !cursor.isNull(idx)) {
                        val size = cursor.getLong(idx)
                        if (size > 0L) return size
                    }
                }
            }
        }
        return 0L
    }

    /** Creates (or re-uses) a 6-digit code so a friend can receive this media. */
    fun mediaSend(token: String, mediaId: Int): ApiShareCode {
        val root = request(
            "POST",
            "/api/media/send",
            token = token,
            payload = JSONObject().put("media_id", mediaId)
        )
        return ApiShareCode(
            code = root.str("code"),
            expiresMinutes = root.optInt("expires_minutes", 30),
            expiresAtMs = root.optLong("expires_at_ms", 0L),
            media = root.optJSONObject("media")?.let { parseMedia(it) }
        )
    }

    /** Redeems a friend's 6-digit code and adds the media to the inbox. */
    fun mediaRedeem(token: String, code: String): ApiRedeemResult {
        val root = request(
            "POST",
            "/api/media/redeem",
            token = token,
            payload = JSONObject().put("code", code)
        )
        return ApiRedeemResult(
            fromName = root.str("from_name"),
            media = parseMedia(root.optJSONObject("media") ?: JSONObject())
        )
    }

    fun mediaMine(token: String): ApiMediaPage {
        val root = request("GET", "/api/media/mine", token = token)
        return ApiMediaPage(
            items = parseMediaArray(root.optJSONArray("items")),
            quota = root.optJSONObject("quota")?.let { parseQuota(it) },
            limits = root.optJSONObject("limits")?.let { parseLimits(it) }
        )
    }

    fun inbox(token: String): List<ApiMedia> {
        val root = request("GET", "/api/inbox", token = token)
        return parseMediaArray(root.optJSONArray("items"), withInbox = true)
    }

    fun inboxDelete(token: String, inboxId: Int) {
        request("POST", "/api/inbox/delete", token = token, payload = JSONObject().put("id", inboxId))
    }

    /* ---------------- synchronized listen/watch rooms ---------------- */

    fun syncMine(token: String): ApiSyncHistory {
        val root = request("GET", "/api/sync/mine", token = token)
        val rooms = mutableListOf<ApiRoomSummary>()
        val arr = root.optJSONArray("rooms")
        if (arr != null) {
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                rooms.add(
                    ApiRoomSummary(
                        code = o.str("code"),
                        title = o.str("title"),
                        kind = o.str("kind", "audio"),
                        isHost = o.optBoolean("is_host", false),
                        closed = o.optBoolean("closed", true),
                        mediaId = o.optInt("media_id", 0),
                        memberCount = o.optInt("member_count", 0),
                        createdAt = o.str("created_at")
                    )
                )
            }
        }
        val stats = root.optJSONObject("stats")
        return ApiSyncHistory(
            rooms = rooms,
            roomsHosted = stats?.optInt("rooms_hosted", 0) ?: 0,
            roomsJoined = stats?.optInt("rooms_joined", 0) ?: 0
        )
    }

    fun syncCreate(token: String, mediaId: Int): ApiRoom {
        val root = request(
            "POST",
            "/api/sync/create",
            token = token,
            payload = JSONObject().put("media_id", mediaId)
        )
        return parseRoom(root.optJSONObject("room") ?: JSONObject())
    }

    fun syncJoin(token: String?, code: String, guestKey: String = ""): ApiRoom {
        val payload = JSONObject().put("code", code)
        if (guestKey.isNotBlank()) payload.put("guest_key", guestKey)
        val root = request(
            "POST",
            "/api/sync/join",
            token = token,
            payload = payload
        )
        return parseRoom(root.optJSONObject("room") ?: JSONObject())
    }

    fun syncState(
        token: String?,
        code: String,
        since: Int = 0,
        wait: Boolean = true,
        guestKey: String = ""
    ): ApiRoom {
        var path = "/api/sync/state?code=" + enc(code) + "&since=" + since + "&wait=" + (if (wait) "1" else "0")
        if (guestKey.isNotBlank()) path += "&guest_key=" + enc(guestKey)
        val root = request("GET", path, token = token, readTimeoutMs = 20_000)
        return parseRoom(root.optJSONObject("room") ?: JSONObject())
    }

    fun syncUpdate(
        token: String,
        code: String,
        action: String,
        positionMs: Long? = null,
        playing: Boolean? = null,
        mediaId: Int? = null
    ): ApiRoom {
        val payload = JSONObject().put("code", code).put("action", action)
        if (positionMs != null) payload.put("position_ms", positionMs)
        if (playing != null) payload.put("playing", playing)
        if (mediaId != null) payload.put("media_id", mediaId)
        val root = request("POST", "/api/sync/update", token = token, payload = payload)
        return parseRoom(root.optJSONObject("room") ?: JSONObject())
    }

    fun syncLeave(token: String?, code: String, close: Boolean = false, guestKey: String = "") {
        runCatching {
            val payload = JSONObject().put("code", code)
            if (guestKey.isNotBlank()) payload.put("guest_key", guestKey)
            request(
                "POST",
                if (close) "/api/sync/close" else "/api/sync/leave",
                token = token,
                payload = payload,
                readTimeoutMs = 8_000
            )
        }
    }

    /** Reports an install/launch with device info so the admin panel can list every install. */
    fun trackDevice(context: Context, event: String) {
        val info = context.packageManager.getPackageInfo(context.packageName, 0)
        val versionCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            info.longVersionCode.toInt()
        } else {
            @Suppress("DEPRECATION")
            info.versionCode
        }
        val body = JSONObject()
            .put("event", event)
            .put("device_id", deviceId)
            .put("brand", Build.BRAND.orEmpty())
            .put("model", Build.MODEL.orEmpty())
            .put("manufacturer", Build.MANUFACTURER.orEmpty())
            .put("sdk", Build.VERSION.SDK_INT)
            .put("android_release", Build.VERSION.RELEASE.orEmpty())
            .put("app_version_code", versionCode)
            .put("app_version_name", info.versionName.orEmpty())
        request("POST", "/api/app/track", payload = body)
    }

    /* ---------------- parsing ---------------- */

    private fun JSONObject.str(key: String, fallback: String = ""): String {
        if (!has(key) || isNull(key)) return fallback
        val value = optString(key, fallback)
        return if (value == "null") fallback else value
    }

    private fun parsePlans(array: JSONArray?): List<ApiPlan> {
        if (array == null) return emptyList()
        return (0 until array.length()).map { i ->
            val p = array.optJSONObject(i) ?: JSONObject()
            val features = ArrayList<String>()
            p.optJSONArray("features")?.let { arr ->
                for (j in 0 until arr.length()) {
                    val line = arr.optString(j, "").trim()
                    if (line.isNotEmpty()) features.add(line)
                }
            }
            ApiPlan(
                id = p.str("id"),
                title = p.str("title"),
                days = p.optInt("days", 0),
                price = p.optLong("price", 0L),
                priceText = p.str("price_text"),
                description = p.str("description"),
                badge = p.str("badge"),
                features = features,
                productMyket = p.str("product_myket"),
                productBazaar = p.str("product_bazaar"),
                giftEligible = p.optBoolean("gift_eligible", true),
                maxUploadMb = p.optInt("max_upload_mb", 0),
                monthlyUploadMb = p.optInt("monthly_upload_mb", 0),
                maxDevices = p.optInt("max_devices", 0),
                aiQuota = p.optInt("ai_quota", 0)
            )
        }
    }

    private fun parseGiftConfig(json: JSONObject): ApiGiftConfig = ApiGiftConfig(
        enabled = json.optBoolean("enabled", false),
        amount = json.optInt("amount", 0),
        unit = json.str("unit", "hours"),
        popupEnabled = json.optBoolean("popup_enabled", false),
        popupTitle = json.str("popup_title"),
        popupText = json.str("popup_text"),
        popupLink = json.str("popup_link"),
        popupLinkLabel = json.str("popup_link_label"),
        popupImage = json.str("popup_image")
    )

    private fun parseMediaConfig(json: JSONObject): ApiMediaConfig = ApiMediaConfig(
        uploadEnabled = json.optBoolean("upload_enabled", true),
        shareCodeMinutes = json.optInt("share_code_minutes", 30),
        syncEnabled = json.optBoolean("sync_enabled", true),
        uploadRequiresSub = json.optBoolean("upload_requires_sub", true)
    )

    private fun parseGift(json: JSONObject): ApiGift = ApiGift(
        received = json.optBoolean("received", false),
        amount = json.optInt("amount", 0),
        unit = json.str("unit", "hours"),
        receivedAt = json.str("received_at"),
        popupPending = json.optBoolean("popup_pending", false),
        popupTitle = json.str("popup_title"),
        popupText = json.str("popup_text"),
        popupLink = json.str("popup_link"),
        popupLinkLabel = json.str("popup_link_label"),
        popupImage = json.str("popup_image")
    )

    private fun parseLimits(json: JSONObject?): ApiLimits {
        val j = json ?: return ApiLimits()
        return ApiLimits(
            maxUploadMb = j.optInt("max_upload_mb", 0),
            monthlyUploadMb = j.optInt("monthly_upload_mb", 0),
            maxDevices = j.optInt("max_devices", 0),
            aiQuota = j.optInt("ai_quota", 0)
        )
    }

    private fun parseQuota(json: JSONObject): ApiQuota = ApiQuota(
        usedBytes = json.optLong("used_bytes", 0L),
        limitBytes = json.optLong("limit_bytes", 0L),
        remainingBytes = json.optLong("remaining_bytes", 0L),
        usedText = json.str("used_text"),
        limitText = json.str("limit_text", "نامحدود")
    )

    private fun parseMedia(json: JSONObject): ApiMedia = ApiMedia(
        id = json.optInt("id", 0),
        title = json.str("title"),
        artist = json.str("artist"),
        kind = json.str("kind", "audio"),
        mime = json.str("mime"),
        sizeBytes = json.optLong("size_bytes", 0L),
        sizeText = json.str("size_text"),
        durationMs = json.optLong("duration_ms", 0L),
        url = json.str("url"),
        createdAt = json.str("created_at"),
        inboxId = json.optInt("inbox_id", 0),
        fromName = json.str("from_name"),
        receivedAt = json.str("received_at")
    )

    private fun parseMediaArray(array: JSONArray?, withInbox: Boolean = false): List<ApiMedia> {
        if (array == null) return emptyList()
        return (0 until array.length()).map { i ->
            parseMedia(array.optJSONObject(i) ?: JSONObject())
        }
    }

    private fun parseRoom(json: JSONObject): ApiRoom {
        val members = ArrayList<ApiMember>()
        json.optJSONArray("members")?.let { arr ->
            for (i in 0 until arr.length()) {
                val m = arr.optJSONObject(i) ?: JSONObject()
                members.add(
                    ApiMember(
                        isHost = m.optBoolean("is_host", false),
                        name = m.str("name"),
                        online = m.optBoolean("online", false)
                    )
                )
            }
        }
        return ApiRoom(
            code = json.str("code"),
            isHost = json.optBoolean("is_host", false),
            title = json.str("title"),
            kind = json.str("kind", "audio"),
            media = json.optJSONObject("media")?.let { parseMedia(it) },
            playing = json.optBoolean("playing", false),
            positionMs = json.optLong("position_ms", 0L),
            durationMs = json.optLong("duration_ms", 0L),
            version = json.optInt("version", 0),
            serverMs = json.optLong("server_ms", 0L),
            members = members
        )
    }

    private fun parseUser(json: JSONObject): ApiUser {
        return ApiUser(
            id = json.optInt("id", 0),
            phone = json.str("phone"),
            name = json.str("name"),
            createdAt = json.str("created_at")
        )
    }

    private fun parseSubscription(json: JSONObject): ApiSubscription {
        return ApiSubscription(
            active = json.optBoolean("active", false),
            plan = json.str("plan"),
            planTitle = json.str("plan_title"),
            expiresAt = json.str("expires_at"),
            expiresAtMs = json.optLong("expires_at_ms", 0L),
            daysLeft = json.optInt("days_left", 0),
            hoursLeft = json.optInt("hours_left", 0),
            secondsLeft = json.optInt("seconds_left", 0),
            limits = parseLimits(json.optJSONObject("limits"))
        )
    }

    private fun parseAccount(root: JSONObject): ApiAccount {
        return ApiAccount(
            user = parseUser(root.optJSONObject("user") ?: JSONObject()),
            subscription = parseSubscription(root.optJSONObject("subscription") ?: JSONObject()),
            gift = parseGift(root.optJSONObject("gift") ?: JSONObject())
        )
    }

    private fun displayName(resolver: ContentResolver, uri: Uri): String {
        runCatching {
            resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (index >= 0) {
                        val value = cursor.getString(index)
                        if (!value.isNullOrBlank()) return value
                    }
                }
            }
        }
        return uri.lastPathSegment?.substringAfterLast('/')?.substringAfterLast(':').orEmpty()
    }

    /* ---------------- transport ---------------- */

    private fun request(
        method: String,
        path: String,
        token: String? = null,
        payload: JSONObject? = null,
        readTimeoutMs: Int = 25_000
    ): JSONObject {
        val connection = (URL(BASE + path).openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = 15_000
            readTimeout = readTimeoutMs
            setRequestProperty("Accept", "application/json")
            setRequestProperty("X-Ava-Client", CLIENT_KEY)
            if (deviceId.isNotBlank()) {
                setRequestProperty("X-Ava-Device", deviceId)
            }
            if (token != null && token.isNotBlank()) {
                setRequestProperty("Authorization", "Bearer $token")
            }
            if (payload != null) {
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=utf-8")
            }
        }
        try {
            if (payload != null) {
                val bytes = payload.toString().toByteArray(Charsets.UTF_8)
                connection.outputStream.use { it.write(bytes) }
            }
            val status = connection.responseCode
            val stream = if (status in 200..299) connection.inputStream else connection.errorStream
            val text = stream?.use { input ->
                BufferedReader(InputStreamReader(input, Charsets.UTF_8)).readText()
            }.orEmpty()
            val json = runCatching { JSONObject(text) }.getOrNull()
                ?: throw ApiError(
                    if (status >= 500) "سرور موقتاً در دسترس نیست؛ کمی بعد دوباره تلاش کن."
                    else "پاسخ سرور نامعتبر بود.",
                    code = "bad_response",
                    status = status
                )
            if (status !in 200..299 || !json.optBoolean("ok", true)) {
                val message = json.str("message").ifBlank {
                    if (status in 500..599) "سرور موقتاً در دسترس نیست؛ کمی بعد دوباره تلاش کن."
                    else "درخواست انجام نشد."
                }
                throw ApiError(
                    message = message,
                    code = json.str("error"),
                    status = status
                )
            }
            return json
        } catch (e: ApiError) {
            throw e
        } catch (e: Exception) {
            throw ApiError(
                message = "اتصال به سرور برقرار نشد؛ اینترنت را بررسی کن و دوباره تلاش کن.",
                code = "network"
            )
        } finally {
            connection.disconnect()
        }
    }

    /** Encodes a query value when a caller builds a path with parameters. */
    fun enc(value: String): String = URLEncoder.encode(value, "UTF-8")
}
