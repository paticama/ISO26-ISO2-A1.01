package com.sescam.radiodiagnostics.server.security;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;

import com.sescam.radiodiagnostics.common.security.api.AuditService;
import com.sescam.radiodiagnostics.common.security.api.RoleAdministrationService;
import com.sescam.radiodiagnostics.security.internal.RoleAdministrationServiceImpl;
import com.sescam.radiodiagnostics.security.internal.RoleRepository;
import com.sescam.radiodiagnostics.security.internal.SensitiveAssignmentPolicy;
import com.sescam.radiodiagnostics.security.internal.UserRepository;

/**
 * Wires UC-ADM-02 of sescam-security (C1). Users and roles come from {@link AccessControlWiringConfig}, the same
 * repositories that decide every role check (ADR-020). Auditing uses the UC-ADM-03 audit trail
 * ({@link SecurityAuditWiringConfig}), so every role change can be searched in the audit and compliance area.
 */
@Configuration(proxyBeanMethods = false)
@Import({AccessControlWiringConfig.class, SecurityAuditWiringConfig.class})
public class SecurityBeansConfig {

    @Bean
    RoleAdministrationService roleAdministrationService(UserRepository users, RoleRepository roles,
                                                        AuditService audit) {
        return new RoleAdministrationServiceImpl(users, roles, audit, new SensitiveAssignmentPolicy());
    }
}
