/*
 * 코디 도우미 (Codi Helper) — a modified version of Mobilerun Portal.
 * Mobilerun Portal: Copyright (C) 2025 Niels Schmidt.
 * Modifications: Copyright (C) 2026 Feel2Real (woori73/codi-helper).
 * Licensed under the GNU Affero General Public License v3.0 (see LICENSE).
 */
package com.mobilerun.portal.codi

import android.app.Activity
import android.os.Bundle
import android.text.util.Linkify
import android.util.TypedValue
import android.widget.ScrollView
import android.widget.TextView
import com.mobilerun.portal.R

/**
 * 「오픈소스 라이선스」: original copyright, AGPL-3.0 notice, where to get this fork's source,
 * and the full license texts bundled in assets/licenses.
 */
class OpenSourceLicensesActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        title = getString(R.string.codi_open_source_licenses)
        val pad = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, 20f, resources.displayMetrics).toInt()
        val text = TextView(this).apply {
            setPadding(pad, pad, pad, pad)
            setTextIsSelectable(true)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            setTextColor(getColor(R.color.text_white))
            text = buildString {
                append(getString(R.string.codi_license_notice))
                LICENSE_FILES.forEach { (title, file) ->
                    append("\n\n────────\n").append(title).append("\n\n")
                    append(readAsset("licenses/$file"))
                }
            }
            Linkify.addLinks(this, Linkify.WEB_URLS)
        }
        setContentView(
            ScrollView(this).apply {
                setBackgroundColor(getColor(R.color.background_primary))
                addView(text)
            },
        )
    }

    private fun readAsset(path: String): String =
        runCatching { assets.open(path).bufferedReader().use { it.readText() } }.getOrDefault("")

    companion object {
        private val LICENSE_FILES = listOf(
            "GNU Affero General Public License v3.0" to "AGPL-3.0.txt",
            "Geist (SIL Open Font License 1.1)" to "geist-OFL.txt",
            "IBM Plex Mono (SIL Open Font License 1.1)" to "ibm-plex-mono-OFL.txt",
            "Anonymous Pro (SIL Open Font License 1.1)" to "anonymous-pro-OFL.txt",
            "Abhaya Libre (SIL Open Font License 1.1)" to "abhaya-libre-OFL.txt",
        )
    }
}
