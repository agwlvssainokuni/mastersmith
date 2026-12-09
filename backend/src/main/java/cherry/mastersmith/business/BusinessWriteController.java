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
package cherry.mastersmith.business;

import cherry.mastersmith.common.security.AuthenticatedUser;
import cherry.mastersmith.common.web.AppPaths;
import cherry.mastersmith.common.web.JsonBody;
import jakarta.servlet.http.HttpServletRequest;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.JsonNode;

/** 業務データの作成・更新・削除の API（ログインだけ）。 */
@RestController
public class BusinessWriteController {

    private final BusinessWriteService service;

    public BusinessWriteController(BusinessWriteService service) {
        this.service = service;
    }

    @PostMapping(path = "/api/tables/rows", consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public Map<String, Object> create(
            @AuthenticationPrincipal AuthenticatedUser me, @RequestBody JsonNode body, HttpServletRequest request) {
        return service.create(me.userId(), JsonBody.of(body).node(), AppPaths.pathWithinApplication(request));
    }

    @PatchMapping(path = "/api/tables/rows", consumes = MediaType.APPLICATION_JSON_VALUE)
    public Map<String, Object> update(
            @AuthenticationPrincipal AuthenticatedUser me, @RequestBody JsonNode body, HttpServletRequest request) {
        return service.update(me.userId(), JsonBody.of(body).node(), AppPaths.pathWithinApplication(request));
    }

    @PostMapping(path = "/api/tables/rows/delete", consumes = MediaType.APPLICATION_JSON_VALUE)
    public Map<String, Object> delete(
            @AuthenticationPrincipal AuthenticatedUser me, @RequestBody JsonNode body, HttpServletRequest request) {
        return service.delete(me.userId(), JsonBody.of(body).node(), AppPaths.pathWithinApplication(request));
    }
}
