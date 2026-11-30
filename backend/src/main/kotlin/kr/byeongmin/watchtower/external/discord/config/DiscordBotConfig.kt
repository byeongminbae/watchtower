package kr.byeongmin.watchtower.external.discord.config

import net.dv8tion.jda.api.JDA
import net.dv8tion.jda.api.JDABuilder
import org.springframework.beans.factory.annotation.Value
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration

@Configuration
@ConditionalOnProperty(name = [DiscordBotConfig.ENABLED_PROPERTY], havingValue = "true", matchIfMissing = true)
class DiscordBotConfig {
    @Bean
    fun discordBot(@Value("\${discord-application-token}") botToken: String): JDA {
        return JDABuilder.createLight(botToken, emptyList())
            .setEnableShutdownHook(false)
            .build()
            .awaitReady()
    }

    companion object {
        const val ENABLED_PROPERTY = "watchtower.discord.bot.enabled"
    }
}
