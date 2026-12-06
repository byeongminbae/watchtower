const GET_PREFIX = /^get[A-Z0-9]/;
const FIND_PREFIX = /^find[A-Z0-9]/;
const NULLABLE_LIKE_TYPE_NAMES = new Set([
  'Array',
  'ReadonlyArray',
  'Map',
  'ReadonlyMap',
  'Set',
  'ReadonlySet',
  'Record',
  'Iterable',
  'AsyncIterable',
  'Generator',
  'AsyncGenerator',
]);

function toTypeName(type) {
  return type.type === 'TSTypeReference' && type.typeName.type === 'Identifier' ? type.typeName.name : null;
}

function unwrapPromise(type) {
  const typeArguments = type.typeArguments ?? type.typeParameters;
  if (toTypeName(type) === 'Promise' && typeArguments?.params.length === 1) {
    return typeArguments.params[0];
  }
  return type;
}

function isNullable(type) {
  const members = type.type === 'TSUnionType' ? type.types : [type];
  return members.some((member) => member.type === 'TSNullKeyword' || member.type === 'TSUndefinedKeyword');
}

function isNullableLike(type) {
  const isReadonlyArray = type.type === 'TSTypeOperator' && type.operator === 'readonly';
  return (
    ['TSArrayType', 'TSTupleType'].includes(type.type) ||
    isReadonlyArray ||
    NULLABLE_LIKE_TYPE_NAMES.has(toTypeName(type))
  );
}

function toNamedFunction(node) {
  if (node.type === 'MethodDefinition' || node.type === 'TSAbstractMethodDefinition') {
    return { name: node.key.name, returnType: node.value.returnType, isOverride: node.override === true };
  }
  if (node.type === 'TSMethodSignature') {
    return { name: node.key.name, returnType: node.returnType, isOverride: false };
  }
  if (node.type === 'FunctionDeclaration' || node.type === 'TSDeclareFunction') {
    return { name: node.id?.name, returnType: node.returnType, isOverride: false };
  }
  const isFunction = ['ArrowFunctionExpression', 'FunctionExpression'].includes(node.init?.type);
  if (node.type === 'VariableDeclarator' && isFunction && node.id.type === 'Identifier') {
    return { name: node.id.name, returnType: node.init.returnType, isOverride: false };
  }
  return null;
}

export default {
  meta: {
    type: 'suggestion',
    docs: { description: 'null 을 돌려주는 조회는 find 로, 없으면 예외를 던지는 조회는 get 으로 시작함' },
    messages: {
      nullableGet: 'get 함수가 null 이나 undefined 를 돌려줌. 없으면 예외를 던지거나 find 로 이름을 바꿔야 함',
      nonNullableFind:
        'find 함수가 null 이나 undefined 를 돌려주지 않음. 없으면 null 을 돌려주거나 get 으로 이름을 바꿔야 함',
    },
    schema: [],
  },
  create(context) {
    function checkNamedFunction(node) {
      const namedFunction = toNamedFunction(node);
      if (!namedFunction?.name || !namedFunction.returnType || namedFunction.isOverride) {
        return;
      }

      const returnType = unwrapPromise(namedFunction.returnType.typeAnnotation);
      if (GET_PREFIX.test(namedFunction.name) && isNullable(returnType)) {
        context.report({ node, messageId: 'nullableGet' });
      }
      if (FIND_PREFIX.test(namedFunction.name) && !isNullable(returnType) && !isNullableLike(returnType)) {
        context.report({ node, messageId: 'nonNullableFind' });
      }
    }

    return {
      MethodDefinition: checkNamedFunction,
      TSAbstractMethodDefinition: checkNamedFunction,
      TSMethodSignature: checkNamedFunction,
      FunctionDeclaration: checkNamedFunction,
      TSDeclareFunction: checkNamedFunction,
      VariableDeclarator: checkNamedFunction,
    };
  },
};
