package kr.byeongmin.watchtower.external.discord

import kr.byeongmin.watchtower.global.port.account.ProviderAccount
import org.junit.jupiter.api.Test
import org.springframework.http.HttpHeaders.AUTHORIZATION
import org.springframework.http.HttpMethod.GET
import org.springframework.http.HttpMethod.PUT
import org.springframework.http.HttpStatus.CREATED
import org.springframework.http.HttpStatus.FORBIDDEN
import org.springframework.http.HttpStatus.NO_CONTENT
import org.springframework.http.MediaType.APPLICATION_JSON
import org.springframework.test.web.client.MockRestServiceServer
import org.springframework.test.web.client.ResponseActions
import org.springframework.test.web.client.match.MockRestRequestMatchers.content
import org.springframework.test.web.client.match.MockRestRequestMatchers.header
import org.springframework.test.web.client.match.MockRestRequestMatchers.method
import org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo
import org.springframework.test.web.client.response.MockRestResponseCreators.withStatus
import org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess
import org.springframework.web.client.HttpClientErrorException
import org.springframework.web.client.RestClient
import tools.jackson.module.kotlin.jacksonObjectMapper
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class DiscordAccountProviderTest {
    private val objectMapper = jacksonObjectMapper()
    private val guildId = "1573265772178968628"
    private val userId = "80351110224678912"
    private val accessToken = "Discord-가-발급한-회원-액세스-토큰"
    private val botToken = "Discord-가-발급한-봇-토큰"

    private val restClientBuilder = RestClient.builder()
    private val mockServer = MockRestServiceServer.bindTo(restClientBuilder).build()
    private val discordAccountProvider = DiscordAccountProvider(
        restClientBuilder = restClientBuilder,
        botToken = botToken,
        guildId = guildId,
    )

    private fun expectGuildMemberAdd(): ResponseActions {
        return mockServer
            .expect(requestTo("https://discord.com/api/v10/guilds/$guildId/members/$userId"))
            .andExpect(method(PUT))
            .andExpect(header(AUTHORIZATION, "Bot $botToken"))
            .andExpect(content().json(objectMapper.writeValueAsString(mapOf("access_token" to accessToken))))
    }

    @Test
    fun `회원 액세스 토큰으로 Discord 계정 ID 와 표시 이름과 기본 아바타 주소를 가져옴`() {
        // given
        mockServer
            .expect(requestTo("https://discord.com/api/v10/users/@me"))
            .andExpect(method(GET))
            .andExpect(header(AUTHORIZATION, "Bearer $accessToken"))
            .andRespond(
                withSuccess(
                    objectMapper.writeValueAsBytes(
                        mapOf("id" to userId, "username" to "nelly", "global_name" to null, "avatar" to null),
                    ),
                    APPLICATION_JSON,
                ),
            )

        // when
        val result = discordAccountProvider.fetchAccount(accessToken)

        // then
        assertEquals(
            ProviderAccount(
                id = userId,
                displayName = "nelly",
                avatarUrl = "${DiscordUserResponseDto.CDN_BASE_URL}/embed/avatars/5.png",
            ),
            result,
        )
        mockServer.verify()
    }

    @Test
    fun `봇이 DM 을 보낼 수 있도록 봇 토큰과 회원 액세스 토큰으로 회원을 우리 서버에 가입시킴`() {
        // given
        expectGuildMemberAdd().andRespond(withStatus(CREATED))

        // when
        discordAccountProvider.allowDirectMessages(userId, accessToken)

        // then
        mockServer.verify()
    }

    @Test
    fun `이미 우리 서버에 있는 회원이면 오류 없이 넘어감`() {
        // given
        expectGuildMemberAdd().andRespond(withStatus(NO_CONTENT))

        // when
        discordAccountProvider.allowDirectMessages(userId, accessToken)

        // then
        mockServer.verify()
    }

    @Test
    fun `Discord 가 서버 가입을 거부하면 오류를 던짐`() {
        // given
        expectGuildMemberAdd().andRespond(withStatus(FORBIDDEN))

        // when
        val exception = assertFailsWith<HttpClientErrorException> {
            discordAccountProvider.allowDirectMessages(userId, accessToken)
        }

        // then
        assertEquals(FORBIDDEN, exception.statusCode)
    }
}
