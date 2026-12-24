package ir.nava.player.data

import android.content.Context
import android.os.Build
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * Talks to the AVA account server (https://ava.signalmajazi.ir). Only the
 * phone number, display name, subscription and redeem codes travel there —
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
        val productMyket: String,
        val productBazaar: String
    )

    data class ApiBilling(
        val activeStore: String,
        val myketEnabled: Boolean,
        val bazaarEnabled: Boolean
    )

    data class ApiConfig(
        val billing: ApiBilling,
        val smsEnabled: Boolean,
        val plans: List<ApiPlan>,
        val supportEmail: String,
        val supportBale: String
    )

    data class ApiUser(
        val id: Int,
        val phone: String,
        val name: String,
        val createdAt: String
    )

    data class ApiSubscription(
        val active: Boolean,
        val plan: String,
        val planTitle: String,
        val expiresAt: String,
        val expiresAtMs: Long,
        val daysLeft: Int
    )

    data class ApiAccount(
        val user: ApiUser,
        val subscription: ApiSubscription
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
                activeStore = billing.optString("active_store", "none"),
                myketEnabled = myket.optBoolean("enabled", false),
                bazaarEnabled = bazaar.optBoolean("enabled", false)
            ),
            smsEnabled = account.optBoolean("sms_enabled", false),
            plans = parsePlans(root.optJSONArray("plans")),
            supportEmail = support.optString("email", ""),
            supportBale = support.optString("bale", "")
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
            token = root.optString("token", ""),
            account = parseAccount(root)
        )
    }

    fun me(token: String): ApiAccount {
        val root = request("GET", "/api/me", token = token)
        return parseAccount(root)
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
                plan = item.optString("plan", ""),
                planTitle = item.optString("plan_title", item.optString("plan", "")),
                days = item.optInt("days", 0),
                startsAt = item.optString("starts_at", ""),
                expiresAt = item.optString("expires_at", ""),
                source = item.optString("source", "")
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

    private fun parsePlans(array: JSONArray?): List<ApiPlan> {
        if (array == null) return emptyList()
        return (0 until array.length()).map { i ->
            val p = array.optJSONObject(i) ?: JSONObject()
            ApiPlan(
                id = p.optString("id", ""),
                title = p.optString("title", ""),
                days = p.optInt("days", 0),
                price = p.optLong("price", 0L),
                priceText = p.optString("price_text", ""),
                productMyket = p.optString("product_myket", ""),
                productBazaar = p.optString("product_bazaar", "")
            )
        }
    }

    private fun parseUser(json: JSONObject): ApiUser {
        return ApiUser(
            id = json.optInt("id", 0),
            phone = json.optString("phone", ""),
            name = json.optString("name", ""),
            createdAt = json.optString("created_at", "")
        )
    }

    private fun parseSubscription(json: JSONObject): ApiSubscription {
        return ApiSubscription(
            active = json.optBoolean("active", false),
            plan = json.optString("plan", ""),
            planTitle = json.optString("plan_title", ""),
            expiresAt = json.optString("expires_at", ""),
            expiresAtMs = json.optLong("expires_at_ms", 0L),
            daysLeft = json.optInt("days_left", 0)
        )
    }

    private fun parseAccount(root: JSONObject): ApiAccount {
        return ApiAccount(
            user = parseUser(root.optJSONObject("user") ?: JSONObject()),
            subscription = parseSubscription(root.optJSONObject("subscription") ?: JSONObject())
        )
    }

    /* ---------------- transport ---------------- */

    private fun request(
        method: String,
        path: String,
        token: String? = null,
        payload: JSONObject? = null
    ): JSONObject {
        val connection = (URL(BASE + path).openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = 15_000
            readTimeout = 25_000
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
                val message = json.optString("message", "").ifBlank {
                    if (status in 500..599) "سرور موقتاً در دسترس نیست؛ کمی بعد دوباره تلاش کن."
                    else "درخواست انجام نشد."
                }
                throw ApiError(
                    message = message,
                    code = json.optString("error", ""),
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
    @Suppress("unused")
    fun enc(value: String): String = URLEncoder.encode(value, "UTF-8")
}
