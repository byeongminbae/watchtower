package kr.byeongmin.watchtower.external.discord.config

import net.dv8tion.jda.api.JDA
import net.dv8tion.jda.api.JDABuilder
import net.dv8tion.jda.api.requests.RestAction
import org.springframework.beans.factory.annotation.Value
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import java.util.concurrent.TimeUnit

@Configuration
@ConditionalOnProperty(name = [DiscordBotConfig.ENABLED_PROPERTY], havingValue = "true", matchIfMissing = true)
class DiscordBotConfig {
    @Bean
    fun discordBot(@Value("\${discord-application-token}") botToken: String): JDA {
        RestAction.setDefaultTimeout(REQUEST_TIMEOUT_SECONDS, TimeUnit.SECONDS)

        return JDABuilder.createLight(botToken, emptyList())
            .setEnableShutdownHook(false)
            .build()
            .awaitReady()
    }

    companion object {
        const val ENABLED_PROPERTY = "watchtower.discord.bot.enabled"
        const val REQUEST_TIMEOUT_SECONDS = 30L
    }
}
