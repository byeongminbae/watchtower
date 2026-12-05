import { RuleTester } from 'eslint';
import rule from '../rules/test-section-comments.js';

const ruleTester = new RuleTester();

ruleTester.run('test-section-comments', rule, {
  valid: [
    "it('works', () => {\n// given\nconst a = 1;\n// when\nconst b = a;\n// then\nexpect(b).toBe(1);\n});",
    "test('works', async () => {\n// when\nconst b = await run();\n// then\nexpect(b).toBe(1);\n});",
    "it('works', () => {\n// given\nconst a = 1;\n// when & then\nexpect(a).toBe(1);\n});",
    "it.each([1, 2])('works %i', (value) => {\n// when, then\nexpect(value).toBeTruthy();\n});",
    "test.describe('group', () => {\nconst value = 1;\n});",
    'test.beforeEach(async () => {\nawait setUp();\n});',
    "test.step('step', async () => {\nawait run();\n});",
    "it('works', () => {\n// given\nconst a = 1;\n// when\nconst b = a;\n// then\nexpect(b).toBe(1);\n// when\nconst c = b;\n// then\nexpect(c).toBe(1);\n});",
  ],
  invalid: [
    { code: "it('works', () => {\nexpect(1).toBe(1);\n});", errors: [{ messageId: 'missingSection' }] },
    { code: "it('works', () => expect(1).toBe(1));", errors: [{ messageId: 'missingSection' }] },
    {
      code: "it('works', () => {\n// given\nconst a = 1;\n// then\nexpect(a).toBe(1);\n});",
      errors: [{ messageId: 'missingSection' }],
    },
    {
      code: "it('works', () => {\n// then\nconst a = 1;\n// when\nexpect(a).toBe(1);\n});",
      errors: [{ messageId: 'missingSection' }],
    },
    {
      code: "it('works', () => {\n// when 값을 바꿈\nconst a = 1;\n// then\nexpect(a).toBe(1);\n});",
      errors: [{ messageId: 'missingSection' }],
    },
    { code: "test.only('works', () => {\nexpect(1).toBe(1);\n});", errors: [{ messageId: 'missingSection' }] },
    {
      code: "it('works', () => {\n// when\nconst a = 1;\n// then\nexpect(a).toBe(1);\n// given\nconst b = 2;\n});",
      errors: [{ messageId: 'missingSection' }],
    },
    {
      code: "it('works', () => {\n// when\nconst a = 1;\n// then\nexpect(a).toBe(1);\n// when\nrun();\n});",
      errors: [{ messageId: 'missingSection' }],
    },
  ],
});
