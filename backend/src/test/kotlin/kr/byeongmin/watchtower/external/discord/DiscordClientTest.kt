package kr.byeongmin.watchtower.external.discord

import kr.byeongmin.watchtower.domain.auth.error.SocialAccountError
import kr.byeongmin.watchtower.external.discord.client.DiscordClient
import kr.byeongmin.watchtower.global.error.CommonError
import kr.byeongmin.watchtower.global.exception.BusinessException
import net.dv8tion.jda.api.JDA
import net.dv8tion.jda.api.entities.Guild
import net.dv8tion.jda.api.entities.UserSnowflake
import net.dv8tion.jda.api.entities.channel.concrete.PrivateChannel
import net.dv8tion.jda.api.exceptions.ErrorResponseException
import net.dv8tion.jda.api.requests.ErrorResponse
import net.dv8tion.jda.api.requests.restaction.CacheRestAction
import net.dv8tion.jda.api.requests.restaction.MemberAction
import net.dv8tion.jda.api.requests.restaction.MessageCreateAction
import net.dv8tion.jda.api.utils.FileUpload
import org.junit.jupiter.api.Test
import org.mockito.Mockito.RETURNS_SELF
import org.mockito.kotlin.any
import org.mockito.kotlin.argumentCaptor
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.eq
import org.mockito.kotlin.mock
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import org.springframework.http.HttpHeaders.AUTHORIZATION
import org.springframework.http.HttpMethod.GET
import org.springframework.http.MediaType.APPLICATION_JSON
import org.springframework.test.web.client.MockRestServiceServer
import org.springframework.test.web.client.match.MockRestRequestMatchers.header
import org.springframework.test.web.client.match.MockRestRequestMatchers.method
import org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo
import org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess
import org.springframework.web.client.RestClient
import tools.jackson.module.kotlin.jacksonObjectMapper
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class DiscordClientTest {
    private val objectMapper = jacksonObjectMapper()
    private val guildId = "1573265772178968628"
    private val userId = "80351110224678912"
    private val accessToken = "Discord-가-발급한-회원-액세스-토큰"
    private val message = "@everyone 이 들어간 페이지 변화"

    private val restClientBuilder = RestClient.builder()
    private val mockServer = MockRestServiceServer.bindTo(restClientBuilder).build()
    private val discordBot = mock<JDA>()
    private val discordClient = DiscordClient(
        restClient = restClientBuilder.build(),
        discordBot = discordBot,
        guildId = guildId
    )

    private val messageCreateAction = mock<MessageCreateAction>(defaultAnswer = RETURNS_SELF)
    private val directMessageChannel = mock<PrivateChannel> {
        on { sendMessage(message) } doReturn messageCreateAction
    }

    private fun stubDirectMessageChannel() {
        val openChannelAction = mock<CacheRestAction<PrivateChannel>> {
            on { complete() } doReturn directMessageChannel
        }
        whenever(discordBot.openPrivateChannelById(userId)).thenReturn(openChannelAction)
    }

    private fun discordError(errorResponse: ErrorResponse): ErrorResponseException {
        return mock {
            on { this.errorResponse } doReturn errorResponse
        }
    }

    @Test
    fun `회원 액세스 토큰으로 Discord 사용자 ID 와 이름을 가져옴`() {
        /** given */
        mockServer
            .expect(requestTo("https://discord.com/api/v10/users/@me"))
            .andExpect(method(GET))
            .andExpect(header(AUTHORIZATION, "Bearer $accessToken"))
            .andRespond(
                withSuccess(
                    objectMapper.writeValueAsBytes(
                        mapOf("id" to userId, "username" to "nelly", "global_name" to null, "avatar" to null)
                    ),
                    APPLICATION_JSON
                )
            )

        /** when */
        val result = discordClient.fetchUser(accessToken)

        /** then */
        assertEquals(userId, result.id)
        assertEquals("nelly", result.getDisplayName())
        mockServer.verify()
    }

    @Test
    fun `회원 액세스 토큰으로 회원을 우리 서버에 가입시킴`() {
        /** given */
        val guild = mock<Guild>()
        val memberAction = mock<MemberAction>()
        whenever(discordBot.getGuildById(guildId)).thenReturn(guild)
        whenever(guild.addMember(eq(accessToken), any())).thenReturn(memberAction)

        /** when */
        discordClient.addGuildMember(userId, accessToken)

        /** then */
        val addedUser = argumentCaptor<UserSnowflake>()
        verify(guild).addMember(eq(accessToken), addedUser.capture())
        assertEquals(userId, addedUser.firstValue.id)
        verify(memberAction).complete()
    }

    @Test
    fun `봇이 우리 서버를 찾지 못하면 외부 API 오류로 처리함`() {
        /** given */
        whenever(discordBot.getGuildById(guildId)).thenReturn(null)

        /** when */
        val exception = assertFailsWith<BusinessException> {
            discordClient.addGuildMember(userId, accessToken)
        }

        /** then */
        assertEquals(CommonError.EXTERNAL_API_ERROR, exception.error)
    }

    @Test
    fun `메시지는 멘션 알림 없이 회원과의 DM 채널로 보냄`() {
        /** given */
        stubDirectMessageChannel()

        /** when */
        discordClient.sendMessage(userId, message)

        /** then */
        verify(messageCreateAction).setAllowedMentions(emptySet())
        verify(messageCreateAction).complete()
    }

    @Test
    fun `이미지를 첨부한 메시지는 멘션 알림 없이 내용과 이미지 파일을 함께 DM 채널로 보냄`() {
        /** given */
        val image = byteArrayOf(1, 2, 3)
        stubDirectMessageChannel()

        /** when */
        discordClient.sendMessageWithImage(userId, message, image)

        /** then */
        val attachedFile = argumentCaptor<FileUpload>()
        verify(messageCreateAction).addFiles(attachedFile.capture())
        assertEquals(DiscordClient.IMAGE_FILE_NAME, attachedFile.firstValue.name)
        assertContentEquals(image, attachedFile.firstValue.data.readBytes())
        verify(messageCreateAction).setAllowedMentions(emptySet())
        verify(messageCreateAction).complete()
    }

    @Test
    fun `회원이 서버 멤버의 DM 을 막아 두었으면 DM 차단 오류로 처리함`() {
        /** given */
        stubDirectMessageChannel()
        val rejection = discordError(ErrorResponse.CANNOT_SEND_TO_USER)
        whenever(messageCreateAction.complete()).thenThrow(rejection)

        /** when */
        val exception = assertFailsWith<BusinessException> {
            discordClient.sendMessage(userId, message)
        }

        /** then */
        assertEquals(SocialAccountError.DISCORD_DIRECT_MESSAGE_BLOCKED, exception.error)
    }

    @Test
    fun `첨부 이미지가 Discord 가 받을 수 있는 크기를 넘으면 첨부 크기 초과 오류로 처리함`() {
        /** given */
        stubDirectMessageChannel()
        val rejection = discordError(ErrorResponse.REQUEST_ENTITY_TOO_LARGE)
        whenever(messageCreateAction.complete()).thenThrow(rejection)

        /** when */
        val exception = assertFailsWith<BusinessException> {
            discordClient.sendMessageWithImage(userId, message, byteArrayOf(1, 2, 3))
        }

        /** then */
        assertEquals(SocialAccountError.DISCORD_ATTACHMENT_TOO_LARGE, exception.error)
    }

    @Test
    fun `그 밖의 이유로 메시지가 거부되면 외부 API 오류로 처리함`() {
        /** given */
        stubDirectMessageChannel()
        val rejection = discordError(ErrorResponse.MISSING_ACCESS)
        whenever(messageCreateAction.complete()).thenThrow(rejection)

        /** when */
        val exception = assertFailsWith<BusinessException> {
            discordClient.sendMessage(userId, message)
        }

        /** then */
        assertEquals(CommonError.EXTERNAL_API_ERROR, exception.error)
    }

    @Test
    fun `Discord 봇 접속을 끈 환경에서는 메시지를 보내지 않고 외부 API 오류로 처리함`() {
        /** given */
        val discordClientWithoutBot = DiscordClient(
            restClient = restClientBuilder.build(),
            discordBot = null,
            guildId = guildId
        )

        /** when */
        val exception = assertFailsWith<BusinessException> {
            discordClientWithoutBot.sendMessage(userId, message)
        }

        /** then */
        assertEquals(CommonError.EXTERNAL_API_ERROR, exception.error)
    }
}
