package kr.byeongmin.watchtower.external.slack

import ch.qos.logback.classic.Level
import ch.qos.logback.classic.Logger
import ch.qos.logback.classic.spi.ILoggingEvent
import ch.qos.logback.classic.spi.ThrowableProxyUtil
import ch.qos.logback.core.AppenderBase
import com.slack.api.Slack
import com.slack.api.webhook.Payload
import jakarta.annotation.PostConstruct
import kr.byeongmin.watchtower.WatchtowerApplication
import org.slf4j.LoggerFactory
import org.springframework.beans.factory.annotation.Value
import org.springframework.core.env.Environment
import org.springframework.stereotype.Component

@Component
class SlackLogAppender(
    environment: Environment,
    @Value("\${backend-slack-webhook-url}") private val webhookUrl: String,
) : AppenderBase<ILoggingEvent>() {
    private val slack = Slack.getInstance()
    private val activeProfile = environment.activeProfiles.first()

    @PostConstruct
    fun attachToApplicationLogger() {
        start()
        (LoggerFactory.getLogger(WatchtowerApplication::class.java.packageName) as Logger).addAppender(this)
    }

    override fun append(event: ILoggingEvent) {
        if (!event.level.isGreaterOrEqual(Level.WARN)) {
            return
        }

        val text = SensitiveValueMasker.mask("[backend:$activeProfile] ${toSlackText(event)}")
        slack.send(webhookUrl, Payload.builder().text(text).build())
    }

    private fun toSlackText(event: ILoggingEvent): String {
        val throwableProxy = event.throwableProxy ?: return event.formattedMessage
        val stackTrace = ThrowableProxyUtil.asString(throwableProxy).take(STACK_TRACE_MAX_LENGTH)
        return "${event.formattedMessage}\n```$stackTrace```"
    }

    companion object {
        const val STACK_TRACE_MAX_LENGTH = 10_000
    }
}
