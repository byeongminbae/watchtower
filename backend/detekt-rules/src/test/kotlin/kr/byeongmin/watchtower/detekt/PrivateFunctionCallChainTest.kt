package kr.byeongmin.watchtower.detekt

import dev.detekt.test.TestConfig
import dev.detekt.test.lint
import kotlin.test.Test
import kotlin.test.assertEquals

class PrivateFunctionCallChainTest {
    private val rule = PrivateFunctionCallChain(TestConfig())

    @Test
    fun `private 함수가 같은 클래스의 다른 private 함수를 부르면 보고함`() {
        // given
        val code = """
            class Flow {
                fun run() {
                    first()
                }

                private fun first() {
                    second()
                    this.second()
                }

                private fun second() {
                }
            }
        """.trimIndent()

        // when
        val findings = rule.lint(code, compile = false)

        // then
        assertEquals(2, findings.size)
    }

    @Test
    fun `최상위 private 함수끼리 부르면 보고함`() {
        // given
        val code = """
            private fun first() {
                second()
            }

            private fun second() {
            }
        """.trimIndent()

        // when
        val findings = rule.lint(code, compile = false)

        // then
        assertEquals(1, findings.size)
    }

    @Test
    fun `private 함수의 기본 인자에서 다른 private 함수를 불러도 보고함`() {
        // given
        val code = """
            private fun first(value: Int = second()): Int {
                return value
            }

            private fun second(): Int {
                return 1
            }
        """.trimIndent()

        // when
        val findings = rule.lint(code, compile = false)

        // then
        assertEquals(1, findings.size)
    }

    @Test
    fun `공개 함수가 private 함수들을 차례로 조합하면 보고하지 않음`() {
        // given
        val code = """
            class Flow {
                fun run() {
                    second(first())
                }

                private fun first(): Int {
                    return 1
                }

                private fun second(value: Int) {
                }
            }
        """.trimIndent()

        // when
        val findings = rule.lint(code, compile = false)

        // then
        assertEquals(0, findings.size)
    }

    @Test
    fun `다른 객체의 같은 이름 함수를 부르거나 자기 자신을 다시 부르면 보고하지 않음`() {
        // given
        val code = """
            class Node(private val next: Node?) {
                private fun depth(): Int {
                    return 1 + (next?.depth() ?: 0)
                }

                private fun countDown(count: Int) {
                    countDown(count - 1)
                }
            }
        """.trimIndent()

        // when
        val findings = rule.lint(code, compile = false)

        // then
        assertEquals(0, findings.size)
    }
}
