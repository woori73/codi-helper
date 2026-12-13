package com.mobilerun.portal.codi

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 코디 도우미는 코디의 기능처럼 보여야 한다: 사용자가 보는 문구(res/values*/strings.xml)에
 * 원본 앱의 회사·제품 이름이 없어야 한다. 원본 저작권 표시는 「오픈소스 라이선스」 화면 한 곳에만 둔다(AGPL-3.0).
 */
class CodiBrandStringsTest {
    private val upstreamBrand = Regex("mobilerun|droidrun|portal", RegexOption.IGNORE_CASE)
    private val stringEntry = Regex("""<string\s+name="([^"]+)"[^>]*>(.*?)</string>""", RegexOption.DOT_MATCHES_ALL)

    /** The only string allowed (and required) to name the upstream project: the license attribution. */
    private val licenseKey = "codi_license_notice"

    private fun resDir(): File =
        listOf(File("src/main/res"), File("app/src/main/res")).first { it.isDirectory }

    private fun stringFiles(): List<File> =
        resDir().listFiles { f -> f.isDirectory && f.name.startsWith("values") }.orEmpty()
            .map { File(it, "strings.xml") }
            .filter { it.isFile }

    private fun entries(file: File): Map<String, String> =
        stringEntry.findAll(file.readText()).associate { it.groupValues[1] to it.groupValues[2] }

    @Test
    fun userFacingStrings_doNotNameUpstreamBrand() {
        // given
        val files = stringFiles()
        assertTrue("strings.xml files not found", files.isNotEmpty())
        // when
        val offenders = files.flatMap { file ->
            entries(file)
                .filter { (key, value) -> key != licenseKey && upstreamBrand.containsMatchIn(value) }
                .map { (key, value) -> "${file.parentFile.name}/$key: $value" }
        }
        // then
        assertTrue("Upstream brand in user-facing strings:\n" + offenders.joinToString("\n"), offenders.isEmpty())
    }

    @Test
    fun appName_isCodiHelperInEveryLocale() {
        // given
        val files = stringFiles().filter { entries(it).containsKey("app_name") }
        // when
        val names = files.map { entries(it).getValue("app_name") }
        // then
        assertTrue(names.isNotEmpty())
        assertTrue("app_name: $names", names.all { it == "코디 도우미" })
    }

    @Test
    fun licenseNotice_keepsUpstreamAttribution() {
        // given
        val notices = stringFiles().mapNotNull { entries(it)[licenseKey] }
        // when / then (AGPL-3.0: keep the original copyright notice and license name)
        assertTrue(notices.isNotEmpty())
        notices.forEach { notice ->
            assertTrue(notice, notice.contains("Copyright (C) 2025 Niels Schmidt"))
            assertTrue(notice, notice.contains("AGPL-3.0"))
        }
    }
}
