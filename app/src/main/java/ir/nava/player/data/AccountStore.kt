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
    val lastSyncMs: Long get() = prefs.getLong(KEY_LAST_SYNC, 0L)

    val loggedIn: Boolean get() = token.isNotBlank()

    fun saveLogin(token: String, account: AccountApi.ApiAccount) {
        prefs.edit()
            .putString(KEY_TOKEN, token)
            .apply()
        saveUser(account.user)
        saveSubscription(account.subscription)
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
            .apply()
        bump()
    }

    fun saveAccount(account: AccountApi.ApiAccount) {
        saveUser(account.user)
        saveSubscription(account.subscription)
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
        private const val KEY_LAST_SYNC = "last_sync_ms"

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
