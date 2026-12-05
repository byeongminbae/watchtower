package kr.byeongmin.watchtower.detekt

import dev.detekt.api.Config
import dev.detekt.api.Entity
import dev.detekt.api.Finding
import dev.detekt.api.Rule
import org.jetbrains.kotlin.psi.KtAnnotationEntry
import org.jetbrains.kotlin.psi.KtStringTemplateExpression
import org.jetbrains.kotlin.psi.psiUtil.collectDescendantsOfType

class LintSuppression(config: Config) : Rule(
    config,
    "lint 규칙은 @Suppress 로 끌 수 없음. 컴파일러 경고(UNCHECKED_CAST 등)만 끌 수 있음",
) {
    override fun visitAnnotationEntry(annotationEntry: KtAnnotationEntry) {
        super.visitAnnotationEntry(annotationEntry)
        if (annotationEntry.shortName?.asString() !in SUPPRESS_ANNOTATIONS) {
            return
        }

        annotationEntry.valueArgumentList
            ?.collectDescendantsOfType<KtStringTemplateExpression>()
            ?.map { it.text.removeSurrounding("\"") }
            ?.filterNot { COMPILER_WARNING_NAME.matches(it) }
            ?.forEach { suppressedName ->
                report(
                    Finding(
                        Entity.from(annotationEntry),
                        "lint 규칙 $suppressedName 을 끌 수 없음. 규칙을 지키도록 고치고, 규칙이 틀렸다면 사용자에게 변경을 요청해야 함",
                    ),
                )
            }
    }

    private companion object {
        val SUPPRESS_ANNOTATIONS = setOf("Suppress", "SuppressWarnings")

        val COMPILER_WARNING_NAME = Regex("^[A-Z][A-Z0-9_]*$")
    }
}
