import { RuleTester } from 'eslint';
import tsParser from '@typescript-eslint/parser';
import rule from '../rules/get-find-nullability.js';

const ruleTester = new RuleTester({ languageOptions: { parser: tsParser } });

ruleTester.run('get-find-nullability', rule, {
  valid: [
    'function findMember(id: number): Member | null {\nreturn null;\n}',
    'function getMember(id: number): Member {\nreturn new Member();\n}',
    'async function findMember(id: number): Promise<Member | undefined> {\nreturn undefined;\n}',
    'function findMembers(): Member[] {\nreturn [];\n}',
    'function findMembers(): ReadonlyArray<Member> {\nreturn [];\n}',
    'function getaway(): string | null {\nreturn null;\n}',
    'class Repository {\noverride getName(): string | null {\nreturn null;\n}\n}',
    'function getMember(id: number) {\nreturn members[id];\n}',
  ],
  invalid: [
    {
      code: 'function getMember(id: number): Member | null {\nreturn null;\n}',
      errors: [{ messageId: 'nullableGet' }],
    },
    {
      code: 'const getMember = async (id: number): Promise<Member | undefined> => undefined;',
      errors: [{ messageId: 'nullableGet' }],
    },
    {
      code: 'interface Repository {\ngetMember(id: number): Member | null;\n}',
      errors: [{ messageId: 'nullableGet' }],
    },
    {
      code: 'class Repository {\nfindMember(id: number): Member {\nreturn new Member();\n}\n}',
      errors: [{ messageId: 'nonNullableFind' }],
    },
    {
      code: 'async function findMember(id: number): Promise<Member> {\nreturn new Member();\n}',
      errors: [{ messageId: 'nonNullableFind' }],
    },
  ],
});
