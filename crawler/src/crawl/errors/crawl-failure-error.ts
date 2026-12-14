import { type CrawlFailureCode, CrawlerResultCode } from '../types/crawler-result-code.js';

export class CrawlFailureError extends Error {
  constructor(
    readonly code: CrawlFailureCode,
    cause?: unknown,
  ) {
    super(CrawlerResultCode[code], { cause });
  }
}
