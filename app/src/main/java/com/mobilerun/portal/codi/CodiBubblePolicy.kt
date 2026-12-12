/*
 * 코디 도우미 (Codi Helper) — a modified version of Mobilerun Portal.
 * Mobilerun Portal: Copyright (C) 2025 Niels Schmidt.
 * Modifications: Copyright (C) 2026 Feel2Real (woori73/codi-helper).
 * Licensed under the GNU Affero General Public License v3.0 (see LICENSE).
 */
package com.mobilerun.portal.codi

import java.util.Locale

/** Why the floating Codi bubble is up. CALL wins over TASK when both are active (shows 「통화 중」). */
enum class CodiBubbleReason {
    TASK,
    CALL;

    companion object {
        /** "call" / "task" (any case) → reason; anything else → null. */
        fun parse(value: String?): CodiBubbleReason? = when (value?.trim()?.lowercase(Locale.ROOT)) {
            "call" -> CALL
            "task" -> TASK
            else -> null
        }
    }
}

/**
 * Show/hide decision for the floating Codi bubble. Pure Kotlin (times passed in) so it is unit tested
 * without Android. Not thread safe: the controller calls it on the main thread only.
 *
 * - TASK: every phone-control command from the Codi server extends it; it ends after [taskIdleMs] without one
 *   or on an explicit hide.
 * - CALL: set by the Codi app (voice call, person left Codi). Ends on an explicit hide, or after [callMaxMs]
 *   as a safety net in case Codi died without saying so. Codi may send show again to extend it.
 * - Never visible while the Codi app itself is the foreground app.
 */
class CodiBubbleState(
    private val codiPackage: String,
    private val taskIdleMs: Long = TASK_IDLE_MS,
    private val callMaxMs: Long = CALL_MAX_MS,
) {
    private var taskUntil = 0L
    private var callUntil = 0L
    private var codiInFront = false

    /** A command arrived from the Codi server. Returns true when it counts as "Codi is controlling the phone". */
    fun onRemoteCommand(method: String, now: Long): Boolean {
        if (!countsAsPhoneControl(method)) return false
        taskUntil = now + taskIdleMs
        return true
    }

    fun show(reason: CodiBubbleReason, now: Long) {
        when (reason) {
            CodiBubbleReason.TASK -> taskUntil = now + taskIdleMs
            CodiBubbleReason.CALL -> callUntil = now + callMaxMs
        }
    }

    /** Ends one reason, or every reason when [reason] is null. */
    fun hide(reason: CodiBubbleReason?) {
        if (reason == null || reason == CodiBubbleReason.TASK) taskUntil = 0L
        if (reason == null || reason == CodiBubbleReason.CALL) callUntil = 0L
    }

    /** Confirmed foreground application package (blank = unknown, ignored). */
    fun onForegroundApp(packageName: String?) {
        val pkg = packageName?.trim().orEmpty()
        if (pkg.isEmpty()) return
        codiInFront = pkg == codiPackage
    }

    fun activeReason(now: Long): CodiBubbleReason? = when {
        now < callUntil -> CodiBubbleReason.CALL
        now < taskUntil -> CodiBubbleReason.TASK
        else -> null
    }

    /** What the bubble should show right now; null = hidden. */
    fun visibleReason(now: Long): CodiBubbleReason? = if (codiInFront) null else activeReason(now)

    /** Milliseconds until the next reason expires, or null when nothing is pending. */
    fun nextExpiryDelay(now: Long): Long? =
        listOf(taskUntil, callUntil).filter { it > now }.minOrNull()?.let { it - now }

    companion object {
        const val TASK_IDLE_MS = 10_000L
        const val CALL_MAX_MS = 3 * 60 * 60 * 1000L

        /** Methods the Codi server's phone task loop sends while it works (see PortalProtocol on the server). */
        private val PHONE_CONTROL = setOf(
            "tap", "swipe", "global", "app", "app/stop", "app/deep-link",
            "keyboard/input", "input", "keyboard/clear", "clear", "keyboard/key", "key",
            "state", "screenshot",
        )
        private val GESTURES = setOf("tap", "swipe")

        fun countsAsPhoneControl(method: String): Boolean = normalize(method) in PHONE_CONTROL

        /**
         * For a gesture, how long the bubble must let touches pass through so the injected tap/swipe reaches
         * the app underneath even if it lands on the bubble. Null = not a gesture.
         */
        fun gesturePassThroughMs(method: String, swipeDurationMs: Int): Long? {
            val m = normalize(method)
            if (m !in GESTURES) return null
            val gesture = if (m == "swipe") swipeDurationMs.coerceIn(0, 10_000).toLong() else 100L
            return gesture + GESTURE_MARGIN_MS
        }

        private const val GESTURE_MARGIN_MS = 400L

        private fun normalize(method: String): String =
            method.removePrefix("/action/").removePrefix("action.").removePrefix("/").lowercase(Locale.ROOT)
    }
}

/** Codi app → helper bubble control through the helper's ContentProvider `call()`. Shared with the Codi app side. */
object CodiBubbleApi {
    /** content://kr.co.feel2real.codi.helper.bubble */
    const val AUTHORITY_SUFFIX = ".bubble"
    const val METHOD_SHOW = "SHOW_CODI_BUBBLE"
    const val METHOD_HIDE = "HIDE_CODI_BUBBLE"
    const val EXTRA_REASON = "reason"
    const val RESULT_OK = "ok"
    const val RESULT_ERROR = "error"

    /** The calling uid must belong to exactly one package, the Codi package (no shared uid). */
    fun callerIsCodiPackage(packagesForUid: Array<String>?, codiPackage: String): Boolean =
        packagesForUid != null && packagesForUid.size == 1 && packagesForUid[0] == codiPackage

    sealed class Request {
        data class Show(val reason: CodiBubbleReason) : Request()
        /** reason null = hide everything. */
        data class Hide(val reason: CodiBubbleReason?) : Request()
    }

    /**
     * Parses a call. SHOW needs reason call|task (arg or extra). HIDE without a reason hides all.
     * Returns null for an unknown method or a bad reason.
     */
    fun parse(method: String?, arg: String?, extraReason: String?): Request? {
        val raw = extraReason ?: arg
        return when (method) {
            METHOD_SHOW -> CodiBubbleReason.parse(raw)?.let { Request.Show(it) }
            METHOD_HIDE ->
                if (raw.isNullOrBlank()) Request.Hide(null)
                else CodiBubbleReason.parse(raw)?.let { Request.Hide(it) }
            else -> null
        }
    }
}
