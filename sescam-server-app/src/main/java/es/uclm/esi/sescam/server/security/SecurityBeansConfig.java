package es.uclm.esi.sescam.server.security;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;

import com.sescam.radiodiagnostics.server.security.AccessControlWiringConfig;
import com.sescam.radiodiagnostics.server.security.SecurityAuditWiringConfig;

import es.uclm.esi.sescam.security.api.AuditService;
import es.uclm.esi.sescam.security.api.RoleAdministrationService;
import es.uclm.esi.sescam.security.internal.RoleAdministrationServiceImpl;
import es.uclm.esi.sescam.security.internal.RoleRepository;
import es.uclm.esi.sescam.security.internal.SensitiveAssignmentPolicy;
import es.uclm.esi.sescam.security.internal.UserRepository;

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
