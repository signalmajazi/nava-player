package ir.nava.player.ads

/**
 * Both ad networks live in this package:
 *  - [AdsManager] decides whether ads are on and which network is active.
 *  - [TapsellAds] and [AdiveryAds] are thin adapters over their SDKs.
 *
 * They are compiled in but stay completely inactive until the admin panel
 * turns ads on ("تبلیغات" page) and a matching SDK dependency is added to
 * app/build.gradle.kts. No ad request is made while the switch is off.
 */
object AdsInfo {
    const val PROVIDER_NONE = "none"
    const val PROVIDER_TAPSELL = AdsManager.PROVIDER_TAPSELL
    const val PROVIDER_ADIVERY = AdsManager.PROVIDER_ADIVERY
}
