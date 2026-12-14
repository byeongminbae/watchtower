export interface EnvironmentConfig {
  readonly concurrency: number;
  readonly requestQueueId: string;
  readonly resultQueueId: string;
  readonly bucketName: string;
}
