import { sha256 } from '../../common/sha256.js';
import { removeDateTimes } from '../utils/date-time-remover.js';

export class ContentHashes {
  constructor(
    readonly textHash: string,
    readonly dateTimeIgnoredTextHash: string,
    readonly imageHash: string | null,
  ) {}

  static of(text: string, imageHashes: readonly string[] | null): ContentHashes {
    return new ContentHashes(sha256(text), sha256(removeDateTimes(text)), ContentHashes.toImageHash(imageHashes));
  }

  private static toImageHash(imageHashes: readonly string[] | null): string | null {
    if (imageHashes === null) {
      return null;
    }
    return sha256(imageHashes.toSorted().join('\n'));
  }

  selectTextHash(ignoreDateTime: boolean): string {
    if (ignoreDateTime) {
      return this.dateTimeIgnoredTextHash;
    }
    return this.textHash;
  }
}
