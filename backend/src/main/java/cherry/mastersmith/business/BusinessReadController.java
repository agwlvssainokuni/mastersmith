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
import cherry.mastersmith.common.web.JsonBody;
import java.util.Map;
import org.springframework.http.MediaType;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.JsonNode;

/** 業務データの読み取りの API（ログインだけ。名前と値は本文で運ぶ）。 */
@RestController
public class BusinessReadController {

    private final BusinessReadService service;
    private final ReferenceService references;

    public BusinessReadController(BusinessReadService service, ReferenceService references) {
        this.service = service;
        this.references = references;
    }

    @PostMapping(path = "/api/tables/definition", consumes = MediaType.APPLICATION_JSON_VALUE)
    public Map<String, Object> definition(@AuthenticationPrincipal AuthenticatedUser me, @RequestBody JsonNode body) {
        return service.definition(me.userId(), JsonBody.of(body).node(), references);
    }

    @PostMapping(path = "/api/tables/rows/search", consumes = MediaType.APPLICATION_JSON_VALUE)
    public Map<String, Object> search(@AuthenticationPrincipal AuthenticatedUser me, @RequestBody JsonNode body) {
        return service.search(me.userId(), JsonBody.of(body).node());
    }

    @PostMapping(path = "/api/tables/reference/rows", consumes = MediaType.APPLICATION_JSON_VALUE)
    public Map<String, Object> referenceRows(
            @AuthenticationPrincipal AuthenticatedUser me, @RequestBody JsonNode body) {
        return references.rows(me.userId(), JsonBody.of(body).node());
    }

    @PostMapping(path = "/api/tables/rows/get", consumes = MediaType.APPLICATION_JSON_VALUE)
    public Map<String, Object> get(@AuthenticationPrincipal AuthenticatedUser me, @RequestBody JsonNode body) {
        return service.get(me.userId(), JsonBody.of(body).node());
    }
}
