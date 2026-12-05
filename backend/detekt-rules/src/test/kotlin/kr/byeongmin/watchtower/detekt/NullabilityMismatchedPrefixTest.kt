package kr.byeongmin.watchtower.detekt

import dev.detekt.test.TestConfig
import dev.detekt.test.lint
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
import kotlin.test.Test
import kotlin.test.assertEquals

class NullabilityMismatchedPrefixTest {
    private val rule = NullabilityMismatchedPrefix(TestConfig())

    @Test
    fun `get 함수가 nullable 을 돌려주면 보고함`() {
        // when
        val findings = rule.lint("fun getMember(id: Long): Member? {\nreturn null\n}", compile = false)

        // then
        assertEquals(1, findings.size)
    }

    @Test
    fun `find 함수가 null 이 될 수 없는 단건을 돌려주면 보고함`() {
        // when
        val findings = rule.lint("fun findMember(id: Long): Member {\nreturn Member()\n}", compile = false)

        // then
        assertEquals(1, findings.size)
    }

    @ParameterizedTest
    @ValueSource(
        strings = [
            "fun findMember(id: Long): Member? {\nreturn null\n}",
            "fun getMember(id: Long): Member {\nreturn Member()\n}",
            "fun findMembers(): List<Member> {\nreturn emptyList()\n}",
            "fun findMembers(): Page<Member> {\nreturn Page.empty()\n}",
            "override fun getName(): String? {\nreturn null\n}",
            "fun getaway(): String? {\nreturn null\n}",
        ],
    )
    fun `이름과 반환 타입이 맞거나 컬렉션, override, 접두사가 아닌 이름은 보고하지 않음`(code: String) {
        // when
        val findings = rule.lint(code, compile = false)

        // then
        assertEquals(0, findings.size)
    }
}
