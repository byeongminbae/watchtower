import type { EnvironmentConfig } from '../environment-config.js';

export const prod: EnvironmentConfig = {
  concurrency: 2,
  requestQueueId: 'ocid1.queue.oc1.ap-osaka-1.amaaaaaaw36r47iasrufpfd2x7pvibd3ouxe3tocsfiht3znod4rxb4ap7hq',
  resultQueueId: 'ocid1.queue.oc1.ap-osaka-1.amaaaaaaw36r47iakszih55zlhcigegkju6bnyzawtb4iqdvgzamywqzrjja',
  bucketName: 'watchtower-snapshot-prod',
};
