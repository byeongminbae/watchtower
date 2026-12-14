import type { DetectionArea } from './detection-area.js';
import type { PageResponse } from './page-response.js';
import type { Screenshot } from './screenshot.js';

/** 재시도해도 결과가 같은 실패는 [CrawlFailureError] 로, 브라우저 종료 같은 일시적인 오류는 그 밖의 예외로 던짐 */
export interface BrowserTab extends AsyncDisposable {
  navigate(url: string): Promise<PageResponse>;

  readDetectionArea(): Promise<DetectionArea>;

  findImageHashes(imageUrls: readonly string[]): Promise<string[] | null>;

  takeScreenshot(detectionArea: DetectionArea): Promise<Screenshot | null>;
}
