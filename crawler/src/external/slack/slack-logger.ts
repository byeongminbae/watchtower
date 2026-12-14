import { inspect } from 'node:util';
import { ConsoleLogger, type LogLevel, type OnApplicationShutdown } from '@nestjs/common';
import { IncomingWebhook } from '@slack/webhook';

const SLACK_LOG_LEVELS: ReadonlySet<LogLevel> = new Set(['warn', 'error', 'fatal']);
const MAX_DETAIL_LENGTH = 3_000;
const SEND_TIMEOUT_MILLIS = 5_000;

/** Nest 가 시작할 때 남기는 log 레벨 로그는 배포마다 여러 건이 쌓이기만 해서 보내지 않음 */
export class SlackLogger extends ConsoleLogger implements OnApplicationShutdown {
  private readonly incomingWebhook: IncomingWebhook;
  private readonly pendingSends = new Set<Promise<void>>();

  constructor(
    slackWebhookUrl: string,
    private readonly runModeName: string,
  ) {
    super();
    this.incomingWebhook = new IncomingWebhook(slackWebhookUrl, { timeout: SEND_TIMEOUT_MILLIS });
  }

  /** 종료 직전에 남긴 로그도 Slack 에 도착하도록 보내는 중인 요청이 끝날 때까지 기다림 */
  async onApplicationShutdown(): Promise<void> {
    await Promise.all(this.pendingSends);
  }

  protected override printMessages(
    messages: unknown[],
    context = '',
    logLevel: LogLevel = 'log',
    writeStreamType?: 'stdout' | 'stderr',
    errorStack?: unknown,
    params?: Record<string, unknown>,
  ): void {
    super.printMessages(messages, context, logLevel, writeStreamType, errorStack, params);
    if (!SLACK_LOG_LEVELS.has(logLevel)) {
      return;
    }

    const [message, ...details] = [...messages, errorStack, params]
      .filter((part) => part !== undefined)
      .map((part) => (typeof part === 'string' ? part : inspect(part, { depth: 5 })));
    const title = `*[crawler:${this.runModeName}] ${logLevel.toUpperCase()}* ${context}\n${message ?? ''}`;
    const detail = details.join('\n').slice(0, MAX_DETAIL_LENGTH);
    const pendingSend = this.sendToSlack(detail === '' ? title : `${title}\n\`\`\`${detail}\`\`\``);
    this.pendingSends.add(pendingSend);
    void pendingSend.finally(() => this.pendingSends.delete(pendingSend));
  }

  /** Slack SDK 의 오류 메시지에는 응답 상태와 본문만 담기고 웹훅 주소는 담기지 않음 */
  private async sendToSlack(text: string): Promise<void> {
    try {
      await this.incomingWebhook.send({ text });
    } catch (error) {
      super.printMessages([`Slack 로그 전송 실패. ${String(error)}`], SlackLogger.name, 'warn');
    }
  }
}
