package com.sescam.radiodiagnostics.server.security;

import com.sescam.radiodiagnostics.common.security.AccessControlService;
import com.sescam.radiodiagnostics.security.internal.StandardRoleCatalog;
import com.sescam.radiodiagnostics.security.service.RoleBasedAccessControlService;

import com.sescam.radiodiagnostics.security.internal.InMemoryRoleRepository;
import com.sescam.radiodiagnostics.security.internal.InMemoryUserRepository;
import com.sescam.radiodiagnostics.security.internal.RoleRepository;
import com.sescam.radiodiagnostics.security.internal.UserRepository;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * C1 decides every role check of the server (ADR-020, #181, #182, #184). The {@link AccessControlService} bean looks
 * the actor up in the C1 user repository and never trusts the role sent by the client. The repositories start with
 * the standard roles and with the accounts in {@code sescam.security.users} ({@code id:ROLE[|ROLE], ...}) until SSO
 * login exists. Persistence is in memory until the database decision exists. Also imported by the UC-ADM-02
 * {@code SecurityBeansConfig}, so role changes and role checks share the same users.
 */
@Configuration(proxyBeanMethods = false)
public class AccessControlWiringConfig {

    /**
     * Accounts of the server itself, used when one module calls another on its own (no person behind the call):
     * booking eligibility and patient contacts read C6, the order gateway reads C5 bookings, notifications and
     * surveys read C2 parameters. Always loaded, whatever {@code sescam.security.users} says.
     */
    static final String SERVICE_ACCOUNTS = "admissions-system:ADMISSIONS_STAFF,orders-system:ADMISSIONS_STAFF,"
            + "communication-system:ADMISSIONS_STAFF|ADMINISTRATOR";

    @Bean
    public RoleRepository roleRepository() {
        InMemoryRoleRepository roles = new InMemoryRoleRepository();
        StandardRoleCatalog.loadRoles(roles);
        return roles;
    }

    @Bean
    public UserRepository userRepository(RoleRepository roles, @Value("${sescam.security.users:}") String users) {
        InMemoryUserRepository repository = new InMemoryUserRepository();
        StandardRoleCatalog.loadUsers(SERVICE_ACCOUNTS, roles, repository);
        StandardRoleCatalog.loadUsers(users, roles, repository);
        return repository;
    }

    @Bean
    public AccessControlService accessControlService(UserRepository users) {
        return new RoleBasedAccessControlService(users);
    }
}
