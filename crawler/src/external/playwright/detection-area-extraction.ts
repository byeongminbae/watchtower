export interface DetectionAreaQuery {
  readonly selector: string | null;
  readonly keywords: readonly string[];
}

export interface RectInPage {
  readonly x: number;
  readonly y: number;
  readonly width: number;
  readonly height: number;
}

export interface HighlightableRects {
  readonly textRects: RectInPage[];
  readonly imageRects: RectInPage[];
  readonly keywordRects: Record<string, RectInPage[]>;
}

export interface ExtractedDetectionArea {
  readonly text: string;
  readonly imageUrls: string[];
  readonly areaRects: RectInPage[];
  readonly highlightableRects: HighlightableRects;
}

/**
 * page.evaluate 는 함수를 브라우저로 직렬화해 보내므로 바깥의 함수를 부를 수 없어서 안에서 정의함
 *
 * @return 선택자 문법이 틀렸으면 null
 */
export function extractDetectionArea({ selector, keywords }: DetectionAreaQuery): ExtractedDetectionArea | null {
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
    highlightableRects: {
      textRects: textNodes.flatMap(measureTextRects).map(offsetByScroll),
      imageRects: images.map((image) => offsetByScroll(image.getBoundingClientRect())),
      keywordRects: Object.fromEntries(
        keywords.map((keyword) => [
          keyword,
          textNodes.flatMap((textNode) => measureKeywordRects(textNode, keyword)).map(offsetByScroll),
        ]),
      ),
    },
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
    return images.map((image) => image.currentSrc).filter((imageUrl) => imageUrl !== '');
  }

  function measureWholePageRect(): RectInPage {
    const page = document.documentElement;
    return { x: 0, y: 0, width: page.scrollWidth, height: page.scrollHeight };
  }

  function measureTextRects(textNode: Text): DOMRect[] {
    const textRange = document.createRange();
    textRange.selectNodeContents(textNode);
    return [...textRange.getClientRects()];
  }

  function measureKeywordRects(textNode: Text, keyword: string): DOMRect[] {
    const keywordRects: DOMRect[] = [];
    const keywordRange = document.createRange();
    let keywordIndex = textNode.data.indexOf(keyword);
    while (keywordIndex !== -1) {
      keywordRange.setStart(textNode, keywordIndex);
      keywordRange.setEnd(textNode, keywordIndex + keyword.length);
      keywordRects.push(...keywordRange.getClientRects());
      keywordIndex = textNode.data.indexOf(keyword, keywordIndex + keyword.length);
    }
    return keywordRects;
  }

  function offsetByScroll(rectInViewport: DOMRect): RectInPage {
    return {
      x: rectInViewport.x + window.scrollX,
      y: rectInViewport.y + window.scrollY,
      width: rectInViewport.width,
      height: rectInViewport.height,
    };
  }
}
