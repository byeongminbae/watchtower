package kr.byeongmin.watchtower.global.port.queue

/**
 * 큐에서 받은 메시지
 *
 * @property [receipt] 처리한 메시지를 큐에서 지울 때 쓰는 값
 */
data class ReceivedMessage<T : Any>(
    val receipt: String,
    val content: T,
    val rawContent: String,
)
