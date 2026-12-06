package kr.byeongmin.watchtower.detekt

import com.intellij.psi.PsiComment
import dev.detekt.api.Config
import dev.detekt.api.Entity
import dev.detekt.api.Finding
import dev.detekt.api.Rule
import org.jetbrains.kotlin.psi.KtNamedFunction
import org.jetbrains.kotlin.psi.psiUtil.collectDescendantsOfType

class MissingTestSectionComment(config: Config) : Rule(
    config,
    "테스트는 given, when, then 영역을 주석으로 순서대로 표기함. given 은 생략할 수 있고 when, then 은 이어서 반복할 수 있음",
) {
    override fun visitNamedFunction(function: KtNamedFunction) {
        super.visitNamedFunction(function)
        val isTest = function.annotationEntries.any { it.shortName?.asString() in TEST_ANNOTATIONS }
        val body = function.bodyBlockExpression
        if (!isTest || (body == null)) {
            return
        }

        val sections = body.collectDescendantsOfType<PsiComment>().flatMap { toSections(it) }
        val distinctSections = sections.filterIndexed { index, section -> section != sections.getOrNull(index - 1) }
        val isOrdered = (listOf(null) + distinctSections).zipWithNext()
            .all { (previous, next) -> next in NEXT_SECTIONS.getValue(previous) }
        if ((distinctSections.lastOrNull() != TestSection.THEN) || !isOrdered) {
            report(
                Finding(
                    Entity.atName(function),
                    "테스트에 when, then 주석이 순서대로 있어야 함. 예: // given, // when, // then, // when & then",
                ),
            )
        }
    }

    private fun toSections(comment: PsiComment): List<TestSection> {
        val words = comment.text
            .removePrefix("//")
            .removePrefix("/**")
            .removePrefix("/*")
            .removeSuffix("*/")
            .split(',', '&', ' ')
            .filter { it.isNotBlank() && (it != "and") }
        val sections = words.mapNotNull { word -> TestSection.entries.find { it.name.equals(word, ignoreCase = true) } }
        if (sections.size != words.size) {
            return emptyList()
        }
        return sections
    }

    private enum class TestSection {
        GIVEN,
        WHEN,
        THEN,
    }

    private companion object {
        val TEST_ANNOTATIONS = setOf("Test", "ParameterizedTest", "RepeatedTest")

        val NEXT_SECTIONS = mapOf(
            null to setOf(TestSection.GIVEN, TestSection.WHEN),
            TestSection.GIVEN to setOf(TestSection.WHEN),
            TestSection.WHEN to setOf(TestSection.THEN),
            TestSection.THEN to setOf(TestSection.WHEN),
        )
    }
}
