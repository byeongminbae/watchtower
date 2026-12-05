package kr.byeongmin.watchtower.global.security

import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.http.converter.FormHttpMessageConverter
import org.springframework.security.oauth2.client.endpoint.OAuth2AccessTokenResponseClient
import org.springframework.security.oauth2.client.endpoint.OAuth2AuthorizationCodeGrantRequest
import org.springframework.security.oauth2.client.endpoint.RestClientAuthorizationCodeTokenResponseClient
import org.springframework.security.oauth2.client.http.OAuth2ErrorResponseErrorHandler
import org.springframework.security.oauth2.core.http.converter.OAuth2AccessTokenResponseHttpMessageConverter
import org.springframework.web.client.RestClient

@Configuration
class AccessTokenResponseClientConfig {
    @Bean
    fun accessTokenResponseClient(
        restClientBuilder: RestClient.Builder,
    ): OAuth2AccessTokenResponseClient<OAuth2AuthorizationCodeGrantRequest> {
        val restClient = restClientBuilder
            .configureMessageConverters {
                it.addCustomConverter(FormHttpMessageConverter())
                it.addCustomConverter(OAuth2AccessTokenResponseHttpMessageConverter())
            }
            .defaultStatusHandler(OAuth2ErrorResponseErrorHandler())
            .build()

        return RestClientAuthorizationCodeTokenResponseClient().apply { setRestClient(restClient) }
    }
}
