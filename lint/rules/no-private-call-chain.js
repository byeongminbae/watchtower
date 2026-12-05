const COMPONENT_NAME = /^[A-Z]/;

function isPrivateMethod(member) {
  return (
    member.type === 'MethodDefinition' &&
    (member.accessibility === 'private' || member.key.type === 'PrivateIdentifier')
  );
}

function toMemberName(key) {
  return key.type === 'PrivateIdentifier' ? `#${key.name}` : key.name;
}

function toExportedNames(statement) {
  if (statement.type === 'ExportNamedDeclaration' && statement.source === null) {
    return statement.specifiers.map((specifier) => specifier.local.name);
  }
  if (statement.type === 'ExportDefaultDeclaration' && statement.declaration.type === 'Identifier') {
    return [statement.declaration.name];
  }
  return [];
}

function toModuleFunction(statement) {
  if (statement.type === 'FunctionDeclaration' && statement.id) {
    return { name: statement.id.name, node: statement };
  }
  const declarator =
    statement.type === 'VariableDeclaration' && statement.declarations.length === 1 ? statement.declarations[0] : null;
  const isFunction = ['ArrowFunctionExpression', 'FunctionExpression'].includes(declarator?.init?.type);
  if (isFunction && declarator.id.type === 'Identifier') {
    return { name: declarator.id.name, node: declarator.init };
  }
  return null;
}

function collectCalls(node, visitorKeys, calls = []) {
  if (node.type === 'CallExpression') {
    calls.push(node);
  }
  for (const key of visitorKeys[node.type] ?? []) {
    const children = [node[key]].flat().filter((child) => child && typeof child.type === 'string');
    children.forEach((child) => collectCalls(child, visitorKeys, calls));
  }
  return calls;
}

export default {
  meta: {
    type: 'suggestion',
    docs: {
      description:
        'private 함수는 다른 private 함수를 부르지 않음. 공개 함수에서 private 함수들을 조합함. JSX 로 그리는 React 컴포넌트는 공개 함수로 봄',
    },
    messages: {
      privateCallChain:
        'private 함수 {{caller}} 에서 private 함수 {{callee}} 를 부름. 두 함수를 부르는 쪽에서 차례로 조합해야 함',
    },
    schema: [],
  },
  create(context) {
    const { visitorKeys } = context.sourceCode;

    function reportCalls(callerName, callerNode, calleeNames, toCalleeName) {
      collectCalls(callerNode, visitorKeys)
        .map((call) => ({ call, calleeName: toCalleeName(call.callee) }))
        .filter(({ calleeName }) => calleeNames.has(calleeName) && calleeName !== callerName)
        .forEach(({ call, calleeName }) =>
          context.report({
            node: call,
            messageId: 'privateCallChain',
            data: { caller: callerName, callee: calleeName },
          }),
        );
    }

    return {
      ClassBody(classBody) {
        const privateMethods = classBody.body.filter(isPrivateMethod);
        const privateMethodNames = new Set(privateMethods.map((method) => toMemberName(method.key)));
        const toThisMemberName = (callee) =>
          callee.type === 'MemberExpression' && callee.object.type === 'ThisExpression'
            ? toMemberName(callee.property)
            : null;
        privateMethods.forEach((method) =>
          reportCalls(toMemberName(method.key), method.value, privateMethodNames, toThisMemberName),
        );
      },
      Program(program) {
        const exportedNames = new Set(program.body.flatMap(toExportedNames));
        const modulePrivateFunctions = program.body
          .map(toModuleFunction)
          .filter(
            (moduleFunction) =>
              moduleFunction !== null &&
              !exportedNames.has(moduleFunction.name) &&
              !COMPONENT_NAME.test(moduleFunction.name),
          );
        const modulePrivateFunctionNames = new Set(
          modulePrivateFunctions.map((privateFunction) => privateFunction.name),
        );
        const toIdentifierName = (callee) => (callee.type === 'Identifier' ? callee.name : null);
        modulePrivateFunctions.forEach((privateFunction) =>
          reportCalls(privateFunction.name, privateFunction.node, modulePrivateFunctionNames, toIdentifierName),
        );
      },
    };
  },
};
