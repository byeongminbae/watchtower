import { Logger } from '@nestjs/common';
import type { models, QueueClient } from 'oci-queue';
import * as Policy from '../../config/policy.js';
import type { ReceivedMessage, RequestQueue } from '../../crawl/interfaces/queue.js';

export class OciRequestQueue<T> implements RequestQueue<T> {
  private static readonly logger = new Logger(OciRequestQueue.name);

  constructor(
    private readonly queueClient: QueueClient,
    private readonly queueId: string,
    private readonly readMessage: (json: unknown) => T | null,
  ) {}

  async receiveMessages(limit: number): Promise<ReceivedMessage<T>[]> {
    const response = await this.queueClient.getMessages({
      queueId: this.queueId,
      limit,
      visibilityInSeconds: Policy.MESSAGE_VISIBILITY_SECONDS,
      timeoutInSeconds: Policy.QUEUE_POLLING_TIMEOUT_SECONDS,
    });
    return response.getMessages.messages.flatMap(({ content, receipt, deliveryCount }) => {
      const message = this.readMessage(OciRequestQueue.parseJson(content));
      if (message === null) {
        OciRequestQueue.logger.error('형식이 잘못된 메시지. dead letter queue 로 이동할 때까지 완료 처리하지 않음', {
          queueId: this.queueId,
          content,
          deliveryCount,
        });
        return [];
      }
      return [{ content: message, receipt, deliveryCount }];
    });
  }

  async deleteMessages(receipts: readonly string[]): Promise<void> {
    const response = await this.queueClient.deleteMessages({
      queueId: this.queueId,
      deleteMessagesDetails: { entries: receipts.map((receipt) => ({ receipt })) },
    });
    OciRequestQueue.logFailedDeletions(response.deleteMessagesResult);
  }

  private static parseJson(content: string): unknown {
    try {
      return JSON.parse(content);
    } catch {
      return null;
    }
  }

  private static logFailedDeletions(deleteResult: models.DeleteMessagesResult): void {
    const failedCount = deleteResult.serverFailures + deleteResult.clientFailures;
    if (failedCount === 0) {
      return;
    }
    OciRequestQueue.logger.error(`요청 ${String(failedCount)}건 완료 처리 실패. 같은 결과가 다시 발행될 수 있음`, {
      errors: deleteResult.entries.filter((entry) => entry.errorCode !== undefined),
    });
  }
}
