import { Logger } from '@nestjs/common';
import { TimeProvider } from '../../src/common/time-provider.js';
import { CrawlService } from '../../src/crawl/crawl.service.js';
import { CrawlRequestMessage } from '../../src/crawl/dto/crawl-request-message.dto.js';
import type { ObjectStorage } from '../../src/crawl/interfaces/object-storage.js';
import type { BrowserTab } from '../../src/crawl/interfaces/browser-tab.js';
import { CrawlFailureError } from '../../src/crawl/errors/crawl-failure-error.js';
import { ResultDeliveryError } from '../../src/crawl/errors/result-delivery-error.js';
import { ScreenshotCaptureError } from '../../src/crawl/errors/screenshot-capture-error.js';
import type { Screenshot } from '../../src/crawl/interfaces/screenshot.js';
import type { WebBrowser } from '../../src/crawl/interfaces/web-browser.js';
import { CrawlerResultCode } from '../../src/crawl/types/crawler-result-code.js';

const extraction = {
  detectionAreaSelector: null,
  collectImageHashes: true,
  ignoreDateTime: false,
  keywords: ['재입고'],
};

function createRequest(overrides: Record<string, unknown> = {}): CrawlRequestMessage {
  return CrawlRequestMessage.from({
    towerId: 7,
    url: 'https://example.com',
    extraction,
    triggeredByMemberId: 21,
    previousTextHash: null,
    previousImageHash: null,
    jobStartedAt: JOB_STARTED_AT,
    ...overrides,
  });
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
  vi.spyOn(timeProvider, 'now').mockReturnValue(crawlingEndedAt);
  return timeProvider;
}

function tabShowing(text: string, screenshot: Screenshot | null = SCREENSHOT): BrowserTab {
  return {
    navigate: vi
      .fn<BrowserTab['navigate']>()
      .mockResolvedValue({ finalUrl: 'https://example.com/moved', httpStatusCode: 404 }),
    readDetectionArea: vi
      .fn<BrowserTab['readDetectionArea']>()
      .mockResolvedValue({ text, imageUrls: [], areaRects: [], textRects: [], imageRects: [] }),
    findImageHashes: vi.fn<BrowserTab['findImageHashes']>().mockResolvedValue(['b'.repeat(64)]),
    takeScreenshot: vi.fn<BrowserTab['takeScreenshot']>().mockResolvedValue(screenshot),
    [Symbol.asyncDispose]: vi.fn<BrowserTab[typeof Symbol.asyncDispose]>().mockResolvedValue(undefined),
  };
}

function browserOpening(tab: BrowserTab): WebBrowser {
  return { openTab: vi.fn<WebBrowser['openTab']>().mockResolvedValue(tab) };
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

describe('CrawlService', () => {
  it('직전 버전이 없는 페이지를 받아오면 크롤링 시작 시각으로 텍스트와 스크린샷과 칠할 수 있는 영역을 저장하고 받아온 내용을 담은 결과를 돌려줌', async () => {
    // given
    const request = createRequest();
    const tab = tabShowing('재입고 알림');
    const objectStorage = new InMemoryObjectStorage();
    const crawlService = new CrawlService(browserOpening(tab), objectStorage, createTimeProvider());

    // when
    const result = await crawlService.crawl(request, crawlingStartedAt);

    // then
    expect(tab.navigate).toHaveBeenCalledWith('https://example.com');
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
      crawlerResultCode: CrawlerResultCode.FETCHED,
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
    const crawlService = new CrawlService(
      browserOpening(tabShowing('재입고 알림', null)),
      objectStorage,
      createTimeProvider(),
    );

    // when
    const result = await crawlService.crawl(createRequest(), crawlingStartedAt);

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
    const webBrowser = browserOpening(tabShowing('재고 3개'));
    const crawlService = new CrawlService(webBrowser, new InMemoryObjectStorage(), createTimeProvider());

    // when
    const result = await crawlService.crawl(request, crawlingStartedAt);

    // then
    expect(webBrowser.openTab).toHaveBeenCalledWith(
      { ...extraction, detectionAreaSelector: '.stock' },
      expect.any(AbortSignal),
    );
    expect(result.pageContent?.detectionAreaSelector).toBe('.stock');
  });

  it('받아온 텍스트와 이미지가 모두 직전 버전과 같으면 텍스트와 스크린샷과 칠할 수 있는 영역을 저장하지 않고 저장 위치 없이 해시만 담은 결과를 돌려줌', async () => {
    // given
    const request = createRequest({ previousTextHash: TEXT_HASH, previousImageHash: IMAGE_HASH });
    const objectStorage = new InMemoryObjectStorage();
    const crawlService = new CrawlService(
      browserOpening(tabShowing('재입고 알림')),
      objectStorage,
      createTimeProvider(),
    );

    // when
    const result = await crawlService.crawl(request, crawlingStartedAt);

    // then
    expect(objectStorage.objectNames()).toEqual([]);
    expect(result).toMatchObject({
      crawlerResultCode: CrawlerResultCode.FETCHED,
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
    const crawlService = new CrawlService(
      browserOpening(tabShowing('재입고 알림')),
      objectStorage,
      createTimeProvider(),
    );

    // when
    const result = await crawlService.crawl(request, crawlingStartedAt);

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
    const crawlService = new CrawlService(
      browserOpening(tabShowing(TEXT_WITH_DATE_TIME)),
      objectStorage,
      createTimeProvider(),
    );

    // when
    const result = await crawlService.crawl(request, crawlingStartedAt);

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
    const crawlService = new CrawlService(
      browserOpening(tabShowing(TEXT_WITH_DATE_TIME)),
      objectStorage,
      createTimeProvider(),
    );

    // when
    const result = await crawlService.crawl(request, crawlingStartedAt);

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
    const crawlService = new CrawlService(
      browserOpening(tabShowing(TEXT_WITH_DATE_TIME)),
      objectStorage,
      createTimeProvider(),
    );

    // when
    await crawlService.crawl(request, crawlingStartedAt);

    // then
    expect(objectStorage.textOf(TEXT_OBJECT_NAME)).toBe(TEXT_WITH_DATE_TIME);
  });

  it('스크린샷을 찍지 못한 페이지는 타워를 붙여 관리자에게 알리고 스크린샷 없이 결과를 돌려줌', async () => {
    // given
    const captureError = new Error('캡처 실패');
    const tab: BrowserTab = {
      ...tabShowing('재입고 알림'),
      takeScreenshot: vi.fn<BrowserTab['takeScreenshot']>().mockRejectedValue(new ScreenshotCaptureError(captureError)),
    };
    const objectStorage = new InMemoryObjectStorage();
    const loggedError = vi.spyOn(Logger.prototype, 'error').mockReturnValue(undefined);
    const crawlService = new CrawlService(browserOpening(tab), objectStorage, createTimeProvider());

    // when
    const result = await crawlService.crawl(createRequest(), crawlingStartedAt);

    // then
    expect(loggedError).toHaveBeenCalledWith(
      '스크린샷 캡처 실패. 스크린샷 없이 크롤링 결과를 보냄',
      expect.objectContaining({ towerId: 7, error: captureError }),
    );
    expect(objectStorage.objectNames()).toEqual([TEXT_OBJECT_NAME]);
    expect(result).toMatchObject({
      crawlerResultCode: CrawlerResultCode.FETCHED,
      pageContent: { textObjectName: TEXT_OBJECT_NAME, screenshotObjectName: null },
    });
  });

  it('페이지를 받아오지 못하면 아무것도 저장하지 않고 탭을 닫은 뒤 실패 이유를 담은 예외를 던짐', async () => {
    // given
    const tab: BrowserTab = {
      ...tabShowing('재입고 알림'),
      navigate: vi
        .fn<BrowserTab['navigate']>()
        .mockRejectedValue(new CrawlFailureError(CrawlerResultCode.URL_NOT_ALLOWED)),
    };
    const objectStorage = new InMemoryObjectStorage();
    const crawlService = new CrawlService(browserOpening(tab), objectStorage, createTimeProvider());

    // when
    const crawling = crawlService.crawl(createRequest(), crawlingStartedAt);

    // then
    await expect(crawling).rejects.toMatchObject({ code: CrawlerResultCode.URL_NOT_ALLOWED });
    expect(objectStorage.objectNames()).toEqual([]);
    expect(tab[Symbol.asyncDispose]).toHaveBeenCalled();
  });

  it('처리 기한이 지나 브라우저 작업이 예외로 끝나면 아무것도 저장하지 않고 탭을 닫은 뒤 처리 시간 초과 예외를 던짐', async () => {
    // given
    const processingDeadline = new AbortController();
    vi.spyOn(AbortSignal, 'timeout').mockReturnValue(processingDeadline.signal);
    const tab: BrowserTab = {
      ...tabShowing('재입고 알림'),
      readDetectionArea: vi.fn<BrowserTab['readDetectionArea']>().mockImplementation(() => {
        processingDeadline.abort();
        return Promise.reject(new Error('브라우저 종료'));
      }),
    };
    const objectStorage = new InMemoryObjectStorage();
    const crawlService = new CrawlService(browserOpening(tab), objectStorage, createTimeProvider());

    // when
    const crawling = crawlService.crawl(createRequest(), crawlingStartedAt);

    // then
    await expect(crawling).rejects.toMatchObject({ code: CrawlerResultCode.PROCESSING_TIMEOUT });
    expect(objectStorage.objectNames()).toEqual([]);
    expect(tab[Symbol.asyncDispose]).toHaveBeenCalled();
  });

  it('처리 기한이 지난 뒤 저장에 실패해도 페이지의 처리 시간 초과로 보지 않고 결과 전달 실패 예외를 던짐', async () => {
    // given
    const processingDeadline = new AbortController();
    vi.spyOn(AbortSignal, 'timeout').mockReturnValue(processingDeadline.signal);
    const storageError = new Error('Object Storage 장애');
    const objectStorage: ObjectStorage = {
      putObject: vi.fn<ObjectStorage['putObject']>().mockImplementation(() => {
        processingDeadline.abort();
        return Promise.reject(storageError);
      }),
    };
    const crawlService = new CrawlService(
      browserOpening(tabShowing('재입고 알림')),
      objectStorage,
      createTimeProvider(),
    );

    // when
    const crawling = crawlService.crawl(createRequest(), crawlingStartedAt);

    // then
    await expect(crawling).rejects.toEqual(new ResultDeliveryError(storageError));
  });

  it('처리 기한 전에 브라우저 작업이 예외로 끝나면 탭을 닫고 예외를 그대로 던져 요청을 다시 전달받음', async () => {
    // given
    const tab: BrowserTab = {
      ...tabShowing('재입고 알림'),
      readDetectionArea: vi.fn<BrowserTab['readDetectionArea']>().mockRejectedValue(new Error('브라우저 종료')),
    };
    const crawlService = new CrawlService(browserOpening(tab), new InMemoryObjectStorage(), createTimeProvider());

    // when
    const crawling = crawlService.crawl(createRequest(), crawlingStartedAt);

    // then
    await expect(crawling).rejects.toThrow('브라우저 종료');
    expect(tab[Symbol.asyncDispose]).toHaveBeenCalled();
  });
});
