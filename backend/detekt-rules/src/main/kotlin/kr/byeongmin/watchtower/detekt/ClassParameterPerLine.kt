package kr.byeongmin.watchtower.detekt

import com.intellij.psi.PsiElement
import dev.detekt.api.Config
import dev.detekt.api.Entity
import dev.detekt.api.Finding
import dev.detekt.api.Rule
import org.jetbrains.kotlin.psi.KtClass

class ClassParameterPerLine(config: Config) : Rule(config, "선언부가 줄바꿈되면 생성자 파라미터를 한 줄에 하나씩 작성함") {
    override fun visitClass(klass: KtClass) {
        super.visitClass(klass)
        val parameterList = klass.getPrimaryConstructorParameterList() ?: return
        val leftParenthesis = parameterList.leftParenthesis ?: return
        val rightParenthesis = parameterList.rightParenthesis ?: return
        val superTypeList = klass.getSuperTypeList() ?: return
        if (parameterList.parameters.isEmpty()) {
            return
        }
        val lines = (listOf(leftParenthesis) + parameterList.parameters + rightParenthesis).map { lineOf(it) }
        val isParameterPerLine = lines.zipWithNext().all { (previous, next) -> previous < next }
        val isSignatureWrapped = lineOf(klass.getClassOrInterfaceKeyword() ?: klass) != lineOf(superTypeList)
        if (isSignatureWrapped && !isParameterPerLine) {
            report(Finding(Entity.from(parameterList), "선언부를 여러 줄로 나눌 때는 생성자 파라미터를 한 줄에 하나씩 작성해야 함"))
        }
        if (isParameterPerLine && (lineOf(rightParenthesis) != lineOf(superTypeList))) {
            report(Finding(Entity.from(superTypeList), "상위 타입은 생성자 닫는 괄호와 같은 줄에 작성해야 함"))
        }
    }

    private fun lineOf(element: PsiElement): Int {
        return element.containingFile.text.take(element.textRange.startOffset).count { it == '\n' }
    }
}
