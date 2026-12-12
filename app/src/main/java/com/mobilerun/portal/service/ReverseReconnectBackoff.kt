package com.mobilerun.portal.service

import kotlin.random.Random

/**
 * Paces reconnects like the iOS portal: 1 s doubling up to 30 s with jitter, within a 10 s budget
 * per outage. Only a connection that stayed open for [healthyConnectionMs] starts a fresh budget,
 * so a relay that accepts and drops at once spends the one it started with. The budget only runs
 * while a network is there; without one it retries every [networkWaitDelayMs] until it returns.
 * Android keeps a network validated for a while after its internet goes, so a budget spent with a
 * network starts a [networkRecheckMs] window that calls [onNetworkRecheck] once before giving up.
 */
internal class ReverseReconnectBackoff(
    private val baseDelayMs: Long = BASE_DELAY_MS,
    private val maxDelayMs: Long = MAX_DELAY_MS,
    private val jitterRatio: Double = JITTER_RATIO,
    private val retryBudgetMs: Long = RETRY_BUDGET_MS,
    private val healthyConnectionMs: Long = HEALTHY_CONNECTION_MS,
    private val networkWaitDelayMs: Long = NETWORK_WAIT_DELAY_MS,
    private val networkRecheckMs: Long = NETWORK_RECHECK_MS,
    private val random: () -> Double = { Random.nextDouble() },
    private val onNetworkRecheck: () -> Unit = {},
    /** Budget for the current outage, read when it starts (lets a self-hosted server get a longer one). */
    private val budgetMs: () -> Long = { retryBudgetMs },
) {
    companion object {
        const val BASE_DELAY_MS = 1_000L
        const val MAX_DELAY_MS = 30_000L
        const val JITTER_RATIO = 0.2
        const val RETRY_BUDGET_MS = 10_000L
        /**
         * A self-hosted server (Codi) is redeployed many times a day and a restart takes about a minute, so a 10 s
         * budget gave up during every deploy and the phone stayed disconnected until the user tapped Reconnect.
         * Once paired the helper keeps trying (capped at [MAX_DELAY_MS]) for as long as the connection is on:
         * a person pairs once and never has to reconnect by hand. Only 401/403-style closes stop it.
         * Large but far from overflow when added to elapsedRealtime.
         */
        const val SELF_HOSTED_RETRY_BUDGET_MS = Long.MAX_VALUE / 4
        const val HEALTHY_CONNECTION_MS = 15_000L
        const val NETWORK_WAIT_DELAY_MS = 5_000L
        const val NETWORK_RECHECK_MS = 15_000L
        private const val MAX_SHIFT = 20
    }

    private var deadlineMs: Long? = null
    private var recheckUntilMs: Long? = null
    private var connectedAtMs: Long? = null
    private var failures = 0

    @Synchronized
    fun onConnected(nowMs: Long) {
        connectedAtMs = nowMs
    }

    /** The delay before the next attempt, or null once the outage has used up its budget and recheck. */
    @Synchronized
    fun nextRetry(nowMs: Long, networkAvailable: Boolean): Long? {
        val connectedForMs = connectedAtMs?.let { nowMs - it }
        connectedAtMs = null
        if (connectedForMs != null && connectedForMs >= healthyConnectionMs) clearBudget()
        if (!networkAvailable) {
            clearBudget()
            return jittered(networkWaitDelayMs)
        }
        recheckUntilMs?.let { return if (nowMs < it) jittered(networkWaitDelayMs) else null }
        val deadline = deadlineMs ?: (nowMs + budgetMs()).also { deadlineMs = it }
        val delayMs = jittered(
            (baseDelayMs shl failures.coerceAtMost(MAX_SHIFT)).coerceAtMost(maxDelayMs),
        )
        if (deadline - nowMs <= delayMs) {
            recheckUntilMs = nowMs + networkRecheckMs
            onNetworkRecheck()
            return jittered(networkWaitDelayMs)
        }
        failures++
        return delayMs
    }

    @Synchronized
    fun reset() {
        clearBudget()
        connectedAtMs = null
    }

    private fun clearBudget() {
        deadlineMs = null
        recheckUntilMs = null
        failures = 0
    }

    private fun jittered(delayMs: Long): Long {
        val jitter = 1.0 + jitterRatio * (2 * random() - 1)
        return (delayMs * jitter).toLong().coerceAtLeast(1L)
    }
}

/** Retry budget per outage: the official cloud keeps the short one, any other (self-hosted) server waits out a redeploy. */
internal fun reconnectBudgetMs(officialCloud: Boolean): Long =
    if (officialCloud) ReverseReconnectBackoff.RETRY_BUDGET_MS else ReverseReconnectBackoff.SELF_HOSTED_RETRY_BUDGET_MS
