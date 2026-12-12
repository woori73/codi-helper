package com.mobilerun.portal.ui

import androidx.annotation.StringRes
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import com.mobilerun.portal.R

/** Portal UI language: Korean (코디 도우미 default) unless the user picks another one in Settings. */
object AppLanguage {
    /** [nativeName] is shown as is; [name] is translated into the current UI language. */
    data class Option(val tag: String, @StringRes val nativeName: Int, @StringRes val name: Int)

    val OPTIONS = listOf(
        Option("en", R.string.language_english, R.string.language_name_english),
        Option("ko", R.string.language_korean, R.string.language_name_korean),
    )

    fun current(): Option {
        val tag = AppCompatDelegate.getApplicationLocales()[0]?.language
        return OPTIONS.firstOrNull { it.tag == tag } ?: OPTIONS.first()
    }

    fun set(tag: String) {
        AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(tag))
    }

    /** 코디 도우미: Korean users first. The upstream default was English, which showed an English first screen. */
    const val DEFAULT_TAG = "ko"

    private const val PREFS = "codi_language"
    private const val KOREAN_SET = "korean_default_v1"

    /**
     * Older builds saved English as the app language, so Codi's connect dialog showed English even on Korean phones.
     * Switch once to Korean when nothing or English is saved; a later choice in Settings is kept.
     */
    fun shouldSwitchToKorean(alreadySwitched: Boolean, savedTag: String?): Boolean =
        !alreadySwitched && (savedTag.isNullOrEmpty() || savedTag == "en")

    /** Called from the Application so every screen (also the connect dialog opened by Codi) starts in Korean. */
    fun applyKoreanOnce(context: android.content.Context) {
        val prefs = context.getSharedPreferences(PREFS, android.content.Context.MODE_PRIVATE)
        val saved = AppCompatDelegate.getApplicationLocales()[0]?.language
        if (shouldSwitchToKorean(prefs.getBoolean(KOREAN_SET, false), saved)) set(DEFAULT_TAG)
        prefs.edit().putBoolean(KOREAN_SET, true).apply()
    }

    /** Call after super.onCreate so the saved choice is loaded on API < 33. */
    fun applyDefault() {
        if (AppCompatDelegate.getApplicationLocales().isEmpty) set(DEFAULT_TAG)
    }
}
