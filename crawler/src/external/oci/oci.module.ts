import { Module } from '@nestjs/common';
import { ConfigService } from '@nestjs/config';
import { type AuthenticationDetailsProvider, ConfigFileAuthenticationDetailsProvider } from 'oci-common';
import { ObjectStorageClient } from 'oci-objectstorage';
import { QueueClient } from 'oci-queue';
import type { RuntimeConfig } from '../../config/profile.js';
import type { CrawlResultMessage } from '../../crawl/dto/crawl-result-message.dto.js';
import { ObjectStorage } from '../../crawl/interfaces/object-storage.js';
import { RequestQueue, ResultQueue } from '../../crawl/interfaces/queue.js';
import { OciObjectStorage } from './oci-object-storage.js';
import { OciRequestQueue } from './oci-request-queue.js';
import { OciResultQueue } from './oci-result-queue.js';

/** circuit breaker 가 클라이언트마다 있어, 한 큐의 장애가 다른 큐 요청을 막지 않도록 큐마다 클라이언트를 따로 둠 */
function createQueueClient(
  authenticationDetailsProvider: AuthenticationDetailsProvider,
  endpoint: string,
): QueueClient {
  const queueClient = new QueueClient({ authenticationDetailsProvider });
  queueClient.endpoint = endpoint;
  return queueClient;
}

@Module({
  providers: [
    /** 크롤러 서버는 인스턴스 메타데이터 접근을 막아야 해서 Instance Principal 대신 ~/.oci/config 의 API 키로 인증함 */
    {
      provide: ConfigFileAuthenticationDetailsProvider,
      useFactory: () => new ConfigFileAuthenticationDetailsProvider(),
    },
    {
      provide: RequestQueue,
      inject: [ConfigService, ConfigFileAuthenticationDetailsProvider],
      useFactory: (
        configService: ConfigService<RuntimeConfig, true>,
        authenticationDetailsProvider: ConfigFileAuthenticationDetailsProvider,
      ) =>
        new OciRequestQueue(
          createQueueClient(authenticationDetailsProvider, configService.get('queueEndpoint', { infer: true })),
          configService.get('requestQueueId', { infer: true }),
        ),
    },
    {
      provide: ResultQueue,
      inject: [ConfigService, ConfigFileAuthenticationDetailsProvider],
      useFactory: (
        configService: ConfigService<RuntimeConfig, true>,
        authenticationDetailsProvider: ConfigFileAuthenticationDetailsProvider,
      ) =>
        new OciResultQueue<CrawlResultMessage>(
          createQueueClient(authenticationDetailsProvider, configService.get('queueEndpoint', { infer: true })),
          configService.get('resultQueueId', { infer: true }),
        ),
    },
    {
      provide: ObjectStorage,
      inject: [ConfigService, ConfigFileAuthenticationDetailsProvider],
      useFactory: (
        configService: ConfigService<RuntimeConfig, true>,
        authenticationDetailsProvider: ConfigFileAuthenticationDetailsProvider,
      ) =>
        new OciObjectStorage(
          new ObjectStorageClient({ authenticationDetailsProvider }),
          configService.get('objectStorageNamespace', { infer: true }),
          configService.get('bucketName', { infer: true }),
        ),
    },
  ],
  exports: [RequestQueue, ResultQueue, ObjectStorage],
})
export class OciModule {}
