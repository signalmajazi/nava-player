package ir.nava.player.data

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * Keeps the signed-in account and the last known subscription state in the
 * app's private storage on this phone. The session token is only ever sent
 * to the AVA account server.
 */
class AccountStore(context: Context) {

    private val prefs =
        context.applicationContext.getSharedPreferences("nava_account", Context.MODE_PRIVATE)

    val token: String get() = prefs.getString(KEY_TOKEN, "").orEmpty()
    val phone: String get() = prefs.getString(KEY_PHONE, "").orEmpty()
    val name: String get() = prefs.getString(KEY_NAME, "").orEmpty()
    val userId: Int get() = prefs.getInt(KEY_USER_ID, 0)
    val createdAt: String get() = prefs.getString(KEY_CREATED, "").orEmpty()

    val subActive: Boolean get() = prefs.getBoolean(KEY_SUB_ACTIVE, false)
    val subPlan: String get() = prefs.getString(KEY_SUB_PLAN, "").orEmpty()
    val subPlanTitle: String get() = prefs.getString(KEY_SUB_PLAN_TITLE, "").orEmpty()
    val subExpiresAt: String get() = prefs.getString(KEY_SUB_EXPIRES, "").orEmpty()
    val subExpiresAtMs: Long get() = prefs.getLong(KEY_SUB_EXPIRES_MS, 0L)
    val subDaysLeft: Int get() = prefs.getInt(KEY_SUB_DAYS_LEFT, 0)
    val subHoursLeft: Int get() = prefs.getInt(KEY_SUB_HOURS_LEFT, 0)
    val subSecondsLeft: Int get() = prefs.getInt(KEY_SUB_SECONDS_LEFT, 0)
    val lastSyncMs: Long get() = prefs.getLong(KEY_LAST_SYNC, 0L)

    val limitMaxUploadMb: Int get() = prefs.getInt(KEY_LIMIT_MAX_UPLOAD, 0)
    val limitMonthlyUploadMb: Int get() = prefs.getInt(KEY_LIMIT_MONTHLY_UPLOAD, 0)
    val limitMaxDevices: Int get() = prefs.getInt(KEY_LIMIT_MAX_DEVICES, 0)
    val limitAiQuota: Int get() = prefs.getInt(KEY_LIMIT_AI_QUOTA, 0)

    val giftReceived: Boolean get() = prefs.getBoolean(KEY_GIFT_RECEIVED, false)
    val giftAmount: Int get() = prefs.getInt(KEY_GIFT_AMOUNT, 0)
    val giftUnit: String get() = prefs.getString(KEY_GIFT_UNIT, "hours").orEmpty()
    val giftReceivedAt: String get() = prefs.getString(KEY_GIFT_RECEIVED_AT, "").orEmpty()

    val giftPopupPending: Boolean get() = prefs.getBoolean(KEY_GIFT_POPUP_PENDING, false)
    val giftPopupTitle: String get() = prefs.getString(KEY_GIFT_POPUP_TITLE, "").orEmpty()
    val giftPopupText: String get() = prefs.getString(KEY_GIFT_POPUP_TEXT, "").orEmpty()
    val giftPopupLink: String get() = prefs.getString(KEY_GIFT_POPUP_LINK, "").orEmpty()
    val giftPopupLinkLabel: String get() = prefs.getString(KEY_GIFT_POPUP_LINK_LABEL, "").orEmpty()
    val giftPopupImage: String get() = prefs.getString(KEY_GIFT_POPUP_IMAGE, "").orEmpty()

    val loggedIn: Boolean get() = token.isNotBlank()

    /**
     * Random per-install key kept on the phone so a guest without an account
     * can join a shared room with its 6-digit code and listen along.
     */
    val guestKey: String
        get() {
            val existing = prefs.getString(KEY_GUEST_KEY, "").orEmpty()
            if (existing.length >= 16) return existing
            val fresh = java.util.UUID.randomUUID().toString().replace("-", "")
            prefs.edit().putString(KEY_GUEST_KEY, fresh).apply()
            return fresh
        }

    fun saveLogin(token: String, account: AccountApi.ApiAccount) {
        prefs.edit()
            .putString(KEY_TOKEN, token)
            .apply()
        saveUser(account.user)
        saveSubscription(account.subscription)
        saveGift(account.gift)
        saveSync()
    }

    fun saveUser(user: AccountApi.ApiUser) {
        prefs.edit()
            .putInt(KEY_USER_ID, user.id)
            .putString(KEY_PHONE, user.phone)
            .putString(KEY_NAME, user.name)
            .putString(KEY_CREATED, user.createdAt)
            .apply()
        bump()
    }

    fun saveSubscription(sub: AccountApi.ApiSubscription) {
        prefs.edit()
            .putBoolean(KEY_SUB_ACTIVE, sub.active)
            .putString(KEY_SUB_PLAN, sub.plan)
            .putString(KEY_SUB_PLAN_TITLE, sub.planTitle)
            .putString(KEY_SUB_EXPIRES, sub.expiresAt)
            .putLong(KEY_SUB_EXPIRES_MS, sub.expiresAtMs)
            .putInt(KEY_SUB_DAYS_LEFT, sub.daysLeft)
            .putInt(KEY_SUB_HOURS_LEFT, sub.hoursLeft)
            .putInt(KEY_SUB_SECONDS_LEFT, sub.secondsLeft)
            .putInt(KEY_LIMIT_MAX_UPLOAD, sub.limits.maxUploadMb)
            .putInt(KEY_LIMIT_MONTHLY_UPLOAD, sub.limits.monthlyUploadMb)
            .putInt(KEY_LIMIT_MAX_DEVICES, sub.limits.maxDevices)
            .putInt(KEY_LIMIT_AI_QUOTA, sub.limits.aiQuota)
            .apply()
        bump()
    }

    fun saveGift(gift: AccountApi.ApiGift) {
        prefs.edit()
            .putBoolean(KEY_GIFT_RECEIVED, gift.received)
            .putInt(KEY_GIFT_AMOUNT, gift.amount)
            .putString(KEY_GIFT_UNIT, gift.unit)
            .putString(KEY_GIFT_RECEIVED_AT, gift.receivedAt)
            .putBoolean(KEY_GIFT_POPUP_PENDING, gift.popupPending)
            .putString(KEY_GIFT_POPUP_TITLE, gift.popupTitle)
            .putString(KEY_GIFT_POPUP_TEXT, gift.popupText)
            .putString(KEY_GIFT_POPUP_LINK, gift.popupLink)
            .putString(KEY_GIFT_POPUP_LINK_LABEL, gift.popupLinkLabel)
            .putString(KEY_GIFT_POPUP_IMAGE, gift.popupImage)
            .apply()
        bump()
    }

    /** Hides the celebration popup on this phone right away. */
    fun clearGiftPopup() {
        prefs.edit().putBoolean(KEY_GIFT_POPUP_PENDING, false).apply()
        bump()
    }

    fun saveAccount(account: AccountApi.ApiAccount) {
        saveUser(account.user)
        saveSubscription(account.subscription)
        saveGift(account.gift)
        saveSync()
    }

    private fun saveSync() {
        prefs.edit().putLong(KEY_LAST_SYNC, System.currentTimeMillis()).apply()
        bump()
    }

    fun clear() {
        prefs.edit().clear().apply()
        bump()
    }

    companion object {
        private const val KEY_TOKEN = "token"
        private const val KEY_USER_ID = "user_id"
        private const val KEY_PHONE = "phone"
        private const val KEY_NAME = "name"
        private const val KEY_CREATED = "created_at"
        private const val KEY_SUB_ACTIVE = "sub_active"
        private const val KEY_SUB_PLAN = "sub_plan"
        private const val KEY_SUB_PLAN_TITLE = "sub_plan_title"
        private const val KEY_SUB_EXPIRES = "sub_expires_at"
        private const val KEY_SUB_EXPIRES_MS = "sub_expires_at_ms"
        private const val KEY_SUB_DAYS_LEFT = "sub_days_left"
        private const val KEY_SUB_HOURS_LEFT = "sub_hours_left"
        private const val KEY_SUB_SECONDS_LEFT = "sub_seconds_left"
        private const val KEY_LAST_SYNC = "last_sync_ms"
        private const val KEY_LIMIT_MAX_UPLOAD = "limit_max_upload"
        private const val KEY_LIMIT_MONTHLY_UPLOAD = "limit_monthly_upload"
        private const val KEY_LIMIT_MAX_DEVICES = "limit_max_devices"
        private const val KEY_LIMIT_AI_QUOTA = "limit_ai_quota"
        private const val KEY_GIFT_RECEIVED = "gift_received"
        private const val KEY_GIFT_AMOUNT = "gift_amount"
        private const val KEY_GIFT_UNIT = "gift_unit"
        private const val KEY_GIFT_RECEIVED_AT = "gift_received_at"
        private const val KEY_GIFT_POPUP_PENDING = "gift_popup_pending"
        private const val KEY_GIFT_POPUP_TITLE = "gift_popup_title"
        private const val KEY_GIFT_POPUP_TEXT = "gift_popup_text"
        private const val KEY_GIFT_POPUP_LINK = "gift_popup_link"
        private const val KEY_GIFT_POPUP_LINK_LABEL = "gift_popup_link_label"
        private const val KEY_GIFT_POPUP_IMAGE = "gift_popup_image"
        private const val KEY_GUEST_KEY = "guest_key"

        /**
         * Bumped whenever the account changes, so every screen that reads it
         * (the settings hub card, the top bar) refreshes immediately.
         */
        var revision by mutableStateOf(0)
            private set

        private fun bump() {
            revision += 1
        }
    }
}
