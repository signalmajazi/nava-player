package ir.nava.player.ads

import android.app.Activity
import android.content.Context
import android.util.Log
import android.view.View
import ir.nava.player.data.AccountApi

/** Tiny reflection helpers so ad SDKs are optional at compile time. */
internal object AdReflect {
    private const val TAG = "AvaAds"

    fun load(vararg classNames: String): Class<*>? {
        for (name in classNames) {
            try {
                return Class.forName(name)
            } catch (_: Throwable) {
            }
        }
        return null
    }

    fun instance(cls: Class<*>): Any? = try {
        cls.getField("INSTANCE").get(null)
    } catch (_: Throwable) {
        runCatching { cls.getDeclaredConstructor().newInstance() }.getOrNull()
    }

    /**
     * Calls the first method from [names] that accepts [args], either on
     * [target] (an SDK object) or as a static method of [cls].
     */
    fun invoke(
        cls: Class<*>?,
        target: Any?,
        names: List<String>,
        args: Array<Any?>
    ): Boolean {
        if (cls == null) return false
        for (name in names) {
            for (m in cls.methods) {
                if (m.name != name) continue
                val params = m.parameterTypes
                if (params.size != args.size) continue
                if (target == null && !java.lang.reflect.Modifier.isStatic(m.modifiers)) continue
                if (target != null && java.lang.reflect.Modifier.isStatic(m.modifiers)) continue
                val converted = arrayOfNulls<Any?>(args.size)
                var ok = true
                for (i in args.indices) {
                    val a = args[i] ?: continue
                    if (params[i].isAssignableFrom(a.javaClass) ||
                        (params[i] == Int::class.javaPrimitiveType && a is Int) ||
                        (params[i] == Boolean::class.javaPrimitiveType && a is Boolean)
                    ) {
                        converted[i] = a
                    } else {
                        ok = false
                        break
                    }
                }
                if (!ok) continue
                try {
                    m.invoke(target, *converted)
                    return true
                } catch (t: Throwable) {
                    Log.w(TAG, "call ${cls.name}.${m.name} failed: ${t.message}")
                }
            }
        }
        return false
    }

    fun invokeAnywhere(cls: Class<*>?, names: List<String>, args: Array<Any?>): Boolean {
        if (cls == null) return false
        val target = instance(cls)
        if (target != null && invoke(cls, target, names, args)) return true
        return invoke(cls, null, names, args)
    }
}

/**
 * Tapsell adapter. Works with Tapsell Mediation (`ir.tapsell.mediation.*`) and
 * falls back to Tapsell Plus class names. Nothing runs unless the panel turns
 * ads on and picks "tapsell".
 */
internal object TapsellAds {
    private val classes = arrayOf(
        "ir.tapsell.mediation.Tapsell",
        "ir.tapsell.plus.TapsellPlus",
        "ir.tapsell.sdk.Tapsell"
    )

    fun initialize(context: Context, cfg: AccountApi.ApiAdsConfig) {
        if (cfg.tapsellAppId.isBlank()) return
        val cls = AdReflect.load(*classes) ?: return
        AdReflect.invokeAnywhere(
            cls,
            listOf("initialize", "init"),
            arrayOf<Any?>(context.applicationContext, cfg.tapsellAppId)
        )
    }

    fun showInterstitial(activity: Activity, cfg: AccountApi.ApiAdsConfig): Boolean {
        val zone = cfg.tapsellInterstitialZone.ifBlank { return false }
        val cls = AdReflect.load(*classes) ?: return false
        return AdReflect.invokeAnywhere(
            cls,
            listOf("requestInterstitialAd", "showInterstitialAd", "showInterstitial"),
            arrayOf<Any?>(activity, zone)
        )
    }

    fun createBanner(context: Context, cfg: AccountApi.ApiAdsConfig): View? {
        // Banner layout is added once the SDK view is wired into the screens.
        if (cfg.tapsellBannerZone.isBlank()) return null
        return null
    }
}

/**
 * Adivery adapter. The SDK (`com.adivery.sdk.*`) is only touched when the
 * panel enables ads with provider "adivery".
 */
internal object AdiveryAds {
    private val classes = arrayOf(
        "com.adivery.sdk.Adivery",
        "com.adivery.sdk.AdiveryAds"
    )

    fun initialize(context: Context, cfg: AccountApi.ApiAdsConfig) {
        if (cfg.adiveryAppId.isBlank()) return
        val cls = AdReflect.load(*classes) ?: return
        AdReflect.invokeAnywhere(
            cls,
            listOf("initialize", "init"),
            arrayOf<Any?>(context.applicationContext, cfg.adiveryAppId)
        )
    }

    fun showInterstitial(activity: Activity, cfg: AccountApi.ApiAdsConfig): Boolean {
        val zone = cfg.adiveryInterstitialZone.ifBlank { return false }
        val cls = AdReflect.load(*classes) ?: return false
        return AdReflect.invokeAnywhere(
            cls,
            listOf("requestInterstitialAd", "showInterstitialAd", "showInterstitial"),
            arrayOf<Any?>(activity, zone)
        )
    }

    fun createBanner(context: Context, cfg: AccountApi.ApiAdsConfig): View? {
        if (cfg.adiveryBannerZone.isBlank()) return null
        return null
    }
}
