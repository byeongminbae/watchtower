import { Logger } from '@nestjs/common';
import * as Policy from '../../src/config/policy.js';
import { CrawlResultBatchProducer } from '../../src/crawl/crawl-result-batch-producer.js';
import { CrawlRequestMessage } from '../../src/crawl/dto/crawl-request-message.dto.js';
import { CrawlResultMessage } from '../../src/crawl/dto/crawl-result-message.dto.js';
import type { RequestQueue, ResultQueue } from '../../src/crawl/interfaces/queue.js';

type CrawlRequestQueue = RequestQueue<CrawlRequestMessage>;
type CrawlResultQueue = ResultQueue<CrawlResultMessage>;

const request = CrawlRequestMessage.from({
  towerId: 1,
  url: 'https://example.com',
  extraction: { detectionAreaSelector: null, collectImageHashes: false, ignoreDateTime: false },
  triggeredByMemberId: null,
  previousTextHash: null,
  previousImageHash: null,
  jobStartedAt: '2026-10-30T00:00:00.123456Z',
});
assert.isNotNull(request);
const result = CrawlResultMessage.failed(
  request,
  new Date('2026-10-30T00:00:01.000Z'),
  new Date('2026-10-30T00:00:02.000Z'),
  'NAVIGATION_TIMEOUT',
);

describe('CrawlResultBatchProducer', () => {
  let resultQueue: CrawlResultQueue;
  let requestQueue: CrawlRequestQueue;

  beforeEach(() => {
    vi.useFakeTimers();
    vi.spyOn(Logger.prototype, 'error').mockReturnValue(undefined);
    resultQueue = { sendMessages: vi.fn<CrawlResultQueue['sendMessages']>().mockResolvedValue(undefined) };
    requestQueue = {
      receiveMessages: vi.fn<CrawlRequestQueue['receiveMessages']>().mockResolvedValue([]),
      deleteMessages: vi.fn<CrawlRequestQueue['deleteMessages']>().mockResolvedValue(undefined),
    };
  });

  afterEach(() => {
    vi.useRealTimers();
  });

  it('배치 크기만큼 모이면 기다리지 않고 한 번에 발행한 뒤 한 번에 완료 처리함', async () => {
    // given
    const producer = new CrawlResultBatchProducer(requestQueue, resultQueue);

    // when
    for (let index = 0; index < Policy.QUEUE_BATCH_SIZE; index++) {
      producer.add(`receipt-${String(index)}`, result);
    }
    await vi.waitFor(() => {
      expect(requestQueue.deleteMessages).toHaveBeenCalled();
    });

    // then
    expect(resultQueue.sendMessages).toHaveBeenCalledTimes(1);
    expect(vi.mocked(resultQueue.sendMessages).mock.calls[0]?.[0]).toHaveLength(Policy.QUEUE_BATCH_SIZE);
    expect(vi.mocked(requestQueue.deleteMessages).mock.calls[0]?.[0]).toHaveLength(Policy.QUEUE_BATCH_SIZE);
  });

  it('배치 크기에 못 미쳐도 대기 시간이 지나면 모인 만큼 발행함', async () => {
    // given
    const producer = new CrawlResultBatchProducer(requestQueue, resultQueue);
    producer.add('receipt-1', result);

    // when
    await vi.advanceTimersByTimeAsync(Policy.RESULT_FLUSH_DELAY_MILLIS);

    // then
    expect(resultQueue.sendMessages).toHaveBeenCalledWith([result]);
    expect(requestQueue.deleteMessages).toHaveBeenCalledWith(['receipt-1']);
  });

  it('발행에 실패하면 요청을 완료 처리하지 않아 다시 전달받게 함', async () => {
    // given
    resultQueue.sendMessages = vi.fn<CrawlResultQueue['sendMessages']>().mockRejectedValue(new Error('결과 큐 장애'));
    const producer = new CrawlResultBatchProducer(requestQueue, resultQueue);
    producer.add('receipt-1', result);

    // when
    await producer.close();

    // then
    expect(requestQueue.deleteMessages).not.toHaveBeenCalled();
  });

  it('종료할 때 대기 시간 전이라도 남은 결과를 모두 발행함', async () => {
    // given
    const producer = new CrawlResultBatchProducer(requestQueue, resultQueue);
    producer.add('receipt-1', result);

    // when
    await producer.close();

    // then
    expect(resultQueue.sendMessages).toHaveBeenCalledWith([result]);
    expect(requestQueue.deleteMessages).toHaveBeenCalledWith(['receipt-1']);
  });
});
