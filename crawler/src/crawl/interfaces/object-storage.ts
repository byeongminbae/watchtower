export abstract class ObjectStorage {
  abstract putObject(objectName: string, body: Buffer, contentType: string): Promise<void>;
}
