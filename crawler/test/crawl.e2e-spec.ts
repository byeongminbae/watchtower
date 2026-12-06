import { setTimeout as sleep } from 'node:timers/promises';
import { Logger } from '@nestjs/common';
import { ConfigModule } from '@nestjs/config';
import { Test, type TestingModule } from '@nestjs/testing';
import { CrawlEnvironment, CrawlEnvironments } from '../src/crawl/crawl-environment.js';
import { CrawlModule } from '../src/crawl/crawl.module.js';
import { CrawlRequestMessage } from '../src/crawl/dto/crawl-request-message.dto.js';
import type { CrawlResultMessage } from '../src/crawl/dto/crawl-result-message.dto.js';
import type { ObjectStorage } from '../src/crawl/interfaces/object-storage.js';
import { FetchedPage, PageFetcher } from '../src/crawl/interfaces/page-fetcher.js';
import type { ReceivedMessage, RequestQueue, ResultQueue } from '../src/crawl/interfaces/queue.js';
import { InternalNetworkIsolationCheck } from '../src/network/internal-network-isolation-check.js';

const prodRequest = CrawlRequestMessage.from({
  towerId: 7,
  url: 'https://example.com',
  extraction: { detectionAreaSelector: null, collectImageHashes: false, ignoreDateTime: false },
  triggeredByMemberId: null,
  previousTextHash: null,
  previousImageHash: null,
  jobStartedAt: '2026-10-30T00:00:00.123456Z',
});
assert.isNotNull(prodRequest);

class InMemoryRequestQueue implements RequestQueue<CrawlRequestMessage> {
  readonly deletedReceipts: string[] = [];
  receiveCount = 0;

  constructor(private readonly messages: ReceivedMessage<CrawlRequestMessage>[]) {}

  async receiveMessages(limit: number): Promise<ReceivedMessage<CrawlRequestMessage>[]> {
    this.receiveCount++;
    if (this.messages.length === 0) {
      await sleep(10);
      return [];
    }
    return this.messages.splice(0, limit);
  }

  deleteMessages(receipts: readonly string[]): Promise<void> {
    this.deletedReceipts.push(...receipts);
    return Promise.resolve();
  }
}

class InMemoryResultQueue implements ResultQueue<CrawlResultMessage> {
  readonly sentMessages: CrawlResultMessage[] = [];

  sendMessages(messages: readonly CrawlResultMessage[]): Promise<void> {
    this.sentMessages.push(...messages);
    return Promise.resolve();
  }
}

describe('크롤러 (e2e)', () => {
  let moduleRef: TestingModule;
  let devRequestQueue: InMemoryRequestQueue;
  let prodRequestQueue: InMemoryRequestQueue;
  let devResultQueue: InMemoryResultQueue;
  let prodResultQueue: InMemoryResultQueue;
  let savedBuckets: string[];
  let compileModule: (isolationCheck: Pick<InternalNetworkIsolationCheck, 'onModuleInit'>) => Promise<TestingModule>;
  const passingIsolationCheck = { onModuleInit: () => Promise.resolve() };

  beforeEach(async () => {
    vi.spyOn(Logger.prototype, 'error').mockReturnValue(undefined);
    devRequestQueue = new InMemoryRequestQueue([]);
    prodRequestQueue = new InMemoryRequestQueue([{ content: prodRequest, receipt: 'prod-1', deliveryCount: 1 }]);
    devResultQueue = new InMemoryResultQueue();
    prodResultQueue = new InMemoryResultQueue();
    savedBuckets = [];

    const pageFetcher: PageFetcher = {
      fetchPage: () => Promise.resolve(new FetchedPage('https://example.com', 200, '재입고 알림', null, null)),
    };
    const objectStorageOf = (bucketName: string): ObjectStorage => {
      return {
        putObject: () => {
          savedBuckets.push(bucketName);
          return Promise.resolve();
        },
      };
    };

    compileModule = (isolationCheck) =>
      Test.createTestingModule({
        imports: [ConfigModule.forRoot({ isGlobal: true, load: [() => ({ concurrency: 2 })] }), CrawlModule],
      })
        // 호스트 방화벽 검사는 실제 인스턴스 메타데이터 주소에 연결을 시도하므로 테스트마다 검사 결과를 정해서 넣음
        .overrideProvider(InternalNetworkIsolationCheck)
        .useValue(isolationCheck)
        .overrideProvider(PageFetcher)
        .useValue(pageFetcher)
        .overrideProvider(CrawlEnvironments)
        .useValue(
          new CrawlEnvironments([
            new CrawlEnvironment('dev', devRequestQueue, devResultQueue, objectStorageOf('watchtower-snapshot-dev')),
            new CrawlEnvironment(
              'prod',
              prodRequestQueue,
              prodResultQueue,
              objectStorageOf('watchtower-snapshot-prod'),
            ),
          ]),
        )
        .compile();
    moduleRef = await compileModule(passingIsolationCheck);
  });

  it('prod 요청 큐로 들어온 요청은 prod 버킷에 저장하고 prod 결과 큐로만 발행한 뒤 요청을 완료 처리함', async () => {
    // given: 요청 큐, 결과 큐, 브라우저, 저장소는 beforeEach 에서 가짜로 준비함

    // when
    await moduleRef.init();
    await vi.waitFor(() => {
      expect(savedBuckets).toHaveLength(1);
    });
    await moduleRef.close();

    // then
    expect(savedBuckets).toEqual(['watchtower-snapshot-prod']);
    expect(prodResultQueue.sentMessages).toEqual([
      expect.objectContaining({ towerId: 7, crawlerResultCode: 'FETCHED', pageHttpStatusCode: 200 }),
    ]);
    expect(devResultQueue.sentMessages).toEqual([]);
    expect(prodRequestQueue.deletedReceipts).toEqual(['prod-1']);
  });

  it('호스트 방화벽 검사가 실패하면 기동을 멈추고 큐에서 요청을 하나도 받지 않음', async () => {
    // given
    const failingIsolationCheck = {
      onModuleInit: () =>
        Promise.reject(new Error('크롤러 컨테이너가 인스턴스 메타데이터에 접근할 수 있어 기동을 멈춤')),
    };
    const blockedModuleRef = await compileModule(failingIsolationCheck);

    // when
    const starting = blockedModuleRef.init();

    // then
    await expect(starting).rejects.toThrow('인스턴스 메타데이터');
    // 수신 루프가 시작됐다면 첫 받기 요청을 보낼 만큼 기다린 뒤 확인함
    await sleep(100);
    expect(prodRequestQueue.receiveCount).toBe(0);
    expect(savedBuckets).toEqual([]);
  });
});
