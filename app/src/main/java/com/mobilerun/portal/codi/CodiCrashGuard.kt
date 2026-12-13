/*
 * 코디 도우미 (Codi Helper) — a modified version of Mobilerun Portal.
 * Mobilerun Portal: Copyright (C) 2025 Niels Schmidt.
 * Modifications: Copyright (C) 2026 Feel2Real (woori73/codi-helper).
 * Licensed under the GNU Affero General Public License v3.0 (see LICENSE).
 */
package com.mobilerun.portal.codi

/**
 * The floating Codi bubble lives in the accessibility service's process. A crash there takes the accessibility service
 * down with it, and repeated crashes can leave the 「코디 도우미」 accessibility switch off. The bubble code catches its own
 * errors; this is the last line: when an uncaught error still comes from bubble code, the bubble is switched off for
 * this app version (persisted before the process dies) so the next start cannot crash the same way again.
 */
object CodiCrashGuard {
    private const val BUBBLE_PACKAGE_PREFIX = "kr.co.feel2real.codi.helper.CodiBubble"

    /** True when [error] (or one of its causes) was thrown from bubble code. */
    fun fromBubble(error: Throwable?): Boolean {
        var current = error
        var depth = 0
        while (current != null && depth < MAX_CAUSES) {
            if (current.stackTrace.any { it.className.startsWith(BUBBLE_PACKAGE_PREFIX) }) return true
            current = current.cause
            depth++
        }
        return false
    }

    /** Bubble switched off after an error in [disabledForVersion]; a newer app version tries again. */
    fun bubbleDisabled(disabledForVersion: Int, currentVersion: Int): Boolean =
        disabledForVersion != NONE && disabledForVersion == currentVersion

    const val NONE = -1
    private const val MAX_CAUSES = 8
}
