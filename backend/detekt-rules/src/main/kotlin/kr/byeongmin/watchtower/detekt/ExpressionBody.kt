package kr.byeongmin.watchtower.detekt

import dev.detekt.api.Config
import dev.detekt.api.Entity
import dev.detekt.api.Finding
import dev.detekt.api.Rule
import org.jetbrains.kotlin.psi.KtDeclarationWithBody
import org.jetbrains.kotlin.psi.KtNamedFunction
import org.jetbrains.kotlin.psi.KtPropertyAccessor

class ExpressionBody(config: Config) : Rule(config, "함수와 프로퍼티 접근자 본문은 `=` 식 대신 `{ }` 와 `return` 으로 작성함") {
    override fun visitNamedFunction(function: KtNamedFunction) {
        super.visitNamedFunction(function)
        reportIfExpressionBody(function)
    }

    override fun visitPropertyAccessor(accessor: KtPropertyAccessor) {
        super.visitPropertyAccessor(accessor)
        reportIfExpressionBody(accessor)
    }

    private fun reportIfExpressionBody(declaration: KtDeclarationWithBody) {
        if (declaration.hasBody() && !declaration.hasBlockBody()) {
            report(Finding(Entity.from(declaration), "본문을 `=` 식으로 쓰지 말고 `{ }` 와 `return` 으로 작성해야 함"))
        }
    }
}
