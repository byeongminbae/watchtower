package kr.byeongmin.watchtower.external.discord

import kr.byeongmin.watchtower.global.port.messenger.RecipientUnreachableException
import net.dv8tion.jda.api.JDA
import net.dv8tion.jda.api.entities.channel.concrete.PrivateChannel
import net.dv8tion.jda.api.exceptions.ErrorResponseException
import net.dv8tion.jda.api.requests.ErrorResponse
import net.dv8tion.jda.api.requests.restaction.CacheRestAction
import net.dv8tion.jda.api.requests.restaction.MessageCreateAction
import net.dv8tion.jda.api.utils.FileUpload
import org.junit.jupiter.api.Test
import org.mockito.Mockito.RETURNS_SELF
import org.mockito.kotlin.any
import org.mockito.kotlin.argumentCaptor
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.mock
import org.mockito.kotlin.times
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertSame

class DiscordDirectMessengerTest {
    private val userId = "80351110224678912"
    private val message = "@everyone 이 들어간 페이지 변화"

    private val discordBot = mock<JDA>()
    private val discordDirectMessenger = DiscordDirectMessenger(discordBot)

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
    fun `메시지는 멘션 알림 없이 회원과의 DM 채널로 보냄`() {
        // given
        stubDirectMessageChannel()

        // when
        discordDirectMessenger.sendMessage(userId, message)

        // then
        verify(messageCreateAction).setAllowedMentions(emptySet())
        verify(messageCreateAction).complete()
    }

    @Test
    fun `이미지를 첨부한 메시지는 멘션 알림 없이 내용과 이미지 파일을 함께 DM 채널로 보냄`() {
        // given
        val image = byteArrayOf(1, 2, 3)
        stubDirectMessageChannel()

        // when
        discordDirectMessenger.sendMessageWithImageOrTextOnly(userId, message, image)

        // then
        val attachedFile = argumentCaptor<FileUpload>()
        verify(messageCreateAction).addFiles(attachedFile.capture())
        assertEquals(DiscordDirectMessenger.IMAGE_FILE_NAME, attachedFile.firstValue.name)
        assertContentEquals(image, attachedFile.firstValue.data.readBytes())
        verify(messageCreateAction).setAllowedMentions(emptySet())
        verify(messageCreateAction).complete()
    }

    @Test
    fun `이미지가 Discord 가 받을 수 있는 첨부 크기를 넘으면 내용만 다시 보냄`() {
        // given
        stubDirectMessageChannel()
        val rejection = discordError(ErrorResponse.REQUEST_ENTITY_TOO_LARGE)
        whenever(messageCreateAction.complete()).thenThrow(rejection).thenReturn(mock())

        // when
        discordDirectMessenger.sendMessageWithImageOrTextOnly(userId, message, byteArrayOf(1, 2, 3))

        // then
        verify(directMessageChannel, times(2)).sendMessage(message)
        verify(messageCreateAction, times(1)).addFiles(any<FileUpload>())
        verify(messageCreateAction, times(2)).complete()
    }

    @Test
    fun `첨부 크기가 아닌 이유로 이미지 메시지가 거부되면 내용만 다시 보내지 않고 Discord 오류를 그대로 던짐`() {
        // given
        stubDirectMessageChannel()
        val rejection = discordError(ErrorResponse.MISSING_ACCESS)
        whenever(messageCreateAction.complete()).thenThrow(rejection)

        // when
        val exception = assertFailsWith<ErrorResponseException> {
            discordDirectMessenger.sendMessageWithImageOrTextOnly(userId, message, byteArrayOf(1, 2, 3))
        }

        // then
        assertSame(rejection, exception)
        verify(directMessageChannel, times(1)).sendMessage(message)
    }

    @Test
    fun `회원이 서버 멤버의 DM 을 막아 두었으면 받을 수 없는 회원 오류로 처리함`() {
        // given
        stubDirectMessageChannel()
        val rejection = discordError(ErrorResponse.CANNOT_SEND_TO_USER)
        whenever(messageCreateAction.complete()).thenThrow(rejection)

        // when
        val exception = assertFailsWith<RecipientUnreachableException> {
            discordDirectMessenger.sendMessage(userId, message)
        }

        // then
        assertSame(rejection, exception.cause)
    }

    @Test
    fun `그 밖의 이유로 메시지가 거부되면 Discord 오류를 그대로 던짐`() {
        // given
        stubDirectMessageChannel()
        val rejection = discordError(ErrorResponse.MISSING_ACCESS)
        whenever(messageCreateAction.complete()).thenThrow(rejection)

        // when
        val exception = assertFailsWith<ErrorResponseException> {
            discordDirectMessenger.sendMessage(userId, message)
        }

        // then
        assertSame(rejection, exception)
    }
}
