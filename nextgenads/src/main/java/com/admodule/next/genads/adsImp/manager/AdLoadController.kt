package com.admodule.next.genads.adsImp.manager

import android.util.Log
import com.google.android.libraries.ads.mobile.sdk.common.LoadAdError
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference

/**
 * Thread-safe load bookkeeping + bounded retry policy shared by the full-screen ad managers.
 *
 * - [tryStart] atomically claims the single in-flight load slot, so concurrent triggers (network
 *   restore, foreground, retry, a button tap) can never fire two requests for the same unit.
 * - [onFailed] retries ONLY transient errors (network / timeout / internal), at most [maxRetries]
 *   times with exponential backoff, and never while the app is backgrounded. A deferred retry is
 *   picked up again by the foreground preload in [AdsManager].
 * - NO_FILL is never retried: there is no inventory for this user right now, so a retry seconds
 *   later almost always no-fills again and only adds an unmatched request (lower match rate).
 *   Instead the unit rests ([NO_FILL_REST_BASE_MS], doubling per consecutive no-fill up to
 *   [NO_FILL_REST_MAX_MS]) so the explicit loads that keep arriving can't fire a request each.
 * - While a retry is scheduled, the unit is busy: explicit loads neither fire a request nor reset
 *   the budget, so a preload or button tap during the backoff can't start a second retry chain.
 * - After giving up on a retryable error the unit rests for [GIVE_UP_COOLDOWN_MS] before any new
 *   load, so repeated explicit loads can't turn a no-fill country into back-to-back request bursts.
 */
internal class AdLoadController(
    private val scope: CoroutineScope,
    private val isAppInForeground: () -> Boolean,
    private val tag: String,
    private val maxRetries: Int = DEFAULT_MAX_RETRIES
) {
    constructor(adsManager: AdsManager, tag: String, maxRetries: Int = DEFAULT_MAX_RETRIES) :
        this(adsManager.scope, { adsManager.isAppInForeground }, tag, maxRetries)

    private val loading = AtomicBoolean(false)
    private val retryAttempt = AtomicInteger(0)
    /** Consecutive no-fills since the last successful load; drives the no-fill rest. */
    private val noFillStreak = AtomicInteger(0)
    /** The scheduled retry, while waiting out its backoff. */
    private val pendingRetry = AtomicReference<Job?>(null)
    /** The rest after giving up, while it lasts. */
    private val cooldown = AtomicReference<Job?>(null)

    private val isRetryPending: Boolean get() = pendingRetry.get()?.isActive == true
    private val isCoolingDown: Boolean get() = cooldown.get()?.isActive == true

    /**
     * Claims the in-flight slot. Returns false when a load is already running, a retry is
     * scheduled (it will load) or the unit is resting after giving up.
     */
    fun tryStart(): Boolean {
        if (isRetryPending || isCoolingDown) return false
        return loading.compareAndSet(false, true)
    }

    fun onLoaded() {
        loading.set(false)
        retryAttempt.set(0)
        noFillStreak.set(0)
        pendingRetry.getAndSet(null)?.cancel()
        cooldown.getAndSet(null)?.cancel()
    }

    /**
     * An explicit (non-retry) load request gets a fresh retry budget, except while a retry is
     * scheduled or the unit is resting: that chain keeps its budget.
     */
    fun resetRetries() {
        if (isRetryPending || isCoolingDown) return
        retryAttempt.set(0)
    }

    /** Ends the in-flight load without retrying (e.g. offline — the network-restore preload reloads). */
    fun onAborted() = loading.set(false)

    /**
     * Ends the in-flight load and schedules [reload] if the error is worth retrying.
     * @return the delay before the scheduled retry, or null when no retry was scheduled.
     */
    fun onFailed(code: LoadAdError.ErrorCode, reload: () -> Unit): Long? {
        loading.set(false)
        if (code == LoadAdError.ErrorCode.NO_FILL) {
            val streak = noFillStreak.incrementAndGet()
            val restMs = (NO_FILL_REST_BASE_MS shl (streak - 1).coerceAtMost(5))
                .coerceAtMost(NO_FILL_REST_MAX_MS)
            Log.w(tag, "No fill (#$streak in a row); not retrying, resting $restMs ms before the next load.")
            pendingRetry.getAndSet(null)?.cancel()
            cooldown.getAndSet(scope.launch { delay(restMs) })?.cancel()
            return null
        }
        if (code !in RETRYABLE_ERRORS) {
            Log.w(tag, "Load error $code is not retryable; waiting for the next explicit load.")
            return null
        }
        val attempt = retryAttempt.incrementAndGet()
        if (attempt > maxRetries) {
            Log.w(tag, "Giving up after $maxRetries retries; resting ${GIVE_UP_COOLDOWN_MS} ms before the next load.")
            cooldown.getAndSet(scope.launch { delay(GIVE_UP_COOLDOWN_MS) })?.cancel()
            return null
        }
        val delayMs = (BASE_DELAY_MS shl attempt).coerceAtMost(MAX_DELAY_MS)
        Log.d(tag, "Scheduling reload in $delayMs ms (retry #$attempt of $maxRetries)")
        lateinit var job: Job
        job = scope.launch {
            delay(delayMs)
            // No longer pending, so the reload below can claim the load slot
            pendingRetry.compareAndSet(job, null)
            if (!isAppInForeground()) {
                Log.d(tag, "App is in the background; deferring retry to the next foreground.")
                return@launch
            }
            reload()
        }
        pendingRetry.getAndSet(job)?.cancel()
        return delayMs
    }

    companion object {
        const val DEFAULT_MAX_RETRIES = 4
        internal const val BASE_DELAY_MS = 1000L
        internal const val MAX_DELAY_MS = 64_000L
        /** Rest after giving up; at least as long as a whole retry chain (2+4+8+16 s). */
        internal const val GIVE_UP_COOLDOWN_MS = 60_000L
        /** First rest after a no-fill; doubles per consecutive no-fill. */
        internal const val NO_FILL_REST_BASE_MS = 15_000L
        internal const val NO_FILL_REST_MAX_MS = 5 * 60_000L

        internal val RETRYABLE_ERRORS = setOf(
            LoadAdError.ErrorCode.NETWORK_ERROR,
            LoadAdError.ErrorCode.TIMEOUT,
            LoadAdError.ErrorCode.INTERNAL_ERROR
        )
    }
}
