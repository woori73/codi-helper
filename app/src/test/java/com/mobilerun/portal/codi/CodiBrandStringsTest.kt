package com.mobilerun.portal.codi

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 코디 도우미는 코디의 기능처럼 보여야 한다: 사용자가 보는 문구(res/values 폴더들의 strings.xml)에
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

    /** Strings the screens use: @string refs in layouts/xml and R.string refs in the main screen code. */
    private fun usedKeys(): Set<String> {
        val res = resDir()
        val xmlRefs = listOf("layout", "xml")
            .flatMap { File(res, it).listFiles().orEmpty().toList() }
            .flatMap { Regex("""@string/(\w+)""").findAll(it.readText()).map { m -> m.groupValues[1] }.toList() }
        val mainActivity = File(res.parentFile, "java/com/mobilerun/portal/ui/MainActivity.kt")
        val codeRefs = Regex("""R\.string\.(\w+)""").findAll(mainActivity.readText()).map { it.groupValues[1] }.toList()
        return (xmlRefs + codeRefs).toSet()
    }

    /** Technical values that stay the same in Korean (paths, HTTP methods, commands). */
    private fun isTechnical(value: String): Boolean =
        value.startsWith("/") || !Regex("[A-Za-z]{3,}").containsMatchIn(value) ||
            value in setOf("GET", "POST", "WebSocket URL") || value.startsWith("adb ")

    @Test
    fun screenStrings_allHaveKoreanTranslation() {
        // given
        val english = entries(File(resDir(), "values/strings.xml"))
        val korean = entries(File(resDir(), "values-ko/strings.xml"))
        val used = usedKeys().filter { it in english }
        assertTrue("no screen strings found", used.size > 100)
        // when
        val missing = used.filter { it !in korean }
        val untranslated = used.filter { it in korean && korean[it] == english[it] && !isTechnical(english.getValue(it)) }
        // then
        assertTrue("values-ko missing: $missing", missing.isEmpty())
        assertTrue("values-ko still English: $untranslated", untranslated.isEmpty())
    }

    @Test
    fun mainScreenWords_areShortKorean() {
        // given: words the owner saw in English on a Korean phone (2026-12-13)
        val korean = entries(File(resDir(), "values-ko/strings.xml"))
        // when / then
        assertEquals("화면 조작 권한", korean["accessibility_service"])
        assertEquals("화면 읽기 시험", korean["test_fetching"])
        assertEquals("조작", korean["controls_header"])
        assertEquals("화면 번호 표시", korean["overlay_label"])
        assertEquals("위치 보정", korean["overlay_offset_label"])
        assertEquals("코디와 연결됨", korean["main_connected_to_cloud"])
        assertEquals("연결 끊기", korean["main_disconnect"])
        assertEquals("로그아웃", korean["sign_out"])
        assertEquals("선택", korean["select_keyboard"])
        assertEquals("초기화", korean["reset_button"])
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
