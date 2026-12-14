package kr.byeongmin.watchtower.global.port.queue

class ReceivedMessage<T : Any>(
    val receipt: String,
    val rawContent: String,
    private val contentReader: (String) -> T,
) {
    fun readContent(): T {
        return contentReader(rawContent)
    }
}
