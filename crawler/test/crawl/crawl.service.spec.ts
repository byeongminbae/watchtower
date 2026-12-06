import { Logger } from '@nestjs/common';
import { TimeProvider } from '../../src/common/time-provider.js';
import { CrawlEnvironment } from '../../src/crawl/crawl-environment.js';
import { CrawlService } from '../../src/crawl/crawl.service.js';
import { CrawlRequestMessage } from '../../src/crawl/dto/crawl-request-message.dto.js';
import type { CrawlResultMessage } from '../../src/crawl/dto/crawl-result-message.dto.js';
import type { ObjectStorage } from '../../src/crawl/interfaces/object-storage.js';
import {
  FetchedPage,
  type PageFetcher,
  PageFetchFailure,
  type Screenshot,
} from '../../src/crawl/interfaces/page-fetcher.js';
import type { RequestQueue, ResultQueue } from '../../src/crawl/interfaces/queue.js';

const extraction = {
  detectionAreaSelector: null,
  collectImageHashes: true,
  ignoreDateTime: false,
  keywords: ['재입고'],
};

function createRequest(overrides: Record<string, unknown> = {}): CrawlRequestMessage {
  const request = CrawlRequestMessage.from({
    towerId: 7,
    url: 'https://example.com',
    extraction,
    triggeredByMemberId: 21,
    previousTextHash: null,
    previousImageHash: null,
    jobStartedAt: JOB_STARTED_AT,
    ...overrides,
  });
  assert.isNotNull(request);
  return request;
}

const TEXT_HASH = 'cc9d0c783b40ec911451311539bb98451925f5be4fe1492b50d8820c37d0af83';
const TEXT_WITH_DATE_TIME = '재입고 알림 2026-11-06 14:30';
const TEXT_WITH_DATE_TIME_HASH = 'ded1db96bfc14265fd339615fadacf515a86ab3910a882e9412e8fbd023fd5d8';
const DATE_TIME_IGNORED_TEXT_HASH = 'c1006af4dabf32a90b6cc4433718f6c8550c674185b73f35c932e7e84e95f4c4';
const IMAGE_HASH = 'a0fab1377f49a759b57f63318262ebe89fabfc990e8e93ceac2984561482b9d4';
const JOB_STARTED_AT = '2026-10-30T00:00:00.123456Z';
const crawlingStartedAt = new Date('2026-10-30T00:00:01.000Z');
const crawlingEndedAt = new Date('2026-10-30T00:00:03.000Z');
const TEXT_OBJECT_NAME = 'towers/7/2026-10-30T00:00:01.000Z.txt';
const SCREENSHOT_OBJECT_NAME = 'towers/7/2026-10-30T00:00:01.000Z.png';
const HIGHLIGHTABLE_AREAS_OBJECT_NAME = 'towers/7/2026-10-30T00:00:01.000Z-highlightable-areas.json';
const SCREENSHOT: Screenshot = {
  png: Buffer.from('PNG 이미지'),
  highlightableAreas: {
    textAreas: [{ x: 0, y: 0, width: 80, height: 20 }],
    imageAreas: [],
    keywordAreas: { 재입고: [{ x: 0, y: 0, width: 30, height: 20 }] },
  },
};

function createTimeProvider(): TimeProvider {
  const timeProvider = new TimeProvider();
  vi.spyOn(timeProvider, 'now').mockReturnValueOnce(crawlingStartedAt).mockReturnValue(crawlingEndedAt);
  return timeProvider;
}

function fetcherReturning(text: string, screenshot: Screenshot | null = SCREENSHOT): PageFetcher {
  return {
    fetchPage: vi
      .fn<PageFetcher['fetchPage']>()
      .mockResolvedValue(new FetchedPage('https://example.com/moved', 404, text, ['b'.repeat(64)], screenshot)),
  };
}

interface StoredObject {
  readonly body: Buffer;
  readonly contentType: string;
}

class InMemoryObjectStorage implements ObjectStorage {
  readonly objects = new Map<string, StoredObject>();

  putObject(objectName: string, body: Buffer, contentType: string): Promise<void> {
    this.objects.set(objectName, { body, contentType });
    return Promise.resolve();
  }

  objectNames(): string[] {
    return [...this.objects.keys()];
  }

  textOf(objectName: string): string | undefined {
    return this.objects.get(objectName)?.body.toString('utf-8');
  }
}

function devEnvironmentStoringIn(objectStorage: ObjectStorage): CrawlEnvironment {
  const requestQueue: RequestQueue<CrawlRequestMessage> = {
    receiveMessages: vi.fn<RequestQueue<CrawlRequestMessage>['receiveMessages']>().mockResolvedValue([]),
    deleteMessages: vi.fn<RequestQueue<CrawlRequestMessage>['deleteMessages']>().mockResolvedValue(undefined),
  };
  const resultQueue: ResultQueue<CrawlResultMessage> = {
    sendMessages: vi.fn<ResultQueue<CrawlResultMessage>['sendMessages']>().mockResolvedValue(undefined),
  };
  return new CrawlEnvironment('dev', requestQueue, resultQueue, objectStorage);
}

describe('CrawlService', () => {
  it('직전 버전이 없는 페이지를 받아오면 크롤링 시작 시각으로 텍스트와 스크린샷과 칠할 수 있는 영역을 저장하고 받아온 내용을 담은 결과를 돌려줌', async () => {
    // given
    const request = createRequest();
    const pageFetcher = fetcherReturning('재입고 알림');
    const objectStorage = new InMemoryObjectStorage();
    const crawlService = new CrawlService(pageFetcher, createTimeProvider());

    // when
    const result = await crawlService.crawl(request, devEnvironmentStoringIn(objectStorage));

    // then
    expect(pageFetcher.fetchPage).toHaveBeenCalledWith('https://example.com', extraction);
    expect(objectStorage.objects.get(TEXT_OBJECT_NAME)).toEqual({
      body: Buffer.from('재입고 알림', 'utf-8'),
      contentType: 'text/plain; charset=utf-8',
    });
    expect(objectStorage.objects.get(SCREENSHOT_OBJECT_NAME)).toEqual({
      body: SCREENSHOT.png,
      contentType: 'image/png',
    });
    const highlightableAreas = objectStorage.objects.get(HIGHLIGHTABLE_AREAS_OBJECT_NAME);
    assert.isDefined(highlightableAreas);
    expect(highlightableAreas.contentType).toBe('application/json');
    expect(JSON.parse(highlightableAreas.body.toString('utf-8'))).toEqual(SCREENSHOT.highlightableAreas);
    expect(result).toEqual({
      towerId: 7,
      requestedUrl: 'https://example.com',
      finalUrl: 'https://example.com/moved',
      jobStartedAt: JOB_STARTED_AT,
      crawlingStartedAt,
      crawlingEndedAt,
      triggeredByMemberId: 21,
      crawlerResultCode: 'FETCHED',
      pageHttpStatusCode: 404,
      pageContent: {
        textHash: TEXT_HASH,
        dateTimeIgnoredTextHash: TEXT_HASH,
        detectionAreaSelector: null,
        textObjectName: TEXT_OBJECT_NAME,
        screenshotObjectName: SCREENSHOT_OBJECT_NAME,
        highlightableAreasObjectName: HIGHLIGHTABLE_AREAS_OBJECT_NAME,
        imageHash: IMAGE_HASH,
      },
    });
  });

  it('스크린샷을 찍지 못한 페이지는 텍스트만 저장하고 스크린샷과 칠할 수 있는 영역 저장 위치 없이 결과를 돌려줌', async () => {
    // given
    const objectStorage = new InMemoryObjectStorage();
    const crawlService = new CrawlService(fetcherReturning('재입고 알림', null), createTimeProvider());

    // when
    const result = await crawlService.crawl(createRequest(), devEnvironmentStoringIn(objectStorage));

    // then
    expect(objectStorage.objectNames()).toEqual([TEXT_OBJECT_NAME]);
    expect(objectStorage.textOf(TEXT_OBJECT_NAME)).toBe('재입고 알림');
    expect(result).toMatchObject({
      pageContent: { textObjectName: TEXT_OBJECT_NAME, screenshotObjectName: null, highlightableAreasObjectName: null },
    });
  });

  it('요청받은 감시 영역으로 페이지를 받아오고 결과에 그 영역을 그대로 돌려줌', async () => {
    // given
    const request = createRequest({ extraction: { ...extraction, detectionAreaSelector: '.stock' } });
    const pageFetcher = fetcherReturning('재고 3개');
    const crawlService = new CrawlService(pageFetcher, createTimeProvider());

    // when
    const result = await crawlService.crawl(request, devEnvironmentStoringIn(new InMemoryObjectStorage()));

    // then
    expect(pageFetcher.fetchPage).toHaveBeenCalledWith('https://example.com', {
      ...extraction,
      detectionAreaSelector: '.stock',
    });
    expect(result.pageContent?.detectionAreaSelector).toBe('.stock');
  });

  it('받아온 텍스트와 이미지가 모두 직전 버전과 같으면 텍스트와 스크린샷과 칠할 수 있는 영역을 저장하지 않고 저장 위치 없이 해시만 담은 결과를 돌려줌', async () => {
    // given
    const request = createRequest({ previousTextHash: TEXT_HASH, previousImageHash: IMAGE_HASH });
    const objectStorage = new InMemoryObjectStorage();
    const crawlService = new CrawlService(fetcherReturning('재입고 알림'), createTimeProvider());

    // when
    const result = await crawlService.crawl(request, devEnvironmentStoringIn(objectStorage));

    // then
    expect(objectStorage.objectNames()).toEqual([]);
    expect(result).toMatchObject({
      crawlerResultCode: 'FETCHED',
      pageContent: {
        textHash: TEXT_HASH,
        textObjectName: null,
        screenshotObjectName: null,
        highlightableAreasObjectName: null,
        imageHash: IMAGE_HASH,
      },
    });
  });

  it('텍스트는 직전 버전과 같아도 이미지가 바뀌면 직전 버전의 객체를 쓰지 않도록 텍스트를 새로 저장함', async () => {
    // given
    const request = createRequest({ previousTextHash: TEXT_HASH, previousImageHash: 'd'.repeat(64) });
    const objectStorage = new InMemoryObjectStorage();
    const crawlService = new CrawlService(fetcherReturning('재입고 알림'), createTimeProvider());

    // when
    const result = await crawlService.crawl(request, devEnvironmentStoringIn(objectStorage));

    // then
    expect(objectStorage.textOf(TEXT_OBJECT_NAME)).toBe('재입고 알림');
    expect(result).toMatchObject({
      pageContent: { textHash: TEXT_HASH, textObjectName: TEXT_OBJECT_NAME, imageHash: IMAGE_HASH },
    });
  });

  it('날짜와 시간을 무시하면 날짜와 시간을 뺀 해시로 직전 버전과 비교해 날짜와 시간만 바뀐 텍스트는 저장하지 않음', async () => {
    // given
    const request = createRequest({
      extraction: { ...extraction, ignoreDateTime: true },
      previousTextHash: DATE_TIME_IGNORED_TEXT_HASH,
      previousImageHash: IMAGE_HASH,
    });
    const objectStorage = new InMemoryObjectStorage();
    const crawlService = new CrawlService(fetcherReturning(TEXT_WITH_DATE_TIME), createTimeProvider());

    // when
    const result = await crawlService.crawl(request, devEnvironmentStoringIn(objectStorage));

    // then
    expect(objectStorage.objectNames()).toEqual([]);
    expect(result).toMatchObject({
      pageContent: {
        textHash: TEXT_WITH_DATE_TIME_HASH,
        dateTimeIgnoredTextHash: DATE_TIME_IGNORED_TEXT_HASH,
        textObjectName: null,
      },
    });
  });

  it('날짜와 시간을 무시하지 않으면 원문 해시로 비교해 날짜와 시간만 바뀌어도 저장하고 두 해시를 모두 담음', async () => {
    // given
    const request = createRequest({
      previousTextHash: DATE_TIME_IGNORED_TEXT_HASH,
      previousImageHash: IMAGE_HASH,
    });
    const objectStorage = new InMemoryObjectStorage();
    const crawlService = new CrawlService(fetcherReturning(TEXT_WITH_DATE_TIME), createTimeProvider());

    // when
    const result = await crawlService.crawl(request, devEnvironmentStoringIn(objectStorage));

    // then
    expect(objectStorage.textOf(TEXT_OBJECT_NAME)).toBe(TEXT_WITH_DATE_TIME);
    expect(result).toMatchObject({
      pageContent: {
        textHash: TEXT_WITH_DATE_TIME_HASH,
        dateTimeIgnoredTextHash: DATE_TIME_IGNORED_TEXT_HASH,
        textObjectName: TEXT_OBJECT_NAME,
      },
    });
  });

  it('날짜와 시간을 무시해도 저장하는 텍스트는 원문 그대로임', async () => {
    // given
    const request = createRequest({ extraction: { ...extraction, ignoreDateTime: true } });
    const objectStorage = new InMemoryObjectStorage();
    const crawlService = new CrawlService(fetcherReturning(TEXT_WITH_DATE_TIME), createTimeProvider());

    // when
    await crawlService.crawl(request, devEnvironmentStoringIn(objectStorage));

    // then
    expect(objectStorage.textOf(TEXT_OBJECT_NAME)).toBe(TEXT_WITH_DATE_TIME);
  });

  it('스크린샷을 찍지 못한 페이지는 요청을 받은 환경과 타워를 붙여 관리자에게 알리고 스크린샷 없이 결과를 돌려줌', async () => {
    // given
    const captureError = new Error('캡처 실패');
    const pageFetcher: PageFetcher = {
      fetchPage: vi
        .fn<PageFetcher['fetchPage']>()
        .mockResolvedValue(new FetchedPage('https://example.com/moved', 200, '재입고 알림', null, null, captureError)),
    };
    const objectStorage = new InMemoryObjectStorage();
    const loggedError = vi.spyOn(Logger.prototype, 'error').mockReturnValue(undefined);
    const crawlService = new CrawlService(pageFetcher, createTimeProvider());

    // when
    const result = await crawlService.crawl(createRequest(), devEnvironmentStoringIn(objectStorage));

    // then
    expect(loggedError).toHaveBeenCalledWith(
      '[dev] 스크린샷 캡처 실패. 스크린샷 없이 크롤링 결과를 보냄',
      expect.objectContaining({ towerId: 7, error: captureError }),
    );
    expect(objectStorage.objectNames()).toEqual([TEXT_OBJECT_NAME]);
    expect(result).toMatchObject({
      crawlerResultCode: 'FETCHED',
      pageContent: { textObjectName: TEXT_OBJECT_NAME, screenshotObjectName: null },
    });
  });

  it('페이지를 받아오지 못하면 아무것도 저장하지 않고 실패 이유를 결과 코드로 담은 결과를 돌려줌', async () => {
    // given
    const pageFetcher: PageFetcher = {
      fetchPage: vi.fn<PageFetcher['fetchPage']>().mockResolvedValue(new PageFetchFailure('URL_NOT_ALLOWED')),
    };
    const objectStorage = new InMemoryObjectStorage();
    const crawlService = new CrawlService(pageFetcher, createTimeProvider());

    // when
    const result = await crawlService.crawl(createRequest(), devEnvironmentStoringIn(objectStorage));

    // then
    expect(objectStorage.objectNames()).toEqual([]);
    expect(result).toMatchObject({
      crawlerResultCode: 'URL_NOT_ALLOWED',
      triggeredByMemberId: 21,
      finalUrl: null,
      pageHttpStatusCode: null,
      pageContent: null,
    });
  });
});
