import { type Browser, errors, type Page, type Response } from 'playwright';
import * as Policy from '../../config/policy.js';
import type { Extraction } from '../../crawl/dto/crawl-request-message.dto.js';
import {
  FetchedPage,
  PageFetchFailure,
  type PageFetchResult,
  type Rectangle,
} from '../../crawl/interfaces/page-fetcher.js';
import { extractDetectionArea, measureElementRects } from './detection-area-extraction.js';
import { ImageHashRecorder } from './image-hash-recorder.js';
import type { RequestFilter } from './request-filter.js';
import { findScreenshotRect, placeOnScreenshot } from './screenshot-areas.js';

export class BrowserTab {
  private constructor(
    private readonly browser: Browser,
    private readonly page: Page,
    private readonly requestFilter: RequestFilter,
    private readonly extraction: Extraction,
    private readonly imageHashRecorder: ImageHashRecorder | null,
  ) {}

  static async open(browser: Browser, requestFilter: RequestFilter, extraction: Extraction): Promise<BrowserTab> {
    const page = await requestFilter.openFilteredPage(browser);
    const imageHashRecorder = extraction.collectImageHashes ? ImageHashRecorder.start(page) : null;
    return new BrowserTab(browser, page, requestFilter, extraction, imageHashRecorder);
  }

  async fetch(url: string): Promise<PageFetchResult> {
    let mainResponse: Response | null;
    try {
      mainResponse = await this.page.goto(url, { waitUntil: 'load', timeout: Policy.NAVIGATION_TIMEOUT_MILLIS });
    } catch (error) {
      this.rethrowIfBrowserDisconnected(error);
      if (error instanceof errors.TimeoutError) {
        return new PageFetchFailure('NAVIGATION_TIMEOUT');
      }
      return new PageFetchFailure('NAVIGATION_FAILED');
    }

    // about:blank 나 같은 문서 안의 해시 이동처럼 응답이 없는 탐색이면 null 이 옴
    if (mainResponse === null) {
      return new PageFetchFailure('NAVIGATION_FAILED');
    }
    if (!(await this.requestFilter.isEveryRedirectUrlAllowed(mainResponse))) {
      return new PageFetchFailure('URL_NOT_ALLOWED');
    }

    await this.waitIgnoringTimeout(this.waitForClientRendering());
    await this.loadLazyImages();
    await this.waitIgnoringTimeout(this.waitForEveryImageComplete());

    const extractedDetectionArea = await this.page.evaluate(
      extractDetectionArea,
      this.extraction.detectionAreaSelector,
    );
    if (extractedDetectionArea === null) {
      return new PageFetchFailure('INVALID_SELECTOR');
    }
    const { text, imageUrls, areaRects, textRects, imageRects } = extractedDetectionArea;
    if (Buffer.byteLength(text) > Policy.MAX_TEXT_BYTES) {
      return new PageFetchFailure('TEXT_TOO_LARGE');
    }

    const imageHashes = (await this.imageHashRecorder?.findHashes(imageUrls)) ?? null;
    const screenshotRect = findScreenshotRect(areaRects);
    if (screenshotRect === null) {
      return new FetchedPage(mainResponse.url(), mainResponse.status(), text, imageHashes, null);
    }
    try {
      const keywordRects = await this.measureKeywordRects();
      const png = await this.takeScreenshot(screenshotRect);
      const highlightableAreas = placeOnScreenshot({ textRects, imageRects, keywordRects }, screenshotRect);
      return new FetchedPage(mainResponse.url(), mainResponse.status(), text, imageHashes, { png, highlightableAreas });
    } catch (error) {
      this.rethrowIfBrowserDisconnected(error);
      return new FetchedPage(mainResponse.url(), mainResponse.status(), text, imageHashes, null, error);
    }
  }

  private waitForClientRendering(): Promise<void> {
    return this.page.waitForLoadState('networkidle', { timeout: Policy.CLIENT_RENDERING_WAIT_MILLIS });
  }

  private async loadLazyImages(): Promise<void> {
    await this.page.locator('img[loading="lazy"]').evaluateAll((lazyImages: HTMLImageElement[]) => {
      for (const image of lazyImages) {
        image.loading = 'eager';
      }
    });
  }

  private waitForEveryImageComplete(): Promise<unknown> {
    return this.page.waitForFunction(() => [...document.images].every((image) => image.complete), undefined, {
      timeout: Policy.CLIENT_RENDERING_WAIT_MILLIS,
    });
  }

  private async measureKeywordRects(): Promise<Map<string, Rectangle[]>> {
    const detectionArea = this.page.locator(this.extraction.detectionAreaSelector ?? 'body');
    const keywordRectEntries = await Promise.all(
      this.extraction.keywords.map(async (keyword) => {
        const keywordElements = detectionArea.getByText(new RegExp(RegExp.escape(keyword))).filter({ visible: true });
        return [keyword, await keywordElements.evaluateAll(measureElementRects)] as const;
      }),
    );
    return new Map(keywordRectEntries);
  }

  private takeScreenshot(screenshotRect: Rectangle): Promise<Buffer> {
    return this.page.screenshot({ fullPage: true, clip: screenshotRect, animations: 'disabled', caret: 'hide' });
  }

  private async waitIgnoringTimeout(waiting: Promise<unknown>): Promise<void> {
    try {
      await waiting;
    } catch (error) {
      if (!(error instanceof errors.TimeoutError)) {
        throw error;
      }
    }
  }

  /** 브라우저가 죽은 경우만 일시적인 오류로 보고 예외를 던져 메시지를 다시 전달받음 */
  private rethrowIfBrowserDisconnected(error: unknown): void {
    if (!this.browser.isConnected()) {
      throw error;
    }
  }
}
