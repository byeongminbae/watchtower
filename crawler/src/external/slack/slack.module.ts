import { Module } from '@nestjs/common';
import { ConfigService } from '@nestjs/config';
import type { RuntimeConfig } from '../../config/profile.js';
import { readVaultSecret } from '../oci/vault-secret.js';
import { SlackLogger } from './slack-logger.js';

const SLACK_WEBHOOK_URL_SECRET_NAME = 'crawler-slack-webhook-url';

@Module({
  providers: [
    {
      provide: SlackLogger,
      inject: [ConfigService],
      /** 오류를 알릴 곳이 없는 채로 돌지 않도록, 비밀값을 읽지 못하면 기동을 멈춤 */
      useFactory: async (configService: ConfigService<RuntimeConfig, true>) => {
        const secretVaultId = configService.get('secretVaultId', { infer: true });
        const slackWebhookUrl = await readVaultSecret(secretVaultId, SLACK_WEBHOOK_URL_SECRET_NAME);
        if (URL.parse(slackWebhookUrl)?.protocol !== 'https:') {
          throw new Error(`${SLACK_WEBHOOK_URL_SECRET_NAME} 비밀값이 https 주소가 아님`);
        }
        return new SlackLogger(slackWebhookUrl, configService.get('runModeName', { infer: true }));
      },
    },
  ],
  exports: [SlackLogger],
})
export class SlackModule {}
