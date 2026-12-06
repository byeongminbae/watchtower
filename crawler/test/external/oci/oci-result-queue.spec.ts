import type { QueueClient, responses } from 'oci-queue';
import { OciResultQueue } from '../../../src/external/oci/oci-result-queue.js';

describe('OciResultQueue', () => {
  it('메시지를 JSON 으로 바꿔 한 번에 넣음', async () => {
    // given
    const putMessages = vi.fn<QueueClient['putMessages']>().mockResolvedValue({} as responses.PutMessagesResponse);
    const queue = new OciResultQueue<{ id: number; checkedAt: Date }>(
      { putMessages } as unknown as QueueClient,
      'queue-id',
    );

    // when
    await queue.sendMessages([
      { id: 1, checkedAt: new Date('2026-10-30T00:00:01.000Z') },
      { id: 2, checkedAt: new Date('2026-10-30T00:00:02.000Z') },
    ]);

    // then
    expect(putMessages).toHaveBeenCalledWith({
      queueId: 'queue-id',
      putMessagesDetails: {
        messages: [
          { content: '{"id":1,"checkedAt":"2026-10-30T00:00:01.000Z"}' },
          { content: '{"id":2,"checkedAt":"2026-10-30T00:00:02.000Z"}' },
        ],
      },
    });
  });
});
