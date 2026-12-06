package kr.byeongmin.watchtower.external.disabled

import kr.byeongmin.watchtower.domain.tower.dto.CrawlRequestMessageDto
import kr.byeongmin.watchtower.domain.tower.dto.CrawlResultMessageDto
import kr.byeongmin.watchtower.external.oci.OciQueueConfig
import kr.byeongmin.watchtower.global.port.queue.MessageQueue
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration

@Configuration
@ConditionalOnProperty(name = [OciQueueConfig.ENABLED_PROPERTY], havingValue = "false")
class DisabledQueueConfig {
    @Bean
    fun crawlRequestQueue(): MessageQueue<CrawlRequestMessageDto> {
        return DisabledMessageQueue()
    }

    @Bean
    fun crawlResultQueue(): MessageQueue<CrawlResultMessageDto> {
        return DisabledMessageQueue()
    }
}
