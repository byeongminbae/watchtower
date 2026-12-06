package kr.byeongmin.watchtower.global.port.queue

interface MessageQueue<T : Any> {
    fun sendMessages(messages: List<T>)

    fun receiveMessages(): List<ReceivedMessage<T>>

    fun deleteMessages(receipts: List<String>)

    companion object {
        /**
         * OCI Queue 가 넣기, 받기, 지우기 요청 한 번에 처리할 수 있는 최대 메시지 수. 요청 수로 과금되므로 최대로 묶음
         *
         * 받기는 이 수가 찰 때까지 기다리지 않고, 응답하는 순간 큐에 있는 메시지를 이 수까지 담아 줌
         */
        const val MAX_BATCH_SIZE = 20
    }
}
