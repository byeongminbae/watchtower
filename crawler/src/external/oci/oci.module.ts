import { Module } from '@nestjs/common';
import { ConfigService } from '@nestjs/config';
import type { AuthenticationDetailsProvider } from 'oci-common';
import { ObjectStorageClient } from 'oci-objectstorage';
import { QueueClient } from 'oci-queue';
import type { RuntimeConfig } from '../../config/profile.js';
import { CrawlEnvironment, CrawlEnvironments } from '../../crawl/crawl-environment.js';
import { CrawlRequestMessage } from '../../crawl/dto/crawl-request-message.dto.js';
import type { CrawlResultMessage } from '../../crawl/dto/crawl-result-message.dto.js';
import { OciObjectStorage } from './oci-object-storage.js';
import { OciRequestQueue } from './oci-request-queue.js';
import { OciResultQueue } from './oci-result-queue.js';

/** 큐마다 메시지 엔드포인트가 다를 수 있어 큐마다 클라이언트를 따로 둠 */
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
    {
      provide: CrawlEnvironments,
      inject: [ConfigService],
      useFactory: (configService: ConfigService<RuntimeConfig, true>) => {
        const authenticationDetailsProvider = configService.get('ociAuthentication', { infer: true });
        const objectStorageNamespace = configService.get('objectStorageNamespace', { infer: true });
        const objectStorageClient = new ObjectStorageClient({ authenticationDetailsProvider });
        return new CrawlEnvironments(
          configService.get('environments', { infer: true }).map((environmentConfig) => {
            return new CrawlEnvironment(
              environmentConfig.deploymentEnvironment,
              new OciRequestQueue(
                createQueueClient(authenticationDetailsProvider, environmentConfig.requestQueueEndpoint),
                environmentConfig.requestQueueId,
                (json) => CrawlRequestMessage.from(json),
              ),
              new OciResultQueue<CrawlResultMessage>(
                createQueueClient(authenticationDetailsProvider, environmentConfig.resultQueueEndpoint),
                environmentConfig.resultQueueId,
              ),
              new OciObjectStorage(objectStorageClient, objectStorageNamespace, environmentConfig.bucketName),
            );
          }),
        );
      },
    },
  ],
  exports: [CrawlEnvironments],
})
export class OciModule {}
