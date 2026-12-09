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

import cherry.mastersmith.role.RoleRepository;
import cherry.mastersmith.role.RoleRepository.HeldRole;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import org.springframework.stereotype.Component;

/** 利用者が持つロールと、有効な作業ロール（ROLE-050・ROLE-060）。要求ごとに内部DB から求める。 */
@Component
public class WorkRoleResolver {

    /** ロールの参照。 */
    public record RoleRef(long roleId, String name) {}

    /** 持つロールと有効な作業ロールと保存。 */
    public record Resolution(List<RoleRef> roles, RoleRef current, Long stored) {}

    private final RoleRepository roles;

    public WorkRoleResolver(RoleRepository roles) {
        this.roles = roles;
    }

    public Resolution resolve(long userId) {
        Map<Long, String> held = new TreeMap<>();
        for (HeldRole h : roles.rolesOfUser(userId)) {
            held.put(h.roleId(), h.roleName());
        }
        List<RoleRef> list = new ArrayList<>();
        held.forEach((id, name) -> list.add(new RoleRef(id, name)));
        Optional<Long> stored = roles.storedWorkRole(userId);
        RoleRef current = null;
        if (!list.isEmpty()) {
            current = stored.filter(held::containsKey)
                    .map(id -> new RoleRef(id, held.get(id)))
                    .orElse(list.getFirst());
        }
        return new Resolution(list, current, stored.orElse(null));
    }
}
