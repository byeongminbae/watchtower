package kr.byeongmin.watchtower.detekt

import dev.detekt.test.TestConfig
import dev.detekt.test.lint
import kotlin.test.Test
import kotlin.test.assertEquals

class ExpressionBodyTest {
    private val rule = ExpressionBody(TestConfig())

    @Test
    fun `함수를 식 본문으로 쓰면 보고함`() {
        // when
        val findings = rule.lint("fun one(): Int = 1", compile = false)

        // then
        assertEquals(1, findings.size)
    }

    @Test
    fun `프로퍼티 getter 를 식 본문으로 쓰면 보고함`() {
        // when
        val findings = rule.lint("val one: Int get() = 1", compile = false)

        // then
        assertEquals(1, findings.size)
    }

    @Test
    fun `블록 본문과 return 으로 쓴 함수와 getter 는 보고하지 않음`() {
        // given
        val code = """
            fun one(): Int {
                return 1
            }

            val two: Int
                get() {
                    return 2
                }
        """.trimIndent()

        // when
        val findings = rule.lint(code, compile = false)

        // then
        assertEquals(0, findings.size)
    }

    @Test
    fun `본문이 없는 추상 함수는 보고하지 않음`() {
        // when
        val findings = rule.lint("interface Counter { fun count(): Int }", compile = false)

        // then
        assertEquals(0, findings.size)
    }
}
