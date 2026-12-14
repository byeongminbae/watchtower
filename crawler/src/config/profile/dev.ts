import type { EnvironmentConfig } from '../environment-config.js';

export const dev: EnvironmentConfig = {
  concurrency: 1,
  requestQueueId: 'ocid1.queue.oc1.ap-osaka-1.amaaaaaaw36r47iaur3pqw4olpn2yhkhhhjyjzqpf26asmegj7rbyuhful2a',
  resultQueueId: 'ocid1.queue.oc1.ap-osaka-1.amaaaaaaw36r47iaodfs4xklavbthpbpaamu5jta5ovojxbv2rvvit2ele4q',
  bucketName: 'watchtower-snapshot-dev',
};
