import { defineConfig, globalIgnores } from "eslint/config";
import nextVitals from "eslint-config-next/core-web-vitals";
import nextTs from "eslint-config-next/typescript";
import prettier from "eslint-config-prettier/flat";
import jestDom from "eslint-plugin-jest-dom";
import testingLibrary from "eslint-plugin-testing-library";
import vitest from "@vitest/eslint-plugin";
import tseslint from "typescript-eslint";
import watchtower from "../lint/index.js";
import unicorn from "eslint-plugin-unicorn";

const UNIT_TEST_FILES = ["**/*.test.{ts,tsx}"];
const NEXT_DEFAULT_EXPORT_FILES = [
  "src/app/**/{page,layout,loading,error,not-found,template,default,global-error,forbidden,unauthorized}.tsx",
  "*.config.{ts,mjs}",
];
const BROWSER_REQUEST_MESSAGE = "브라우저 요청은 apiClient 로 /bff/ 경로에만 보냄";
const BACKEND_CLIENT_IMPORT = {
  name: "ky",
  message: "백엔드 직접 호출은 프론트 서버(src/lib/server, src/app/bff)에서만 함",
};
const PARENT_FOLDER_IMPORT = { group: ["../*"], message: "상위 폴더는 @/ 경로로 가져옴" };

export default defineConfig([
  ...nextVitals,
  ...nextTs,
  tseslint.configs.strictTypeChecked,
  tseslint.configs.stylisticTypeChecked,
  {
    languageOptions: {
      parserOptions: { projectService: true, tsconfigRootDir: import.meta.dirname },
    },
    linterOptions: { noInlineConfig: true, reportUnusedDisableDirectives: "error" },
    plugins: { watchtower, unicorn },
    rules: {
      "@typescript-eslint/prefer-nullish-coalescing": ["error", { ignorePrimitives: { string: true } }],
      "import/no-default-export": "error",
      "no-restricted-globals": [
        "error",
        { name: "fetch", message: BROWSER_REQUEST_MESSAGE },
        { name: "XMLHttpRequest", message: BROWSER_REQUEST_MESSAGE },
        { name: "EventSource", message: BROWSER_REQUEST_MESSAGE },
        { name: "WebSocket", message: BROWSER_REQUEST_MESSAGE },
      ],
      "no-restricted-properties": [
        "error",
        { object: "window", property: "fetch", message: BROWSER_REQUEST_MESSAGE },
        { object: "globalThis", property: "fetch", message: BROWSER_REQUEST_MESSAGE },
      ],
      "no-restricted-imports": ["error", BACKEND_CLIENT_IMPORT],
      "unicorn/filename-case": ["error", { case: "kebabCase", ignore: [String.raw`^\[.+\]$`] }],
      "import/no-restricted-paths": [
        "error",
        {
          zones: [
            {
              target: ["./src/lib", "./src/hooks", "./src/types"],
              from: ["./src/components", "./src/app"],
              message: "lib, hooks, types 는 화면 계층(components, app)을 가져오지 않음",
            },
            { target: "./src/components", from: "./src/app", message: "컴포넌트는 라우트(app)를 가져오지 않음" },
            {
              target: "./src/components/ui",
              from: ["./src/components", "./src/lib/api"],
              except: ["./ui"],
              message: "shadcn ui 는 기능 컴포넌트와 API 를 가져오지 않음",
            },
            {
              target: ["./src/components/common", "./src/components/layout"],
              from: ["./src/components/tower", "./src/components/home"],
              message: "공용 컴포넌트는 기능 컴포넌트를 가져오지 않음",
            },
            {
              target: ["./src/components", "./src/hooks", "./src/types", "./src/lib/!(server)/**", "./src/lib/*"],
              from: "./src/lib/server",
              message: "서버 전용 모듈은 app 과 proxy 에서만 가져옴",
            },
          ],
        },
      ],
      "watchtower/get-find-nullability": "error",
      "watchtower/no-private-call-chain": "error",
      "watchtower/test-section-comments": "error",
    },
  },
  {
    files: ["src/**"],
    rules: { "no-restricted-imports": ["error", { paths: [BACKEND_CLIENT_IMPORT], patterns: [PARENT_FOLDER_IMPORT] }] },
  },
  {
    files: ["src/hooks/use-api-data.ts"],
    rules: { "react-hooks/exhaustive-deps": "off" },
  },
  {
    files: ["src/lib/api/client.ts"],
    rules: { "no-restricted-globals": "off" },
  },
  {
    files: ["src/lib/server/**", "src/app/bff/**"],
    rules: { "no-restricted-imports": ["error", { patterns: [PARENT_FOLDER_IMPORT] }] },
  },
  {
    files: NEXT_DEFAULT_EXPORT_FILES,
    rules: { "import/no-default-export": "off" },
  },
  {
    files: UNIT_TEST_FILES,
    extends: [vitest.configs.recommended, testingLibrary.configs["flat/react"], jestDom.configs["flat/recommended"]],
    rules: { "@typescript-eslint/require-await": "off" },
  },
  {
    files: ["**/*.{js,mjs,cjs}"],
    extends: [tseslint.configs.disableTypeChecked],
  },
  prettier,
  globalIgnores([
    ".next/**",
    "out/**",
    "build/**",
    "playwright-report/**",
    "test-results/**",
    "coverage/**",
    "next-env.d.ts",
  ]),
]);
