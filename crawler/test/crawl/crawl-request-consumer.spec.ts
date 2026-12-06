import { Logger } from '@nestjs/common';
import { ConfigService } from '@nestjs/config';
import type { DeploymentEnvironment, RuntimeConfig } from '../../src/config/profile.js';
import { CrawlEnvironment, CrawlEnvironments } from '../../src/crawl/crawl-environment.js';
import { CrawlRequestConsumer } from '../../src/crawl/crawl-request-consumer.js';
import type { CrawlService } from '../../src/crawl/crawl.service.js';
import { CrawlRequestMessage } from '../../src/crawl/dto/crawl-request-message.dto.js';
import { CrawlResultMessage } from '../../src/crawl/dto/crawl-result-message.dto.js';
import type { ObjectStorage } from '../../src/crawl/interfaces/object-storage.js';
import type { ReceivedMessage, RequestQueue, ResultQueue } from '../../src/crawl/interfaces/queue.js';

type CrawlRequestQueue = RequestQueue<CrawlRequestMessage>;
type CrawlResultQueue = ResultQueue<CrawlResultMessage>;

const request = CrawlRequestMessage.from({
  towerId: 1,
  url: 'https://example.com',
  extraction: { detectionAreaSelector: null, collectImageHashes: false, ignoreDateTime: false },
  triggeredByMemberId: null,
  previousTextHash: null,
  previousImageHash: null,
  jobStartedAt: '2026-10-30T00:00:00.123456Z',
});
assert.isNotNull(request);
const message: ReceivedMessage<CrawlRequestMessage> = { content: request, receipt: 'receipt-1', deliveryCount: 1 };
const result = CrawlResultMessage.failed(
  request,
  new Date('2026-10-30T00:00:01.000Z'),
  new Date('2026-10-30T00:00:02.000Z'),
  'NAVIGATION_TIMEOUT',
);

const configService = new ConfigService<RuntimeConfig, true>({ concurrency: 2 });

/** 처음 한 번만 주어진 메시지를 돌려주고, 이후에는 메시지가 없는 큐처럼 동작함 */
function createRequestQueue(messages: ReceivedMessage<CrawlRequestMessage>[]): CrawlRequestQueue {
  return {
    receiveMessages: vi.fn<CrawlRequestQueue['receiveMessages']>(async () => {
      if (messages.length > 0) {
        return messages.splice(0);
      }
      await new Promise((resolve) => setTimeout(resolve, 5));
      return [];
    }),
    deleteMessages: vi.fn<CrawlRequestQueue['deleteMessages']>().mockResolvedValue(undefined),
  };
}

interface TestEnvironment {
  environment: CrawlEnvironment;
  requestQueue: CrawlRequestQueue;
  resultQueue: CrawlResultQueue;
  objectStorage: ObjectStorage;
}

function createEnvironment(
  deploymentEnvironment: DeploymentEnvironment,
  requestQueue: CrawlRequestQueue,
): TestEnvironment {
  const resultQueue: CrawlResultQueue = {
    sendMessages: vi.fn<CrawlResultQueue['sendMessages']>().mockResolvedValue(undefined),
  };
  const objectStorage: ObjectStorage = {
    putObject: vi.fn<ObjectStorage['putObject']>().mockResolvedValue(undefined),
  };
  return {
    environment: new CrawlEnvironment(deploymentEnvironment, requestQueue, resultQueue, objectStorage),
    requestQueue,
    resultQueue,
    objectStorage,
  };
}

function createConsumer(testEnvironments: TestEnvironment[], crawlService: CrawlService): CrawlRequestConsumer {
  const environments = new CrawlEnvironments(testEnvironments.map(({ environment }) => environment));
  return new CrawlRequestConsumer(environments, configService, crawlService);
}

describe('CrawlRequestConsumer', () => {
  beforeEach(() => {
    vi.spyOn(Logger.prototype, 'error').mockReturnValue(undefined);
  });

  it('결과는 요청을 받은 환경의 저장소와 결과 큐로만 보내고 요청을 완료 처리함', async () => {
    // given
    const dev = createEnvironment('dev', createRequestQueue([]));
    const prod = createEnvironment('prod', createRequestQueue([message]));
    const crawlService = { crawl: vi.fn<CrawlService['crawl']>().mockResolvedValue(result) } as unknown as CrawlService;
    const requestConsumer = createConsumer([dev, prod], crawlService);

    // when
    requestConsumer.onApplicationBootstrap();
    await vi.waitFor(() => {
      expect(crawlService.crawl).toHaveBeenCalled();
    });
    await requestConsumer.beforeApplicationShutdown();

    // then
    expect(crawlService.crawl).toHaveBeenCalledWith(expect.objectContaining({ towerId: 1 }), prod.environment);
    expect(prod.resultQueue.sendMessages).toHaveBeenCalledWith([result]);
    expect(prod.requestQueue.deleteMessages).toHaveBeenCalledWith(['receipt-1']);
    expect(dev.resultQueue.sendMessages).not.toHaveBeenCalled();
  });

  it('일시적인 오류로 크롤링하지 못하면 결과를 발행하지 않고 요청을 남겨 다시 전달받음', async () => {
    // given
    const dev = createEnvironment('dev', createRequestQueue([message]));
    const crawlService = {
      crawl: vi.fn<CrawlService['crawl']>().mockRejectedValue(new Error('Object Storage 장애')),
    } as unknown as CrawlService;
    const requestConsumer = createConsumer([dev], crawlService);

    // when
    requestConsumer.onApplicationBootstrap();
    await vi.waitFor(() => {
      expect(crawlService.crawl).toHaveBeenCalled();
    });
    await requestConsumer.beforeApplicationShutdown();

    // then
    expect(dev.resultQueue.sendMessages).not.toHaveBeenCalled();
    expect(dev.requestQueue.deleteMessages).not.toHaveBeenCalled();
  });

  it('종료하면 진행 중인 크롤링이 끝나고 그 결과를 발행한 뒤에 종료가 끝남', async () => {
    // given
    const dev = createEnvironment('dev', createRequestQueue([message]));
    let finishCrawl: (() => void) | undefined;
    const crawlService = {
      crawl: vi.fn<CrawlService['crawl']>(async () => {
        await new Promise<void>((resolve) => {
          finishCrawl = resolve;
        });
        return result;
      }),
    } as unknown as CrawlService;
    const requestConsumer = createConsumer([dev], crawlService);
    requestConsumer.onApplicationBootstrap();
    await vi.waitFor(() => {
      expect(crawlService.crawl).toHaveBeenCalled();
    });

    // when
    let isShutdownFinished = false;
    const shutdown = requestConsumer.beforeApplicationShutdown().then(() => {
      isShutdownFinished = true;
    });
    await new Promise((resolve) => setTimeout(resolve, 20));
    const isFinishedBeforeCrawlEnds = isShutdownFinished;
    finishCrawl?.();
    await shutdown;

    // then
    expect(isFinishedBeforeCrawlEnds).toBe(false);
    expect(dev.resultQueue.sendMessages).toHaveBeenCalledTimes(1);
    expect(dev.requestQueue.deleteMessages).toHaveBeenCalledWith([message.receipt]);
  });

  it('모든 환경의 큐를 받되 동시 처리 한도는 환경끼리 함께 씀', async () => {
    // given
    const dev = createEnvironment(
      'dev',
      createRequestQueue([
        { ...message, receipt: 'dev-1' },
        { ...message, receipt: 'dev-2' },
      ]),
    );
    const prod = createEnvironment('prod', createRequestQueue([{ ...message, receipt: 'prod-1' }]));
    let running = 0;
    let maxRunning = 0;
    const crawlService = {
      crawl: vi.fn<CrawlService['crawl']>(async () => {
        running++;
        maxRunning = Math.max(maxRunning, running);
        await new Promise((resolve) => setTimeout(resolve, 10));
        running--;
        return result;
      }),
    } as unknown as CrawlService;
    const requestConsumer = createConsumer([dev, prod], crawlService);

    // when
    requestConsumer.onApplicationBootstrap();
    await vi.waitFor(() => {
      expect(crawlService.crawl).toHaveBeenCalledTimes(3);
    });
    await requestConsumer.beforeApplicationShutdown();

    // then
    expect(maxRunning).toBe(configService.get('concurrency', { infer: true }));
    expect(dev.requestQueue.deleteMessages).toHaveBeenCalledWith(['dev-1', 'dev-2']);
    expect(prod.requestQueue.deleteMessages).toHaveBeenCalledWith(['prod-1']);
  });
});
