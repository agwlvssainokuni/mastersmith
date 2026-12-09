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

package cherry.mastersmith.common.web;

import jakarta.servlet.http.HttpServletRequest;

/** アプリの中のパス（コンテキストパスを除いたもの）の区分の判定（PLT-003・SEC-005）。 */
public final class AppPaths {

    private AppPaths() {}

    /** 要求のアプリの中のパス（問い合わせを含まない。デコードしない）。 */
    public static String pathWithinApplication(HttpServletRequest request) {
        String uri = request.getRequestURI();
        String context = request.getContextPath();
        if (uri == null) {
            return "";
        }
        if (context != null && !context.isEmpty() && uri.startsWith(context)) {
            return uri.substring(context.length());
        }
        return uri;
    }

    /** {@code /api} と {@code /api/} の下。 */
    public static boolean isApi(String path) {
        return under(path, "/api");
    }

    /** {@code /actuator} と {@code /actuator/} の下。 */
    public static boolean isActuator(String path) {
        return under(path, "/actuator");
    }

    /** 管理者の領域（{@code /api/admin} と {@code /api/admin/} の下。大文字と小文字を区別する）。 */
    public static boolean isAdminArea(String path) {
        return under(path, "/api/admin");
    }

    /** {@code /assets/} の下。 */
    public static boolean isAssets(String path) {
        return path != null && path.startsWith("/assets/");
    }

    private static boolean under(String path, String prefix) {
        return path != null && (path.equals(prefix) || path.startsWith(prefix + "/"));
    }
}
