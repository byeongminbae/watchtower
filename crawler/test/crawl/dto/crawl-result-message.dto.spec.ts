import { CrawlRequestMessage } from '../../../src/crawl/dto/crawl-request-message.dto.js';
import { CrawlResultMessage } from '../../../src/crawl/dto/crawl-result-message.dto.js';
import { CrawlerResultCode } from '../../../src/crawl/types/crawler-result-code.js';

describe('CrawlResultMessage', () => {
  it('JSON 으로 직렬화하면 결과 코드는 번호가 아니라 이름으로, 나머지 필드는 그대로 나감', () => {
    // given
    const request = CrawlRequestMessage.from({
      towerId: 7,
      url: 'https://example.com',
      extraction: { detectionAreaSelector: null, collectImageHashes: false, ignoreDateTime: false },
      triggeredByMemberId: 21,
      previousTextHash: null,
      previousImageHash: null,
      jobStartedAt: '2026-10-30T00:00:00.123456Z',
    });
    const result = CrawlResultMessage.failed(
      request,
      new Date('2026-10-30T00:00:01.000Z'),
      new Date('2026-10-30T00:00:02.000Z'),
      CrawlerResultCode.URL_NOT_ALLOWED,
    );

    // when
    const json: unknown = JSON.parse(JSON.stringify(result));

    // then
    expect(json).toEqual({
      towerId: 7,
      requestedUrl: 'https://example.com',
      jobStartedAt: '2026-10-30T00:00:00.123456Z',
      triggeredByMemberId: 21,
      crawlingStartedAt: '2026-10-30T00:00:01.000Z',
      crawlingEndedAt: '2026-10-30T00:00:02.000Z',
      crawlerResultCode: 'URL_NOT_ALLOWED',
      finalUrl: null,
      pageHttpStatusCode: null,
      pageContent: null,
    });
  });
});
