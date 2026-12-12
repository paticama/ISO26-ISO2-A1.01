package com.sescam.radiodiagnostics.security.service;

import com.sescam.radiodiagnostics.common.security.AccessControlService;
import com.sescam.radiodiagnostics.common.security.Permission;
import com.sescam.radiodiagnostics.common.security.StandardRoles;

import es.uclm.esi.sescam.security.internal.User;
import es.uclm.esi.sescam.security.internal.UserRepository;

import java.util.Objects;

/**
 * C1 decides every role check of the system (ADR-020, #181, #182, #184). An actor is permitted when it is an
 * active user stored in C1, it holds the role it claims (exact name) and that stored role grants the permission.
 * The role the client sends is never trusted on its own: a user who claims a role it does not hold is refused.
 */
public class RoleBasedAccessControlService implements AccessControlService {

    /** Account status of users that may act. */
    public static final String ACTIVE = "ACTIVE";

    private final UserRepository users;

    public RoleBasedAccessControlService(UserRepository users) {
        this.users = Objects.requireNonNull(users, "users");
    }

    @Override
    public boolean isPermitted(String actorId, String role, Permission permission) {
        if (actorId == null || role == null || permission == null) {
            return false;
        }
        String claimed = StandardRoles.normalize(role);
        es.uclm.esi.sescam.security.internal.Permission wanted =
                new es.uclm.esi.sescam.security.internal.Permission(permission.name());
        return users.findById(actorId)
                .filter(user -> ACTIVE.equals(user.accountStatus()))
                .map(User::roles)
                .stream()
                .flatMap(java.util.Set::stream)
                .anyMatch(held -> held.name().equals(claimed) && held.permissions().contains(wanted));
    }
}
