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

package cherry.mastersmith.invitation;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 招待の設定（USR-020）。値の検証は {@link InvitationSettings} で行う。
 *
 * @param validity 有効期限の長さ
 * @param retention 終わった招待を残す長さ
 * @param cleanupCron 定期の削除の時刻
 */
@ConfigurationProperties("mastersmith.invitation")
public record InvitationProperties(Duration validity, Duration retention, String cleanupCron) {}
