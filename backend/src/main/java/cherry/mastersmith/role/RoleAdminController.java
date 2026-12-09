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

package cherry.mastersmith.role;

import cherry.mastersmith.common.error.ApiException;
import cherry.mastersmith.common.error.FieldViolation;
import cherry.mastersmith.common.security.AuthenticatedUser;
import cherry.mastersmith.common.web.JsonBody;
import cherry.mastersmith.common.web.PageParam;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.JsonNode;

/** ロール・グループ・割り当ての管理の API（ROLE-010〜052）。管理者だけ。 */
@RestController
public class RoleAdminController {

    private final RoleService roles;
    private final GroupService groups;
    private final AssignmentService assignments;

    public RoleAdminController(RoleService roles, GroupService groups, AssignmentService assignments) {
        this.roles = roles;
        this.groups = groups;
        this.assignments = assignments;
    }

    /** 名前を読んで検証し、整えた値を返す。 */
    static String name(JsonNode request) {
        String raw = JsonBody.of(request).textField("name");
        String reason = NameRules.violation(raw);
        if (reason != null) {
            throw ApiException.validation("name", reason);
        }
        return NameRules.normalize(raw);
    }

    // ---- ロール

    @GetMapping("/api/admin/roles")
    public RoleService.RolePage listRoles(@RequestParam(name = "page", required = false) String page) {
        return roles.list(PageParam.parse(page));
    }

    @PostMapping(path = "/api/admin/roles", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<RoleService.RoleView> createRole(
            @AuthenticationPrincipal AuthenticatedUser me, @RequestBody JsonNode request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(roles.create(me.userId(), name(request)));
    }

    @GetMapping("/api/admin/roles/{roleId}")
    public RoleService.RoleView getRole(@PathVariable long roleId) {
        return roles.get(roleId);
    }

    @PutMapping(path = "/api/admin/roles/{roleId}", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<Void> renameRole(
            @AuthenticationPrincipal AuthenticatedUser me, @PathVariable long roleId, @RequestBody JsonNode request) {
        roles.rename(me.userId(), roleId, name(request));
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("/api/admin/roles/{roleId}")
    public ResponseEntity<Void> deleteRole(@AuthenticationPrincipal AuthenticatedUser me, @PathVariable long roleId) {
        roles.delete(me.userId(), roleId);
        return ResponseEntity.noContent().build();
    }

    // ---- 割り当て

    @GetMapping("/api/admin/roles/{roleId}/assignments")
    public AssignmentService.RoleAssignments getAssignments(@PathVariable long roleId) {
        return assignments.assignments(roleId);
    }

    @PostMapping(path = "/api/admin/roles/{roleId}/assignments", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<Void> assign(
            @AuthenticationPrincipal AuthenticatedUser me, @PathVariable long roleId, @RequestBody JsonNode request) {
        JsonBody body = JsonBody.of(request);
        Long userId = body.longField("userId");
        Long groupId = body.longField("groupId");
        if (userId == null && groupId == null) {
            throw ApiException.validation("userId", FieldViolation.REQUIRED);
        }
        if (userId != null && groupId != null) {
            throw ApiException.validation("groupId", FieldViolation.INVALID_VALUE);
        }
        if (userId != null) {
            assignments.assignUser(me.userId(), roleId, userId);
        } else {
            assignments.assignGroup(me.userId(), roleId, groupId);
        }
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("/api/admin/roles/{roleId}/assignments/users/{userId}")
    public ResponseEntity<Void> unassignUser(
            @AuthenticationPrincipal AuthenticatedUser me, @PathVariable long roleId, @PathVariable long userId) {
        assignments.unassignUser(me.userId(), roleId, userId);
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("/api/admin/roles/{roleId}/assignments/groups/{groupId}")
    public ResponseEntity<Void> unassignGroup(
            @AuthenticationPrincipal AuthenticatedUser me, @PathVariable long roleId, @PathVariable long groupId) {
        assignments.unassignGroup(me.userId(), roleId, groupId);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/api/admin/users/{userId}/roles")
    public List<AssignmentService.UserRole> userRoles(@PathVariable long userId) {
        return assignments.userRoles(userId);
    }

    // ---- グループ

    @GetMapping("/api/admin/groups")
    public GroupService.GroupPage listGroups(@RequestParam(name = "page", required = false) String page) {
        return groups.list(PageParam.parse(page));
    }

    @PostMapping(path = "/api/admin/groups", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<GroupService.GroupView> createGroup(
            @AuthenticationPrincipal AuthenticatedUser me, @RequestBody JsonNode request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(groups.create(me.userId(), name(request)));
    }

    @GetMapping("/api/admin/groups/{groupId}")
    public GroupService.GroupDetail getGroup(@PathVariable long groupId) {
        return groups.get(groupId);
    }

    @PutMapping(path = "/api/admin/groups/{groupId}", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<Void> renameGroup(
            @AuthenticationPrincipal AuthenticatedUser me, @PathVariable long groupId, @RequestBody JsonNode request) {
        groups.rename(me.userId(), groupId, name(request));
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("/api/admin/groups/{groupId}")
    public ResponseEntity<Void> deleteGroup(@AuthenticationPrincipal AuthenticatedUser me, @PathVariable long groupId) {
        groups.delete(me.userId(), groupId);
        return ResponseEntity.noContent().build();
    }

    @PostMapping(path = "/api/admin/groups/{groupId}/members", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<Void> addMember(
            @AuthenticationPrincipal AuthenticatedUser me, @PathVariable long groupId, @RequestBody JsonNode request) {
        Long userId = JsonBody.of(request).longField("userId");
        if (userId == null) {
            throw ApiException.validation("userId", FieldViolation.REQUIRED);
        }
        groups.addMember(me.userId(), groupId, userId);
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("/api/admin/groups/{groupId}/members/{userId}")
    public ResponseEntity<Void> removeMember(
            @AuthenticationPrincipal AuthenticatedUser me, @PathVariable long groupId, @PathVariable long userId) {
        groups.removeMember(me.userId(), groupId, userId);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/api/admin/groups/{groupId}/roles")
    public List<AssignmentService.RoleRef> groupRoles(@PathVariable long groupId) {
        return groups.roles(groupId);
    }
}
