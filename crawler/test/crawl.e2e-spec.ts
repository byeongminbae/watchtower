import { setTimeout as sleep } from 'node:timers/promises';
import { Logger } from '@nestjs/common';
import { ConfigModule } from '@nestjs/config';
import { ConfigFileAuthenticationDetailsProvider } from 'oci-common';
import { Test, type TestingModule } from '@nestjs/testing';
import { CrawlModule } from '../src/crawl/crawl.module.js';
import type { CrawlResultMessage } from '../src/crawl/dto/crawl-result-message.dto.js';
import { CrawlerResultCode } from '../src/crawl/types/crawler-result-code.js';
import { ObjectStorage } from '../src/crawl/interfaces/object-storage.js';
import { WebBrowser } from '../src/crawl/interfaces/web-browser.js';
import { type ReceivedMessage, RequestQueue, ResultQueue } from '../src/crawl/interfaces/queue.js';
import { InternalNetworkIsolationCheck } from '../src/network/internal-network-isolation-check.js';

const requestJson = {
  towerId: 7,
  url: 'https://example.com',
  extraction: { detectionAreaSelector: null, collectImageHashes: false, ignoreDateTime: false },
  triggeredByMemberId: null,
  previousTextHash: null,
  previousImageHash: null,
  jobStartedAt: '2026-10-30T00:00:00.123456Z',
};

class InMemoryRequestQueue implements RequestQueue {
  readonly deletedReceipts: string[] = [];
  receiveCount = 0;

  constructor(private readonly messages: ReceivedMessage[]) {}

  async receiveMessages(limit: number): Promise<ReceivedMessage[]> {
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
  let requestQueue: InMemoryRequestQueue;
  let resultQueue: InMemoryResultQueue;
  let savedObjectNames: string[];
  let compileModule: (isolationCheck: Pick<InternalNetworkIsolationCheck, 'onModuleInit'>) => Promise<TestingModule>;
  const passingIsolationCheck = { onModuleInit: () => Promise.resolve() };

  beforeEach(async () => {
    vi.spyOn(Logger.prototype, 'error').mockReturnValue(undefined);
    requestQueue = new InMemoryRequestQueue([
      { content: JSON.stringify(requestJson), receipt: 'receipt-1', deliveryCount: 1 },
    ]);
    resultQueue = new InMemoryResultQueue();
    savedObjectNames = [];

    const webBrowser: WebBrowser = {
      openTab: () =>
        Promise.resolve({
          navigate: () => Promise.resolve({ finalUrl: 'https://example.com', httpStatusCode: 200 }),
          readDetectionArea: () =>
            Promise.resolve({ text: '재입고 알림', imageUrls: [], areaRects: [], textRects: [], imageRects: [] }),
          findImageHashes: () => Promise.resolve(null),
          takeScreenshot: () => Promise.resolve(null),
          [Symbol.asyncDispose]: () => Promise.resolve(),
        }),
    };
    const objectStorage: ObjectStorage = {
      putObject: (objectName) => {
        savedObjectNames.push(objectName);
        return Promise.resolve();
      },
    };

    compileModule = (isolationCheck) =>
      Test.createTestingModule({
        imports: [ConfigModule.forRoot({ isGlobal: true, load: [() => ({ concurrency: 2 })] }), CrawlModule],
      })
        // 호스트 방화벽 검사는 실제 인스턴스 메타데이터 주소에 연결을 시도하므로 테스트마다 검사 결과를 정해서 넣음
        .overrideProvider(InternalNetworkIsolationCheck)
        .useValue(isolationCheck)
        .overrideProvider(WebBrowser)
        .useValue(webBrowser)
        .overrideProvider(ConfigFileAuthenticationDetailsProvider)
        .useValue({})
        .overrideProvider(RequestQueue)
        .useValue(requestQueue)
        .overrideProvider(ResultQueue)
        .useValue(resultQueue)
        .overrideProvider(ObjectStorage)
        .useValue(objectStorage)
        .compile();
    moduleRef = await compileModule(passingIsolationCheck);
  });

  it('요청 큐로 들어온 요청을 크롤링해 텍스트를 저장하고 결과 큐로 발행한 뒤 요청을 완료 처리함', async () => {
    // given: 요청 큐, 결과 큐, 브라우저, 저장소는 beforeEach 에서 가짜로 준비함

    // when
    await moduleRef.init();
    await vi.waitFor(() => {
      expect(savedObjectNames).toHaveLength(1);
    });
    await moduleRef.close();

    // then
    expect(savedObjectNames).toEqual([expect.stringMatching(/^towers\/7\/.+\.txt$/)]);
    expect(resultQueue.sentMessages).toEqual([
      expect.objectContaining({ towerId: 7, crawlerResultCode: CrawlerResultCode.FETCHED, pageHttpStatusCode: 200 }),
    ]);
    expect(requestQueue.deletedReceipts).toEqual(['receipt-1']);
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
    expect(requestQueue.receiveCount).toBe(0);
    expect(savedObjectNames).toEqual([]);
  });

  it('형식이 틀린 요청은 크롤링하지 않고 결과도 발행하지 않아 dead letter queue 로 가도록 완료 처리하지 않음', async () => {
    // given
    requestQueue = new InMemoryRequestQueue([
      {
        content: JSON.stringify({ ...requestJson, url: 'file:///etc/passwd' }),
        receipt: 'receipt-1',
        deliveryCount: 1,
      },
    ]);
    const invalidRequestModuleRef = await compileModule(passingIsolationCheck);

    // when
    await invalidRequestModuleRef.init();
    await vi.waitFor(() => {
      expect(Logger.prototype.error).toHaveBeenCalled();
    });
    await invalidRequestModuleRef.close();

    // then
    expect(savedObjectNames).toEqual([]);
    expect(resultQueue.sentMessages).toEqual([]);
    expect(requestQueue.deletedReceipts).toEqual([]);
  });
});
