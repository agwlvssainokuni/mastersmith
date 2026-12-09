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

/** E2E の環境（./gradlew e2eTest が渡す）。 */
export const baseURL = process.env.E2E_BASE_URL ?? 'http://localhost:18080'
export const adminEmail = process.env.E2E_ADMIN_EMAIL ?? 'e2e-admin@example.com'
export const adminPassword = process.env.E2E_ADMIN_PASSWORD ?? ''

/** 管理者でない利用者（準備で招待と登録をして作る）。 */
export const userEmail = 'e2e-user@example.com'
export const userPassword = () => process.env.E2E_USER_PASSWORD ?? ''
