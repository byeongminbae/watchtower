package kr.byeongmin.watchtower.external.disabled

import kr.byeongmin.watchtower.global.port.queue.MessageQueue
import kr.byeongmin.watchtower.global.port.queue.ReceivedMessage

class DisabledMessageQueue<T : Any> : MessageQueue<T> {
    override fun sendMessages(messages: List<T>) {
        error(DISABLED_MESSAGE)
    }

    override fun receiveMessages(): List<ReceivedMessage<T>> {
        return emptyList()
    }

    override fun deleteMessages(receipts: List<String>) {
        error(DISABLED_MESSAGE)
    }

    companion object {
        const val DISABLED_MESSAGE = "크롤링 큐를 끈 환경임"
    }
}
