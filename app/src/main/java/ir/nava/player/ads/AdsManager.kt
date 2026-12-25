package ir.nava.player.ads

import android.app.Activity
import android.content.Context
import android.view.View
import ir.nava.player.data.AccountApi
import ir.nava.player.data.RemoteConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

/**
 * Central entry point for the two ad networks (Tapsell and Adivery).
 *
 * Everything here is OFF by default. The admin panel decides whether ads are
 * shown and which network is active; until then [isEnabled] stays false and
 * every call below is a harmless no-op, so no SDK is loaded and no ad is
 * requested. The adapters talk to the SDKs through reflection, so the APK
 * builds without the ad libraries and starts using them as soon as the
 * matching dependency is added to app/build.gradle.kts.
 */
object AdsManager {
    const val PROVIDER_TAPSELL = "tapsell"
    const val PROVIDER_ADIVERY = "adivery"

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile
    private var config = AccountApi.ApiAdsConfig()

    @Volatile
    private var appContext: Context? = null

    @Volatile
    private var initialized = false

    /** True only when the panel enabled ads and picked a known network. */
    val isEnabled: Boolean
        get() = config.enabled &&
            (config.provider == PROVIDER_TAPSELL || config.provider == PROVIDER_ADIVERY)

    val activeProvider: String
        get() = if (isEnabled) config.provider else "none"

    fun init(context: Context) {
        if (initialized) return
        initialized = true
        appContext = context.applicationContext
        scope.launch {
            RemoteConfig.config.collectLatest { cfg ->
                applyConfig(cfg?.ads ?: AccountApi.ApiAdsConfig())
            }
        }
    }

    private fun applyConfig(ads: AccountApi.ApiAdsConfig) {
        config = ads
        val ctx = appContext ?: return
        if (!ads.enabled) return
        when (ads.provider) {
            PROVIDER_TAPSELL -> TapsellAds.initialize(ctx, ads)
            PROVIDER_ADIVERY -> AdiveryAds.initialize(ctx, ads)
        }
    }

    /**
     * Requests an interstitial ad if ads are on. Returns false when nothing
     * was shown (disabled, unknown provider or SDK not installed yet).
     */
    fun showInterstitial(activity: Activity): Boolean {
        if (!isEnabled) return false
        return when (config.provider) {
            PROVIDER_TAPSELL -> TapsellAds.showInterstitial(activity, config)
            PROVIDER_ADIVERY -> AdiveryAds.showInterstitial(activity, config)
            else -> false
        }
    }

    /** Creates a banner view for a screen that explicitly asks for one. */
    fun createBanner(context: Context): View? {
        if (!isEnabled) return null
        return when (config.provider) {
            PROVIDER_TAPSELL -> TapsellAds.createBanner(context, config)
            PROVIDER_ADIVERY -> AdiveryAds.createBanner(context, config)
            else -> null
        }
    }
}
