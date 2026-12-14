import type { EnvironmentConfig } from '../environment-config.js';

export const local: EnvironmentConfig = {
  concurrency: 1,
  requestQueueId: 'ocid1.queue.oc1.ap-osaka-1.amaaaaaaw36r47iayiwr7o4un42ywx3u2dlbhjc55ykl4neing3vpqbss7ya',
  resultQueueId: 'ocid1.queue.oc1.ap-osaka-1.amaaaaaaw36r47iae4shyzwkan7zjiwsgio2ezjbluws53x2kiejsflqxhkq',
  bucketName: 'watchtower-snapshot-local',
};
