import { Injectable, Logger } from '@nestjs/common';
import { TimeProvider } from '../common/time-provider.js';
import * as Policy from '../config/policy.js';
import type { CrawlRequestMessage } from './dto/crawl-request-message.dto.js';
import { CrawlResultMessage, type PageContentObjectNames } from './dto/crawl-result-message.dto.js';
import { CrawlFailureError } from './errors/crawl-failure-error.js';
import { ResultDeliveryError } from './errors/result-delivery-error.js';
import { ScreenshotCaptureError } from './errors/screenshot-capture-error.js';
import { ObjectStorage } from './interfaces/object-storage.js';
import type { Screenshot } from './interfaces/screenshot.js';
import { WebBrowser } from './interfaces/web-browser.js';
import { ContentHashes } from './vo/content-hashes.js';
import { CrawlerResultCode } from './types/crawler-result-code.js';

@Injectable()
export class CrawlService {
  private readonly logger = new Logger(CrawlService.name);

  constructor(
    private readonly webBrowser: WebBrowser,
    private readonly objectStorage: ObjectStorage,
    private readonly timeProvider: TimeProvider,
  ) {}

  async crawl(request: CrawlRequestMessage, crawlingStartedAt: Date): Promise<CrawlResultMessage> {
    const processingDeadline = AbortSignal.timeout(Policy.PROCESSING_TIMEOUT_MILLIS);
    try {
      await using browserTab = await this.webBrowser.openTab(request.extraction, processingDeadline);
      const pageResponse = await browserTab.navigate(request.url);
      const detectionArea = await browserTab.readDetectionArea();
      const imageHashes = await browserTab.findImageHashes(detectionArea.imageUrls);
      const screenshot = await browserTab
        .takeScreenshot(detectionArea)
        .catch((error: unknown) => this.continueWithoutScreenshot(error, request));

      const contentHashes = ContentHashes.of(detectionArea.text, imageHashes);
      const pageContentObjectNames = request.hasSameContentAsPrevious(contentHashes)
        ? null
        : await this.savePageContent(request, crawlingStartedAt, detectionArea.text, screenshot).catch(
            (error: unknown) => {
              throw new ResultDeliveryError(error);
            },
          );
      return CrawlResultMessage.fetched(
        request,
        crawlingStartedAt,
        this.timeProvider.now(),
        pageResponse,
        contentHashes,
        pageContentObjectNames,
      );
    } catch (error) {
      if (processingDeadline.aborted && !(error instanceof ResultDeliveryError)) {
        throw new CrawlFailureError(CrawlerResultCode.PROCESSING_TIMEOUT, error);
      }
      throw error;
    }
  }

  private continueWithoutScreenshot(error: unknown, request: CrawlRequestMessage): null {
    if (!(error instanceof ScreenshotCaptureError)) {
      throw error;
    }
    this.logger.error('스크린샷 캡처 실패. 스크린샷 없이 크롤링 결과를 보냄', {
      towerId: request.towerId,
      url: request.url,
      error: error.cause,
    });
    return null;
  }

  private async savePageContent(
    request: CrawlRequestMessage,
    crawlingStartedAt: Date,
    text: string,
    screenshot: Screenshot | null,
  ): Promise<PageContentObjectNames> {
    const textObjectName = request.toTextObjectName(crawlingStartedAt);
    await this.objectStorage.putObject(textObjectName, Buffer.from(text, 'utf-8'), 'text/plain; charset=utf-8');
    if (screenshot === null) {
      return { textObjectName, screenshotObjectName: null, highlightableAreasObjectName: null };
    }

    const screenshotObjectName = request.toScreenshotObjectName(crawlingStartedAt);
    const highlightableAreasObjectName = request.toHighlightableAreasObjectName(crawlingStartedAt);
    await this.objectStorage.putObject(screenshotObjectName, screenshot.png, 'image/png');
    await this.objectStorage.putObject(
      highlightableAreasObjectName,
      Buffer.from(JSON.stringify(screenshot.highlightableAreas), 'utf-8'),
      'application/json',
    );
    return { textObjectName, screenshotObjectName, highlightableAreasObjectName };
  }
}
