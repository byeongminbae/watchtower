package kr.byeongmin.watchtower.detekt

import dev.detekt.api.Config
import dev.detekt.api.Entity
import dev.detekt.api.Finding
import dev.detekt.api.Rule
import org.jetbrains.kotlin.psi.KtCallExpression
import org.jetbrains.kotlin.psi.KtDeclaration
import org.jetbrains.kotlin.psi.KtNamedFunction
import org.jetbrains.kotlin.psi.KtQualifiedExpression
import org.jetbrains.kotlin.psi.KtThisExpression
import org.jetbrains.kotlin.psi.psiUtil.collectDescendantsOfType
import org.jetbrains.kotlin.psi.psiUtil.containingClassOrObject
import org.jetbrains.kotlin.psi.psiUtil.isPrivate

class PrivateFunctionCallChain(config: Config) : Rule(
    config,
    "private 함수는 다른 private 함수를 부르지 않음. 최상위 함수에서 private 함수들을 조합함",
) {
    override fun visitNamedFunction(function: KtNamedFunction) {
        super.visitNamedFunction(function)
        if (!function.isPrivate() || function.isLocal) {
            return
        }

        val siblingPrivateFunctionNames = findSiblingDeclarations(function)
            .filterIsInstance<KtNamedFunction>()
            .filter { it.isPrivate() && (it.name != function.name) }
            .mapNotNull { it.name }
            .toSet()
        function.collectDescendantsOfType<KtCallExpression>()
            .filter { it.calleeExpression?.text in siblingPrivateFunctionNames }
            .filter { call ->
                val qualifiedCall = call.parent as? KtQualifiedExpression
                (qualifiedCall?.selectorExpression != call) || (qualifiedCall.receiverExpression is KtThisExpression)
            }
            .forEach { call ->
                report(
                    Finding(
                        Entity.from(call),
                        "private 함수 ${function.name} 에서 private 함수 ${call.calleeExpression?.text} 를 부름. " +
                            "두 함수를 부르는 쪽에서 차례로 조합해야 함",
                    ),
                )
            }
    }

    private fun findSiblingDeclarations(function: KtNamedFunction): List<KtDeclaration> {
        val containingClass = function.containingClassOrObject
        if (containingClass != null) {
            return containingClass.declarations
        }
        return function.containingKtFile.declarations
    }
}
