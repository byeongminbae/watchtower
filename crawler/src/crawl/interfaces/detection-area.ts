import type { Rectangle } from './rectangle.js';

/**
 * @property text 감시 영역에서 화면에 보이는 텍스트
 */
export interface DetectionArea {
  readonly text: string;
  readonly imageUrls: readonly string[];
  readonly areaRects: readonly Rectangle[];
  readonly textRects: readonly Rectangle[];
  readonly imageRects: readonly Rectangle[];
}
