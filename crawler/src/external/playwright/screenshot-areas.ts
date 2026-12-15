import * as Policy from '../../config/policy.js';
import type { DetectionArea } from '../../crawl/interfaces/detection-area.js';
import type { HighlightableAreas } from '../../crawl/interfaces/highlightable-areas.js';
import type { Rectangle } from '../../crawl/interfaces/rectangle.js';

export function findScreenshotRect(areaRects: readonly Rectangle[]): Rectangle | null {
  const enclosingArea = encloseRectangles(alignVisibleRectsToPixels(areaRects));
  if (enclosingArea === null) {
    return null;
  }
  return {
    ...enclosingArea,
    width: Math.min(enclosingArea.width, Policy.MAX_SCREENSHOT_WIDTH_PIXELS),
    height: Math.min(enclosingArea.height, Policy.MAX_SCREENSHOT_HEIGHT_PIXELS),
  };
}

export function placeOnScreenshot(
  { textRects, imageRects }: DetectionArea,
  keywordRects: ReadonlyMap<string, Rectangle[]>,
  screenshotRect: Rectangle,
): HighlightableAreas {
  const placeRectsOnScreenshot = (rects: readonly Rectangle[]): Rectangle[] =>
    alignVisibleRectsToPixels(rects)
      .filter((rectangle) => overlapsIgnoringBottom(screenshotRect, rectangle))
      .map((rectangle) => ({ ...rectangle, x: rectangle.x - screenshotRect.x, y: rectangle.y - screenshotRect.y }));
  return {
    textAreas: placeRectsOnScreenshot(textRects),
    imageAreas: placeRectsOnScreenshot(imageRects),
    keywordAreas: Object.fromEntries(
      keywordRects.entries().map(([keyword, rectsOfKeyword]) => [keyword, placeRectsOnScreenshot(rectsOfKeyword)]),
    ),
  };
}

function alignVisibleRectsToPixels(rects: readonly Rectangle[]): Rectangle[] {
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

function encloseRectangles(rectangles: Rectangle[]): Rectangle | null {
  if (rectangles.length === 0) {
    return null;
  }
  const left = Math.min(...rectangles.map((rectangle) => rectangle.x));
  const top = Math.min(...rectangles.map((rectangle) => rectangle.y));
  const right = Math.max(...rectangles.map((rectangle) => rectangle.x + rectangle.width));
  const bottom = Math.max(...rectangles.map((rectangle) => rectangle.y + rectangle.height));
  return { x: left, y: top, width: right - left, height: bottom - top };
}

function overlapsIgnoringBottom(screenshot: Rectangle, rectangle: Rectangle): boolean {
  return (
    screenshot.x < rectangle.x + rectangle.width &&
    rectangle.x < screenshot.x + screenshot.width &&
    screenshot.y < rectangle.y + rectangle.height
  );
}
