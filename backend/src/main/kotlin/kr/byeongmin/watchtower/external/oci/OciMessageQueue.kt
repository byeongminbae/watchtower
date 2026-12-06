package kr.byeongmin.watchtower.external.oci

import com.oracle.bmc.queue.QueueClient
import com.oracle.bmc.queue.model.DeleteMessagesDetails
import com.oracle.bmc.queue.model.DeleteMessagesDetailsEntry
import com.oracle.bmc.queue.model.GetMessage
import com.oracle.bmc.queue.model.PutMessagesDetails
import com.oracle.bmc.queue.model.PutMessagesDetailsEntry
import com.oracle.bmc.queue.requests.DeleteMessagesRequest
import com.oracle.bmc.queue.requests.GetMessagesRequest
import com.oracle.bmc.queue.requests.PutMessagesRequest
import io.github.oshai.kotlinlogging.KotlinLogging
import kr.byeongmin.watchtower.global.port.alert.AdminNotifier
import kr.byeongmin.watchtower.global.port.queue.MessageQueue
import kr.byeongmin.watchtower.global.port.queue.ReceivedMessage
import tools.jackson.databind.ObjectMapper

class OciMessageQueue<T : Any>(
    private val queueClient: QueueClient,
    private val queueId: String,
    private val messageType: Class<T>,
    private val objectMapper: ObjectMapper,
    private val adminNotifier: AdminNotifier,
) : MessageQueue<T> {
    private val logger = KotlinLogging.logger {}

    /** 메시지를 한 번에 넣음. OCI Queue 는 일부만 넣지 않고, 실패하면 모두 넣지 않음 */
    override fun sendMessages(messages: List<T>) {
        if (messages.size > MessageQueue.MAX_BATCH_SIZE) {
            throw IllegalStateException("한 번에 넣을 수 있는 메시지 수를 넘음 size=${messages.size}")
        }

        val putMessagesRequest = PutMessagesRequest.builder()
            .queueId(queueId)
            .putMessagesDetails(
                PutMessagesDetails.builder()
                    .messages(
                        messages.map {
                            PutMessagesDetailsEntry.builder().content(objectMapper.writeValueAsString(it)).build()
                        },
                    )
                    .build(),
            )
            .build()

        queueClient.putMessages(putMessagesRequest)
    }

    /** 메시지가 하나라도 있으면 바로, 없으면 [LONG_POLLING_SECONDS] 동안 기다렸다가 빈 목록을 돌려줌 */
    override fun receiveMessages(): List<ReceivedMessage<T>> {
        val getMessagesRequest = GetMessagesRequest.builder()
            .queueId(queueId)
            .timeoutInSeconds(LONG_POLLING_SECONDS)
            .limit(MessageQueue.MAX_BATCH_SIZE)
            .build()

        return queueClient.getMessages(getMessagesRequest).getMessages.messages.mapNotNull { tryReadMessage(it) }
    }

    /** 지우지 못한 메시지는 visibility 시간이 지나면 다시 전달됨 */
    override fun deleteMessages(receipts: List<String>) {
        val deleteMessagesRequest = DeleteMessagesRequest.builder()
            .queueId(queueId)
            .deleteMessagesDetails(
                DeleteMessagesDetails.builder()
                    .entries(receipts.map { DeleteMessagesDetailsEntry.builder().receipt(it).build() })
                    .build(),
            )
            .build()

        queueClient.deleteMessages(deleteMessagesRequest)
    }

    private fun tryReadMessage(message: GetMessage): ReceivedMessage<T>? {
        try {
            return ReceivedMessage(
                receipt = message.receipt,
                content = objectMapper.readValue(message.content, messageType),
                rawContent = message.content,
            )
        } catch (exception: Exception) {
            val failureMessage = "큐 메시지 변환 실패 content=${message.content}"
            logger.error(exception) { failureMessage }
            adminNotifier.sendErrorAlert(failureMessage, exception)
            return null
        }
    }

    companion object {
        /**
         * 큐가 비어 있을 때 받기 요청 하나가 메시지를 기다리는 최대 시간(OCI Queue 최대값). 메시지가 하나라도 있으면 바로 응답함
         *
         * 짧으면 빈 큐에 대한 요청 수(비용)가 늘고, 길면 애플리케이션 종료가 그만큼 늦어짐
         */
        const val LONG_POLLING_SECONDS = 30
    }
}
