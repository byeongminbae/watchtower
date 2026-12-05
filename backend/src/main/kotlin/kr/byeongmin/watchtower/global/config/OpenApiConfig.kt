package kr.byeongmin.watchtower.global.config

import io.swagger.v3.oas.models.Components
import io.swagger.v3.oas.models.OpenAPI
import io.swagger.v3.oas.models.Operation
import io.swagger.v3.oas.models.PathItem
import io.swagger.v3.oas.models.responses.ApiResponse
import io.swagger.v3.oas.models.responses.ApiResponses
import io.swagger.v3.oas.models.security.SecurityRequirement
import io.swagger.v3.oas.models.security.SecurityScheme
import kr.byeongmin.watchtower.global.security.MemberId
import org.springdoc.core.utils.SpringDocUtils
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration

/**
 * 스웨거 설정 클래스
 */
@Configuration
class OpenApiConfig {
    init {
        SpringDocUtils.getConfig().addAnnotationsToIgnore(MemberId::class.java)
    }

    @Bean
    fun openApi(): OpenAPI {
        val sessionCookie = SecurityScheme()
            .type(SecurityScheme.Type.APIKEY)
            .`in`(SecurityScheme.In.COOKIE)
            .name("SESSION")
        val csrfToken = SecurityScheme()
            .type(SecurityScheme.Type.APIKEY)
            .`in`(SecurityScheme.In.HEADER)
            .name("X-CSRF-TOKEN")
            .description("GET /api/v1/auth/csrf 응답의 token을 입력. 로그인과 로그아웃 후에는 다시 조회해서 갱신")

        return OpenAPI().components(
            Components().addSecuritySchemes(
                "Session Cookie",
                sessionCookie,
            ).addSecuritySchemes(
                "CSRF Token",
                csrfToken,
            ),
        ).addSecurityItem(
            SecurityRequirement().addList("Session Cookie").addList("CSRF Token"),
        ).path(
            "/api/v1/auth/logout",
            PathItem().delete(
                Operation()
                    .operationId("logout")
                    .summary("현재 로그인한 세션 삭제")
                    .tags(listOf("auth-controller"))
                    .security(listOf(SecurityRequirement().addList("CSRF Token")))
                    .responses(
                        ApiResponses().addApiResponse(
                            "200",
                            ApiResponse().description("로그아웃 성공"),
                        ),
                    ),
            ),
        )
    }
}
