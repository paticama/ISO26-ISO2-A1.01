package com.sescam.radiodiagnostics.security.service;

import com.sescam.radiodiagnostics.common.security.Permission;
import com.sescam.radiodiagnostics.security.internal.StandardRoleCatalog;

import com.sescam.radiodiagnostics.security.internal.InMemoryRoleRepository;
import com.sescam.radiodiagnostics.security.internal.InMemoryUserRepository;
import com.sescam.radiodiagnostics.security.internal.User;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;

class RoleBasedAccessControlServiceTest {

    private InMemoryUserRepository users;
    private RoleBasedAccessControlService c1;

    @BeforeEach
    void setUp() {
        InMemoryRoleRepository roles = new InMemoryRoleRepository();
        StandardRoleCatalog.loadRoles(roles);
        users = new InMemoryUserRepository();
        StandardRoleCatalog.loadUsers("dr-1:PHYSICIAN,rad-1:RADIOLOGIST|PHYSICIAN,pat-1:PATIENT", roles, users);
        users.save(new User("dr-off", "SUSPENDED", Set.of(roles.findByName("PHYSICIAN").orElseThrow())));
        c1 = new RoleBasedAccessControlService(users);
    }

    @Test
    @DisplayName("An active user holding the claimed role is permitted what that role grants")
    void heldRoleGrantsItsPermissions() {
        assertThat(c1.canOrderProcedures("dr-1", "PHYSICIAN")).isTrue();
        assertThat(c1.canOrderProcedures("dr-1", " physician ")).isTrue();
        assertThat(c1.canManageOwnAppointments("pat-1", "PATIENT")).isTrue();
    }

    @Test
    @DisplayName("#181: a role the user does not hold is refused, even if that role would grant the permission")
    void claimedRoleNotHeldIsRefused() {
        assertThat(c1.canManageConfiguration("dr-1", "ADMINISTRATOR")).isFalse();
        assertThat(c1.canOrderProcedures("pat-1", "PHYSICIAN")).isFalse();
    }

    @Test
    @DisplayName("A held role that does not grant the permission is refused")
    void heldRoleWithoutPermissionIsRefused() {
        assertThat(c1.canManageBookings("dr-1", "PHYSICIAN")).isFalse();
    }

    @Test
    @DisplayName("A user with two roles acts with the one it claims")
    void actsWithClaimedRole() {
        assertThat(c1.canOrderProcedures("rad-1", "PHYSICIAN")).isTrue();
        assertThat(c1.canOrderProcedures("rad-1", "RADIOLOGIST")).isFalse();
        assertThat(c1.canAuthorDiagnosticReports("rad-1", "RADIOLOGIST")).isTrue();
    }

    @Test
    @DisplayName("Unknown and inactive users are refused")
    void unknownOrInactiveUsersAreRefused() {
        assertThat(c1.canOrderProcedures("nobody", "PHYSICIAN")).isFalse();
        assertThat(c1.canOrderProcedures("dr-off", "PHYSICIAN")).isFalse();
    }

    @Test
    @DisplayName("Null arguments are refused and a repository is required")
    void nullArguments() {
        assertThat(c1.isPermitted(null, "PHYSICIAN", Permission.ORDER_PROCEDURES)).isFalse();
        assertThat(c1.isPermitted("dr-1", null, Permission.ORDER_PROCEDURES)).isFalse();
        assertThat(c1.isPermitted("dr-1", "PHYSICIAN", null)).isFalse();
        assertThatNullPointerException().isThrownBy(() -> new RoleBasedAccessControlService(null));
    }
}
