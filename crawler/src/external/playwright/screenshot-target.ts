import * as Policy from '../../config/policy.js';
import type { HighlightableAreas, Rectangle } from '../../crawl/interfaces/page-fetcher.js';
import type { ExtractedDetectionArea, RectInPage } from './detection-area-extraction.js';

export interface ScreenshotTarget {
  readonly area: Rectangle;
  readonly highlightableAreas: HighlightableAreas;
}

export function toScreenshotTarget(extractedDetectionArea: ExtractedDetectionArea): ScreenshotTarget | null {
  const screenshotArea = toEnclosingRectangle(toVisibleRectangles(extractedDetectionArea.areaRects));
  if (screenshotArea === null) {
    return null;
  }

  const toAreasInScreenshot = (rects: RectInPage[]): Rectangle[] =>
    toVisibleRectangles(rects).map((rectangle) => toRectangleRelativeTo(screenshotArea, rectangle));
  return {
    area: toAreaWithinMaxSize(screenshotArea),
    highlightableAreas: {
      textAreas: toAreasInScreenshot(extractedDetectionArea.textRects),
      imageAreas: toAreasInScreenshot(extractedDetectionArea.imageRects),
      keywordAreas: Object.fromEntries(
        Object.entries(extractedDetectionArea.keywordRects).map(([keyword, keywordRects]) => [
          keyword,
          toAreasInScreenshot(keywordRects),
        ]),
      ),
    },
  };
}

function toVisibleRectangles(rects: RectInPage[]): Rectangle[] {
  return rects
    .filter((rect) => rect.width > 0 && rect.height > 0)
    .map((rect) => {
      const left = Math.floor(rect.x);
      const top = Math.floor(rect.y);
      const right = Math.ceil(rect.x + rect.width);
      const bottom = Math.ceil(rect.y + rect.height);
      return { x: left, y: top, width: right - left, height: bottom - top };
    });
}

function toEnclosingRectangle(rectangles: Rectangle[]): Rectangle | null {
  if (rectangles.length === 0) {
    return null;
  }
  const left = Math.min(...rectangles.map((rectangle) => rectangle.x));
  const top = Math.min(...rectangles.map((rectangle) => rectangle.y));
  const right = Math.max(...rectangles.map((rectangle) => rectangle.x + rectangle.width));
  const bottom = Math.max(...rectangles.map((rectangle) => rectangle.y + rectangle.height));
  return { x: left, y: top, width: right - left, height: bottom - top };
}

function toRectangleRelativeTo(baseArea: Rectangle, rectangle: Rectangle): Rectangle {
  return { ...rectangle, x: rectangle.x - baseArea.x, y: rectangle.y - baseArea.y };
}

function toAreaWithinMaxSize(area: Rectangle): Rectangle {
  return {
    ...area,
    width: Math.min(area.width, Policy.MAX_SCREENSHOT_WIDTH_PIXELS),
    height: Math.min(area.height, Policy.MAX_SCREENSHOT_HEIGHT_PIXELS),
  };
}
