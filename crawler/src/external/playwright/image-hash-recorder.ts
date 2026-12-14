import type { Page, Response } from 'playwright';
import { sha256 } from '../../common/sha256.js';
import { findRedirectChainUrls } from './redirect-chain.js';

/** 이미지를 다시 요청하지 않고 브라우저가 받은 응답 본문으로 해시를 계산함 */
export class ImageHashRecorder {
  private readonly hashesByRequestedUrl = new Map<string, Promise<string | null>>();

  static start(page: Page): ImageHashRecorder {
    const imageHashRecorder = new ImageHashRecorder();
    page.on('response', (response) => {
      if (ImageHashRecorder.isReceivedImage(response)) {
        const requestedUrl = findRedirectChainUrls(response.request()).at(-1) ?? response.url();
        imageHashRecorder.hashesByRequestedUrl.set(requestedUrl, ImageHashRecorder.hashBody(response));
      }
    });
    return imageHashRecorder;
  }

  /** 받지 못했거나 막은 주소(data: URL, 내부 주소 등)는 결과에서 빠짐 */
  async findHashes(imageUrls: readonly string[]): Promise<string[]> {
    const imageHashes = await Promise.all(
      imageUrls.flatMap((imageUrl) => this.hashesByRequestedUrl.get(imageUrl) ?? []),
    );
    return imageHashes.filter((imageHash) => imageHash !== null);
  }

  private static isReceivedImage(response: Response): boolean {
    return response.request().resourceType() === 'image' && response.ok();
  }

  private static async hashBody(response: Response): Promise<string | null> {
    try {
      return sha256(await response.body());
    } catch {
      // 리다이렉트 응답이나 페이지를 닫는 중에 받은 응답은 본문이 없어서 건너뜀
      return null;
    }
  }
}
