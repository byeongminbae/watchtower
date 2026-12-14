package kr.byeongmin.watchtower.external.slack

import ch.qos.logback.classic.Logger
import com.sun.net.httpserver.HttpServer
import io.github.oshai.kotlinlogging.KotlinLogging
import kr.byeongmin.watchtower.WatchtowerApplication
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.slf4j.LoggerFactory
import org.springframework.http.HttpStatus
import org.springframework.mock.env.MockEnvironment
import tools.jackson.module.kotlin.jacksonObjectMapper
import java.net.InetAddress
import java.net.InetSocketAddress
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SlackLogAppenderTest {
    private val objectMapper = jacksonObjectMapper()
    private val applicationLogger = KotlinLogging.logger("${WatchtowerApplication::class.java.packageName}.domain.Any")
    private val receivedTexts = CopyOnWriteArrayList<String>()
    private val slackServer = HttpServer.create(InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0)
    private var slackStatus = HttpStatus.OK

    @BeforeEach
    fun setUp() {
        slackServer.createContext("/webhook") { exchange ->
            receivedTexts.add(objectMapper.readTree(exchange.requestBody.readAllBytes())["text"].asString())
            exchange.sendResponseHeaders(slackStatus.value(), -1)
            exchange.close()
        }
        slackServer.start()
        val environment = MockEnvironment().apply { setActiveProfiles("prod") }
        val webhookUrl = "http://${slackServer.address.hostString}:${slackServer.address.port}/webhook"
        SlackLogAppender(environment, webhookUrl).attachToApplicationLogger()
    }

    @AfterEach
    fun tearDown() {
        (LoggerFactory.getLogger(WatchtowerApplication::class.java.packageName) as Logger).detachAndStopAllAppenders()
        slackServer.stop(0)
    }

    @Test
    fun `경고와 오류 로그만 실행 프로파일을 붙여 Slack 으로 보냄`() {
        // when
        applicationLogger.info { "정보" }
        applicationLogger.warn { "경고" }
        applicationLogger.error { "오류" }

        // then
        assertEquals(listOf("[backend:prod] 경고", "[backend:prod] 오류"), receivedTexts)
    }

    @Test
    fun `예외와 함께 남긴 로그는 스택 트레이스를 붙이고 민감한 값을 가려 보냄`() {
        // given
        val exception = IllegalStateException("DB 연결 끊김 access_token=secret")

        // when
        applicationLogger.error(exception) { "요청 처리 실패" }

        // then
        val receivedText = receivedTexts.single()
        assertTrue(receivedText.startsWith("[backend:prod] 요청 처리 실패\n```"))
        assertContains(receivedText, "IllegalStateException: DB 연결 끊김 access_token=***")
        assertContains(receivedText, "SlackLogAppenderTest")
    }

    @Test
    fun `Slack 이 요청을 거부해도 로그를 남긴 쪽에 예외를 던지지 않고 다음 로그를 계속 보냄`() {
        // given
        slackStatus = HttpStatus.INTERNAL_SERVER_ERROR

        // when
        applicationLogger.error { "첫째" }
        applicationLogger.error { "둘째" }

        // then
        assertEquals(listOf("[backend:prod] 첫째", "[backend:prod] 둘째"), receivedTexts)
    }

    @Test
    fun `애플리케이션 밖의 라이브러리가 남긴 오류는 보내지 않음`() {
        // when
        KotlinLogging.logger("org.example.Library").error { "라이브러리 오류" }

        // then
        assertEquals(emptyList(), receivedTexts)
    }
}
