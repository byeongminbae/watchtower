import { setTimeout as sleep } from 'node:timers/promises';
import { Logger } from '@nestjs/common';
import { ConfigService } from '@nestjs/config';
import { TimeProvider } from '../../../src/common/time-provider.js';
import * as Policy from '../../../src/config/policy.js';
import type { RuntimeConfig } from '../../../src/config/profile.js';
import type { CrawlService } from '../../../src/crawl/crawl.service.js';
import { CrawlRequestConsumer } from '../../../src/crawl/transport/crawl-request-consumer.js';
import { CrawlRequestMessage } from '../../../src/crawl/dto/crawl-request-message.dto.js';
import { CrawlResultMessage } from '../../../src/crawl/dto/crawl-result-message.dto.js';
import { CrawlFailureError } from '../../../src/crawl/errors/crawl-failure-error.js';
import { ResultDeliveryError } from '../../../src/crawl/errors/result-delivery-error.js';
import type { ReceivedMessage, RequestQueue, ResultQueue } from '../../../src/crawl/interfaces/queue.js';
import { CrawlerResultCode } from '../../../src/crawl/types/crawler-result-code.js';

vi.mock('node:timers/promises', () => ({ setTimeout: vi.fn<() => Promise<void>>() }));

type CrawlResultQueue = ResultQueue<CrawlResultMessage>;
type Crawl = CrawlService['crawl'];

const requestJson = {
  towerId: 1,
  url: 'https://example.com',
  extraction: { detectionAreaSelector: null, collectImageHashes: false, ignoreDateTime: false },
  triggeredByMemberId: null,
  previousTextHash: null,
  previousImageHash: null,
  jobStartedAt: '2026-10-30T00:00:00.123456Z',
};
const message: ReceivedMessage = { content: JSON.stringify(requestJson), receipt: 'receipt-1', deliveryCount: 1 };
const crawlingStartedAt = new Date('2026-10-30T00:00:01.000Z');
const crawlingEndedAt = new Date('2026-10-30T00:00:02.000Z');
const result = CrawlResultMessage.failed(
  CrawlRequestMessage.from(requestJson),
  crawlingStartedAt,
  crawlingEndedAt,
  CrawlerResultCode.NAVIGATION_TIMEOUT,
);

const configService = new ConfigService<RuntimeConfig, true>({ concurrency: 2 });

/** 주어진 메시지를 요청한 개수만큼 차례로 돌려주고, 다 돌려준 뒤에는 메시지가 없는 큐처럼 동작함 */
function createRequestQueue(messages: ReceivedMessage[]): RequestQueue {
  return {
    receiveMessages: vi.fn<RequestQueue['receiveMessages']>(async (limit) => {
      if (messages.length > 0) {
        return messages.splice(0, limit);
      }
      await new Promise((resolve) => setTimeout(resolve, 5));
      return [];
    }),
    deleteMessages: vi.fn<RequestQueue['deleteMessages']>().mockResolvedValue(undefined),
  };
}

function createConsumer(requestQueue: RequestQueue, resultQueue: CrawlResultQueue, crawl: Crawl): CrawlRequestConsumer {
  return new CrawlRequestConsumer(
    requestQueue,
    resultQueue,
    { crawl } as CrawlService,
    new TimeProvider(),
    configService,
  );
}

describe('CrawlRequestConsumer', () => {
  let resultQueue: CrawlResultQueue;

  beforeEach(() => {
    vi.mocked(sleep).mockReset().mockResolvedValue(undefined);
    resultQueue = { sendMessages: vi.fn<CrawlResultQueue['sendMessages']>().mockResolvedValue(undefined) };
    vi.spyOn(Logger.prototype, 'error').mockReturnValue(undefined);
    vi.spyOn(TimeProvider.prototype, 'now').mockReturnValueOnce(crawlingStartedAt).mockReturnValue(crawlingEndedAt);
  });

  it('받은 요청을 크롤링하고 결과를 발행한 뒤 요청을 완료 처리함', async () => {
    // given
    const requestQueue = createRequestQueue([message]);
    const crawl = vi.fn<Crawl>().mockResolvedValue(result);

    // when
    const consumer = createConsumer(requestQueue, resultQueue, crawl);
    consumer.onApplicationBootstrap();
    await vi.waitFor(() => {
      expect(crawl).toHaveBeenCalled();
    });
    await consumer.beforeApplicationShutdown();

    // then
    expect(crawl).toHaveBeenCalledWith(CrawlRequestMessage.from(requestJson), crawlingStartedAt);
    expect(resultQueue.sendMessages).toHaveBeenCalledWith([result]);
    expect(requestQueue.deleteMessages).toHaveBeenCalledWith(['receipt-1']);
  });

  it('재시도해도 결과가 같은 실패는 실패 코드와 크롤링 시각을 담은 결과로 발행하고 요청을 완료 처리함', async () => {
    // given
    const requestQueue = createRequestQueue([message]);
    const crawl = vi.fn<Crawl>().mockRejectedValue(new CrawlFailureError(CrawlerResultCode.URL_NOT_ALLOWED));

    // when
    const consumer = createConsumer(requestQueue, resultQueue, crawl);
    consumer.onApplicationBootstrap();
    await vi.waitFor(() => {
      expect(crawl).toHaveBeenCalled();
    });
    await consumer.beforeApplicationShutdown();

    // then
    expect(resultQueue.sendMessages).toHaveBeenCalledWith([
      CrawlResultMessage.failed(
        CrawlRequestMessage.from(requestJson),
        crawlingStartedAt,
        crawlingEndedAt,
        CrawlerResultCode.URL_NOT_ALLOWED,
      ),
    ]);
    expect(requestQueue.deleteMessages).toHaveBeenCalledWith(['receipt-1']);
  });

  it('브라우저 오류로 크롤링하지 못하면 결과를 발행하지 않고 요청을 남긴 뒤 쉬지 않고 다음 요청을 받음', async () => {
    // given
    const requestQueue = createRequestQueue([message]);
    const crawl = vi.fn<Crawl>().mockRejectedValue(new Error('브라우저 종료'));

    // when
    const consumer = createConsumer(requestQueue, resultQueue, crawl);
    consumer.onApplicationBootstrap();
    await vi.waitFor(() => {
      expect(crawl).toHaveBeenCalled();
    });
    await consumer.beforeApplicationShutdown();

    // then
    expect(resultQueue.sendMessages).not.toHaveBeenCalled();
    expect(requestQueue.deleteMessages).not.toHaveBeenCalled();
    expect(sleep).not.toHaveBeenCalled();
  });

  it('결과를 저장하지 못하면 요청을 완료 처리하지 않고 재시도 간격만큼 쉼', async () => {
    // given
    const requestQueue = createRequestQueue([message]);
    const crawl = vi.fn<Crawl>().mockRejectedValue(new ResultDeliveryError(new Error('Object Storage 장애')));

    // when
    const consumer = createConsumer(requestQueue, resultQueue, crawl);
    consumer.onApplicationBootstrap();
    await vi.waitFor(() => {
      expect(Logger.prototype.error).toHaveBeenCalled();
    });
    await consumer.beforeApplicationShutdown();

    // then
    expect(requestQueue.deleteMessages).not.toHaveBeenCalled();
    expect(sleep).toHaveBeenCalledExactlyOnceWith(Policy.QUEUE_RETRY_DELAY_MILLIS);
  });

  it('결과 발행에 실패하면 요청을 완료 처리하지 않고 재시도 간격만큼 쉼', async () => {
    // given
    const requestQueue = createRequestQueue([message]);
    const crawl = vi.fn<Crawl>().mockResolvedValue(result);
    vi.mocked(resultQueue.sendMessages).mockRejectedValue(new Error('결과 큐 장애'));

    // when
    const consumer = createConsumer(requestQueue, resultQueue, crawl);
    consumer.onApplicationBootstrap();
    await vi.waitFor(() => {
      expect(Logger.prototype.error).toHaveBeenCalled();
    });
    await consumer.beforeApplicationShutdown();

    // then
    expect(resultQueue.sendMessages).toHaveBeenCalledWith([result]);
    expect(requestQueue.deleteMessages).not.toHaveBeenCalled();
    expect(sleep).toHaveBeenCalledExactlyOnceWith(Policy.QUEUE_RETRY_DELAY_MILLIS);
  });

  it('JSON 이 아닌 요청은 크롤링하지 않고 원문을 로그로 남긴 뒤 쉬지 않고 다음 요청을 받음', async () => {
    // given
    const requestQueue = createRequestQueue([{ ...message, content: 'not json' }]);
    const crawl = vi.fn<Crawl>();

    // when
    const consumer = createConsumer(requestQueue, resultQueue, crawl);
    consumer.onApplicationBootstrap();
    await vi.waitFor(() => {
      expect(Logger.prototype.error).toHaveBeenCalled();
    });
    await consumer.beforeApplicationShutdown();

    // then
    expect(Logger.prototype.error).toHaveBeenCalledWith(
      '크롤링 또는 결과 발행 실패. 재전달 후 다시 처리함',
      expect.objectContaining({ content: 'not json' }),
    );
    expect(crawl).not.toHaveBeenCalled();
    expect(requestQueue.deleteMessages).not.toHaveBeenCalled();
    expect(sleep).not.toHaveBeenCalled();
  });

  it('종료하면 진행 중인 크롤링이 끝나고 그 결과를 발행한 뒤에 종료가 끝남', async () => {
    // given
    const requestQueue = createRequestQueue([message]);
    let finishCrawl: (() => void) | undefined;
    const crawl = vi.fn<Crawl>(async () => {
      await new Promise<void>((resolve) => {
        finishCrawl = resolve;
      });
      return result;
    });
    const consumer = createConsumer(requestQueue, resultQueue, crawl);
    consumer.onApplicationBootstrap();
    await vi.waitFor(() => {
      expect(crawl).toHaveBeenCalled();
    });

    // when
    let isShutdownFinished = false;
    const shuttingDown = consumer.beforeApplicationShutdown().then(() => {
      isShutdownFinished = true;
    });
    await new Promise((resolve) => setTimeout(resolve, 20));
    const isFinishedBeforeCrawlEnds = isShutdownFinished;
    finishCrawl?.();
    await shuttingDown;

    // then
    expect(isFinishedBeforeCrawlEnds).toBe(false);
    expect(resultQueue.sendMessages).toHaveBeenCalledTimes(1);
    expect(requestQueue.deleteMessages).toHaveBeenCalledWith([message.receipt]);
  });

  it('요청이 많아도 동시 처리 한도까지만 함께 처리함', async () => {
    // given
    const requestQueue = createRequestQueue([
      { ...message, receipt: 'receipt-1' },
      { ...message, receipt: 'receipt-2' },
      { ...message, receipt: 'receipt-3' },
    ]);
    let running = 0;
    let maxRunning = 0;
    const crawl = vi.fn<Crawl>(async () => {
      running++;
      maxRunning = Math.max(maxRunning, running);
      await new Promise((resolve) => setTimeout(resolve, 10));
      running--;
      return result;
    });

    // when
    const consumer = createConsumer(requestQueue, resultQueue, crawl);
    consumer.onApplicationBootstrap();
    await vi.waitFor(() => {
      expect(crawl).toHaveBeenCalledTimes(3);
    });
    await consumer.beforeApplicationShutdown();

    // then
    expect(maxRunning).toBe(configService.get('concurrency', { infer: true }));
    expect(requestQueue.deleteMessages).toHaveBeenCalledTimes(3);
  });
});
