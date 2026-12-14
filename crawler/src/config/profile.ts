import { common } from './profile/common.js';
import { dev } from './profile/dev.js';
import { local } from './profile/local.js';
import { prod } from './profile/prod.js';

const ENVIRONMENT_CONFIGS = new Map([
  ['dev', dev],
  ['prod', prod],
  ['local', local],
]);

export type RuntimeConfig = ReturnType<typeof loadRuntimeConfig>;

export function loadRuntimeConfig(env: NodeJS.ProcessEnv) {
  const runModeName = env.CRAWLER_RUN_MODE ?? '';
  const environmentConfig = ENVIRONMENT_CONFIGS.get(runModeName);
  if (environmentConfig === undefined) {
    throw new Error(`CRAWLER_RUN_MODE 는 ${[...ENVIRONMENT_CONFIGS.keys()].join(', ')} 중 하나여야 함`);
  }
  return { ...common, ...environmentConfig, runModeName };
}
