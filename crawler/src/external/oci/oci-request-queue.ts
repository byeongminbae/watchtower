import type { models, QueueClient } from 'oci-queue';
import * as Policy from '../../config/policy.js';
import type { ReceivedMessage, RequestQueue } from '../../crawl/interfaces/queue.js';

export class OciRequestQueue implements RequestQueue {
  constructor(
    private readonly queueClient: QueueClient,
    private readonly queueId: string,
  ) {}

  async receiveMessages(limit: number): Promise<ReceivedMessage[]> {
    const response = await this.queueClient.getMessages({
      queueId: this.queueId,
      limit,
      visibilityInSeconds: Policy.MESSAGE_VISIBILITY_SECONDS,
      timeoutInSeconds: Policy.QUEUE_POLLING_TIMEOUT_SECONDS,
    });
    return response.getMessages.messages.map(({ content, receipt, deliveryCount }) => ({
      content,
      receipt,
      deliveryCount,
    }));
  }

  async deleteMessages(receipts: readonly string[]): Promise<void> {
    const response = await this.queueClient.deleteMessages({
      queueId: this.queueId,
      deleteMessagesDetails: { entries: receipts.map((receipt) => ({ receipt })) },
    });
    OciRequestQueue.throwIfAnyDeletionFailed(response.deleteMessagesResult);
  }

  private static throwIfAnyDeletionFailed(deleteResult: models.DeleteMessagesResult): void {
    const failedCount = deleteResult.serverFailures + deleteResult.clientFailures;
    if (failedCount > 0) {
      throw new Error(`요청 ${String(failedCount)}건 삭제 실패`, {
        cause: deleteResult.entries.filter((entry) => entry.errorCode !== undefined),
      });
    }
  }
}
