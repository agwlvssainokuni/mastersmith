/*
 * Copyright 2026 agwlvssainokuni
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

// ESLint は React のフックの決まりだけを見る（ほかは oxlint。UI キットと同じ分け方）。
// 道具は lint/ に分けて入れてある（TypeScript 7 には typescript-eslint が使う JavaScript の API が無いため、TypeScript 6 とともに置く）
import { createRequire } from 'node:module'

const require = createRequire(new URL('./lint/package.json', import.meta.url))
const tsParser = require('@typescript-eslint/parser')
const reactHooks = require('eslint-plugin-react-hooks')

export default [
  {
    files: ['src/**/*.{ts,tsx}'],
    plugins: { 'react-hooks': reactHooks },
    languageOptions: {
      parser: tsParser,
      parserOptions: { ecmaVersion: 'latest', sourceType: 'module', ecmaFeatures: { jsx: true } },
    },
    // フックの決まり（呼ぶ場所・依存の配列）は誤りにする。React Compiler 向けの規則（effect の中の setState・
    // 描画の中の ref など）は、このアプリが Compiler を使わないため警告として見えるようにだけする
    rules: {
      ...Object.fromEntries(
        Object.keys(reactHooks.configs.recommended.rules).map((k) => [k, 'warn']),
      ),
      'react-hooks/rules-of-hooks': 'error',
      'react-hooks/exhaustive-deps': 'error',
    },
  },
]
