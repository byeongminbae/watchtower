package kr.byeongmin.watchtower.external.openai

import com.openai.client.OpenAIClient
import com.openai.core.JsonValue
import com.openai.models.chat.completions.ChatCompletionCreateParams
import kr.byeongmin.watchtower.global.port.llm.LanguageModel
import org.springframework.beans.factory.annotation.Value
import org.springframework.stereotype.Component

@Component
class OpenAiLanguageModel(
    private val openAiClient: OpenAIClient,
    @Value("\${watchtower.llm.model}") private val model: String,
) : LanguageModel {
    override fun complete(instruction: String, input: String): String {
        val request = ChatCompletionCreateParams.builder()
            .model(model)
            .temperature(TEMPERATURE)
            .putAdditionalBodyProperty("chat_template_kwargs", JsonValue.from(THINKING_DISABLED))
            .addSystemMessage(instruction)
            .addUserMessage(input)
            .build()

        return openAiClient.chat().completions().create(request).choices().first().message().content().orElse("")
    }

    companion object {
        private const val TEMPERATURE = 0.2
        private val THINKING_DISABLED = mapOf("enable_thinking" to false)
    }
}
