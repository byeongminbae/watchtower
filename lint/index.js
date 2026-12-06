import getFindNullability from './rules/get-find-nullability.js';
import noPrivateCallChain from './rules/no-private-call-chain.js';
import testSectionComments from './rules/test-section-comments.js';

export default {
  meta: { name: 'watchtower' },
  rules: {
    'get-find-nullability': getFindNullability,
    'no-private-call-chain': noPrivateCallChain,
    'test-section-comments': testSectionComments,
  },
};
