/*
 * 코디 도우미 (Codi Helper) — a modified version of Mobilerun Portal.
 * Mobilerun Portal: Copyright (C) 2025 Niels Schmidt.
 * Modifications: Copyright (C) 2026 Feel2Real (woori73/codi-helper).
 * Licensed under the GNU Affero General Public License v3.0 (see LICENSE).
 */
package kr.co.feel2real.codi.helper

import android.content.Context
import android.content.pm.PackageManager
import android.content.pm.Signature
import android.os.Build
import com.mobilerun.portal.BuildConfig
import com.mobilerun.portal.codi.CodiHelperPolicy

/** Checks that a caller really is the Codi app: the pinned Codi package signed with the pinned certificate. */
object CodiCaller {
    /** The package's current signing certificate must match the build-time pin (empty pin = never). */
    @Suppress("DEPRECATION")
    fun trustedCert(context: Context, pkg: String): Boolean {
        val packageManager = context.packageManager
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
}
