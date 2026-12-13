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

    /**
     * v1 ran in Application.onCreate through AppCompatDelegate. On Android 13+ AppCompat only reaches the
     * LocaleManager through a live activity, so at that point it read "nothing saved", changed nothing and still
     * marked the switch as done — phones that had English saved kept the English main screen. v2 runs once more.
     */
    private const val KOREAN_SET = "korean_default_v2"

    /**
     * Older builds saved English as the app language, so Codi's connect dialog showed English even on Korean phones.
     * Switch once to Korean when nothing or English is saved; a later choice in Settings is kept.
     */
    fun shouldSwitchToKorean(alreadySwitched: Boolean, savedTag: String?): Boolean =
        !alreadySwitched && (savedTag.isNullOrEmpty() || savedTag == "en")

    /** Called from the Application so every screen (also the connect dialog opened by Codi) starts in Korean. */
    fun applyKoreanOnce(context: android.content.Context) {
        val prefs = context.getSharedPreferences(PREFS, android.content.Context.MODE_PRIVATE)
        if (shouldSwitchToKorean(prefs.getBoolean(KOREAN_SET, false), savedTag(context))) {
            setFromApplication(context, DEFAULT_TAG)
        }
        prefs.edit().putBoolean(KOREAN_SET, true).apply()
    }

    /** Saved per-app language. Android 13+: ask the system directly (works before any activity exists). */
    private fun savedTag(context: android.content.Context): String? =
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
            context.getSystemService(android.app.LocaleManager::class.java)?.applicationLocales?.get(0)?.language
        } else {
            AppCompatDelegate.getApplicationLocales()[0]?.language
        }

    private fun setFromApplication(context: android.content.Context, tag: String) {
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
            context.getSystemService(android.app.LocaleManager::class.java)
                ?.setApplicationLocales(android.os.LocaleList.forLanguageTags(tag))
        } else {
            set(tag)
        }
    }

    /** Call after super.onCreate so the saved choice is loaded on API < 33. */
    fun applyDefault() {
        if (AppCompatDelegate.getApplicationLocales().isEmpty) set(DEFAULT_TAG)
    }
}
