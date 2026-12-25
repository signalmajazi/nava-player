package ir.nava.player.data

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Small in-memory cache of /api/config. The settings hub, the support page
 * and the ads module all read the same copy instead of hitting the server
 * each time a screen opens. If the server is unreachable the app keeps
 * working with the last (or default) values.
 */
object RemoteConfig {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _config = MutableStateFlow<AccountApi.ApiConfig?>(null)
    val config: StateFlow<AccountApi.ApiConfig?> = _config.asStateFlow()

    @Volatile
    private var started = false

    /** Starts one background refresh at app launch. Safe to call more than once. */
    fun init(context: Context) {
        if (started) return
        started = true
        refresh()
    }

    fun refresh() {
        scope.launch {
            runCatching { AccountApi.config() }.onSuccess { _config.value = it }
        }
    }
}
