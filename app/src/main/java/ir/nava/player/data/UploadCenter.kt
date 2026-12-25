package ir.nava.player.data

import ir.nava.player.ui.components.UploadProgressInfo
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean

/**
 * App-wide upload runner. Uploads live here instead of a screen's compose
 * scope, so opening the full player, changing tabs or leaving the page never
 * cancels an upload. Progress is a shared state, so the upload card is still
 * shown when the user comes back. Only the user's cancel button stops it.
 */
object UploadCenter {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _progress = MutableStateFlow<UploadProgressInfo?>(null)
    val progress: StateFlow<UploadProgressInfo?> = _progress.asStateFlow()

    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy.asStateFlow()

    /** Set to true only by the user's «لغو آپلود» button. */
    val cancel = AtomicBoolean(false)

    /** Starts an upload job unless another one is already running. */
    fun start(block: suspend () -> Unit) {
        if (_busy.value) return
        cancel.set(false)
        _busy.value = true
        scope.launch {
            try {
                block()
            } finally {
                _busy.value = false
                _progress.value = null
                cancel.set(false)
            }
        }
    }

    fun setProgress(info: UploadProgressInfo?) {
        _progress.value = info
    }

    fun patchBytes(sent: Long, total: Long, speed: Long) {
        val cur = _progress.value ?: return
        _progress.value = cur.copy(
            sentBytes = sent,
            totalBytes = if (total > 0L) total else cur.totalBytes,
            bytesPerSec = speed
        )
    }

    fun patchWaiting(message: String?) {
        val cur = _progress.value ?: return
        _progress.value = cur.copy(waitingMessage = message)
    }
}

/** Keeps the active sync room alive while the user visits the full player. */
object SyncSession {
    @Volatile
    var room: AccountApi.ApiRoom? = null
}
