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
package cherry.mastersmith.permission;

import cherry.mastersmith.common.error.ApiException;
import cherry.mastersmith.common.error.FieldViolation;
import cherry.mastersmith.common.i18n.AcceptLanguageResolver;
import cherry.mastersmith.common.security.AuthenticatedUser;
import cherry.mastersmith.common.web.JsonBody;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.JsonNode;

/** 権限の設定・作業ロール・自分の権限・業務のメニューの API（ROLE-040〜083）。 */
@RestController
public class PermissionController {

    private final PermissionTreeService trees;
    private final PermissionSaveService saves;
    private final WorkRoleService workRoles;
    private final NavigationService navigation;

    public PermissionController(
            PermissionTreeService trees,
            PermissionSaveService saves,
            WorkRoleService workRoles,
            NavigationService navigation) {
        this.trees = trees;
        this.saves = saves;
        this.workRoles = workRoles;
        this.navigation = navigation;
    }

    private static String required(String value, String field) {
        if (value == null || value.isEmpty()) {
            throw ApiException.validation(field, FieldViolation.REQUIRED);
        }
        return value;
    }

    @GetMapping("/api/admin/roles/{roleId}/permissions/schemas")
    public PermissionTreeService.PermissionNodes adminSchemas(
            @PathVariable long roleId,
            @RequestHeader(name = HttpHeaders.ACCEPT_LANGUAGE, required = false) String lang) {
        return trees.adminTree(roleId, null, null, AcceptLanguageResolver.resolve(lang));
    }

    @GetMapping("/api/admin/roles/{roleId}/permissions/tables")
    public PermissionTreeService.PermissionNodes adminTables(
            @PathVariable long roleId,
            @RequestParam(name = "schema", required = false) String schema,
            @RequestHeader(name = HttpHeaders.ACCEPT_LANGUAGE, required = false) String lang) {
        required(schema, "schema");
        return trees.adminTree(roleId, schema, null, AcceptLanguageResolver.resolve(lang));
    }

    @GetMapping("/api/admin/roles/{roleId}/permissions/columns")
    public PermissionTreeService.PermissionNodes adminColumns(
            @PathVariable long roleId,
            @RequestParam(name = "schema", required = false) String schema,
            @RequestParam(name = "table", required = false) String table,
            @RequestHeader(name = HttpHeaders.ACCEPT_LANGUAGE, required = false) String lang) {
        required(schema, "schema");
        required(table, "table");
        return trees.adminTree(roleId, schema, table, AcceptLanguageResolver.resolve(lang));
    }

    @PutMapping(path = "/api/admin/roles/{roleId}/permissions", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<Void> save(
            @AuthenticationPrincipal AuthenticatedUser me, @PathVariable long roleId, @RequestBody JsonNode request) {
        saves.save(
                me.userId(),
                roleId,
                PermissionSaveService.parseSave(JsonBody.of(request).node()));
        return ResponseEntity.noContent().build();
    }

    @PostMapping(path = "/api/admin/roles/{roleId}/permissions/clear", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<Void> clear(
            @AuthenticationPrincipal AuthenticatedUser me, @PathVariable long roleId, @RequestBody JsonNode request) {
        saves.clear(me.userId(), roleId, saves.parseClear(JsonBody.of(request).node()));
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/api/me/work-role")
    public WorkRoleService.WorkRole workRole(@AuthenticationPrincipal AuthenticatedUser me) {
        return workRoles.get(me.userId());
    }

    @PutMapping(path = "/api/me/work-role", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<Void> switchWorkRole(
            @AuthenticationPrincipal AuthenticatedUser me, @RequestBody JsonNode request) {
        Long roleId = JsonBody.of(request).longField("roleId");
        if (roleId == null) {
            throw ApiException.validation("roleId", FieldViolation.REQUIRED);
        }
        workRoles.switchTo(me.userId(), roleId);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/api/me/permissions/schemas")
    public PermissionTreeService.MyPermissionNodes mySchemas(
            @AuthenticationPrincipal AuthenticatedUser me,
            @RequestHeader(name = HttpHeaders.ACCEPT_LANGUAGE, required = false) String lang) {
        return trees.myTree(me.userId(), null, null, AcceptLanguageResolver.resolve(lang));
    }

    @GetMapping("/api/me/permissions/tables")
    public PermissionTreeService.MyPermissionNodes myTables(
            @AuthenticationPrincipal AuthenticatedUser me,
            @RequestParam(name = "schema", required = false) String schema,
            @RequestHeader(name = HttpHeaders.ACCEPT_LANGUAGE, required = false) String lang) {
        required(schema, "schema");
        return trees.myTree(me.userId(), schema, null, AcceptLanguageResolver.resolve(lang));
    }

    @GetMapping("/api/me/permissions/columns")
    public PermissionTreeService.MyPermissionNodes myColumns(
            @AuthenticationPrincipal AuthenticatedUser me,
            @RequestParam(name = "schema", required = false) String schema,
            @RequestParam(name = "table", required = false) String table,
            @RequestHeader(name = HttpHeaders.ACCEPT_LANGUAGE, required = false) String lang) {
        required(schema, "schema");
        required(table, "table");
        return trees.myTree(me.userId(), schema, table, AcceptLanguageResolver.resolve(lang));
    }

    @GetMapping("/api/me/navigation")
    public NavigationService.Navigation navigation(@AuthenticationPrincipal AuthenticatedUser me) {
        return navigation.navigation(me.userId());
    }
}
