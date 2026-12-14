package kr.byeongmin.watchtower

import ch.qos.logback.classic.Level
import ch.qos.logback.classic.Logger
import ch.qos.logback.classic.spi.ILoggingEvent
import ch.qos.logback.classic.spi.ThrowableProxy
import ch.qos.logback.core.read.ListAppender
import org.junit.jupiter.api.extension.AfterEachCallback
import org.junit.jupiter.api.extension.BeforeEachCallback
import org.junit.jupiter.api.extension.ExtensionContext
import org.slf4j.LoggerFactory
import kotlin.reflect.KClass

class LogRecorder(
    loggingClass: KClass<*>,
) : BeforeEachCallback,
    AfterEachCallback {
    private val logger = LoggerFactory.getLogger(loggingClass.java) as Logger
    private val listAppender = ListAppender<ILoggingEvent>()

    override fun beforeEach(context: ExtensionContext) {
        listAppender.start()
        logger.addAppender(listAppender)
    }

    override fun afterEach(context: ExtensionContext) {
        logger.detachAppender(listAppender)
    }

    fun findMessages(level: Level): List<String> {
        return listAppender.list.filter { it.level == level }.map { it.formattedMessage }
    }

    fun findLoggedExceptions(): List<Throwable> {
        return listAppender.list.mapNotNull { (it.throwableProxy as? ThrowableProxy)?.throwable }
    }
}
