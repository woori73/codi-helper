/*
 * 코디 도우미 (Codi Helper) — a modified version of Mobilerun Portal.
 * Mobilerun Portal: Copyright (C) 2025 Niels Schmidt.
 * Modifications: Copyright (C) 2026 Feel2Real (woori73/codi-helper).
 * Licensed under the GNU Affero General Public License v3.0 (see LICENSE).
 */
package com.mobilerun.portal.codi

import java.util.Locale

/**
 * Accessibility (「화면 조작 권한」) state as the Codi server sees it. Pure Kotlin so it is unit tested without Android.
 *
 * - ON: the service is bound and phone control works.
 * - NOT_RUNNING: switched on in Settings but the system has not bound it (it crashed, or Samsung/Android stopped it).
 *   Turning it off and on once in Settings fixes it.
 * - OFF: switched off in Settings (an update, the person, or the phone turned it off).
 *
 * The service component name (com.mobilerun.portal/.service.MobilerunAccessibilityService) must never change:
 * Android remembers the switch by that name, so renaming it turns the switch off for every user on update.
 */
enum class CodiA11yState(val wire: String) {
    ON("on"),
    NOT_RUNNING("not_running"),
    OFF("off");

    companion object {
        fun of(bound: Boolean, enabledInSettings: Boolean): CodiA11yState = when {
            bound -> ON
            enabledInSettings -> NOT_RUNNING
            else -> OFF
        }
    }
}

object CodiA11yPolicy {
    /** Wire method the Codi server calls to read the state (works with or without the accessibility service). */
    const val STATUS_METHOD = "codi/a11y"

    /**
     * Is [serviceClass] of [packageName] in Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES ("pkg/cls:pkg/.cls:...")?
     * Both the full and the short ("pkg/.Cls") forms are accepted, case-insensitively, as the platform does.
     */
    fun enabledInSettings(setting: String?, packageName: String, serviceClass: String): Boolean {
        if (setting.isNullOrBlank()) return false
        val full = "$packageName/$serviceClass".lowercase(Locale.ROOT)
        val short = if (serviceClass.startsWith("$packageName.")) {
            "$packageName/${serviceClass.removePrefix(packageName)}".lowercase(Locale.ROOT)
        } else {
            full
        }
        return setting.split(':').map { it.trim().lowercase(Locale.ROOT) }.any { it == full || it == short }
    }
}
