package kr.byeongmin.watchtower.external.oci

import com.oracle.bmc.queue.QueueClient
import kr.byeongmin.watchtower.domain.tower.dto.CrawlRequestMessageDto
import kr.byeongmin.watchtower.domain.tower.dto.CrawlResultMessageDto
import kr.byeongmin.watchtower.global.port.queue.MessageQueue
import org.springframework.beans.factory.annotation.Value
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import tools.jackson.databind.ObjectMapper

@Configuration
@ConditionalOnProperty(name = [OciQueueConfig.ENABLED_PROPERTY], havingValue = "true", matchIfMissing = true)
class OciQueueConfig(
    private val queueClient: QueueClient,
    private val objectMapper: ObjectMapper,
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
        )
    }

    companion object {
        const val ENABLED_PROPERTY = "spring.cloud.oci.queue.enabled"
    }
}
