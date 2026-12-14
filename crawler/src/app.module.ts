import { Module } from '@nestjs/common';
import { ConfigModule } from '@nestjs/config';
import { loadRuntimeConfig } from './config/profile.js';
import { CrawlModule } from './crawl/crawl.module.js';
import { SlackModule } from './external/slack/slack.module.js';
import { NetworkModule } from './network/network.module.js';

@Module({
  imports: [
    ConfigModule.forRoot({ isGlobal: true, load: [() => loadRuntimeConfig(process.env)] }),
    SlackModule,
    NetworkModule,
    CrawlModule,
  ],
})
export class AppModule {}
