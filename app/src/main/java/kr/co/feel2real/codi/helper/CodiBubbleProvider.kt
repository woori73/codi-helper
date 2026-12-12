/*
 * 코디 도우미 (Codi Helper) — a modified version of Mobilerun Portal.
 * Mobilerun Portal: Copyright (C) 2025 Niels Schmidt.
 * Modifications: Copyright (C) 2026 Feel2Real (woori73/codi-helper).
 * Licensed under the GNU Affero General Public License v3.0 (see LICENSE).
 */
package kr.co.feel2real.codi.helper

import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.net.Uri
import android.os.Binder
import android.os.Bundle
import android.util.Log
import com.mobilerun.portal.BuildConfig
import com.mobilerun.portal.codi.CodiBubbleApi
import com.mobilerun.portal.service.MobilerunAccessibilityService

/**
 * Lets the Codi app show/hide the floating Codi bubble (e.g. during a voice call, when the person leaves Codi):
 *
 *   contentResolver.call(Uri.parse("content://kr.co.feel2real.codi.helper.bubble"),
 *       "SHOW_CODI_BUBBLE" | "HIDE_CODI_BUBBLE", null, bundleOf("reason" to "call" | "task"))
 *
 * Only the Codi package signed with the pinned certificate is served (checked on the binder calling uid, which
 * the OS sets and a caller cannot fake). Everything else gets result "error" and nothing changes. No data is read
 * or returned; the query/insert/update/delete surface is empty.
 */
class CodiBubbleProvider : ContentProvider() {

    override fun onCreate(): Boolean = true

    override fun call(method: String, arg: String?, extras: Bundle?): Bundle {
        val context = context ?: return result(CodiBubbleApi.RESULT_ERROR, "not_ready")
        val packages = context.packageManager.getPackagesForUid(Binder.getCallingUid())
        val trusted = CodiBubbleApi.callerIsCodiPackage(packages, BuildConfig.CODI_PACKAGE) &&
            CodiCaller.trustedCert(context, BuildConfig.CODI_PACKAGE)
        if (!trusted) {
            Log.w(TAG, "Rejected bubble call")
            return result(CodiBubbleApi.RESULT_ERROR, "untrusted_caller")
        }
        val request = CodiBubbleApi.parse(method, arg, extras?.getString(CodiBubbleApi.EXTRA_REASON))
            ?: return result(CodiBubbleApi.RESULT_ERROR, "bad_request")
        val bubble = MobilerunAccessibilityService.getInstance()?.codiBubble
            ?: return result(CodiBubbleApi.RESULT_ERROR, "accessibility_off")
        when (request) {
            is CodiBubbleApi.Request.Show -> bubble.show(request.reason)
            is CodiBubbleApi.Request.Hide -> bubble.hide(request.reason)
        }
        return result(CodiBubbleApi.RESULT_OK, null)
    }

    private fun result(status: String, error: String?) = Bundle().apply {
        putString("result", status)
        if (error != null) putString("error", error)
    }

    override fun query(
        uri: Uri, projection: Array<out String>?, selection: String?, selectionArgs: Array<out String>?,
        sortOrder: String?,
    ): Cursor? = null

    override fun getType(uri: Uri): String? = null

    override fun insert(uri: Uri, values: ContentValues?): Uri? = null

    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0

    override fun update(
        uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?,
    ): Int = 0

    private companion object {
        const val TAG = "CodiBubbleProvider"
    }
}
