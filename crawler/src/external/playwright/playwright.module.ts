import { Module } from '@nestjs/common';
import { WebBrowser } from '../../crawl/interfaces/web-browser.js';
import { NetworkModule } from '../../network/network.module.js';
import { PlaywrightWebBrowser } from './playwright-web-browser.js';

@Module({
  imports: [NetworkModule],
  providers: [{ provide: WebBrowser, useClass: PlaywrightWebBrowser }],
  exports: [WebBrowser],
})
export class PlaywrightModule {}
