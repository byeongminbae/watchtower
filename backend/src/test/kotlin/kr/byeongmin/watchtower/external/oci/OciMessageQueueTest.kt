package kr.byeongmin.watchtower.external.oci

import com.oracle.bmc.queue.QueueClient
import com.oracle.bmc.queue.model.GetMessage
import com.oracle.bmc.queue.model.GetMessages
import com.oracle.bmc.queue.requests.PutMessagesRequest
import com.oracle.bmc.queue.responses.GetMessagesResponse
import org.junit.jupiter.api.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.argumentCaptor
import org.mockito.kotlin.mock
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import tools.jackson.module.kotlin.jacksonObjectMapper
import kotlin.test.assertEquals
import kotlin.test.assertFails

class OciMessageQueueTest {
    private data class TestMessage(val id: Long, val text: String)

    private val queueClient = mock<QueueClient>()
    private val ociMessageQueue = OciMessageQueue(
        queueClient = queueClient,
        queueId = "queue-id",
        messageType = TestMessage::class.java,
        objectMapper = jacksonObjectMapper(),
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
        val receivedMessage = ociMessageQueue.receiveMessages().single()

        // then
        assertEquals("receipt", receivedMessage.receipt)
        assertEquals("""{"id":1,"text":"첫째"}""", receivedMessage.rawContent)
        assertEquals(TestMessage(1L, "첫째"), receivedMessage.readContent())
    }

    @Test
    fun `형식이 잘못된 메시지가 섞여 있어도 모두 돌려주고 그 메시지를 읽을 때만 예외를 던짐`() {
        // given
        respondWithMessages(
            "malformed" to "형식이 잘못된 메시지",
            "receipt" to """{"id":1,"text":"첫째"}""",
        )

        // when
        val receivedMessages = ociMessageQueue.receiveMessages()

        // then
        assertEquals(listOf("malformed", "receipt"), receivedMessages.map { it.receipt })
        assertFails { receivedMessages.first().readContent() }
        assertEquals(TestMessage(1L, "첫째"), receivedMessages.last().readContent())
    }
}
