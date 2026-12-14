import type { Locator, Page } from 'playwright';
import * as Policy from '../../config/policy.js';
import type { Extraction } from '../../crawl/dto/crawl-request-message.dto.js';
import type { Rectangle } from '../../crawl/interfaces/rectangle.js';

export async function measureKeywordRects(page: Page, extraction: Extraction): Promise<Map<string, Rectangle[]>> {
  const detectionArea = page.locator(extraction.detectionAreaSelector ?? 'body');
  const keywordRects = new Map<string, Rectangle[]>();
  for (const keyword of extraction.keywords) {
    const keywordElements = getVisibleKeywordElements(detectionArea, keyword);
    keywordRects.set(keyword, await keywordElements.evaluateAll(measureRectsOnPage, Policy.MAX_RECTS_PER_KEYWORD));
  }
  return keywordRects;
}

function getVisibleKeywordElements(detectionArea: Locator, keyword: string): Locator {
  return detectionArea.getByText(new RegExp(RegExp.escape(keyword))).filter({ visible: true });
}

function measureRectsOnPage(elements: Element[], maxRects: number): Rectangle[] {
  return elements.slice(0, maxRects).map((element) => {
    const { x, y, width, height } = element.getBoundingClientRect();
    return { x: x + window.scrollX, y: y + window.scrollY, width, height };
  });
}
