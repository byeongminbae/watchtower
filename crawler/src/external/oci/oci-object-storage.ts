import type { ObjectStorageClient } from 'oci-objectstorage';
import type { ObjectStorage } from '../../crawl/interfaces/object-storage.js';

export class OciObjectStorage implements ObjectStorage {
  constructor(
    private readonly objectStorageClient: ObjectStorageClient,
    private readonly namespaceName: string,
    private readonly bucketName: string,
  ) {}

  async putObject(objectName: string, body: Buffer, contentType: string): Promise<void> {
    await this.objectStorageClient.putObject({
      namespaceName: this.namespaceName,
      bucketName: this.bucketName,
      objectName,
      putObjectBody: body,
      contentType,
    });
  }
}
