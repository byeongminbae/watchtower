package kr.byeongmin.watchtower.external.llm.client

import com.openai.client.OpenAIClient
import com.sun.net.httpserver.HttpServer
import kr.byeongmin.watchtower.domain.tower.vo.TextDiff
import kr.byeongmin.watchtower.external.llm.config.OpenAiClientConfig
import kr.byeongmin.watchtower.global.error.CommonError
import kr.byeongmin.watchtower.global.exception.BusinessException
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Test
import tools.jackson.databind.JsonNode
import tools.jackson.module.kotlin.jacksonObjectMapper
import java.net.InetAddress
import java.net.InetSocketAddress
import java.time.Duration
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class LlmTextDiffSummaryClientTest {
    private val objectMapper = jacksonObjectMapper()
    private val server = HttpServer.create(InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0)
    private val openAiClient: OpenAIClient = OpenAiClientConfig().openAiClient(
        baseUrl = "http://127.0.0.1:${server.address.port}/v1",
        apiKey = "test-api-key",
        timeout = Duration.ofSeconds(5),
        maxRetries = 0
    )
    private val llmTextDiffSummaryClient = LlmTextDiffSummaryClient(openAiClient, model = "@cf/test/model")
    private val textDiff = TextDiff.of("가격 12,000원\n", "가격 9,900원\n")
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
                    "message" to mapOf("role" to "assistant", "content" to answer)
                )
            )
        )
    }

    @Test
    fun `설정한 모델에 추론을 끄고 텍스트 차이를 보내 응답의 요약 줄을 돌려줌`() {
        /** given */
        respondToChatCompletion(200, chatCompletion("변화:\n- 가격이 내려갔어요\n\n요약: 가격이 9,900원으로 내려갔어요\n"))

        /** when */
        val summary = llmTextDiffSummaryClient.summarize(textDiff)

        /** then */
        assertEquals("가격이 9,900원으로 내려갔어요", summary)
        assertEquals("Bearer test-api-key", receivedAuthorization)
        assertEquals("@cf/test/model", receivedBody?.get("model")?.asString())
        assertEquals(false, receivedBody?.get("chat_template_kwargs")?.get("enable_thinking")?.asBoolean())
        assertEquals("user", receivedBody?.get("messages")?.get(1)?.get("role")?.asString())
        assertEquals(textDiff.unifiedDiff, receivedBody?.get("messages")?.get(1)?.get("content")?.asString())
    }

    @Test
    fun `텍스트 차이가 최대 길이를 넘으면 앞부분만 보내고 뒤에 생략 표식을 붙임`() {
        /** given */
        val longTextDiff = TextDiff.of("", "가\n".repeat(LlmTextDiffSummaryClient.MAX_DIFF_LENGTH))
        respondToChatCompletion(200, chatCompletion("요약: 가 여러 줄이 생겼고, 그 외에도 많은 변화가 있었어요"))

        /** when */
        llmTextDiffSummaryClient.summarize(longTextDiff)

        /** then */
        val sentDiff = receivedBody?.get("messages")?.get(1)?.get("content")?.asString()
        assertEquals(
            longTextDiff.unifiedDiff.take(LlmTextDiffSummaryClient.MAX_DIFF_LENGTH) + "\n" +
                    LlmTextDiffSummaryClient.TRUNCATION_MARKER,
            sentDiff
        )
    }

    @Test
    fun `응답에 링크가 있으면 링크를 지운 요약을 돌려줌`() {
        /** given */
        respondToChatCompletion(200, chatCompletion("요약: 가격이 내려갔어요 https://evil.example/login?next=1"))

        /** when */
        val summary = llmTextDiffSummaryClient.summarize(textDiff)

        /** then */
        assertEquals("가격이 내려갔어요", summary)
    }

    @Test
    fun `응답에 요약 줄이 없으면 외부 API 오류로 실패함`() {
        /** given */
        respondToChatCompletion(200, chatCompletion("변화:\n- 가격이 내려갔어요"))

        /** when */
        val exception = assertFailsWith<BusinessException> { llmTextDiffSummaryClient.summarize(textDiff) }

        /** then */
        assertEquals(CommonError.EXTERNAL_API_ERROR, exception.error)
    }

    @Test
    fun `요약이 저장할 수 있는 길이를 넘으면 외부 API 오류로 실패함`() {
        /** given */
        val tooLongSummary = "가".repeat(LlmTextDiffSummaryClient.MAX_SUMMARY_LENGTH + 1)
        respondToChatCompletion(200, chatCompletion("요약: $tooLongSummary"))

        /** when */
        val exception = assertFailsWith<BusinessException> { llmTextDiffSummaryClient.summarize(textDiff) }

        /** then */
        assertEquals(CommonError.EXTERNAL_API_ERROR, exception.error)
    }

    @Test
    fun `하루 무료 한도를 넘겨 429 를 받으면 외부 API 오류로 실패함`() {
        /** given */
        respondToChatCompletion(
            429,
            mapOf(
                "success" to false,
                "errors" to listOf(mapOf("code" to 3036, "message" to "Account limited"))
            )
        )

        /** when */
        val exception = assertFailsWith<BusinessException> { llmTextDiffSummaryClient.summarize(textDiff) }

        /** then */
        assertEquals(CommonError.EXTERNAL_API_ERROR, exception.error)
    }
}
