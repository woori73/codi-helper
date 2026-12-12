package com.mobilerun.portal.codi

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CodiBubblePolicyTest {
    private val codi = "kr.co.feel2real.codi"

    private fun state() = CodiBubbleState(codi, taskIdleMs = 10_000L, callMaxMs = 60_000L)

    @Test
    fun remoteCommand_phoneControlShowsTaskBubbleOverOtherApp() {
        // given
        val state = state()
        state.onForegroundApp("com.kakao.talk")
        // when
        val counted = state.onRemoteCommand("tap", now = 1_000L)
        // then
        assertTrue(counted)
        assertEquals(CodiBubbleReason.TASK, state.visibleReason(1_000L))
    }

    @Test
    fun remoteCommand_nonControlMethodsDoNotShowBubble() {
        // given
        val state = state()
        // when
        val counted = listOf("version", "webrtc/keepAlive", "packages", "clipboard/get", "time")
            .map { state.onRemoteCommand(it, now = 1_000L) }
        // then
        assertTrue(counted.none { it })
        assertNull(state.visibleReason(1_000L))
    }

    @Test
    fun remoteCommand_normalizesActionPrefixes() {
        // given / when / then
        assertTrue(CodiBubbleState.countsAsPhoneControl("/action/tap"))
        assertTrue(CodiBubbleState.countsAsPhoneControl("action.keyboard/input"))
        assertTrue(CodiBubbleState.countsAsPhoneControl("STATE"))
        assertFalse(CodiBubbleState.countsAsPhoneControl("sms/send"))
    }

    @Test
    fun task_hidesAfterIdleTimeoutAndEachCommandExtendsIt() {
        // given
        val state = state()
        state.onRemoteCommand("state", now = 0L)
        // when
        state.onRemoteCommand("tap", now = 8_000L)
        // then
        assertEquals(CodiBubbleReason.TASK, state.visibleReason(17_999L))
        assertNull(state.visibleReason(18_000L))
    }

    @Test
    fun task_explicitHideEndsItImmediately() {
        // given
        val state = state()
        state.onRemoteCommand("tap", now = 0L)
        // when
        state.hide(CodiBubbleReason.TASK)
        // then
        assertNull(state.visibleReason(1L))
    }

    @Test
    fun codiInFront_hidesBubbleAndLeavingCodiShowsItAgain() {
        // given
        val state = state()
        state.show(CodiBubbleReason.CALL, now = 0L)
        // when
        state.onForegroundApp(codi)
        val inCodi = state.visibleReason(1L)
        state.onForegroundApp("com.android.chrome")
        val inChrome = state.visibleReason(2L)
        // then
        assertNull(inCodi)
        assertEquals(CodiBubbleReason.CALL, inChrome)
    }

    @Test
    fun foreground_blankPackageIsIgnored() {
        // given
        val state = state()
        state.onForegroundApp(codi)
        state.show(CodiBubbleReason.TASK, now = 0L)
        // when
        state.onForegroundApp(" ")
        state.onForegroundApp(null)
        // then
        assertNull(state.visibleReason(1L))
    }

    @Test
    fun call_winsOverTaskAndHideCallLeavesTask() {
        // given
        val state = state()
        state.onRemoteCommand("tap", now = 0L)
        state.show(CodiBubbleReason.CALL, now = 0L)
        // when
        val both = state.visibleReason(1L)
        state.hide(CodiBubbleReason.CALL)
        val afterCallHide = state.visibleReason(1L)
        // then
        assertEquals(CodiBubbleReason.CALL, both)
        assertEquals(CodiBubbleReason.TASK, afterCallHide)
    }

    @Test
    fun call_expiresAfterSafetyMaxAndHideAllClearsEverything() {
        // given
        val state = state()
        state.show(CodiBubbleReason.CALL, now = 0L)
        // when / then
        assertEquals(CodiBubbleReason.CALL, state.visibleReason(59_999L))
        assertNull(state.visibleReason(60_000L))
        state.show(CodiBubbleReason.CALL, now = 70_000L)
        state.onRemoteCommand("tap", now = 70_000L)
        state.hide(null)
        assertNull(state.visibleReason(70_001L))
    }

    @Test
    fun nextExpiryDelay_pointsAtEarliestPendingExpiry() {
        // given
        val state = state()
        // when
        val none = state.nextExpiryDelay(0L)
        state.show(CodiBubbleReason.CALL, now = 0L)
        state.onRemoteCommand("tap", now = 1_000L)
        // then
        assertNull(none)
        assertEquals(10_000L, state.nextExpiryDelay(1_000L))
        assertEquals(49_000L, state.nextExpiryDelay(11_000L))
        assertNull(state.nextExpiryDelay(60_000L))
    }

    @Test
    fun gesturePassThrough_onlyForTapAndSwipe() {
        // given / when / then
        assertEquals(500L, CodiBubbleState.gesturePassThroughMs("tap", 0))
        assertEquals(700L, CodiBubbleState.gesturePassThroughMs("swipe", 300))
        assertEquals(10_400L, CodiBubbleState.gesturePassThroughMs("swipe", 999_999))
        assertNull(CodiBubbleState.gesturePassThroughMs("state", 300))
    }

    @Test
    fun reason_parse() {
        // given / when / then
        assertEquals(CodiBubbleReason.CALL, CodiBubbleReason.parse(" Call "))
        assertEquals(CodiBubbleReason.TASK, CodiBubbleReason.parse("task"))
        assertNull(CodiBubbleReason.parse("other"))
        assertNull(CodiBubbleReason.parse(null))
    }

    @Test
    fun api_parseShowAndHide() {
        // given / when / then
        assertEquals(
            CodiBubbleApi.Request.Show(CodiBubbleReason.CALL),
            CodiBubbleApi.parse("SHOW_CODI_BUBBLE", null, "call"),
        )
        assertEquals(
            CodiBubbleApi.Request.Show(CodiBubbleReason.TASK),
            CodiBubbleApi.parse("SHOW_CODI_BUBBLE", "task", null),
        )
        assertNull(CodiBubbleApi.parse("SHOW_CODI_BUBBLE", null, null))
        assertEquals(CodiBubbleApi.Request.Hide(null), CodiBubbleApi.parse("HIDE_CODI_BUBBLE", null, null))
        assertEquals(
            CodiBubbleApi.Request.Hide(CodiBubbleReason.CALL),
            CodiBubbleApi.parse("HIDE_CODI_BUBBLE", null, "call"),
        )
        assertNull(CodiBubbleApi.parse("HIDE_CODI_BUBBLE", null, "bogus"))
        assertNull(CodiBubbleApi.parse("OPEN_SOMETHING", null, "call"))
    }

    @Test
    fun api_callerMustBeOnlyTheCodiPackage() {
        // given / when / then
        assertTrue(CodiBubbleApi.callerIsCodiPackage(arrayOf(codi), codi))
        assertFalse(CodiBubbleApi.callerIsCodiPackage(null, codi))
        assertFalse(CodiBubbleApi.callerIsCodiPackage(arrayOf(), codi))
        assertFalse(CodiBubbleApi.callerIsCodiPackage(arrayOf("com.evil"), codi))
        assertFalse(CodiBubbleApi.callerIsCodiPackage(arrayOf(codi, "com.evil"), codi))
    }
}
