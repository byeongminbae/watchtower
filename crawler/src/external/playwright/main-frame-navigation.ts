import type { Page, Request } from 'playwright';

export class MainFrameNavigation {
  private lastRequest: Request | null = null;
  private isBlocked = false;

  static async track(page: Page): Promise<MainFrameNavigation> {
    const navigation = new MainFrameNavigation();
    const isMainFrameNavigation = (request: Request): boolean =>
      request.isNavigationRequest() && request.frame() === page.mainFrame();

    page.on('request', (request) => {
      if (isMainFrameNavigation(request)) {
        navigation.lastRequest = request;
      }
    });
    await page.route('**/*', (route) =>
      // blockedbyclient 로 막으면 Chromium 이 오류 페이지로 바꿔서 처음 페이지를 잃음. aborted 는 이동만 취소하고 지금 페이지를 유지함
      navigation.isBlocked && isMainFrameNavigation(route.request()) ? route.abort('aborted') : route.fallback(),
    );
    return navigation;
  }

  async waitForLastRequestThenBlock(waitForRendering: () => Promise<void>): Promise<Request | null> {
    let settledRequest: Request | null;
    do {
      settledRequest = this.lastRequest;
      await settledRequest?.response();
      await waitForRendering();
    } while (settledRequest !== this.lastRequest);
    this.isBlocked = true;
    return settledRequest;
  }
}
