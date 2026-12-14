import type { Extraction } from '../dto/crawl-request-message.dto.js';
import type { BrowserTab } from './browser-tab.js';

export abstract class WebBrowser {
  abstract openTab(extraction: Extraction, deadline: AbortSignal): Promise<BrowserTab>;
}
