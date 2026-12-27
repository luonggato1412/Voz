package com.vozreader.data.network

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.concurrent.atomic.AtomicLong
import javax.inject.Inject
import javax.inject.Singleton

data class CloudflareChallengeRequest(
    val id: Long,
    val url: String,
    val previousCfClearance: String?,
)

/**
 * Single-flight coordinator for Cloudflare verification dialogs.
 *
 * Ensures that if multiple parallel OkHttp requests encounter a Cloudflare challenge at the
 * same time, only a single [CloudflareChallengeRequest] is shown in the UI and all waiting
 * callers share its outcome.
 */
@Singleton
class CloudflareChallengeCoordinator @Inject constructor() {

    private val mutex = Mutex()
    private val nextId = AtomicLong(1L)

    private val _activeChallenge = MutableStateFlow<CloudflareChallengeRequest?>(null)
    val activeChallenge: StateFlow<CloudflareChallengeRequest?> = _activeChallenge.asStateFlow()

    private var inFlightDeferred: CompletableDeferred<Boolean>? = null

    /**
     * Suspends until the user completes or dismisses the Cloudflare WebView dialog.
     *
     * @return `true` if Cloudflare verification succeeded and cookies were synced; `false` if canceled.
     */
    suspend fun requestVerification(
        url: String,
        previousCfClearance: String? = null,
    ): Boolean {
        val deferred = mutex.withLock {
            inFlightDeferred?.let { existing ->
                return@withLock existing
            }
            val newDeferred = CompletableDeferred<Boolean>()
            inFlightDeferred = newDeferred
            _activeChallenge.value = CloudflareChallengeRequest(
                id = nextId.getAndIncrement(),
                url = url,
                previousCfClearance = previousCfClearance,
            )
            newDeferred
        }

        return deferred.await()
    }

    /**
     * Resolves the currently displayed challenge request from the UI layer.
     */
    suspend fun resolveChallenge(requestId: Long, succeeded: Boolean) {
        mutex.withLock {
            val current = _activeChallenge.value ?: return
            if (current.id != requestId) return

            val deferred = inFlightDeferred
            inFlightDeferred = null
            _activeChallenge.value = null
            deferred?.complete(succeeded)
        }
    }
}
