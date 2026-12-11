package com.sescam.radiodiagnostics.security.internal;

import com.sescam.radiodiagnostics.common.security.StandardRoles;

import es.uclm.esi.sescam.security.internal.InMemoryRoleRepository;
import es.uclm.esi.sescam.security.internal.InMemoryUserRepository;
import es.uclm.esi.sescam.security.internal.Permissions;
import es.uclm.esi.sescam.security.internal.Role;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

class StandardRoleCatalogTest {

    @Test
    @DisplayName("Loads every standard role; administrators keep the UC-ADM-02 permission")
    void loadsStandardRoles() {
        InMemoryRoleRepository roles = new InMemoryRoleRepository();
        StandardRoleCatalog.loadRoles(roles);

        for (String name : StandardRoles.names()) {
            assertThat(roles.findByName(name)).as(name).isPresent();
        }
        Role admin = roles.findByName("SYSTEM_ADMINISTRATOR").orElseThrow();
        assertThat(admin.permissions()).contains(Permissions.MANAGE_ROLES_AND_PERMISSIONS);
    }

    @Test
    @DisplayName("Parses 'id:ROLE|ROLE' entries, trimming and upper-casing, and skips blank entries")
    void parsesUsers() {
        Map<String, Set<String>> users = StandardRoleCatalog.parseUsers(" dr-1 : physician | radiologist ,, pat-1:PATIENT");

        assertThat(users).containsOnlyKeys("dr-1", "pat-1");
        assertThat(users.get("dr-1")).containsExactly("PHYSICIAN", "RADIOLOGIST");
        assertThat(StandardRoleCatalog.parseUsers(null)).isEmpty();
        assertThat(StandardRoleCatalog.parseUsers("  ")).isEmpty();
    }

    @Test
    @DisplayName("Entries without id or role are rejected")
    void rejectsBadEntries() {
        assertThatIllegalArgumentException().isThrownBy(() -> StandardRoleCatalog.parseUsers("dr-1"));
        assertThatIllegalArgumentException().isThrownBy(() -> StandardRoleCatalog.parseUsers(":PHYSICIAN"));
        assertThatIllegalArgumentException().isThrownBy(() -> StandardRoleCatalog.parseUsers("dr-1: "));
    }

    @Test
    @DisplayName("Saves active users with their roles and rejects unknown role names")
    void loadsUsers() {
        InMemoryRoleRepository roles = new InMemoryRoleRepository();
        StandardRoleCatalog.loadRoles(roles);
        InMemoryUserRepository users = new InMemoryUserRepository();

        StandardRoleCatalog.loadUsers("adm-1:ADMISSIONS_STAFF", roles, users);

        assertThat(users.findById("adm-1")).hasValueSatisfying(user -> {
            assertThat(user.accountStatus()).isEqualTo("ACTIVE");
            assertThat(user.roles()).extracting(Role::name).containsExactly("ADMISSIONS_STAFF");
        });
        assertThatIllegalArgumentException()
                .isThrownBy(() -> StandardRoleCatalog.loadUsers("x-1:RECEPTIONIST", roles, users))
                .withMessageContaining("RECEPTIONIST");
    }
}
