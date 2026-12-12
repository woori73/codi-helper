package com.mobilerun.portal.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppLanguageTest {
    @Test
    fun switchesToKorean_whenEnglishWasSavedByOldBuild() {
        // given
        val saved = "en"
        // when
        val result = AppLanguage.shouldSwitchToKorean(alreadySwitched = false, savedTag = saved)
        // then
        assertTrue(result)
    }

    @Test
    fun switchesToKorean_whenNothingSaved() {
        // given / when
        val result = AppLanguage.shouldSwitchToKorean(alreadySwitched = false, savedTag = null)
        // then
        assertTrue(result)
    }

    @Test
    fun keepsUserChoice_afterFirstSwitch() {
        // given: the user picked English in Settings after the one-time switch
        // when
        val result = AppLanguage.shouldSwitchToKorean(alreadySwitched = true, savedTag = "en")
        // then
        assertFalse(result)
    }
}
