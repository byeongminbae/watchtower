package kr.byeongmin.watchtower.detekt

import dev.detekt.test.TestConfig
import dev.detekt.test.lint
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
import kotlin.test.Test
import kotlin.test.assertEquals

class LintSuppressionTest {
    private val rule = LintSuppression(TestConfig())

    @ParameterizedTest
    @ValueSource(
        strings = [
            "@Suppress(\"MagicNumber\")\nfun a() {\n}",
            "@Suppress(\"detekt:MagicNumber\")\nfun a() {\n}",
            "@Suppress(\"all\")\nfun a() {\n}",
            "@SuppressWarnings(\"ktlint:standard:max-line-length\")\nfun a() {\n}",
            "@file:Suppress(\"watchtower\")\n\nfun a() {\n}",
        ],
    )
    fun `lint 규칙이나 규칙 묶음 이름을 끄면 보고함`(code: String) {
        // when
        val findings = rule.lint(code, compile = false)

        // then
        assertEquals(1, findings.size)
    }

    @Test
    fun `컴파일러 경고 이름만 끄면 보고하지 않음`() {
        // when
        val findings = rule.lint("@Suppress(\"UNCHECKED_CAST\", \"DEPRECATION\")\nfun a() {\n}", compile = false)

        // then
        assertEquals(0, findings.size)
    }

    @Test
    fun `컴파일러 경고와 lint 규칙을 함께 끄면 lint 규칙만 보고함`() {
        // when
        val findings = rule.lint("@Suppress(\"UNCHECKED_CAST\", \"MagicNumber\")\nfun a() {\n}", compile = false)

        // then
        assertEquals(1, findings.size)
    }
}
