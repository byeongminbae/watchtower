import type { QueueClient } from 'oci-queue';
import type { ResultQueue } from '../../crawl/interfaces/queue.js';

export class OciResultQueue<T> implements ResultQueue<T> {
  constructor(
    private readonly queueClient: QueueClient,
    private readonly queueId: string,
  ) {}

  async sendMessages(messages: readonly T[]): Promise<void> {
    await this.queueClient.putMessages({
      queueId: this.queueId,
      putMessagesDetails: { messages: messages.map((message) => ({ content: JSON.stringify(message) })) },
    });
  }
}
