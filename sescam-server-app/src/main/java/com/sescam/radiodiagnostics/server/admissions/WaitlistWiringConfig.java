package com.sescam.radiodiagnostics.server.admissions;

import com.sescam.radiodiagnostics.admissions.internal.DefaultWaitlistPolicyGateway;
import com.sescam.radiodiagnostics.admissions.repository.InMemoryWaitlistRepository;
import com.sescam.radiodiagnostics.admissions.repository.WaitlistRepository;
import com.sescam.radiodiagnostics.admissions.service.WaitlistServiceImpl;
import com.sescam.radiodiagnostics.common.admissions.PatientEligibilityGateway;
import com.sescam.radiodiagnostics.common.admissions.PendingOrderGateway;
import com.sescam.radiodiagnostics.common.admissions.WaitlistPolicyGateway;
import com.sescam.radiodiagnostics.common.admissions.WaitlistService;
import com.sescam.radiodiagnostics.common.schedules.ScheduleService;
import com.sescam.radiodiagnostics.common.security.AccessControlService;
import com.sescam.radiodiagnostics.common.security.AuditService;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;

/**
 * Spring wiring of UC-AAD-03. It reuses the PendingOrderGateway and PatientEligibilityGateway beans of
 * BookingWiringConfig (UC-AAD-05), so the waitlist and booking see the same pending orders.
 */
@Configuration
public class WaitlistWiringConfig {

    @Bean
    public WaitlistRepository waitlistRepository() {
        return new InMemoryWaitlistRepository();
    }

    @Bean
    public WaitlistPolicyGateway waitlistPolicyGateway() {
        return new DefaultWaitlistPolicyGateway();
    }

    @Bean
    public WaitlistService waitlistService(WaitlistRepository waitlistRepository,
                                           PendingOrderGateway pendingOrderGateway,
                                           PatientEligibilityGateway patientEligibilityGateway,
                                           ScheduleService scheduleService,
                                           WaitlistPolicyGateway waitlistPolicyGateway,
                                           AccessControlService accessControlService,
                                           AuditService auditService) {
        return new WaitlistServiceImpl(waitlistRepository, pendingOrderGateway, patientEligibilityGateway,
                scheduleService, waitlistPolicyGateway, accessControlService, auditService, Clock.systemUTC());
    }
}
