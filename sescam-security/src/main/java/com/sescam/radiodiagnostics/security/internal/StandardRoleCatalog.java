package com.sescam.radiodiagnostics.security.internal;

import com.sescam.radiodiagnostics.common.security.StandardRoles;
import com.sescam.radiodiagnostics.security.service.RoleBasedAccessControlService;

import es.uclm.esi.sescam.security.internal.InMemoryRoleRepository;
import es.uclm.esi.sescam.security.internal.Permission;
import es.uclm.esi.sescam.security.internal.Role;
import es.uclm.esi.sescam.security.internal.RoleRepository;
import es.uclm.esi.sescam.security.internal.User;
import es.uclm.esi.sescam.security.internal.UserRepository;

import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Loads the initial content of C1 (ADR-020): the {@link StandardRoles} with their permissions, and the user accounts
 * listed in configuration. There is no login yet (SSO, UC-ADM-04), so these accounts are the actors the server
 * accepts.
 */
public final class StandardRoleCatalog {

    private StandardRoleCatalog() {
    }

    /** Adds every standard role to the repository. */
    public static void loadRoles(InMemoryRoleRepository roles) {
        for (String name : StandardRoles.names()) {
            Set<Permission> permissions = StandardRoles.permissionsOf(name).stream()
                    .map(p -> new Permission(p.name()))
                    .collect(Collectors.toSet());
            roles.add(new Role(name, permissions));
        }
    }

    /**
     * Parses {@code "actorId:ROLE[|ROLE...], ..."} into user id and role names. Blank entries are ignored.
     *
     * @throws IllegalArgumentException if an entry has no id or no role
     */
    public static Map<String, Set<String>> parseUsers(String spec) {
        Map<String, Set<String>> result = new LinkedHashMap<>();
        if (spec == null || spec.isBlank()) {
            return result;
        }
        for (String entry : spec.split(",")) {
            if (entry.isBlank()) {
                continue;
            }
            String[] parts = entry.split(":", 2);
            if (parts.length != 2 || parts[0].isBlank() || parts[1].isBlank()) {
                throw new IllegalArgumentException("User entry must be 'id:ROLE', got '" + entry.trim() + "'");
            }
            Set<String> roleNames = new LinkedHashSet<>();
            for (String role : parts[1].split("\\|")) {
                if (!role.isBlank()) {
                    roleNames.add(StandardRoles.normalize(role));
                }
            }
            result.computeIfAbsent(parts[0].trim(), id -> new LinkedHashSet<>()).addAll(roleNames);
        }
        return result;
    }

    /**
     * Saves one active user per entry of {@code spec}, with roles taken from {@code roles}.
     *
     * @throws IllegalArgumentException if an entry names a role that does not exist
     */
    public static void loadUsers(String spec, RoleRepository roles, UserRepository users) {
        parseUsers(spec).forEach((id, roleNames) -> {
            Set<Role> held = roleNames.stream()
                    .map(name -> roles.findByName(name)
                            .orElseThrow(() -> new IllegalArgumentException("Unknown role '" + name + "' for " + id)))
                    .collect(Collectors.toSet());
            users.save(new User(id, RoleBasedAccessControlService.ACTIVE, held));
        });
    }
}
