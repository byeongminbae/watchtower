package kr.byeongmin.watchtower.external.oci

import com.oracle.bmc.queue.QueueClient
import kr.byeongmin.watchtower.domain.tower.dto.CrawlRequestMessageDto
import kr.byeongmin.watchtower.domain.tower.dto.CrawlResultMessageDto
import kr.byeongmin.watchtower.global.port.alert.AdminNotifier
import kr.byeongmin.watchtower.global.port.queue.MessageQueue
import org.springframework.beans.factory.annotation.Value
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import tools.jackson.databind.ObjectMapper

/**
 * 크롤러와 주고받는 OCI Queue. 큐는 실행 프로파일(local, dev, prod)마다 다름
 *
 * Spring Cloud OCI 의 큐 기능 설정([ENABLED_PROPERTY])을 끈 환경(OCI 자격 증명이 없는 CI 등)에서는 만들지 않음
 */
@Configuration
@ConditionalOnProperty(name = [OciQueueConfig.ENABLED_PROPERTY], havingValue = "true", matchIfMissing = true)
class OciQueueConfig(
    private val queueClient: QueueClient,
    private val objectMapper: ObjectMapper,
    private val adminNotifier: AdminNotifier,
) {
    @Bean
    fun crawlRequestQueue(
        @Value("\${watchtower.crawl-queue.request-queue-id}") requestQueueId: String,
    ): MessageQueue<CrawlRequestMessageDto> {
        return OciMessageQueue(
            queueClient = queueClient,
            queueId = requestQueueId,
            messageType = CrawlRequestMessageDto::class.java,
            objectMapper = objectMapper,
            adminNotifier = adminNotifier,
        )
    }

    @Bean
    fun crawlResultQueue(
        @Value("\${watchtower.crawl-queue.result-queue-id}") resultQueueId: String,
    ): MessageQueue<CrawlResultMessageDto> {
        return OciMessageQueue(
            queueClient = queueClient,
            queueId = resultQueueId,
            messageType = CrawlResultMessageDto::class.java,
            objectMapper = objectMapper,
            adminNotifier = adminNotifier,
        )
    }

    companion object {
        /** Spring Cloud OCI 가 큐 자동 설정을 켜고 끄는 설정. 기본값은 true */
        const val ENABLED_PROPERTY = "spring.cloud.oci.queue.enabled"
    }
}
