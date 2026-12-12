/*
 * 코디 도우미 (Codi Helper) — a modified version of Mobilerun Portal.
 * Mobilerun Portal: Copyright (C) 2025 Niels Schmidt.
 * Modifications: Copyright (C) 2026 Feel2Real (woori73/codi-helper).
 * Licensed under the GNU Affero General Public License v3.0 (see LICENSE).
 */
package com.mobilerun.portal.codi

import java.net.URI
import java.net.URISyntaxException
import java.security.MessageDigest
import java.util.Locale

/** Fork switches. Upstream features that Codi Helper does not ship stay in the source but are turned off here. */
object CodiHelperFeatures {
    /** Upstream cloud sign-in, API key, credits and cloud task prompt UI. */
    const val UPSTREAM_CLOUD = false

    /** Upstream self-updater (needs REQUEST_INSTALL_PACKAGES, which this fork does not request). */
    const val SELF_UPDATE = false
}

/**
 * Rules for the Codi → Codi Helper link. Pure Kotlin so it can be unit tested without Android.
 * Must stay in sync with the Codi app side (kr.co.feel2real.codi.HelperLink).
 */
object CodiHelperPolicy {
    const val EXTRA_URL = "url"
    const val EXTRA_TOKEN = "token"
    const val SOCKET_PATH = "/ws/phone-portal"
    /** Opens Codi's 「내 폰 연결」 screen (Codi declares this deep link). */
    const val CODI_PHONE_LINK = "codi://phone"
    /** After Codi pairs, turning accessibility on within this window brings the person back to Codi. */
    const val RETURN_WINDOW_MS = 15 * 60 * 1000L
    private const val MAX_URL_LENGTH = 500
    private val TOKEN = Regex("f2rp_[A-Za-z0-9_-]{20,90}")
    private val HEX_64 = Regex("[0-9A-F]{64}")

    /** Methods whose permissions this fork removed (SMS, location, contacts/triggers, broad storage, APK install). */
    fun blocksMethod(method: String): Boolean {
        val m = method.removePrefix("/action/").removePrefix("action.").removePrefix("/").lowercase(Locale.ROOT)
        return m.startsWith("sms/") || m.startsWith("triggers/") || m.startsWith("files/") ||
            m == "location/get" || m == "install"
    }

    /** "a.com, B.com" → {"a.com", "b.com"}. */
    fun allowedHosts(csv: String): Set<String> =
        csv.split(',').map { it.trim().lowercase(Locale.ROOT) }.filter { it.isNotEmpty() }.toSet()

    /** Only wss://<allowed host>/ws/phone-portal, default port, no user info, query or fragment. */
    fun socketUrl(url: String?, allowedHosts: Set<String>): Boolean {
        if (url == null || url.length > MAX_URL_LENGTH) return false
        val uri = try {
            URI(url)
        } catch (wrong: URISyntaxException) {
            return false
        }
        val host = uri.host?.lowercase(Locale.ROOT) ?: return false
        return uri.scheme == "wss" && uri.port == -1 && uri.userInfo == null && uri.query == null &&
            uri.fragment == null && uri.path == SOCKET_PATH && host in allowedHosts
    }

    fun token(token: String?): Boolean = token != null && TOKEN.matches(token)

    /** SHA-256 of a signing certificate, upper-case hex without colons. */
    fun certDigest(cert: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(cert).joinToString("") { "%02X".format(Locale.ROOT, it) }

    /** True only when a 64-hex pin is configured and equals the actual digest. Empty pin = always false. */
    fun trustedCert(pinned: String?, actual: String?): Boolean {
        if (pinned == null || actual == null) return false
        val want = pinned.replace(":", "").trim().uppercase(Locale.ROOT)
        return HEX_64.matches(want) && want == actual.uppercase(Locale.ROOT)
    }

    /**
     * Ask Android once, right after the first successful Codi pairing, to stop battery optimization for the helper.
     * Without it doze cuts the connection while the screen is off. Never asked again after that one time.
     */
    fun shouldAskBatteryExemption(saved: Boolean, alreadyExempt: Boolean, askedBefore: Boolean): Boolean =
        saved && !alreadyExempt && !askedBefore

    /** True when Codi paired this helper recently (markedAt, epoch ms) and accessibility was just turned on. */
    fun shouldReturnToCodi(markedAt: Long, now: Long): Boolean =
        markedAt > 0 && now >= markedAt && now - markedAt <= RETURN_WINDOW_MS

    /**
     * Codi re-linking this helper with a fresh key for the server the person already chose (the saved URL is that same
     * Codi server) needs no second 「코디와 연결할까요?」: only the key changes, and the caller is already the pinned Codi app.
     * Without this a key refresh after a dropped connection waited on a dialog the person often never saw, and the helper
     * stayed disconnected. A different or empty saved URL still asks.
     */
    fun relinkWithoutAsking(savedUrl: String?, url: String?): Boolean =
        !savedUrl.isNullOrBlank() && savedUrl == url

    /** Host shown in the confirm dialog, or null when the URL is not acceptable. */
    fun displayHost(url: String?, allowedHosts: Set<String>): String? =
        if (socketUrl(url, allowedHosts)) URI(url).host.lowercase(Locale.ROOT) else null
}
