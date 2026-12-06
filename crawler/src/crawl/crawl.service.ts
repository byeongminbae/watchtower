import { Injectable, Logger } from '@nestjs/common';
import { TimeProvider } from '../common/time-provider.js';
import type { CrawlEnvironment } from './crawl-environment.js';
import type { CrawlRequestMessage } from './dto/crawl-request-message.dto.js';
import { CrawlResultMessage, type PageContentObjectNames } from './dto/crawl-result-message.dto.js';
import type { ObjectStorage } from './interfaces/object-storage.js';
import { type FetchedPage, PageFetcher } from './interfaces/page-fetcher.js';
import { ContentHashes } from './vo/content-hashes.js';

@Injectable()
export class CrawlService {
  private readonly logger = new Logger(CrawlService.name);

  constructor(
    private readonly pageFetcher: PageFetcher,
    private readonly timeProvider: TimeProvider,
  ) {}

  /**
   * 재시도해도 결과가 같은 실패는 실패 결과로 돌려줌
   * 브라우저 종료나 저장 실패 같은 일시적인 오류는 예외로 던져서, 요청이 완료 처리되지 않고 다시 전달되게 함
   */
  async crawl(request: CrawlRequestMessage, environment: CrawlEnvironment): Promise<CrawlResultMessage> {
    const crawlingStartedAt = this.timeProvider.now();
    const fetchResult = await this.pageFetcher.fetchPage(request.url, request.extraction);
    if (fetchResult.isFailed) {
      return CrawlResultMessage.failed(request, crawlingStartedAt, this.timeProvider.now(), fetchResult.code);
    }
    if (fetchResult.screenshotCaptureError !== null) {
      this.logger.error(`[${environment.deploymentEnvironment}] 스크린샷 캡처 실패. 스크린샷 없이 크롤링 결과를 보냄`, {
        towerId: request.towerId,
        url: request.url,
        error: fetchResult.screenshotCaptureError,
      });
    }

    const contentHashes = ContentHashes.from(fetchResult);
    const pageContentObjectNames = await this.savePageContentIfChanged(
      request,
      crawlingStartedAt,
      fetchResult,
      contentHashes,
      environment.objectStorage,
    );

    return CrawlResultMessage.fetched(
      request,
      crawlingStartedAt,
      this.timeProvider.now(),
      fetchResult,
      contentHashes,
      pageContentObjectNames,
    );
  }

  private async savePageContentIfChanged(
    request: CrawlRequestMessage,
    crawlingStartedAt: Date,
    page: FetchedPage,
    contentHashes: ContentHashes,
    objectStorage: ObjectStorage,
  ): Promise<PageContentObjectNames | null> {
    if (request.hasSameContentAsPrevious(contentHashes)) {
      return null;
    }
    const textObjectName = request.toTextObjectName(crawlingStartedAt);
    await objectStorage.putObject(textObjectName, Buffer.from(page.text, 'utf-8'), 'text/plain; charset=utf-8');
    if (page.screenshot === null) {
      return { textObjectName, screenshotObjectName: null, highlightableAreasObjectName: null };
    }

    const screenshotObjectName = request.toScreenshotObjectName(crawlingStartedAt);
    const highlightableAreasObjectName = request.toHighlightableAreasObjectName(crawlingStartedAt);
    await objectStorage.putObject(screenshotObjectName, page.screenshot.png, 'image/png');
    await objectStorage.putObject(
      highlightableAreasObjectName,
      Buffer.from(JSON.stringify(page.screenshot.highlightableAreas), 'utf-8'),
      'application/json',
    );
    return { textObjectName, screenshotObjectName, highlightableAreasObjectName };
  }
}
