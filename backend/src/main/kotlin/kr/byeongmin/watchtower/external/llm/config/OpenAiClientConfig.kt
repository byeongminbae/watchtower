package kr.byeongmin.watchtower.external.llm.config

import com.openai.client.OpenAIClient
import com.openai.client.okhttp.OpenAIOkHttpClient
import org.springframework.beans.factory.annotation.Value
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import java.time.Duration

@Configuration
class OpenAiClientConfig {
    @Bean
    fun openAiClient(
        @Value("\${watchtower.llm.base-url}") baseUrl: String,
        @Value("\${watchtower.llm.api-key}") apiKey: String,
        @Value("\${watchtower.llm.timeout}") timeout: Duration,
        @Value("\${watchtower.llm.max-retries}") maxRetries: Int,
    ): OpenAIClient {
        return OpenAIOkHttpClient.builder()
            .baseUrl(baseUrl)
            .apiKey(apiKey)
            .timeout(timeout)
            .maxRetries(maxRetries)
            .build()
    }
}
