import { hash } from 'node:crypto';
import { createServer, type Server } from 'node:http';
import type { AddressInfo } from 'node:net';
import type { Browser, Page } from 'playwright';
import { WebSocketServer } from 'ws';
import * as Policy from '../../../src/config/policy.js';
import type { Extraction } from '../../../src/crawl/dto/crawl-request-message.dto.js';
import { FetchedPage, PageFetchFailure, type Rectangle } from '../../../src/crawl/interfaces/page-fetcher.js';
import { PlaywrightPageFetcher } from '../../../src/external/playwright/playwright-page-fetcher.js';
import { RequestFilter } from '../../../src/external/playwright/request-filter.js';
import { DnsResolver } from '../../../src/network/dns-resolver.js';

/** 127.0.0.1 은 외부 주소로 조회되게 하고 localhost 는 그대로 두어, 같은 테스트 서버로 허용과 차단을 모두 재현함 */
class TestDnsResolver extends DnsResolver {
  override resolveAll(host: string): Promise<string[]> {
    return Promise.resolve(host === '127.0.0.1' ? ['93.184.216.34'] : ['127.0.0.1']);
  }
}

const pageFetcher = new PlaywrightPageFetcher(new TestDnsResolver());
const wholePage: Extraction = {
  detectionAreaSelector: null,
  collectImageHashes: false,
  ignoreDateTime: false,
  keywords: [],
};
const IMAGE_A = Buffer.from('이미지 A');
const IMAGE_B = Buffer.from('이미지 B');
const IMAGE_C = Buffer.from('이미지 C');
const IMAGE_BODIES: Record<string, Buffer> = {
  '/image-a.png': IMAGE_A,
  '/image-b.png': IMAGE_B,
  '/image-c.png': IMAGE_C,
};

let server: Server;
let allowedOrigin: string;
let blockedOrigin: string;
let secretRequestCount = 0;
let webSocketConnectionCount = 0;
const requestedPaths = new Set<string>();

beforeAll(async () => {
  server = createServer((request, response) => {
    requestedPaths.add(request.url ?? '');
    if (request.url === '/secret') {
      secretRequestCount++;
    }
    const blockedSecretUrl = `${blockedOrigin}/secret`;
    const imageBody = IMAGE_BODIES[request.url ?? ''];
    if (imageBody !== undefined) {
      response.setHeader('content-type', 'image/png');
      response.end(imageBody);
      return;
    }
    response.setHeader('content-type', 'text/html; charset=utf-8');
    switch (request.url) {
      case '/page':
        response.end(
          `<html><body>감시 대상<img src="${blockedSecretUrl}"><script src="${blockedSecretUrl}"></script></body></html>`,
        );
        return;
      case '/client-rendered':
        response.end(
          `<html><body><div id="content"></div><script>window.addEventListener('load', async () => { document.getElementById('content').textContent = await (await fetch('/client-rendered-data')).text(); });</script></body></html>`,
        );
        return;
      case '/client-rendered-data':
        setTimeout(() => response.end('나중에 그려진 감시 대상'), 500);
        return;
      case '/navigate-to-blocked-after-load':
        response.end(
          `<html><body>처음 페이지<script>window.addEventListener('load', () => { location.href = '/redirect-to-blocked'; });</script></body></html>`,
        );
        return;
      case '/web-socket-allowed':
        response.end(webSocketPage(allowedOrigin));
        return;
      case '/web-socket-blocked':
        response.end(webSocketPage(blockedOrigin));
        return;
      case '/missing':
        response.writeHead(404).end('<html><body>없음</body></html>');
        return;
      case '/areas':
        response.end(
          `<html><body><p class="notice">공지 1</p><p>무관한 글</p><div class="notice">공지 2 <span class="notice">중첩</span></div></body></html>`,
        );
        return;
      case '/images':
        response.end(
          `<html><body><div class="area"><img src="/image-a.png"><img loading="lazy" style="display:block; margin-top:5000px" src="/image-b.png"></div><img src="/image-c.png"><img src="${blockedSecretUrl}"></body></html>`,
        );
        return;
      case '/hidden-elements':
        response.end(
          `<html><head><style>.hidden { display: none; }</style></head><body><p data-ved="요청마다 바뀌는 값">보이는 공지</p><p class="hidden">숨긴 공지</p><input type="hidden" value="숨긴 입력값"><script>window.trackingValue = '스크립트 값';</script></body></html>`,
        );
        return;
      case '/redirect-to-blocked':
        response.writeHead(302, { location: blockedSecretUrl }).end();
        return;
      case '/redirect-to-page':
        response.writeHead(302, { location: '/page' }).end();
        return;
      case '/screenshot':
        response.end(
          `<html><body style="margin:0"><div style="height:2000px">긴 페이지</div><p class="price" style="width:120px; height:30px; margin:0">12,000원</p><p class="sold-out" style="display:none">품절</p></body></html>`,
        );
        return;
      case '/highlightable-areas':
        response.end(
          `<html><body style="margin:0; font-size:20px"><p style="margin:0; height:30px">품절 상품</p><img src="/image-a.png" style="display:block; width:120px; height:80px; margin-top:1000px"><p style="margin:0; height:30px">재입고 알림 재입고</p><p style="display:none">재입고 숨김</p><div class="stock" style="position:absolute; left:40px; top:300px"><img src="/image-c.png" style="display:block; width:50px; height:50px"><p style="margin:0; height:30px">재입고 3개</p></div></body></html>`,
        );
        return;
      case '/split-keyword':
        response.end(
          `<html><body style="margin:0; font-size:20px"><p style="margin:0; height:30px">상품 <span>재</span><b>입고</b> 알림</p></body></html>`,
        );
        return;
      case '/scrolled-highlightable-areas':
        response.end(
          `<html><body style="margin:0; font-size:20px"><div style="height:2000px"></div><p style="margin:0; height:30px">재입고</p><script>window.scrollTo(0, 1500);</script></body></html>`,
        );
        return;
      case '/rendered-resources':
        response.end(
          `<html><head><style>@font-face { font-family: Rendered; src: url(/rendered-font.woff2); } body { font-family: Rendered; }</style></head><body>웹 글꼴<img src="/rendered-image.png"><img loading="lazy" style="display:block; margin-top:5000px" src="/rendered-lazy-image.png"></body></html>`,
        );
        return;
      case '/too-large':
        response.end(
          `<html><body style="margin:0"><div style="width:${String(Policy.MAX_SCREENSHOT_WIDTH_PIXELS + 500)}px; height:${String(Policy.MAX_SCREENSHOT_HEIGHT_PIXELS + 500)}px">아주 넓고 긴 페이지</div></body></html>`,
        );
        return;
      case '/keyword-beyond-max-size':
        response.end(
          `<html><body style="margin:0; font-size:20px"><p style="margin:0; height:30px">재입고</p><div style="height:${String(Policy.MAX_SCREENSHOT_HEIGHT_PIXELS)}px"></div><p style="margin:0; height:30px">재입고</p></body></html>`,
        );
        return;
      case '/large':
        response.end(`<html><body>${'a'.repeat(Policy.MAX_TEXT_BYTES + 1)}</body></html>`);
        return;
      default:
        response.end('<html><body>내부 비밀</body></html>');
    }
  });
  const webSocketServer = new WebSocketServer({ server });
  webSocketServer.on('connection', (webSocket) => {
    webSocketConnectionCount++;
    webSocket.send('WebSocket 으로 받은 감시 대상');
  });
  await new Promise<void>((resolve) => server.listen(0, '127.0.0.1', resolve));
  const { port } = server.address() as AddressInfo;
  allowedOrigin = `http://127.0.0.1:${String(port)}`;
  blockedOrigin = `http://localhost:${String(port)}`;
});

/** 받은 WebSocket 메시지를 본문에 그리는 페이지. origin 의 http 를 ws 로 바꿔 연결함 */
function webSocketPage(origin: string): string {
  const webSocketUrl = origin.replace('http:', 'ws:');
  return `<html><body>처음 페이지<div id="content"></div><script>new WebSocket('${webSocketUrl}').onmessage = (event) => { document.getElementById('content').textContent = event.data; };</script></body></html>`;
}

afterAll(() => {
  server.close();
});

function pngSize(png: Buffer): { width: number; height: number } {
  return { width: png.readUInt32BE(16), height: png.readUInt32BE(20) };
}

function expectOneAreaInsideRow(
  areas: readonly Rectangle[] | undefined,
  row: { x: number; top: number; height: number },
): void {
  expect(areas).toHaveLength(1);
  const [area] = areas ?? [];
  assert.isDefined(area);
  expect(area.x).toBe(row.x);
  expect(area.y).toBeGreaterThanOrEqual(row.top);
  expect(area.y + area.height).toBeLessThanOrEqual(row.top + row.height);
}

function replaceScreenshotOfOpenedPage(takeScreenshot: (page: Page) => Promise<Buffer>): void {
  const openFilteredPage = RequestFilter.prototype.openFilteredPage;
  vi.spyOn(RequestFilter.prototype, 'openFilteredPage').mockImplementation(async function (
    this: RequestFilter,
    browser: Browser,
  ) {
    const page = await openFilteredPage.call(this, browser);
    vi.spyOn(page, 'screenshot').mockImplementation(() => takeScreenshot(page));
    return page;
  });
}

describe('PlaywrightPageFetcher', { timeout: 30_000 }, () => {
  it('허용된 주소의 페이지를 받아오고 내부 주소를 가리키는 하위 리소스는 막음', async () => {
    // given
    const url = `${allowedOrigin}/page`;
    secretRequestCount = 0;

    // when
    const outcome = await pageFetcher.fetchPage(url, wholePage);

    // then
    assert.instanceOf(outcome, FetchedPage);
    expect(outcome).toMatchObject({ finalUrl: url, httpStatusCode: 200, imageHashes: null });
    expect(outcome.text).toContain('감시 대상');
    expect(secretRequestCount).toBe(0);
  });

  it('감시 영역을 고르면 그 영역의 텍스트만 문서 순서대로 수집하고 영역 안에 겹친 영역은 한 번만 담음', async () => {
    // given
    const url = `${allowedOrigin}/areas`;

    // when
    const outcome = await pageFetcher.fetchPage(url, { ...wholePage, detectionAreaSelector: '.notice' });

    // then
    expect(outcome).toMatchObject({ text: '공지 1\n공지 2 중첩' });
  });

  it('영역 선택자 문법이 틀리면 선택자 오류로 실패함', async () => {
    // given
    const url = `${allowedOrigin}/areas`;

    // when
    const outcome = await pageFetcher.fetchPage(url, { ...wholePage, detectionAreaSelector: '>>>' });

    // then
    expect(outcome).toEqual(new PageFetchFailure('INVALID_SELECTOR'));
  });

  it('이미지를 수집하면 지연 로딩 이미지까지 받아 img 요소 순서대로 해시를 담고 내부 주소 이미지는 막음', async () => {
    // given
    const url = `${allowedOrigin}/images`;
    secretRequestCount = 0;

    // when
    const outcome = await pageFetcher.fetchPage(url, { ...wholePage, collectImageHashes: true });

    // then
    expect(outcome).toMatchObject({
      imageHashes: [hash('sha256', IMAGE_A), hash('sha256', IMAGE_B), hash('sha256', IMAGE_C)],
    });
    expect(secretRequestCount).toBe(0);
  });

  it('감시 영역을 고르고 이미지를 수집하면 영역 안 이미지의 해시만 담음', async () => {
    // given
    const url = `${allowedOrigin}/images`;

    // when
    const outcome = await pageFetcher.fetchPage(url, {
      ...wholePage,
      detectionAreaSelector: '.area',
      collectImageHashes: true,
    });

    // then
    expect(outcome).toMatchObject({
      imageHashes: [hash('sha256', IMAGE_A), hash('sha256', IMAGE_B)],
    });
  });

  it('화면에 보이는 텍스트만 수집하고 숨긴 요소, 속성 값, 스크립트는 수집하지 않음', async () => {
    // given
    const url = `${allowedOrigin}/hidden-elements`;

    // when
    const outcome = await pageFetcher.fetchPage(url, wholePage);

    // then
    expect(outcome).toMatchObject({ text: '보이는 공지' });
  });

  it('load 이후 스크립트가 받아와 그린 내용도 함께 수집함', async () => {
    // given
    const url = `${allowedOrigin}/client-rendered`;

    // when
    const result = await pageFetcher.fetchPage(url, wholePage);

    // then
    assert.instanceOf(result, FetchedPage);
    expect(result.text).toContain('나중에 그려진 감시 대상');
  });

  it('load 이후 스크립트가 내부 주소로 리다이렉트되는 주소로 이동하려 하면 막고 처음 페이지를 수집함', async () => {
    // given
    const url = `${allowedOrigin}/navigate-to-blocked-after-load`;
    secretRequestCount = 0;

    // when
    const result = await pageFetcher.fetchPage(url, wholePage);

    // then
    assert.instanceOf(result, FetchedPage);
    expect(result.text).toContain('처음 페이지');
    expect(result.text).not.toContain('내부 비밀');
    expect(secretRequestCount).toBe(0);
  });

  it('페이지가 공인 주소의 WebSocket 으로 받아 그린 내용도 함께 수집함', async () => {
    // given
    const url = `${allowedOrigin}/web-socket-allowed`;

    // when
    const result = await pageFetcher.fetchPage(url, wholePage);

    // then
    assert.instanceOf(result, FetchedPage);
    expect(result.text).toContain('WebSocket 으로 받은 감시 대상');
  });

  it('페이지가 내부 주소로 WebSocket 을 연결하려 하면 서버에 연결하지 않고 끊음', async () => {
    // given
    const url = `${allowedOrigin}/web-socket-blocked`;
    webSocketConnectionCount = 0;

    // when
    const result = await pageFetcher.fetchPage(url, wholePage);

    // then
    assert.instanceOf(result, FetchedPage);
    expect(result.text).toContain('처음 페이지');
    expect(result.text).not.toContain('WebSocket 으로 받은 감시 대상');
    expect(webSocketConnectionCount).toBe(0);
  });

  it('4xx 응답도 받아온 페이지로 돌려주고 판단은 백엔드에 맡김', async () => {
    // given
    const url = `${allowedOrigin}/missing`;

    // when
    const outcome = await pageFetcher.fetchPage(url, wholePage);

    // then
    expect(outcome).toMatchObject({ httpStatusCode: 404 });
  });

  it('내부 주소로 바로 접근하면 허용되지 않은 주소로 실패함', async () => {
    // given
    const url = `${blockedOrigin}/secret`;

    // when
    const outcome = await pageFetcher.fetchPage(url, wholePage);

    // then
    expect(outcome).toEqual(new PageFetchFailure('URL_NOT_ALLOWED'));
  });

  it('허용된 주소로 리다이렉트하면 리다이렉트를 따라간 뒤 페이지를 응답한 URL 을 최종 URL 로 담음', async () => {
    // given
    const url = `${allowedOrigin}/redirect-to-page`;

    // when
    const outcome = await pageFetcher.fetchPage(url, wholePage);

    // then
    expect(outcome).toMatchObject({ finalUrl: `${allowedOrigin}/page`, httpStatusCode: 200 });
  });

  it('외부 주소가 내부 주소로 리다이렉트하면 받아온 내부 페이지를 버리고 허용되지 않은 주소로 실패함', async () => {
    // given
    const url = `${allowedOrigin}/redirect-to-blocked`;

    // when
    const outcome = await pageFetcher.fetchPage(url, wholePage);

    // then
    expect(outcome).toEqual(new PageFetchFailure('URL_NOT_ALLOWED'));
  });

  it('감시 영역이 없으면 페이지 전체를 PNG 스크린샷으로 찍음', async () => {
    // given
    const url = `${allowedOrigin}/screenshot`;

    // when
    const outcome = await pageFetcher.fetchPage(url, wholePage);

    // then
    assert.instanceOf(outcome, FetchedPage);
    assert.isNotNull(outcome.screenshot);
    expect(pngSize(outcome.screenshot.png)).toEqual({ width: 1280, height: 2030 });
  });

  it('감시 영역을 고르면 그 영역만 스크린샷으로 찍음', async () => {
    // given
    const url = `${allowedOrigin}/screenshot`;

    // when
    const outcome = await pageFetcher.fetchPage(url, { ...wholePage, detectionAreaSelector: '.price' });

    // then
    assert.instanceOf(outcome, FetchedPage);
    assert.isNotNull(outcome.screenshot);
    expect(pngSize(outcome.screenshot.png)).toEqual({ width: 120, height: 30 });
  });

  it('감시 영역이 화면에 보이지 않으면 스크린샷을 찍지 않음', async () => {
    // given
    const url = `${allowedOrigin}/screenshot`;

    // when
    const outcome = await pageFetcher.fetchPage(url, { ...wholePage, detectionAreaSelector: '.sold-out' });

    // then
    expect(outcome).toMatchObject({ screenshot: null });
  });

  it('감시 영역이 없으면 페이지 왼쪽 위를 기준으로 보이는 글자와 이미지와 요청한 키워드의 위치를 잼', async () => {
    // given
    const url = `${allowedOrigin}/highlightable-areas`;

    // when
    const outcome = await pageFetcher.fetchPage(url, { ...wholePage, keywords: ['재입고', '품절'] });

    // then
    assert.instanceOf(outcome, FetchedPage);
    assert.isNotNull(outcome.screenshot);
    const highlightableAreas = outcome.screenshot.highlightableAreas;
    expect(highlightableAreas.textAreas).toHaveLength(3);
    expect(highlightableAreas.imageAreas).toEqual([
      { x: 0, y: 1030, width: 120, height: 80 },
      { x: 40, y: 300, width: 50, height: 50 },
    ]);
    expect(highlightableAreas.keywordAreas['품절']).toEqual([expect.objectContaining({ x: 0 })]);
    expect(highlightableAreas.keywordAreas['재입고']).toHaveLength(2);
  });

  it('키워드가 태그로 쪼개져 있어도 키워드를 담은 요소의 위치를 잼', async () => {
    // given
    const url = `${allowedOrigin}/split-keyword`;

    // when
    const outcome = await pageFetcher.fetchPage(url, { ...wholePage, keywords: ['재입고'] });

    // then
    assert.instanceOf(outcome, FetchedPage);
    assert.isNotNull(outcome.screenshot);
    expectOneAreaInsideRow(outcome.screenshot.highlightableAreas.keywordAreas['재입고'], { x: 0, top: 0, height: 30 });
  });

  it('감시 영역을 고르면 그 영역 왼쪽 위를 기준으로 영역 안의 위치만 잼', async () => {
    // given
    const url = `${allowedOrigin}/highlightable-areas`;

    // when
    const outcome = await pageFetcher.fetchPage(url, {
      ...wholePage,
      detectionAreaSelector: '.stock',
      keywords: ['재입고', '품절'],
    });

    // then
    assert.instanceOf(outcome, FetchedPage);
    assert.isNotNull(outcome.screenshot);
    const highlightableAreas = outcome.screenshot.highlightableAreas;
    expect(highlightableAreas.imageAreas).toEqual([{ x: 0, y: 0, width: 50, height: 50 }]);
    expectOneAreaInsideRow(highlightableAreas.keywordAreas['재입고'], { x: 0, top: 50, height: 30 });
    expect(highlightableAreas.keywordAreas['품절']).toEqual([]);
  });

  it('페이지가 스스로 스크롤해도 스크롤 위치와 상관없이 페이지 왼쪽 위를 기준으로 위치를 잼', async () => {
    // given
    const url = `${allowedOrigin}/scrolled-highlightable-areas`;

    // when
    const outcome = await pageFetcher.fetchPage(url, { ...wholePage, keywords: ['재입고'] });

    // then
    assert.instanceOf(outcome, FetchedPage);
    assert.isNotNull(outcome.screenshot);
    const highlightableAreas = outcome.screenshot.highlightableAreas;
    expectOneAreaInsideRow(highlightableAreas.keywordAreas['재입고'], { x: 0, top: 2000, height: 30 });
  });

  it('페이지가 스크린샷 최대 크기보다 넓고 길면 최대 가로 폭과 높이까지만 찍음', async () => {
    // given
    const url = `${allowedOrigin}/too-large`;

    // when
    const outcome = await pageFetcher.fetchPage(url, wholePage);

    // then
    assert.instanceOf(outcome, FetchedPage);
    assert.isNotNull(outcome.screenshot);
    expect(pngSize(outcome.screenshot.png)).toEqual({
      width: Policy.MAX_SCREENSHOT_WIDTH_PIXELS,
      height: Policy.MAX_SCREENSHOT_HEIGHT_PIXELS,
    });
  });

  it('스크린샷 최대 크기 밖에 있는 위치는 칠할 수 있는 영역에서 뺌', async () => {
    // given
    const url = `${allowedOrigin}/keyword-beyond-max-size`;

    // when
    const outcome = await pageFetcher.fetchPage(url, { ...wholePage, keywords: ['재입고'] });

    // then
    assert.instanceOf(outcome, FetchedPage);
    assert.isNotNull(outcome.screenshot);
    expectOneAreaInsideRow(outcome.screenshot.highlightableAreas.keywordAreas['재입고'], { x: 0, top: 0, height: 30 });
  });

  it('스크린샷 캡처가 실패하면 스크린샷 없이 텍스트와 캡처 오류를 담아 돌려줌', async () => {
    // given
    const url = `${allowedOrigin}/screenshot`;
    const captureError = new Error('캡처 실패');
    replaceScreenshotOfOpenedPage(() => Promise.reject(captureError));

    // when
    const outcome = await pageFetcher.fetchPage(url, wholePage);

    // then
    assert.instanceOf(outcome, FetchedPage);
    expect(outcome).toMatchObject({ screenshot: null, screenshotCaptureError: captureError });
    expect(outcome.text).toContain('긴 페이지');
  });

  it('스크린샷을 찍다가 브라우저 연결이 끊기면 예외를 던져 요청을 다시 전달받음', async () => {
    // given
    const url = `${allowedOrigin}/screenshot`;
    replaceScreenshotOfOpenedPage(async (page) => {
      await page.context().browser()?.close();
      throw new Error('브라우저 종료');
    });

    // when
    const fetching = pageFetcher.fetchPage(url, wholePage);

    // then
    await expect(fetching).rejects.toThrow('브라우저 종료');
  });

  it('이미지를 수집하지 않아도 스크린샷에 그릴 이미지와 지연 로딩 이미지와 웹 글꼴을 받음', async () => {
    // given
    const url = `${allowedOrigin}/rendered-resources`;

    // when
    await pageFetcher.fetchPage(url, wholePage);

    // then
    expect([...requestedPaths]).toEqual(
      expect.arrayContaining(['/rendered-image.png', '/rendered-lazy-image.png', '/rendered-font.woff2']),
    );
  });

  it('페이지 텍스트가 수집 한도를 넘으면 크기 초과로 실패함', async () => {
    // given
    const url = `${allowedOrigin}/large`;

    // when
    const outcome = await pageFetcher.fetchPage(url, wholePage);

    // then
    expect(outcome).toEqual(new PageFetchFailure('TEXT_TOO_LARGE'));
  });

  it('연결할 수 없는 주소는 탐색 실패로 돌려줌', async () => {
    // given
    const closedServer = createServer();
    await new Promise<void>((resolve) => closedServer.listen(0, '127.0.0.1', resolve));
    const { port } = closedServer.address() as AddressInfo;
    await new Promise<void>((resolve) => {
      closedServer.close(() => {
        resolve();
      });
    });

    // when
    const outcome = await pageFetcher.fetchPage(`http://127.0.0.1:${String(port)}/`, wholePage);

    // then
    expect(outcome).toEqual(new PageFetchFailure('NAVIGATION_FAILED'));
  });
});
