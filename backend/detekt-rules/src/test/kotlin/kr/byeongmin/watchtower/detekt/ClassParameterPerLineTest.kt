package kr.byeongmin.watchtower.detekt

import dev.detekt.test.TestConfig
import dev.detekt.test.lint
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
import kotlin.test.assertEquals

class ClassParameterPerLineTest {
    private val rule = ClassParameterPerLine(TestConfig())

    @ParameterizedTest
    @ValueSource(
        strings = [
            "data class Keyword(val id: Long, val keyword: String) :\n    Condition",
            "class Keyword(\n    val id: Long, val keyword: String,\n) : Condition",
            "class Keyword(val id: Long,\n    val keyword: String,\n) : Condition",
            "class Keyword(\n    val id: Long,\n    val keyword: String) : Condition",
            "class Keyword(\n    val id: Long,\n    val keyword: String,\n) :\n    Condition",
        ],
    )
    fun `선언부가 여러 줄인데 생성자 파라미터가 한 줄에 하나씩이 아니거나 상위 타입이 닫는 괄호와 다른 줄이면 보고함`(code: String) {
        // when
        val findings = rule.lint(code, compile = false)

        // then
        assertEquals(1, findings.size)
    }

    @ParameterizedTest
    @ValueSource(
        strings = [
            "data class Keyword(val id: Long, val keyword: String) : Condition",
            "class Keyword(\n    val id: Long,\n    val keyword: String,\n) : Condition",
            "class Empty() :\n    Condition",
            "@Entity\nclass Keyword(val id: Long)",
            "class Keyword(val id: Long) : Condition(\n    id,\n    \"keyword\",\n)",
        ],
    )
    fun `선언부가 한 줄이거나 생성자 파라미터가 한 줄에 하나씩이고 상위 타입이 닫는 괄호 뒤에 이어지면 보고하지 않음`(code: String) {
        // when
        val findings = rule.lint(code, compile = false)

        // then
        assertEquals(0, findings.size)
    }
}
