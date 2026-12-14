import type { QueueClient, responses } from 'oci-queue';
import { OciRequestQueue } from '../../../src/external/oci/oci-request-queue.js';

function queueClientReturning(...contents: string[]): QueueClient {
  const messages = contents.map((content, index) => ({
    content,
    receipt: `receipt-${String(index)}`,
    deliveryCount: 1,
  }));
  const getMessages = vi
    .fn<QueueClient['getMessages']>()
    .mockResolvedValue({ getMessages: { messages } } as unknown as responses.GetMessagesResponse);
  return { getMessages } as unknown as QueueClient;
}

describe('OciRequestQueue', () => {
  it('받은 메시지를 원문 그대로 돌려줌', async () => {
    // given
    const queue = new OciRequestQueue(queueClientReturning('{"id":1}', 'not json'), 'queue-id');

    // when
    const receivedMessages = await queue.receiveMessages(5);

    // then
    expect(receivedMessages).toEqual([
      { content: '{"id":1}', receipt: 'receipt-0', deliveryCount: 1 },
      { content: 'not json', receipt: 'receipt-1', deliveryCount: 1 },
    ]);
  });

  it('요청 일부를 지우지 못하면 실패한 건수를 담은 예외를 던짐', async () => {
    // given
    const deleteMessages = vi.fn<QueueClient['deleteMessages']>().mockResolvedValue({
      deleteMessagesResult: {
        serverFailures: 1,
        clientFailures: 0,
        entries: [{}, { errorCode: 'InternalServerError', errorMessage: '삭제 실패' }],
      },
    } as unknown as responses.DeleteMessagesResponse);
    const queue = new OciRequestQueue({ deleteMessages } as unknown as QueueClient, 'queue-id');

    // when
    const deleting = queue.deleteMessages(['receipt-0', 'receipt-1']);

    // then
    await expect(deleting).rejects.toThrow('요청 1건 삭제 실패');
  });
});
