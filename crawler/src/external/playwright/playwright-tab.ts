import { type Browser, errors, type Page } from 'playwright';
import * as Policy from '../../config/policy.js';
import type { Extraction } from '../../crawl/dto/crawl-request-message.dto.js';
import type { BrowserTab } from '../../crawl/interfaces/browser-tab.js';
import { CrawlFailureError } from '../../crawl/errors/crawl-failure-error.js';
import { ScreenshotCaptureError } from '../../crawl/errors/screenshot-capture-error.js';
import type { DetectionArea } from '../../crawl/interfaces/detection-area.js';
import type { PageResponse } from '../../crawl/interfaces/page-response.js';
import type { Screenshot } from '../../crawl/interfaces/screenshot.js';
import type { CrawlHostValidator } from '../../network/crawl-host-validator.js';
import { extractDetectionArea } from './detection-area-extraction.js';
import { ImageHashRecorder } from './image-hash-recorder.js';
import { measureKeywordRects } from './keyword-rects.js';
import { MainFrameNavigation } from './main-frame-navigation.js';
import { RequestFilter } from './request-filter.js';
import { findScreenshotRect, placeOnScreenshot } from './screenshot-areas.js';
import { CrawlerResultCode } from '../../crawl/types/crawler-result-code.js';

export class PlaywrightTab implements BrowserTab {
  private constructor(
    private readonly browser: Browser,
    private readonly page: Page,
    private readonly hostValidator: CrawlHostValidator,
    private readonly requestFilter: RequestFilter,
    private readonly mainFrameNavigation: MainFrameNavigation,
    private readonly extraction: Extraction,
    private readonly imageHashRecorder: ImageHashRecorder | null,
  ) {}

  static async open(
    browser: Browser,
    hostValidator: CrawlHostValidator,
    extraction: Extraction,
  ): Promise<PlaywrightTab> {
    const requestFilter = new RequestFilter(hostValidator);
    const page = await requestFilter.openFilteredPage(browser);
    const mainFrameNavigation = await MainFrameNavigation.track(page);
    const imageHashRecorder = extraction.collectImageHashes ? ImageHashRecorder.start(page) : null;
    return new PlaywrightTab(
      browser,
      page,
      hostValidator,
      requestFilter,
      mainFrameNavigation,
      extraction,
      imageHashRecorder,
    );
  }

  async navigate(url: string): Promise<PageResponse> {
    if (!(await this.hostValidator.isAllowedUrl(url))) {
      throw new CrawlFailureError(CrawlerResultCode.URL_NOT_ALLOWED);
    }
    try {
      await this.page.goto(url, { waitUntil: 'domcontentloaded', timeout: Policy.NAVIGATION_TIMEOUT_MILLIS });
    } catch (error) {
      const failureCode =
        error instanceof errors.TimeoutError
          ? CrawlerResultCode.NAVIGATION_TIMEOUT
          : CrawlerResultCode.NAVIGATION_FAILED;
      throw this.browser.isConnected() ? new CrawlFailureError(failureCode, error) : error;
    }

    const lastRequest = await this.mainFrameNavigation.waitForLastRequestThenBlock(() => this.waitForRendering());
    if (lastRequest !== null && !(await this.requestFilter.isEveryRedirectUrlAllowed(lastRequest))) {
      throw new CrawlFailureError(CrawlerResultCode.URL_NOT_ALLOWED);
    }
    const mainResponse = await lastRequest?.response();
    if (!mainResponse) {
      throw new CrawlFailureError(CrawlerResultCode.NAVIGATION_FAILED);
    }
    return { finalUrl: mainResponse.url(), httpStatusCode: mainResponse.status() };
  }

  private async waitForRendering(): Promise<void> {
    await this.page.waitForLoadState('load', { timeout: Policy.PAGE_LOAD_WAIT_MILLIS }).catch(ignoreTimeout);
    await this.page
      .waitForLoadState('networkidle', { timeout: Policy.CLIENT_RENDERING_WAIT_MILLIS })
      .catch(ignoreTimeout);
    await this.page
      .waitForFunction(
        () => {
          for (const image of document.querySelectorAll<HTMLImageElement>('img[loading="lazy"]')) {
            image.loading = 'eager';
          }
          return [...document.images].every((image) => image.complete);
        },
        undefined,
        { timeout: Policy.CLIENT_RENDERING_WAIT_MILLIS },
      )
      .catch(ignoreTimeout);
  }

  async readDetectionArea(): Promise<DetectionArea> {
    const detectionArea = await this.page.evaluate(extractDetectionArea, this.extraction.detectionAreaSelector);
    if (detectionArea === null) {
      throw new CrawlFailureError(CrawlerResultCode.INVALID_SELECTOR);
    }
    if (Buffer.byteLength(detectionArea.text) > Policy.MAX_TEXT_BYTES) {
      throw new CrawlFailureError(CrawlerResultCode.TEXT_TOO_LARGE);
    }
    return detectionArea;
  }

  async findImageHashes(imageUrls: readonly string[]): Promise<string[] | null> {
    return (await this.imageHashRecorder?.findHashes(imageUrls)) ?? null;
  }

  async takeScreenshot(detectionArea: DetectionArea): Promise<Screenshot | null> {
    const screenshotRect = findScreenshotRect(detectionArea.areaRects);
    if (screenshotRect === null) {
      return null;
    }
    try {
      const keywordRects = await measureKeywordRects(this.page, this.extraction);
      const png = await this.page.screenshot({
        fullPage: true,
        clip: screenshotRect,
        animations: 'disabled',
        caret: 'hide',
      });
      return { png, highlightableAreas: placeOnScreenshot(detectionArea, keywordRects, screenshotRect) };
    } catch (error) {
      throw this.browser.isConnected() ? new ScreenshotCaptureError(error) : error;
    }
  }

  async [Symbol.asyncDispose](): Promise<void> {
    await this.browser.close();
  }
}

function ignoreTimeout(error: unknown): void {
  if (!(error instanceof errors.TimeoutError)) {
    throw error;
  }
}
