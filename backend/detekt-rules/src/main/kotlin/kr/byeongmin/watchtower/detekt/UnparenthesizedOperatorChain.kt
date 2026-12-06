package kr.byeongmin.watchtower.detekt

import com.intellij.psi.PsiElement
import dev.detekt.api.Config
import dev.detekt.api.Entity
import dev.detekt.api.Finding
import dev.detekt.api.Rule
import org.jetbrains.kotlin.lexer.KtTokens
import org.jetbrains.kotlin.psi.KtBinaryExpression
import org.jetbrains.kotlin.psi.KtStringTemplateExpression

class UnparenthesizedOperatorChain(config: Config) : Rule(
    config,
    "괄호 밖으로 이어진 산술, 범위, 비교 연산자가 3개 이상이면 괄호로 끊음. 문자열 이어 붙이기는 세지 않음",
) {
    override fun visitBinaryExpression(expression: KtBinaryExpression) {
        super.visitBinaryExpression(expression)
        val chainedOperatorCount = countChainedOperators(expression)
        val isChainStart = countChainedOperators(expression.parent) == 0
        if (isChainStart && (chainedOperatorCount >= MAX_CHAINED_OPERATORS)) {
            report(
                Finding(
                    Entity.from(expression),
                    "괄호 밖으로 연산자가 ${chainedOperatorCount}개 이어짐. 3개 이상이면 괄호로 묶어야 함",
                ),
            )
        }
    }

    private fun countChainedOperators(element: PsiElement?): Int {
        val isCountedOperator = (element is KtBinaryExpression) &&
            (
                (element.operationToken in COUNTED_OPERATOR_TOKENS) ||
                    (element.operationReference.getReferencedName() in COUNTED_INFIX_FUNCTIONS)
                )
        val isStringConcatenation = (element is KtBinaryExpression) &&
            (element.operationToken == KtTokens.PLUS) &&
            ((element.left is KtStringTemplateExpression) || (element.right is KtStringTemplateExpression))
        if (!isCountedOperator || isStringConcatenation) {
            return 0
        }
        return 1 + countChainedOperators(element.left) + countChainedOperators(element.right)
    }

    private companion object {
        const val MAX_CHAINED_OPERATORS = 3

        val COUNTED_OPERATOR_TOKENS = setOf(
            KtTokens.PLUS,
            KtTokens.MINUS,
            KtTokens.MUL,
            KtTokens.DIV,
            KtTokens.PERC,
            KtTokens.RANGE,
            KtTokens.RANGE_UNTIL,
            KtTokens.LT,
            KtTokens.GT,
            KtTokens.LTEQ,
            KtTokens.GTEQ,
        )

        val COUNTED_INFIX_FUNCTIONS = setOf("until", "downTo", "step")
    }
}
