package kr.byeongmin.watchtower.global.config

import io.github.oshai.kotlinlogging.KotlinLogging
import org.springframework.boot.task.ThreadPoolTaskSchedulerCustomizer
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.scheduling.annotation.EnableScheduling

@Configuration
@EnableScheduling
class SchedulingConfig {
    private val logger = KotlinLogging.logger {}

    @Bean
    fun scheduledTaskFailureAlertCustomizer(): ThreadPoolTaskSchedulerCustomizer {
        return ThreadPoolTaskSchedulerCustomizer { scheduler ->
            scheduler.setErrorHandler { exception ->
                logger.error(exception) { "예약되어있던 스케줄 작업 실패" }
            }
        }
    }
}
