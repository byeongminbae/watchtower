package kr.byeongmin.watchtower.external.openai

import com.openai.client.OpenAIClient
import com.openai.errors.RateLimitException
import com.sun.net.httpserver.HttpServer
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Test
import tools.jackson.databind.JsonNode
import tools.jackson.module.kotlin.jacksonObjectMapper
import java.net.InetAddress
import java.net.InetSocketAddress
import java.time.Duration
import kotlin.test.assertEquals
import kotlin.test.assertIs

class OpenAiLanguageModelTest {
    private val objectMapper = jacksonObjectMapper()
    private val server = HttpServer.create(InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0)
    private val openAiClient: OpenAIClient = OpenAiClientConfig().openAiClient(
        baseUrl = "http://127.0.0.1:${server.address.port}/v1",
        apiKey = "test-api-key",
        timeout = Duration.ofSeconds(5),
        maxRetries = 0,
    )
    private val openAiLanguageModel = OpenAiLanguageModel(openAiClient, model = "@cf/test/model")
    private var receivedAuthorization: String? = null
    private var receivedBody: JsonNode? = null

    @AfterEach
    fun stopServer() {
        openAiClient.close()
        server.stop(0)
    }

    private fun respondToChatCompletion(statusCode: Int, body: Any) {
        server.createContext("/v1/chat/completions") { exchange ->
            receivedAuthorization = exchange.requestHeaders.getFirst("Authorization")
            receivedBody = objectMapper.readTree(exchange.requestBody.readAllBytes())
            val responseBody = objectMapper.writeValueAsBytes(body)
            exchange.responseHeaders.add("Content-Type", "application/json")
            exchange.sendResponseHeaders(statusCode, responseBody.size.toLong())
            exchange.responseBody.use { it.write(responseBody) }
        }
        server.start()
    }

    private fun chatCompletion(answer: String): Map<String, Any> {
        return mapOf(
            "id" to "chatcmpl-1",
            "object" to "chat.completion",
            "created" to 0,
            "model" to "@cf/test/model",
            "choices" to listOf(
                mapOf(
                    "index" to 0,
                    "finish_reason" to "stop",
                    "message" to mapOf("role" to "assistant", "content" to answer),
                ),
            ),
        )
    }

    @Test
    fun `설정한 모델에 추론을 끄고 지시문과 입력을 보내 응답 본문을 그대로 돌려줌`() {
        // given
        respondToChatCompletion(200, chatCompletion("변화:\n가격이 내려갔어요\n\n요약:\n가격이 9,900원으로 내려갔어요\n"))

        // when
        val answer = openAiLanguageModel.complete(instruction = "변화를 요약해", input = "가격 12,000원 -> 9,900원")

        // then
        assertEquals("변화:\n가격이 내려갔어요\n\n요약:\n가격이 9,900원으로 내려갔어요\n", answer)
        assertEquals("Bearer test-api-key", receivedAuthorization)
        assertEquals("@cf/test/model", receivedBody?.get("model")?.asString())
        assertEquals(false, receivedBody?.get("chat_template_kwargs")?.get("enable_thinking")?.asBoolean())
        assertEquals("system", receivedBody?.get("messages")?.get(0)?.get("role")?.asString())
        assertEquals("변화를 요약해", receivedBody?.get("messages")?.get(0)?.get("content")?.asString())
        assertEquals("user", receivedBody?.get("messages")?.get(1)?.get("role")?.asString())
        assertEquals("가격 12,000원 -> 9,900원", receivedBody?.get("messages")?.get(1)?.get("content")?.asString())
    }

    @Test
    fun `하루 무료 한도를 넘겨 429 를 받으면 요청 한도 초과 오류로 실패함`() {
        // given
        respondToChatCompletion(
            429,
            mapOf(
                "success" to false,
                "errors" to listOf(mapOf("code" to 3036, "message" to "Account limited")),
            ),
        )

        // when
        val result = runCatching { openAiLanguageModel.complete(instruction = "변화를 요약해", input = "가격") }

        // then
        assertIs<RateLimitException>(result.exceptionOrNull())
    }
}
