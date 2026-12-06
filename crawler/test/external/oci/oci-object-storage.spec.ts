import type { ObjectStorageClient, responses } from 'oci-objectstorage';
import { OciObjectStorage } from '../../../src/external/oci/oci-object-storage.js';

describe('OciObjectStorage', () => {
  it('객체를 넘긴 이름과 형식과 내용 그대로 설정한 버킷에 압축하지 않고 저장함', async () => {
    // given
    const putObject = vi.fn<ObjectStorageClient['putObject']>().mockResolvedValue({} as responses.PutObjectResponse);
    const storage = new OciObjectStorage({ putObject } as unknown as ObjectStorageClient, 'namespace', 'bucket');
    const body = Buffer.from('재입고 알림', 'utf-8');

    // when
    await storage.putObject('towers/7/2026-11-04T01:00:00.000Z.txt', body, 'text/plain; charset=utf-8');

    // then
    expect(putObject).toHaveBeenCalledWith({
      namespaceName: 'namespace',
      bucketName: 'bucket',
      objectName: 'towers/7/2026-11-04T01:00:00.000Z.txt',
      putObjectBody: body,
      contentType: 'text/plain; charset=utf-8',
    });
  });
});
