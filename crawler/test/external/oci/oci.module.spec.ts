import { ConfigModule } from '@nestjs/config';
import { Test, type TestingModule } from '@nestjs/testing';
import type { ConfigFileAuthenticationDetailsProvider } from 'oci-common';
import { ObjectStorage } from '../../../src/crawl/interfaces/object-storage.js';
import { RequestQueue, ResultQueue } from '../../../src/crawl/interfaces/queue.js';
import { OciModule } from '../../../src/external/oci/oci.module.js';

const { getMessages, putMessages, putObject } = vi.hoisted(() => ({
  getMessages: vi.fn<(request: unknown) => Promise<unknown>>(),
  putMessages: vi.fn<(request: unknown) => Promise<unknown>>(),
  putObject: vi.fn<(request: unknown) => Promise<unknown>>(),
}));

vi.mock('oci-common', () => ({
  ConfigFileAuthenticationDetailsProvider: vi.fn<typeof ConfigFileAuthenticationDetailsProvider>(),
}));
vi.mock('oci-queue', () => ({
  QueueClient: class {
    getMessages = getMessages;
    putMessages = putMessages;
  },
}));
vi.mock('oci-objectstorage', () => ({
  ObjectStorageClient: class {
    putObject = putObject;
  },
}));

describe('OciModule', () => {
  let moduleRef: TestingModule;

  beforeEach(async () => {
    const config = {
      queueEndpoint: 'https://queue.example.com',
      requestQueueId: 'request-queue',
      resultQueueId: 'result-queue',
      objectStorageNamespace: 'namespace',
      bucketName: 'bucket',
    };
    moduleRef = await Test.createTestingModule({
      imports: [ConfigModule.forRoot({ isGlobal: true, load: [() => config] }), OciModule],
    }).compile();
  });

  it('요청은 요청 큐에서 받고 결과는 결과 큐에 넣고 객체는 설정한 버킷에 저장함', async () => {
    // given
    getMessages.mockResolvedValue({ getMessages: { messages: [] } });
    putMessages.mockResolvedValue({});
    putObject.mockResolvedValue({});

    // when
    await moduleRef.get(RequestQueue).receiveMessages(1);
    await moduleRef.get<ResultQueue<object>>(ResultQueue).sendMessages([{}]);
    await moduleRef.get(ObjectStorage).putObject('a.txt', Buffer.from('a'), 'text/plain');

    // then
    expect(getMessages).toHaveBeenCalledWith(expect.objectContaining({ queueId: 'request-queue' }));
    expect(putMessages).toHaveBeenCalledWith(expect.objectContaining({ queueId: 'result-queue' }));
    expect(putObject).toHaveBeenCalledWith(
      expect.objectContaining({ namespaceName: 'namespace', bucketName: 'bucket' }),
    );
  });
});
