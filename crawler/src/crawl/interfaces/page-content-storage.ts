import type { HighlightableAreas } from './page-fetcher.js';

export interface PageContentStorage {
  saveText(objectName: string, text: string): Promise<void>;
  saveScreenshot(objectName: string, screenshot: Buffer): Promise<void>;
  saveHighlightableAreas(objectName: string, highlightableAreas: HighlightableAreas): Promise<void>;
}
