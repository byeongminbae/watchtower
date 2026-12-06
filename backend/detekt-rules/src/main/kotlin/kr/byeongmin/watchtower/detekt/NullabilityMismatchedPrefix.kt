package kr.byeongmin.watchtower.detekt

import dev.detekt.api.Config
import dev.detekt.api.Entity
import dev.detekt.api.Finding
import dev.detekt.api.Rule
import org.jetbrains.kotlin.lexer.KtTokens
import org.jetbrains.kotlin.psi.KtNamedFunction
import org.jetbrains.kotlin.psi.KtNullableType
import org.jetbrains.kotlin.psi.KtUserType

class NullabilityMismatchedPrefix(config: Config) : Rule(
    config,
    "null 을 돌려주는 조회는 find 로, 없으면 예외를 던지는 조회는 get 으로 시작함",
) {
    override fun visitNamedFunction(function: KtNamedFunction) {
        super.visitNamedFunction(function)
        val name = function.name.orEmpty()
        val returnType = function.typeReference?.typeElement
        if ((returnType == null) || function.hasModifier(KtTokens.OVERRIDE_KEYWORD)) {
            return
        }

        val isNullable = returnType is KtNullableType
        val returnTypeName = (returnType as? KtUserType)?.referencedName
        if (GET_PREFIX.matches(name) && isNullable) {
            report(Finding(Entity.atName(function), "get 함수가 null 을 돌려줌. 없으면 예외를 던지거나 find 로 이름을 바꿔야 함"))
        }
        if (FIND_PREFIX.matches(name) && !isNullable && (returnTypeName !in NULLABLE_LIKE_TYPE_NAMES)) {
            report(Finding(Entity.atName(function), "find 함수가 null 을 돌려주지 않음. 없으면 null 을 돌려주거나 get 으로 이름을 바꿔야 함"))
        }
    }

    private companion object {
        val GET_PREFIX = Regex("^get[A-Z0-9].*")

        val FIND_PREFIX = Regex("^find[A-Z0-9].*")

        val NULLABLE_LIKE_TYPE_NAMES = setOf(
            "List",
            "MutableList",
            "Set",
            "MutableSet",
            "Map",
            "MutableMap",
            "Collection",
            "Iterable",
            "Sequence",
            "Array",
            "Page",
            "Slice",
            "Optional",
        )
    }
}
