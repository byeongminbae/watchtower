import type { Browser, Page, Request, Route, WebSocketRoute } from 'playwright';
import * as Policy from '../../config/policy.js';
import type { CrawlHostValidator } from '../../network/crawl-host-validator.js';
import { findRedirectChainUrls } from './redirect-chain.js';

/**
 * 리다이렉트로 이어진 요청은 route 핸들러를 거치지 않아서 요청 전에 막을 수 없음(직접 확인함)
 * 그래서 탐색이 끝난 뒤 리다이렉트를 거친 모든 주소를 다시 검사하고, 하나라도 허용되지 않으면 텍스트를 버림
 * 요청 자체가 내부망에 도달하는 것은 크롤러 서버의 망 격리로 막아야 함
 */
export class RequestFilter {
  constructor(private readonly hostValidator: CrawlHostValidator) {}

  async openFilteredPage(browser: Browser): Promise<Page> {
    const browserContext = await browser.newContext({
      // 서비스 워커 등록을 막음. 서비스 워커가 보내는 요청은 아래 route 핸들러를 거치지 않아 주소 검사를 피할 수 있기 때문
      serviceWorkers: 'block',
      acceptDownloads: false,
    });
    // WebSocket 은 route 핸들러를 거치지 않아서 따로 거름. CSR 페이지가 WebSocket 으로 내용을 받을 수 있어서 공인 주소면 연결함
    await browserContext.routeWebSocket(/.*/, (webSocketRoute) => this.connectOrCloseWebSocket(webSocketRoute));
    await browserContext.route('**/*', (route) => this.allowOrBlockRequest(route));

    return browserContext.newPage();
  }

  async isEveryRedirectUrlAllowed(finalRequest: Request): Promise<boolean> {
    const allowedResults = await Promise.all(
      findRedirectChainUrls(finalRequest).map((url) => this.hostValidator.isAllowedUrl(url)),
    );
    return allowedResults.every((isAllowed) => isAllowed);
  }

  private async allowOrBlockRequest(route: Route): Promise<void> {
    const request = route.request();
    if (Policy.SKIPPED_RESOURCE_TYPES.has(request.resourceType())) {
      return route.abort('blockedbyclient');
    }
    if (!(await this.hostValidator.isAllowedUrl(request.url()))) {
      return route.abort('blockedbyclient');
    }
    return route.continue();
  }

  private async connectOrCloseWebSocket(webSocketRoute: WebSocketRoute): Promise<void> {
    if (!(await this.hostValidator.isAllowedWebSocketUrl(webSocketRoute.url()))) {
      return webSocketRoute.close();
    }
    webSocketRoute.connectToServer();
  }
}
