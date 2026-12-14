import { setTimeout as sleep } from 'node:timers/promises';
import { type BeforeApplicationShutdown, Injectable, Logger, type OnApplicationBootstrap } from '@nestjs/common';
import { ConfigService } from '@nestjs/config';
import { TimeProvider } from '../../common/time-provider.js';
import type { RuntimeConfig } from '../../config/profile.js';
import * as Policy from '../../config/policy.js';
import { CrawlService } from '../crawl.service.js';
import { CrawlRequestMessage } from '../dto/crawl-request-message.dto.js';
import { CrawlResultMessage } from '../dto/crawl-result-message.dto.js';
import { CrawlFailureError } from '../errors/crawl-failure-error.js';
import { ResultDeliveryError } from '../errors/result-delivery-error.js';
import { type ReceivedMessage, RequestQueue, ResultQueue } from '../interfaces/queue.js';

@Injectable()
export class CrawlRequestConsumer implements OnApplicationBootstrap, BeforeApplicationShutdown {
  private readonly logger = new Logger(CrawlRequestConsumer.name);
  private crawlLoops: Promise<unknown> = Promise.resolve();
  private isShuttingDown = false;

  constructor(
    private readonly requestQueue: RequestQueue,
    private readonly resultQueue: ResultQueue<CrawlResultMessage>,
    private readonly crawlService: CrawlService,
    private readonly timeProvider: TimeProvider,
    private readonly configService: ConfigService<RuntimeConfig, true>,
  ) {}

  onApplicationBootstrap(): void {
    const concurrency = this.configService.get('concurrency', { infer: true });
    this.crawlLoops = Promise.all(Array.from({ length: concurrency }, () => this.runCrawlLoop()));
  }

  async beforeApplicationShutdown(): Promise<void> {
    this.isShuttingDown = true;
    await this.crawlLoops;
  }

  async runCrawlLoop(): Promise<void> {
    while (!this.isShuttingDown) {
      const receivedMessage = await this.receiveMessage();
      // 중지 중에 받은 메시지는 처리하지 않음. 어차피 visibility 시간이 지나면 다시 전달됨
      if (receivedMessage !== undefined && !(this.isShuttingDown as boolean)) {
        await this.crawlAndPublishResult(receivedMessage);
      }
    }
  }

  private async receiveMessage(): Promise<ReceivedMessage | undefined> {
    try {
      const [receivedMessage] = await this.requestQueue.receiveMessages(1);
      return receivedMessage;
    } catch (error) {
      this.logger.error('크롤링 요청 수신 실패', error);
      await sleep(Policy.QUEUE_RETRY_DELAY_MILLIS);
      return undefined;
    }
  }

  private async crawlAndPublishResult({ content, receipt, deliveryCount }: ReceivedMessage): Promise<void> {
    const crawlingStartedAt = this.timeProvider.now();
    try {
      const request = CrawlRequestMessage.from(JSON.parse(content));
      const result = await this.crawlService.crawl(request, crawlingStartedAt).catch((error: unknown) => {
        if (error instanceof CrawlFailureError) {
          return CrawlResultMessage.failed(request, crawlingStartedAt, this.timeProvider.now(), error.code);
        }
        throw error;
      });
      await this.resultQueue
        .sendMessages([result])
        .then(() => this.requestQueue.deleteMessages([receipt]))
        .catch((error: unknown) => {
          throw new ResultDeliveryError(error);
        });
    } catch (error) {
      this.logger.error('크롤링 또는 결과 발행 실패. 재전달 후 다시 처리함', { content, deliveryCount, error });
      if (error instanceof ResultDeliveryError) {
        await sleep(Policy.QUEUE_RETRY_DELAY_MILLIS);
      }
    }
  }
}
