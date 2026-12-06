const TEST_FUNCTION_NAMES = new Set(['it', 'test']);
const TEST_MODIFIERS = new Set([
  'concurrent',
  'each',
  'fail',
  'fails',
  'fixme',
  'only',
  'runIf',
  'sequential',
  'skip',
  'skipIf',
]);
const NEXT_SECTIONS = { start: ['given', 'when'], given: ['when'], when: ['then'], then: ['when'] };
const SECTION_COMMENT = /^\s*(given|when|then)(\s*(,|&|and)\s*(given|when|then))*\s*$/i;

function isTestFunction(callee) {
  if (callee.type === 'Identifier') {
    return TEST_FUNCTION_NAMES.has(callee.name);
  }
  if (callee.type === 'MemberExpression') {
    return TEST_MODIFIERS.has(callee.property.name) && isTestFunction(callee.object);
  }
  if (callee.type === 'CallExpression') {
    return isTestFunction(callee.callee);
  }
  return false;
}

function toSections(comment) {
  if (!SECTION_COMMENT.test(comment.value)) {
    return [];
  }
  return comment.value.toLowerCase().match(/given|when|then/g);
}

export default {
  meta: {
    type: 'suggestion',
    docs: {
      description:
        '테스트는 given, when, then 영역을 주석으로 순서대로 표기함. given 은 생략할 수 있고 when, then 은 이어서 반복할 수 있음',
    },
    messages: {
      missingSection: '테스트에 when, then 주석이 순서대로 있어야 함. 예: // given, // when, // then, // when & then',
    },
    schema: [],
  },
  create(context) {
    return {
      CallExpression(node) {
        const callback = node.arguments.find(
          (argument) => argument.type === 'ArrowFunctionExpression' || argument.type === 'FunctionExpression',
        );
        if (!callback || !isTestFunction(node.callee)) {
          return;
        }

        const [bodyStart, bodyEnd] = callback.body.range;
        const sections = context.sourceCode
          .getAllComments()
          .filter((comment) => comment.range[0] >= bodyStart && comment.range[1] <= bodyEnd)
          .flatMap(toSections);
        const distinctSections = sections.filter((section, index) => section !== sections[index - 1]);
        const isOrdered = distinctSections.every((section, index) =>
          NEXT_SECTIONS[distinctSections[index - 1] ?? 'start'].includes(section),
        );
        if (distinctSections.at(-1) !== 'then' || !isOrdered) {
          context.report({ node: node.callee, messageId: 'missingSection' });
        }
      },
    };
  },
};
