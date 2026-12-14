import { loadRuntimeConfig } from '../../src/config/profile.js';

describe('loadRuntimeConfig', () => {
  it('CRAWLER_RUN_MODE 가 없으면 실패함', () => {
    // given
    const env = {};

    // when
    const loading = () => loadRuntimeConfig(env);

    // then
    expect(loading).toThrow('CRAWLER_RUN_MODE');
  });

  it('없는 실행 모드를 지정하면 실패함', () => {
    // given
    const env = { CRAWLER_RUN_MODE: 'server' };

    // when
    const loading = () => loadRuntimeConfig(env);

    // then
    expect(loading).toThrow('CRAWLER_RUN_MODE');
  });

  it.each(['dev', 'prod', 'local'])('%s 실행 모드는 그 환경의 버킷만 씀', (runModeName) => {
    // given
    const env = { CRAWLER_RUN_MODE: runModeName };

    // when
    const config = loadRuntimeConfig(env);

    // then
    expect(config.bucketName).toBe(`watchtower-snapshot-${runModeName}`);
  });

  it('실행 모드마다 요청 큐와 결과 큐가 서로 겹치지 않음', () => {
    // given
    const runModeNames = ['dev', 'prod', 'local'];

    // when
    const queueIds = runModeNames.flatMap((runModeName) => {
      const { requestQueueId, resultQueueId } = loadRuntimeConfig({ CRAWLER_RUN_MODE: runModeName });
      return [requestQueueId, resultQueueId];
    });

    // then
    expect(new Set(queueIds).size).toBe(6);
  });
});
