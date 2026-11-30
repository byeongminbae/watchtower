package kr.byeongmin.watchtower.external.discord.client

import kr.byeongmin.watchtower.domain.auth.error.SocialAccountError
import kr.byeongmin.watchtower.external.discord.dto.DiscordUserResponseDto
import kr.byeongmin.watchtower.global.error.CommonError
import kr.byeongmin.watchtower.global.exception.BusinessException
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
    restClient: RestClient,
    private val discordBot: JDA?,
    @Value("\${watchtower.discord.guild-id}") private val guildId: String
) {
    private val discordRestClient = restClient.mutate()
        .baseUrl(API_BASE_URL)
        .defaultHeader(USER_AGENT, USER_AGENT_VALUE)
        .build()

    fun fetchUser(accessToken: String): DiscordUserResponseDto {
        return discordRestClient.get()
            .uri("/users/@me")
            .header(AUTHORIZATION, "Bearer $accessToken")
            .retrieve()
            .body<DiscordUserResponseDto>()
            ?: throw BusinessException(CommonError.EXTERNAL_API_ERROR)
    }

    fun addGuildMember(userId: String, accessToken: String) {
        val guild = getDiscordBot().getGuildById(guildId) ?: throw BusinessException(CommonError.EXTERNAL_API_ERROR)
        guild.addMember(accessToken, UserSnowflake.fromId(userId)).complete()
    }

    fun sendMessage(userId: String, content: String) {
        sendDirectMessage(userId) { it.sendMessage(content) }
    }

    fun sendMessageWithImage(userId: String, content: String, image: ByteArray) {
        sendDirectMessage(userId) { it.sendMessage(content).addFiles(FileUpload.fromData(image, IMAGE_FILE_NAME)) }
    }

    private fun sendDirectMessage(userId: String, createMessage: (PrivateChannel) -> MessageCreateAction) {
        try {
            val directMessageChannel = getDiscordBot().openPrivateChannelById(userId).complete()
            createMessage(directMessageChannel).setAllowedMentions(emptySet()).complete()
        } catch (exception: ErrorResponseException) {
            throw toMessageRejectedException(exception)
        }
    }

    private fun getDiscordBot(): JDA {
        return discordBot ?: throw BusinessException(CommonError.EXTERNAL_API_ERROR)
    }

    private fun toMessageRejectedException(exception: ErrorResponseException): BusinessException {
        val error = when (exception.errorResponse) {
            ErrorResponse.CANNOT_SEND_TO_USER -> SocialAccountError.DISCORD_DIRECT_MESSAGE_BLOCKED
            ErrorResponse.REQUEST_ENTITY_TOO_LARGE -> SocialAccountError.DISCORD_ATTACHMENT_TOO_LARGE
            else -> CommonError.EXTERNAL_API_ERROR
        }
        return BusinessException(error = error, cause = exception)
    }

    companion object {
        const val API_BASE_URL = "https://discord.com/api/v10"
        const val USER_AGENT_VALUE = "DiscordBot (https://watchtower.boo, 1.0)"
        const val IMAGE_FILE_NAME = "image.png"
    }
}
