package com.mobilerun.portal.codi

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CodiCrashGuardTest {
    private fun errorFrom(className: String): Throwable = IllegalStateException("boom").apply {
        stackTrace = arrayOf(StackTraceElement(className, "attach", "X.kt", 1))
    }

    @Test
    fun fromBubble_trueForBubbleFrameOrBubbleCause() {
        // given
        val direct = errorFrom("kr.co.feel2real.codi.helper.CodiBubbleController")
        val wrapped = RuntimeException("outer", errorFrom("kr.co.feel2real.codi.helper.CodiBubbleController\$DragOrTap"))
            .apply { stackTrace = arrayOf(StackTraceElement("android.os.Handler", "dispatch", "H.java", 1)) }
        // when / then
        assertTrue(CodiCrashGuard.fromBubble(direct))
        assertTrue(CodiCrashGuard.fromBubble(wrapped))
    }

    @Test
    fun fromBubble_falseForOtherCodeAndNull() {
        // given
        val other = errorFrom("com.mobilerun.portal.service.MobilerunAccessibilityService")
        // when / then
        assertFalse(CodiCrashGuard.fromBubble(other))
        assertFalse(CodiCrashGuard.fromBubble(null))
    }

    @Test
    fun bubbleDisabled_onlyForTheVersionThatFailed() {
        // given
        val failedIn = 114
        // when / then
        assertTrue(CodiCrashGuard.bubbleDisabled(failedIn, 114))
        assertFalse(CodiCrashGuard.bubbleDisabled(failedIn, 115))
        assertFalse(CodiCrashGuard.bubbleDisabled(CodiCrashGuard.NONE, 114))
    }
}
