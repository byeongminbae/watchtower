package kr.byeongmin.watchtower.external.discord

import kr.byeongmin.watchtower.global.port.account.AccountProvider
import kr.byeongmin.watchtower.global.port.account.ProviderAccount
import org.springframework.beans.factory.annotation.Value
import org.springframework.http.HttpHeaders.AUTHORIZATION
import org.springframework.http.HttpHeaders.USER_AGENT
import org.springframework.http.MediaType.APPLICATION_JSON
import org.springframework.stereotype.Component
import org.springframework.web.client.RestClient
import org.springframework.web.client.body

@Component
class DiscordAccountProvider(
    restClientBuilder: RestClient.Builder,
    @Value("\${discord-application-token}") private val botToken: String,
    @Value("\${watchtower.discord.guild-id}") private val guildId: String,
) : AccountProvider {
    private val discordRestClient = restClientBuilder
        .baseUrl(API_BASE_URL)
        .defaultHeader(USER_AGENT, USER_AGENT_VALUE)
        .build()

    override fun fetchAccount(accessToken: String): ProviderAccount {
        val discordUser = discordRestClient.get()
            .uri("/users/@me")
            .header(AUTHORIZATION, "Bearer $accessToken")
            .retrieve()
            .body<DiscordUserResponseDto>()
            ?: throw IllegalStateException("Discord 사용자 응답 본문이 비어 있음")
        return discordUser.toProviderAccount()
    }

    override fun allowDirectMessages(accountId: String, accessToken: String) {
        discordRestClient.put()
            .uri("/guilds/{guildId}/members/{userId}", guildId, accountId)
            .header(AUTHORIZATION, "Bot $botToken")
            .contentType(APPLICATION_JSON)
            .body(mapOf("access_token" to accessToken))
            .retrieve()
            .toBodilessEntity()
    }

    companion object {
        const val API_BASE_URL = "https://discord.com/api/v10"
        const val USER_AGENT_VALUE = "DiscordBot (https://watchtower.boo, 1.0)"
    }
}
