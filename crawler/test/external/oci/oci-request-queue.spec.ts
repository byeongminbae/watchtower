import { Logger } from '@nestjs/common';
import type { QueueClient, responses } from 'oci-queue';
import { z } from 'zod';
import { OciRequestQueue } from '../../../src/external/oci/oci-request-queue.js';

const TEST_MESSAGE_SCHEMA = z.object({ id: z.int() });

type TestMessage = z.infer<typeof TEST_MESSAGE_SCHEMA>;

function readTestMessage(json: unknown): TestMessage | null {
  return TEST_MESSAGE_SCHEMA.safeParse(json).data ?? null;
}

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
  it('받은 메시지를 JSON 으로 읽어 지정한 형식으로 바꿔 돌려줌', async () => {
    // given
    const queue = new OciRequestQueue(queueClientReturning('{"id":1}'), 'queue-id', readTestMessage);

    // when
    const receivedMessages = await queue.receiveMessages(5);

    // then
    expect(receivedMessages).toEqual([{ content: { id: 1 }, receipt: 'receipt-0', deliveryCount: 1 }]);
  });

  it('JSON 이 아니거나 형식이 틀린 메시지는 dead letter queue 로 가도록 지우지 못하게 빼고 돌려주고 원문을 남김', async () => {
    // given
    const loggedError = vi.spyOn(Logger.prototype, 'error').mockReturnValue(undefined);
    const queue = new OciRequestQueue(
      queueClientReturning('not json', '{"id":"1"}', '{"id":2}'),
      'queue-id',
      readTestMessage,
    );

    // when
    const receivedMessages = await queue.receiveMessages(5);

    // then
    expect(receivedMessages.map(({ receipt }) => receipt)).toEqual(['receipt-2']);
    expect(loggedError).toHaveBeenCalledWith(
      expect.any(String),
      expect.objectContaining({ queueId: 'queue-id', content: 'not json' }),
    );
    expect(loggedError).toHaveBeenCalledWith(
      expect.any(String),
      expect.objectContaining({ queueId: 'queue-id', content: '{"id":"1"}' }),
    );
  });
});
