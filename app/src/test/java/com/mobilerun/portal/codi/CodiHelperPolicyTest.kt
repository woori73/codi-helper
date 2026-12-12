package com.mobilerun.portal.codi

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CodiHelperPolicyTest {
    private val hosts = CodiHelperPolicy.allowedHosts("feel2real.co.kr")
    private val pin = "AB".repeat(32)

    @Test
    fun socketUrl_acceptsOnlyAllowedWssPhonePortal() {
        // given
        val good = "wss://feel2real.co.kr/ws/phone-portal"
        // when / then
        assertTrue(CodiHelperPolicy.socketUrl(good, hosts))
        assertEquals("feel2real.co.kr", CodiHelperPolicy.displayHost(good, hosts))
    }

    @Test
    fun socketUrl_rejectsOtherSchemeHostPortPathQueryAndUserInfo() {
        // given
        val bad = listOf(
            null,
            "ws://feel2real.co.kr/ws/phone-portal",
            "https://feel2real.co.kr/ws/phone-portal",
            "wss://evil.example/ws/phone-portal",
            "wss://feel2real.co.kr.evil.example/ws/phone-portal",
            "wss://feel2real.co.kr:8443/ws/phone-portal",
            "wss://feel2real.co.kr/ws/other",
            "wss://feel2real.co.kr/ws/phone-portal?x=1",
            "wss://feel2real.co.kr/ws/phone-portal#x",
            "wss://user@feel2real.co.kr/ws/phone-portal",
            "wss://feel2real.co.kr/ws/phone-portal/" + "a".repeat(600),
            "not a url",
        )
        // when / then
        bad.forEach { url ->
            assertFalse(url.toString(), CodiHelperPolicy.socketUrl(url, hosts))
            assertNull(CodiHelperPolicy.displayHost(url, hosts))
        }
    }

    @Test
    fun allowedHosts_trimsLowercasesAndDropsBlanks() {
        // given
        val csv = " Feel2Real.co.kr, ,www.feel2real.co.kr "
        // when
        val parsed = CodiHelperPolicy.allowedHosts(csv)
        // then
        assertEquals(setOf("feel2real.co.kr", "www.feel2real.co.kr"), parsed)
    }

    @Test
    fun token_matchesCodiKeyShapeOnly() {
        // given
        val good = "f2rp_" + "a".repeat(43)
        // when / then
        assertTrue(CodiHelperPolicy.token(good))
        assertFalse(CodiHelperPolicy.token(null))
        assertFalse(CodiHelperPolicy.token("f2rp_short"))
        assertFalse(CodiHelperPolicy.token("sk_" + "a".repeat(43)))
        assertFalse(CodiHelperPolicy.token(good + " "))
    }

    @Test
    fun trustedCert_requiresConfiguredMatchingPin() {
        // given
        val actual = pin
        // when / then
        assertTrue(CodiHelperPolicy.trustedCert(pin, actual))
        assertTrue(CodiHelperPolicy.trustedCert(pin.chunked(2).joinToString(":").lowercase(), actual))
        assertFalse(CodiHelperPolicy.trustedCert("", actual))
        assertFalse(CodiHelperPolicy.trustedCert(null, actual))
        assertFalse(CodiHelperPolicy.trustedCert(pin, "CD".repeat(32)))
        assertFalse(CodiHelperPolicy.trustedCert("AB", "AB"))
    }

    @Test
    fun certDigest_isUpperHexSha256() {
        // given
        val bytes = "abc".toByteArray()
        // when
        val digest = CodiHelperPolicy.certDigest(bytes)
        // then
        assertEquals("BA7816BF8F01CFEA414140DE5DAE2223B00361A396177A9CB410FF61F20015AD", digest)
    }

    @Test
    fun blocksMethod_blocksRemovedPermissionFeaturesOnly() {
        // given
        val blocked = listOf("sms/send", "/action/sms/status", "triggers/rules/list", "files/list", "location/get", "install")
        val allowed = listOf("tap", "swipe", "state", "screenshot", "global", "app", "keyboard/input", "packages")
        // when / then
        blocked.forEach { assertTrue(it, CodiHelperPolicy.blocksMethod(it)) }
        allowed.forEach { assertFalse(it, CodiHelperPolicy.blocksMethod(it)) }
    }

    @Test
    fun shouldReturnToCodi_onlyRightAfterCodiPaired() {
        // given
        val pairedAt = 1_000_000L
        val window = CodiHelperPolicy.RETURN_WINDOW_MS

        // when / then
        assertTrue(CodiHelperPolicy.shouldReturnToCodi(pairedAt, pairedAt + 60_000L))
        assertTrue(CodiHelperPolicy.shouldReturnToCodi(pairedAt, pairedAt + window))
        assertFalse(CodiHelperPolicy.shouldReturnToCodi(pairedAt, pairedAt + window + 1))
        assertFalse(CodiHelperPolicy.shouldReturnToCodi(0L, pairedAt))
        assertFalse(CodiHelperPolicy.shouldReturnToCodi(pairedAt, pairedAt - 1))
        assertEquals("codi://phone", CodiHelperPolicy.CODI_PHONE_LINK)
    }

    @Test
    fun shouldAskBatteryExemption_onlyOnceAfterASavedPairingWhenNotExempt() {
        // given / when / then
        assertTrue(CodiHelperPolicy.shouldAskBatteryExemption(saved = true, alreadyExempt = false, askedBefore = false))
        assertFalse(CodiHelperPolicy.shouldAskBatteryExemption(saved = false, alreadyExempt = false, askedBefore = false))
        assertFalse(CodiHelperPolicy.shouldAskBatteryExemption(saved = true, alreadyExempt = true, askedBefore = false))
        assertFalse(CodiHelperPolicy.shouldAskBatteryExemption(saved = true, alreadyExempt = false, askedBefore = true))
    }

    @Test
    fun relinkWithoutAsking_onlyForTheSameAlreadyChosenCodiServer() {
        // given
        val codi = "wss://feel2real.co.kr/ws/phone-portal"
        // when / then
        assertTrue(CodiHelperPolicy.relinkWithoutAsking(codi, codi))
        assertFalse(CodiHelperPolicy.relinkWithoutAsking(null, codi))
        assertFalse(CodiHelperPolicy.relinkWithoutAsking("", codi))
        assertFalse(CodiHelperPolicy.relinkWithoutAsking("wss://api.mobilerun.ai/v1/providers/personal/join", codi))
        assertFalse(CodiHelperPolicy.relinkWithoutAsking(codi, null))
    }
}
