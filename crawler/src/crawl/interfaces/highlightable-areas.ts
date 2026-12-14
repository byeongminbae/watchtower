import type { Rectangle } from './rectangle.js';

export interface HighlightableAreas {
  readonly textAreas: readonly Rectangle[];
  readonly imageAreas: readonly Rectangle[];
  readonly keywordAreas: Readonly<Record<string, readonly Rectangle[]>>;
}
