package kr.byeongmin.watchtower.detekt

import dev.detekt.api.RuleSet
import dev.detekt.api.RuleSetId
import dev.detekt.api.RuleSetProvider

class WatchtowerRuleSetProvider : RuleSetProvider {
    override val ruleSetId: RuleSetId = RuleSetId("watchtower")

    override fun instance(): RuleSet {
        return RuleSet(
            ruleSetId,
            listOf(
                ::ExpressionBody,
                ::UnparenthesizedOperatorChain,
                ::MissingTestSectionComment,
                ::PrivateFunctionCallChain,
                ::NullabilityMismatchedPrefix,
                ::LintSuppression,
                ::ClassParameterPerLine,
            ),
        )
    }
}
