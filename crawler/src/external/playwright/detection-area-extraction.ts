import type { DetectionArea } from '../../crawl/interfaces/detection-area.js';
import type { Rectangle } from '../../crawl/interfaces/rectangle.js';

/**
 * page.evaluate 는 함수를 브라우저로 직렬화해 보내므로 바깥의 함수를 부를 수 없어서 안에서 정의함
 *
 * @return 선택자 문법이 틀렸으면 null
 */
export function extractDetectionArea(selector: string | null): DetectionArea | null {
  const outermostAreas = findOutermostAreas(selector ?? 'body');
  if (outermostAreas === null) {
    return null;
  }
  const images = collectImages(outermostAreas);
  const textNodes = collectTextNodes(outermostAreas);
  return {
    text: joinVisibleTexts(outermostAreas),
    imageUrls: collectImageUrls(images),
    areaRects:
      selector === null
        ? [measureWholePageRect()]
        : outermostAreas.map((area) => offsetByScroll(area.getBoundingClientRect())),
    textRects: textNodes.flatMap(measureTextRects).map(offsetByScroll),
    imageRects: images.map((image) => offsetByScroll(image.getBoundingClientRect())),
  };

  /** 다른 매칭 영역 안에 들어 있지 않은 영역만 고름. 텍스트와 이미지가 중복되지 않게 함 */
  function findOutermostAreas(areaSelector: string): Element[] | null {
    try {
      const matchedAreas = [...document.querySelectorAll(areaSelector)];
      return matchedAreas.filter((area) => !area.parentElement?.closest(areaSelector));
    } catch {
      return null;
    }
  }

  function collectImages(areas: Element[]): HTMLImageElement[] {
    return areas.flatMap((area) => [...area.querySelectorAll('img')]);
  }

  function collectTextNodes(areas: Element[]): Text[] {
    const textNodes: Text[] = [];
    for (const area of areas) {
      const textWalker = document.createTreeWalker(area, NodeFilter.SHOW_TEXT);
      while (textWalker.nextNode() !== null) {
        textNodes.push(textWalker.currentNode as Text);
      }
    }
    return textNodes;
  }

  function joinVisibleTexts(areas: Element[]): string {
    return areas.map((area) => (area instanceof HTMLElement ? area.innerText : '')).join('\n');
  }

  function collectImageUrls(images: HTMLImageElement[]): string[] {
    return images
      .filter((image) => image.complete)
      .map((image) => image.currentSrc)
      .filter((imageUrl) => imageUrl !== '');
  }

  function measureWholePageRect(): Rectangle {
    const page = document.documentElement;
    return { x: 0, y: 0, width: page.scrollWidth, height: page.scrollHeight };
  }

  function measureTextRects(textNode: Text): DOMRect[] {
    const textRange = document.createRange();
    textRange.selectNodeContents(textNode);
    return [...textRange.getClientRects()];
  }

  function offsetByScroll(rectInViewport: DOMRect): Rectangle {
    return {
      x: rectInViewport.x + window.scrollX,
      y: rectInViewport.y + window.scrollY,
      width: rectInViewport.width,
      height: rectInViewport.height,
    };
  }
}
