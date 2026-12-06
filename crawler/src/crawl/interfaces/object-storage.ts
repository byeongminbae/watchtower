export interface ObjectStorage {
  putObject(objectName: string, body: Buffer, contentType: string): Promise<void>;
}
