/*
 * 코디 도우미 (Codi Helper) — a modified version of Mobilerun Portal.
 * Mobilerun Portal: Copyright (C) 2025 Niels Schmidt.
 * Modifications: Copyright (C) 2026 Feel2Real (woori73/codi-helper).
 * Licensed under the GNU Affero General Public License v3.0 (see LICENSE).
 */
package kr.co.feel2real.codi.helper

import android.app.Activity
import android.app.AlertDialog
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.content.pm.PackageManager
import android.content.pm.Signature
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.util.Log
import android.widget.Toast
import com.mobilerun.portal.BuildConfig
import com.mobilerun.portal.R
import com.mobilerun.portal.api.ApiResponse
import com.mobilerun.portal.codi.CodiHelperPolicy
import com.mobilerun.portal.config.ConfigManager
import com.mobilerun.portal.service.MobilerunAccessibilityService
import com.mobilerun.portal.service.handleReverseConnectionConfigInsert

/**
 * The only entry point this fork adds. Codi calls it with startActivityForResult and an explicit
 * component `kr.co.feel2real.codi.helper/.ConnectFromCodiActivity`, extras `url` and `token`.
 *
 * 1. The caller must be the Codi package and signed with the certificate pinned at build time
 *    (BuildConfig.CODI_CERT_SHA256; empty = reject everyone).
 * 2. The URL must be wss://<allowed host>/ws/phone-portal and the token must look like a Codi key.
 * 3. A person confirms 「코디와 연결할까요?」. Only then are URL and token saved through the same
 *    config path the upstream app uses, "Reconnect After Restart" is turned on and the connection starts.
 *    When the saved URL is already this same Codi server, only the key changes and no dialog is shown
 *    (CodiHelperPolicy.relinkWithoutAsking).
 * Result: RESULT_OK when saved, RESULT_CANCELED otherwise. Nothing is stored on any rejection.
 */
class ConnectFromCodiActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val url = intent.getStringExtra(CodiHelperPolicy.EXTRA_URL)
        val token = intent.getStringExtra(CodiHelperPolicy.EXTRA_TOKEN)
        val hosts = CodiHelperPolicy.allowedHosts(BuildConfig.CODI_ALLOWED_HOSTS)
        val host = CodiHelperPolicy.displayHost(url, hosts)
        val caller = callingActivity?.packageName
        if (caller != BuildConfig.CODI_PACKAGE || !trustedCaller(caller) || host == null ||
            !CodiHelperPolicy.token(token)
        ) {
            Log.w(TAG, "Rejected connect request")
            cancel()
            return
        }
        if (CodiHelperPolicy.relinkWithoutAsking(ConfigManager.getInstance(this).reverseConnectionUrl, url)) {
            Log.i(TAG, "Re-linking with a new key for the already chosen Codi server")
            connect(url!!, token!!)
            return
        }
        val dialog = AlertDialog.Builder(this)
            .setTitle(R.string.codi_connect_title)
            .setMessage(getString(R.string.codi_connect_message, host))
            .setPositiveButton(R.string.codi_connect_positive) { _, _ -> connect(url!!, token!!) }
            .setNegativeButton(R.string.cancel) { _, _ -> cancel() }
            .setOnCancelListener { cancel() }
            .create()
        dialog.show()
        // Ignore taps that arrive through another app's overlay (tapjacking).
        dialog.getButton(AlertDialog.BUTTON_POSITIVE)?.filterTouchesWhenObscured = true
    }

    private fun connect(url: String, token: String) {
        val config = ConfigManager.getInstance(this)
        config.reconnectAfterRestartEnabled = true
        val values = ContentValues().apply {
            put("url", url)
            put("token", token)
            put("enabled", true)
        }
        val saved = handleReverseConnectionConfigInsert(this, config, values) is ApiResponse.Success
        // Only when accessibility is still off: turning it on next is what brings the person back to Codi.
        if (saved && MobilerunAccessibilityService.getInstance() == null) markReturnToCodi(this)
        if (saved) askBatteryExemptionOnce()
        if (!saved) {
            Toast.makeText(this, R.string.codi_connect_failed, Toast.LENGTH_LONG).show()
        }
        setResult(if (saved) RESULT_OK else RESULT_CANCELED)
        finish()
    }

    /** Pair once, stay connected: doze would otherwise drop the socket while the screen is off. Asked one time only. */
    @android.annotation.SuppressLint("BatteryLife")
    private fun askBatteryExemptionOnce() {
        val prefs = getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val exempt = getSystemService(PowerManager::class.java)?.isIgnoringBatteryOptimizations(packageName) == true
        if (!CodiHelperPolicy.shouldAskBatteryExemption(true, exempt, prefs.getBoolean(BATTERY_ASKED, false))) return
        prefs.edit().putBoolean(BATTERY_ASKED, true).apply()
        try {
            startActivity(
                Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:$packageName"))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        } catch (e: Exception) {
            Log.w(TAG, "Could not ask for battery optimization exemption", e)
        }
    }

    private fun cancel() {
        setResult(RESULT_CANCELED)
        finish()
    }

    /** The caller's current signing certificate must match the build-time pin. */
    @Suppress("DEPRECATION")
    private fun trustedCaller(pkg: String): Boolean {
        val signatures: Array<Signature>? = try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val info = packageManager.getPackageInfo(pkg, PackageManager.GET_SIGNING_CERTIFICATES)
                val signing = info.signingInfo ?: return false
                if (signing.hasMultipleSigners()) return false
                signing.apkContentsSigners
            } else {
                packageManager.getPackageInfo(pkg, PackageManager.GET_SIGNATURES).signatures
            }
        } catch (missing: PackageManager.NameNotFoundException) {
            return false
        }
        if (signatures == null || signatures.size != 1) return false
        val actual = CodiHelperPolicy.certDigest(signatures[0].toByteArray())
        return CodiHelperPolicy.trustedCert(BuildConfig.CODI_CERT_SHA256, actual)
    }

    companion object {
        private const val TAG = "ConnectFromCodi"
        private const val PREFS = "codi_helper"
        private const val RETURN_AT = "return_to_codi_at"
        private const val BATTERY_ASKED = "battery_exemption_asked"

        /** Codi just paired: when accessibility is turned on soon after, go back to Codi's 「내 폰 연결」 by itself. */
        fun markReturnToCodi(context: Context) {
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .putLong(RETURN_AT, System.currentTimeMillis()).apply()
        }

        /** Called when the accessibility service connects. Opens Codi once, only right after a Codi pairing. */
        fun returnToCodiIfPending(context: Context) {
            val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            val markedAt = prefs.getLong(RETURN_AT, 0L)
            if (markedAt == 0L) return
            prefs.edit().remove(RETURN_AT).apply()
            if (!CodiHelperPolicy.shouldReturnToCodi(markedAt, System.currentTimeMillis())) return
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(CodiHelperPolicy.CODI_PHONE_LINK))
                .setPackage(BuildConfig.CODI_PACKAGE)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            try {
                context.startActivity(intent)
            } catch (e: Exception) {
                Log.w(TAG, "Could not return to Codi", e)
            }
        }
    }
}
