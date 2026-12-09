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

package cherry.mastersmith.roletransfer;

import cherry.mastersmith.permission.Setting;
import cherry.mastersmith.permission.Target;
import java.util.List;
import java.util.Map;

/**
 * 読み込んだ受け渡しの YAML。
 *
 * @param roles ファイルのロール（書いた順）
 */
public record TransferFile(List<FileRole> roles) {

    /** ファイルのロール（名前は ROLE-004 の 1 で整えた値）。 */
    public record FileRole(String name, String key, Map<Target, Setting> settings) {}

    /** 中身の誤り（ROLE-092）。 */
    public record Error(String reason, Integer line, Integer column, String path) {}
}
