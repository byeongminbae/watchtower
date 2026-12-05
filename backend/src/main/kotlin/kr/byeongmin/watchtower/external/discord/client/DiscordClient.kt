package kr.byeongmin.watchtower.external.discord.client

import kr.byeongmin.watchtower.domain.notification.exception.RecipientUnreachableException
import kr.byeongmin.watchtower.external.discord.dto.DiscordUserResponseDto
import net.dv8tion.jda.api.JDA
import net.dv8tion.jda.api.entities.UserSnowflake
import net.dv8tion.jda.api.entities.channel.concrete.PrivateChannel
import net.dv8tion.jda.api.exceptions.ErrorResponseException
import net.dv8tion.jda.api.requests.ErrorResponse
import net.dv8tion.jda.api.requests.restaction.MessageCreateAction
import net.dv8tion.jda.api.utils.FileUpload
import org.springframework.beans.factory.annotation.Value
import org.springframework.http.HttpHeaders.AUTHORIZATION
import org.springframework.http.HttpHeaders.USER_AGENT
import org.springframework.stereotype.Component
import org.springframework.web.client.RestClient
import org.springframework.web.client.body

@Component
class DiscordClient(
    restClientBuilder: RestClient.Builder,
    private val discordBot: JDA?,
    @Value("\${watchtower.discord.guild-id}") private val guildId: String,
) {
    private val discordRestClient = restClientBuilder
        .baseUrl(API_BASE_URL)
        .defaultHeader(USER_AGENT, USER_AGENT_VALUE)
        .build()

    fun fetchUser(accessToken: String): DiscordUserResponseDto {
        return discordRestClient.get()
            .uri("/users/@me")
            .header(AUTHORIZATION, "Bearer $accessToken")
            .retrieve()
            .body<DiscordUserResponseDto>()
            ?: throw IllegalStateException("Discord 사용자 응답 본문이 비어 있음")
    }

    fun addGuildMember(userId: String, accessToken: String) {
        val guild = getDiscordBot().getGuildById(guildId)
            ?: throw IllegalStateException("Discord 봇이 서버를 찾지 못함 guildId=$guildId")
        guild.addMember(accessToken, UserSnowflake.fromId(userId)).complete()
    }

    fun sendMessage(userId: String, content: String) {
        sendDirectMessage(getDiscordBot(), userId) { it.sendMessage(content) }
    }

    fun sendMessageWithImageOrTextOnly(userId: String, content: String, image: ByteArray) {
        try {
            sendDirectMessage(getDiscordBot(), userId) {
                it.sendMessage(content).addFiles(FileUpload.fromData(image, IMAGE_FILE_NAME))
            }
        } catch (exception: ErrorResponseException) {
            if (exception.errorResponse != ErrorResponse.REQUEST_ENTITY_TOO_LARGE) {
                throw exception
            }
            sendMessage(userId, content)
        }
    }

    private fun sendDirectMessage(
        discordBot: JDA,
        userId: String,
        createMessage: (PrivateChannel) -> MessageCreateAction,
    ) {
        try {
            val directMessageChannel = discordBot.openPrivateChannelById(userId).complete()
            createMessage(directMessageChannel).setAllowedMentions(emptySet()).complete()
        } catch (exception: ErrorResponseException) {
            if (exception.errorResponse == ErrorResponse.CANNOT_SEND_TO_USER) {
                throw RecipientUnreachableException(exception)
            }
            throw exception
        }
    }

    private fun getDiscordBot(): JDA {
        return discordBot ?: throw IllegalStateException("Discord 봇 접속을 끈 환경임")
    }

    companion object {
        const val API_BASE_URL = "https://discord.com/api/v10"
        const val USER_AGENT_VALUE = "DiscordBot (https://watchtower.boo, 1.0)"
        const val IMAGE_FILE_NAME = "image.png"
    }
}
