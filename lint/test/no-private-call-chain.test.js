import { RuleTester } from 'eslint';
import tsParser from '@typescript-eslint/parser';
import rule from '../rules/no-private-call-chain.js';

const ruleTester = new RuleTester({ languageOptions: { parser: tsParser } });

ruleTester.run('no-private-call-chain', rule, {
  valid: [
    'class Flow {\nrun() {\nthis.second(this.first());\n}\nprivate first() {\nreturn 1;\n}\nprivate second(value: number) {\n}\n}',
    'class Node {\nprivate depth(): number {\nreturn 1 + this.depth();\n}\nprivate other(node: Node) {\nnode.depth();\n}\n}',
    'export function run() {\nsecond(first());\n}\nfunction first() {\nreturn 1;\n}\nfunction second(value: number) {\n}',
    'function first() {\nreturn first();\n}',
    'export function first() {\nsecond();\n}\nfunction second() {\n}',
    'function first() {\nsecond();\n}\nfunction second() {\n}\nexport { first };',
    'function first() {\nsecond();\n}\nfunction second() {\n}\nexport default first;',
    'function Panel() {\nreturn label();\n}\nfunction label() {\nreturn "";\n}',
  ],
  invalid: [
    {
      code: 'class Flow {\nprivate first() {\nthis.second();\n}\nprivate second() {\n}\n}',
      errors: [{ messageId: 'privateCallChain', data: { caller: 'first', callee: 'second' } }],
    },
    {
      code: 'class Flow {\n#first() {\nthis.#second();\n}\n#second() {\n}\n}',
      errors: [{ messageId: 'privateCallChain', data: { caller: '#first', callee: '#second' } }],
    },
    {
      code: 'function first() {\nsecond();\n}\nconst second = () => {\n};',
      errors: [{ messageId: 'privateCallChain', data: { caller: 'first', callee: 'second' } }],
    },
    {
      code: 'function first(value = second()) {\nreturn value;\n}\nfunction second() {\nreturn 1;\n}',
      errors: [{ messageId: 'privateCallChain', data: { caller: 'first', callee: 'second' } }],
    },
  ],
});
