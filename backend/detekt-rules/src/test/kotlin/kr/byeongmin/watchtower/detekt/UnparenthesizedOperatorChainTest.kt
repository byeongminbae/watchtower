package kr.byeongmin.watchtower.detekt

import dev.detekt.test.TestConfig
import dev.detekt.test.lint
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
import kotlin.test.Test
import kotlin.test.assertEquals

class UnparenthesizedOperatorChainTest {
    private val rule = UnparenthesizedOperatorChain(TestConfig())

    @ParameterizedTest
    @ValueSource(
        strings = [
            "val chained = a + b * c - d",
            "val chained = a + 1 > b - 1",
            "val chained = 0 until size - 1 step 2",
            "val chained = a..b + c - d",
        ],
    )
    fun `괄호 밖으로 산술, 범위, 비교 연산자가 3개 이상 이어지면 보고함`(code: String) {
        // when
        val findings = rule.lint(code, compile = false)

        // then
        assertEquals(1, findings.size)
    }

    @ParameterizedTest
    @ValueSource(
        strings = [
            "val chained = a + b * c",
            "val chained = (a + b) * (c - d)",
            "val chained = a + 1 > b && b - 1 < c",
            "val chained = a ?: b + c - d",
            "val chained = a + b == c - d",
        ],
    )
    fun `괄호, 논리 연산자, 엘비스, 동등 비교로 끊긴 연산자는 따로 세어 2개 이하면 보고하지 않음`(code: String) {
        // when
        val findings = rule.lint(code, compile = false)

        // then
        assertEquals(0, findings.size)
    }

    @Test
    fun `문자열 이어 붙이기는 세지 않음`() {
        // when
        val findings = rule.lint("val message = \"a\" + first + \"b\" + second + \"c\"", compile = false)

        // then
        assertEquals(0, findings.size)
    }

    @Test
    fun `한 연산자 묶음은 한 번만 보고함`() {
        // when
        val findings = rule.lint("val chained = a + b + c + d + e", compile = false)

        // then
        assertEquals(1, findings.size)
    }
}
