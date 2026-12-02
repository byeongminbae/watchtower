package kr.byeongmin.watchtower.global.security

import org.junit.jupiter.api.Test
import org.springframework.http.HttpMethod.POST
import org.springframework.http.MediaType.APPLICATION_JSON
import org.springframework.security.oauth2.client.endpoint.OAuth2AuthorizationCodeGrantRequest
import org.springframework.security.oauth2.client.registration.ClientRegistration
import org.springframework.security.oauth2.core.AuthorizationGrantType
import org.springframework.security.oauth2.core.OAuth2AuthorizationException
import org.springframework.security.oauth2.core.OAuth2ErrorCodes
import org.springframework.security.oauth2.core.endpoint.OAuth2AuthorizationExchange
import org.springframework.security.oauth2.core.endpoint.OAuth2AuthorizationRequest
import org.springframework.security.oauth2.core.endpoint.OAuth2AuthorizationResponse
import org.springframework.test.web.client.MockRestServiceServer
import org.springframework.test.web.client.match.MockRestRequestMatchers.content
import org.springframework.test.web.client.match.MockRestRequestMatchers.method
import org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo
import org.springframework.test.web.client.response.MockRestResponseCreators.withBadRequest
import org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess
import org.springframework.web.client.RestClient
import tools.jackson.module.kotlin.jacksonObjectMapper
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class AccessTokenResponseClientConfigTest {
    private val objectMapper = jacksonObjectMapper()
    private val tokenUri = "https://discord.com/api/v10/oauth2/token"
    private val redirectUri = "https://watchtower.example/bff/oauth2/callback/discord"
    private val authorizationUri = "https://discord.com/oauth2/authorize"

    private val restClientBuilder = RestClient.builder()
    private val mockServer = MockRestServiceServer.bindTo(restClientBuilder).build()
    private val accessTokenResponseClient = AccessTokenResponseClientConfig().accessTokenResponseClient(restClientBuilder)

    private val grantRequest = OAuth2AuthorizationCodeGrantRequest(
        ClientRegistration.withRegistrationId("discord")
            .clientId("discord-application-id")
            .clientSecret("discord-application-client-secret")
            .authorizationGrantType(AuthorizationGrantType.AUTHORIZATION_CODE)
            .redirectUri(redirectUri)
            .authorizationUri(authorizationUri)
            .tokenUri(tokenUri)
            .build(),
        OAuth2AuthorizationExchange(
            OAuth2AuthorizationRequest.authorizationCode()
                .authorizationUri(authorizationUri)
                .clientId("discord-application-id")
                .redirectUri(redirectUri)
                .state("state")
                .build(),
            OAuth2AuthorizationResponse.success("인가 코드").redirectUri(redirectUri).state("state").build()
        )
    )

    @Test
    fun `인가 코드를 폼으로 보내 액세스 토큰을 발급받음`() {
        /** given */
        mockServer.expect(requestTo(tokenUri))
            .andExpect(method(POST))
            .andExpect(
                content().formDataContains(mapOf("grant_type" to "authorization_code", "code" to "인가 코드"))
            )
            .andRespond(
                withSuccess(
                    objectMapper.writeValueAsBytes(
                        mapOf("access_token" to "access", "token_type" to "Bearer", "expires_in" to 604800)
                    ),
                    APPLICATION_JSON
                )
            )

        /** when */
        val tokenResponse = accessTokenResponseClient.getTokenResponse(grantRequest)

        /** then */
        assertEquals("access", tokenResponse.accessToken.tokenValue)
        mockServer.verify()
    }

    @Test
    fun `토큰 발급이 거부되면 응답에 담긴 OAuth2 오류 코드로 실패함`() {
        /** given */
        mockServer.expect(requestTo(tokenUri)).andRespond(
            withBadRequest()
                .contentType(APPLICATION_JSON)
                .body(objectMapper.writeValueAsBytes(mapOf("error" to OAuth2ErrorCodes.INVALID_GRANT)))
        )

        /** when */
        val exception = assertFailsWith<OAuth2AuthorizationException> {
            accessTokenResponseClient.getTokenResponse(grantRequest)
        }

        /** then */
        assertEquals(OAuth2ErrorCodes.INVALID_GRANT, exception.error.errorCode)
    }
}
