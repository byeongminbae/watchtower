package kr.byeongmin.watchtower.detekt

import dev.detekt.test.TestConfig
import dev.detekt.test.lint
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
import kotlin.test.Test
import kotlin.test.assertEquals

class MissingTestSectionCommentTest {
    private val rule = MissingTestSectionComment(TestConfig())

    private fun testFunction(body: String): String {
        return "@Test\nfun works() {\n$body\n}"
    }

    @ParameterizedTest
    @ValueSource(
        strings = [
            "// given\nval a = 1\n// when\nval b = a\n// then\ncheck(b == 1)",
            "// when\nval b = 1\n// then\ncheck(b == 1)",
            "// given\nval a = 1\n// when & then\ncheck(a == 1)",
            "// when, then\ncheck(true)",
            "// when\nval b = 1\n// then\ncheck(b == 1)\n// when\nval c = b\n// then\ncheck(c == 1)",
        ],
    )
    fun `when 과 then 주석이 순서대로 있으면 보고하지 않음`(body: String) {
        // when
        val findings = rule.lint(testFunction(body), compile = false)

        // then
        assertEquals(0, findings.size)
    }

    @ParameterizedTest
    @ValueSource(
        strings = [
            "val a = 1\ncheck(a == 1)",
            "// given\nval a = 1\n// then\ncheck(a == 1)",
            "// then\nval a = 1\n// when\ncheck(a == 1)",
            "// when 값을 바꿈\nval a = 1\n// then\ncheck(a == 1)",
            "// when\nval a = 1\n// then\ncheck(a == 1)\n// given\nval b = 2",
            "// when\nval a = 1\n// then\ncheck(a == 1)\n// when\nrun()",
        ],
    )
    fun `when 이나 then 주석이 없거나 순서가 바뀌면 보고함`(body: String) {
        // when
        val findings = rule.lint(testFunction(body), compile = false)

        // then
        assertEquals(1, findings.size)
    }

    @Test
    fun `테스트 어노테이션이 없는 함수는 검사하지 않음`() {
        // when
        val findings = rule.lint("fun helper() {\nval a = 1\n}", compile = false)

        // then
        assertEquals(0, findings.size)
    }
}
