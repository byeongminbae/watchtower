package kr.byeongmin.watchtower.external.oci

import com.oracle.bmc.queue.QueueClient
import com.oracle.bmc.queue.model.GetMessage
import com.oracle.bmc.queue.model.GetMessages
import com.oracle.bmc.queue.requests.PutMessagesRequest
import com.oracle.bmc.queue.responses.GetMessagesResponse
import kr.byeongmin.watchtower.global.port.alert.AdminNotifier
import kr.byeongmin.watchtower.global.port.queue.ReceivedMessage
import org.junit.jupiter.api.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.argThat
import org.mockito.kotlin.argumentCaptor
import org.mockito.kotlin.mock
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import tools.jackson.module.kotlin.jacksonObjectMapper
import kotlin.test.assertEquals

class OciMessageQueueTest {
    private data class TestMessage(val id: Long, val text: String)

    private val queueClient = mock<QueueClient>()
    private val adminNotifier = mock<AdminNotifier>()
    private val ociMessageQueue = OciMessageQueue(
        queueClient = queueClient,
        queueId = "queue-id",
        messageType = TestMessage::class.java,
        objectMapper = jacksonObjectMapper(),
        adminNotifier = adminNotifier,
    )

    private fun respondWithMessages(vararg receiptToContent: Pair<String, String>) {
        val messages = receiptToContent.map { (receipt, content) ->
            GetMessage.builder().receipt(receipt).content(content).build()
        }
        whenever(queueClient.getMessages(any())).thenReturn(
            GetMessagesResponse.builder().getMessages(GetMessages.builder().messages(messages).build()).build(),
        )
    }

    @Test
    fun `메시지를 JSON 으로 바꿔 한 번에 넣음`() {
        // when
        ociMessageQueue.sendMessages(listOf(TestMessage(1L, "첫째"), TestMessage(2L, "둘째")))

        // then
        val putMessagesRequest = argumentCaptor<PutMessagesRequest>()
        verify(queueClient).putMessages(putMessagesRequest.capture())
        assertEquals("queue-id", putMessagesRequest.firstValue.queueId)
        assertEquals(
            listOf("""{"id":1,"text":"첫째"}""", """{"id":2,"text":"둘째"}"""),
            putMessagesRequest.firstValue.putMessagesDetails.messages.map { it.content },
        )
    }

    @Test
    fun `받은 메시지를 지정한 형식으로 읽어 원문과 함께 돌려줌`() {
        // given
        respondWithMessages("receipt" to """{"id":1,"text":"첫째"}""")

        // when
        val receivedMessages = ociMessageQueue.receiveMessages()

        // then
        assertEquals(
            listOf(ReceivedMessage("receipt", TestMessage(1L, "첫째"), """{"id":1,"text":"첫째"}""")),
            receivedMessages,
        )
    }

    @Test
    fun `읽을 수 없는 메시지는 지우지 못하도록 빼고 돌려줘 다시 전달받게 하고 운영자에게 원문을 알림`() {
        // given
        respondWithMessages(
            "malformed" to "형식이 잘못된 메시지",
            "receipt" to """{"id":1,"text":"첫째"}""",
        )

        // when
        val receivedMessages = ociMessageQueue.receiveMessages()

        // then
        assertEquals(listOf("receipt"), receivedMessages.map { it.receipt })
        verify(adminNotifier).sendErrorAlert(argThat { contains("형식이 잘못된 메시지") }, any())
    }
}
