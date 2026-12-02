package com.sescam.radiodiagnostics.server.communication;

import com.sescam.radiodiagnostics.common.admissions.PatientAppointmentService;
import com.sescam.radiodiagnostics.common.communication.PatientCareItemGateway;
import com.sescam.radiodiagnostics.common.communication.PatientIncidentEventPublisher;
import com.sescam.radiodiagnostics.common.communication.PatientIncidentService;
import com.sescam.radiodiagnostics.common.diagnostics.PatientHistoryService;
import com.sescam.radiodiagnostics.common.security.AccessControlService;
import com.sescam.radiodiagnostics.common.security.AuditService;
import com.sescam.radiodiagnostics.communication.internal.IncidentRules;
import com.sescam.radiodiagnostics.communication.internal.NoOpPatientIncidentEventPublisher;
import com.sescam.radiodiagnostics.communication.repository.InMemoryPatientIncidentRepository;
import com.sescam.radiodiagnostics.communication.repository.PatientIncidentRepository;
import com.sescam.radiodiagnostics.communication.service.PatientIncidentServiceImpl;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;
import java.time.ZoneId;

/**
 * Wiring of UC-PAT-05 (patient incident reports, C8 v1.1.0) over the real patient services of C5 and C7. Only the publisher for the staff consumer is a no-op.
 */
@Configuration
public class PatientIncidentWiringConfig {

    private static final ZoneId MADRID = ZoneId.of("Europe/Madrid");

    @Bean
    public PatientIncidentRepository patientIncidentRepository() {
        return new InMemoryPatientIncidentRepository();
    }

    @Bean
    public PatientCareItemGateway patientCareItemGateway(PatientAppointmentService appointments,
                                                     PatientHistoryService history) {
        return new PatientCareItemGatewayAdapter(appointments, history, MADRID);
    }

    @Bean
    public PatientIncidentEventPublisher patientIncidentEventPublisher() {
        return new NoOpPatientIncidentEventPublisher();
    }

    @Bean
    public IncidentRules incidentRules() {
        return new IncidentRules();
    }

    @Bean
    public PatientIncidentService patientIncidentService(PatientIncidentRepository repository,
                                                         PatientCareItemGateway careItemGateway,
                                                         PatientIncidentEventPublisher eventPublisher,
                                                         AccessControlService accessControlService,
                                                         AuditService auditService,
                                                         IncidentRules rules) {
        // The patient's own calendar day decides whether an incident date is "in the future".
        return new PatientIncidentServiceImpl(repository, careItemGateway, eventPublisher, accessControlService,
                auditService, rules, Clock.system(MADRID));
    }
}
