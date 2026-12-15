package kr.byeongmin.watchtower.external.discord

import kr.byeongmin.watchtower.global.port.messenger.DirectMessenger
import kr.byeongmin.watchtower.global.port.messenger.RecipientUnreachableException
import net.dv8tion.jda.api.JDA
import net.dv8tion.jda.api.entities.channel.concrete.PrivateChannel
import net.dv8tion.jda.api.exceptions.ErrorResponseException
import net.dv8tion.jda.api.requests.ErrorResponse
import net.dv8tion.jda.api.requests.restaction.MessageCreateAction
import net.dv8tion.jda.api.utils.FileUpload
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty
import org.springframework.stereotype.Component

@Component
@ConditionalOnProperty(name = [DiscordBotConfig.ENABLED_PROPERTY], havingValue = "true", matchIfMissing = true)
class DiscordDirectMessenger(private val discordBot: JDA) : DirectMessenger {
    override fun sendMessage(userId: String, content: String) {
        sendDirectMessage(userId) { it.sendMessage(content) }
    }

    override fun sendMessageWithImagesOrTextOnly(userId: String, content: String, images: List<ByteArray>) {
        try {
            sendDirectMessage(userId) {
                it.sendMessage(content).addFiles(images.map { image -> FileUpload.fromData(image, IMAGE_FILE_NAME) })
            }
        } catch (exception: ErrorResponseException) {
            if (exception.errorResponse != ErrorResponse.REQUEST_ENTITY_TOO_LARGE) {
                throw exception
            }
            sendMessage(userId, content)
        }
    }

    private fun sendDirectMessage(userId: String, createMessage: (PrivateChannel) -> MessageCreateAction) {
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

    companion object {
        const val IMAGE_FILE_NAME = "image.png"
    }
}
