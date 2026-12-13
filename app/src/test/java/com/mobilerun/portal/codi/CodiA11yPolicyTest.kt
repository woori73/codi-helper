package com.mobilerun.portal.codi

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CodiA11yPolicyTest {
    private val pkg = "kr.co.feel2real.codi.helper"
    private val cls = "com.mobilerun.portal.service.MobilerunAccessibilityService"

    @Test
    fun enabledInSettings_findsHelperAmongOtherServices() {
        // given
        val setting = "com.samsung.accessibility/.Foo:$pkg/$cls:com.other/.Bar"
        // when
        val enabled = CodiA11yPolicy.enabledInSettings(setting, pkg, cls)
        // then
        assertTrue(enabled)
    }

    @Test
    fun enabledInSettings_falseWhenMissingEmptyOrOnlyOthers() {
        // given
        val settings = listOf(null, "", "   ", "com.other/.Bar", "$pkg/com.mobilerun.portal.service.Other")
        // when / then
        settings.forEach { assertFalse(it.toString(), CodiA11yPolicy.enabledInSettings(it, pkg, cls)) }
    }

    @Test
    fun enabledInSettings_acceptsShortFormAndAnyCase() {
        // given
        val shortPkg = "com.mobilerun.portal"
        // when / then
        assertTrue(CodiA11yPolicy.enabledInSettings("$shortPkg/.service.MobilerunAccessibilityService", shortPkg, cls))
        assertTrue(CodiA11yPolicy.enabledInSettings("${pkg.uppercase()}/$cls", pkg, cls))
    }

    @Test
    fun state_boundWinsThenSettingThenOff() {
        // given / when / then
        assertEquals(CodiA11yState.ON, CodiA11yState.of(bound = true, enabledInSettings = false))
        assertEquals(CodiA11yState.ON, CodiA11yState.of(bound = true, enabledInSettings = true))
        assertEquals(CodiA11yState.NOT_RUNNING, CodiA11yState.of(bound = false, enabledInSettings = true))
        assertEquals(CodiA11yState.OFF, CodiA11yState.of(bound = false, enabledInSettings = false))
        assertEquals("not_running", CodiA11yState.NOT_RUNNING.wire)
    }

    @Test
    fun statusMethod_isNotBlockedForCodi() {
        // given
        val method = CodiA11yPolicy.STATUS_METHOD
        // when / then
        assertFalse(CodiHelperPolicy.blocksMethod(method))
    }
}
