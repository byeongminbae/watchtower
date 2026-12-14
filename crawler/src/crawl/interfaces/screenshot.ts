import type { HighlightableAreas } from './highlightable-areas.js';

export interface Screenshot {
  readonly png: Buffer;
  readonly highlightableAreas: HighlightableAreas;
}
