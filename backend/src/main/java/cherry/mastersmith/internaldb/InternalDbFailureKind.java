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

package cherry.mastersmith.internaldb;

/** 内部DB の起動の失敗の区分（PLT-031・IDB-038）。 */
public enum InternalDbFailureKind {
    EMPTY_URL,
    UNSUPPORTED_KIND,
    CONNECTION_FAILED,
    MIGRATION_FAILED,
    MIGRATION_VALIDATION_FAILED,
    UNKNOWN
}
