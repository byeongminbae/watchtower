import { ConfigModule } from '@nestjs/config';
import { Test } from '@nestjs/testing';
import { IncomingWebhook } from '@slack/webhook';
import type { ConfigFileAuthenticationDetailsProvider } from 'oci-common';
import { SlackLogger } from '../../../src/external/slack/slack-logger.js';
import { SlackModule } from '../../../src/external/slack/slack.module.js';

const { getSecretBundleByName } = vi.hoisted(() => ({
  getSecretBundleByName: vi.fn<(request: unknown) => Promise<unknown>>(),
}));

vi.mock('oci-common', () => ({
  ConfigFileAuthenticationDetailsProvider: vi.fn<typeof ConfigFileAuthenticationDetailsProvider>(),
}));
vi.mock('oci-secrets', () => ({
  SecretsClient: class {
    getSecretBundleByName = getSecretBundleByName;
  },
}));
vi.mock('@slack/webhook', () => ({ IncomingWebhook: vi.fn<typeof IncomingWebhook>() }));

function mockSecretContent(content: string): void {
  getSecretBundleByName.mockResolvedValue({
    secretBundle: { secretBundleContent: { content: Buffer.from(content).toString('base64') } },
  });
}

function createSlackModule() {
  const config = { secretVaultId: 'vault-id', runModeName: 'prod' };
  return Test.createTestingModule({
    imports: [ConfigModule.forRoot({ isGlobal: true, load: [() => config] }), SlackModule],
  }).compile();
}

describe('SlackModule', () => {
  afterEach(() => {
    getSecretBundleByName.mockReset();
  });

  it('Vault 의 crawler-slack-webhook-url 비밀값을 그대로 Slack Webhook 주소로 씀', async () => {
    // given
    const slackWebhookUrl = 'https://hooks.slack.com/services/test';
    mockSecretContent(slackWebhookUrl);

    // when
    const module = await createSlackModule();

    // then
    expect(module.get(SlackLogger)).toBeInstanceOf(SlackLogger);
    expect(getSecretBundleByName).toHaveBeenCalledWith({
      secretName: 'crawler-slack-webhook-url',
      vaultId: 'vault-id',
    });
    expect(IncomingWebhook).toHaveBeenCalledWith(slackWebhookUrl, expect.anything());
  });

  it('Slack Webhook 비밀값이 https 주소가 아니면 기동을 멈춤', async () => {
    // given
    mockSecretContent('{"slackWebhookUrl":"https://hooks.slack.com/services/test"}');

    // when
    const creating = () => createSlackModule();

    // then
    await expect(creating).rejects.toThrow('https 주소가 아님');
  });
});
