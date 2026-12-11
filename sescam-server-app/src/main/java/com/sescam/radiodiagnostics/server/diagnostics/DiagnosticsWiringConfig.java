package com.sescam.radiodiagnostics.server.diagnostics;

import com.sescam.radiodiagnostics.admissions.repository.BookingRepository;
import com.sescam.radiodiagnostics.common.communication.NotificationService;
import com.sescam.radiodiagnostics.common.diagnostics.DiagnosticReportingService;
import com.sescam.radiodiagnostics.common.diagnostics.EhrDiagnosticHistoryGateway;
import com.sescam.radiodiagnostics.common.diagnostics.FhirDiagnosticReportGateway;
import com.sescam.radiodiagnostics.common.diagnostics.PacsGateway;
import com.sescam.radiodiagnostics.common.diagnostics.PatientHistoryService;
import com.sescam.radiodiagnostics.common.diagnostics.ProcedureEventPublisher;
import com.sescam.radiodiagnostics.common.diagnostics.ProcedureExecutionService;
import com.sescam.radiodiagnostics.common.diagnostics.ReportEventPublisher;
import com.sescam.radiodiagnostics.common.diagnostics.ScheduledProcedureGateway;
import com.sescam.radiodiagnostics.common.security.AccessControlService;
import com.sescam.radiodiagnostics.common.security.AuditService;
import com.sescam.radiodiagnostics.diagnostics.internal.InMemoryPacsGateway;
import com.sescam.radiodiagnostics.diagnostics.internal.NoOpEhrDiagnosticHistoryGateway;
import com.sescam.radiodiagnostics.diagnostics.internal.NoOpFhirDiagnosticReportGateway;
import com.sescam.radiodiagnostics.diagnostics.repository.ExecutionRepository;
import com.sescam.radiodiagnostics.diagnostics.repository.InMemoryExecutionRepository;
import com.sescam.radiodiagnostics.diagnostics.repository.InMemoryReportRepository;
import com.sescam.radiodiagnostics.diagnostics.repository.ReportRepository;
import com.sescam.radiodiagnostics.diagnostics.service.DiagnosticReportingServiceImpl;
import com.sescam.radiodiagnostics.diagnostics.service.PatientHistoryServiceImpl;
import com.sescam.radiodiagnostics.diagnostics.service.ProcedureExecutionServiceImpl;
import com.sescam.radiodiagnostics.orders.repository.OrderRepository;
import com.sescam.radiodiagnostics.orders.repository.SurveillancePlanRepository;
import com.sescam.radiodiagnostics.server.admissions.AdmissionsExecutionEventBridge;
import com.sescam.radiodiagnostics.server.admissions.FollowUpSchedulingQueue;
import com.sescam.radiodiagnostics.server.orders.OrderStatusEventBridge;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.ZoneId;

/**
 * Spring configuration wiring module C7 (sescam-diagnostics) into the server application.
 *
 * <p>Stand-ins are wired for downstream/external modules (C5 bookings, C9 PACS/FHIR, C8 event subscribers)
 * until those integrations are connected.
 */
@Configuration
public class DiagnosticsWiringConfig {

    @Bean
    public ExecutionRepository executionRepository() {
        return new InMemoryExecutionRepository();
    }

    @Bean
    public ScheduledProcedureGateway scheduledProcedureGateway(BookingRepository bookingRepository,
                                                               OrderRepository orderRepository,
                                                               SurveillancePlanRepository surveillancePlanRepository,
                                                               FollowUpSchedulingQueue followUpSchedulingQueue) {
        return new BookingScheduledProcedureGateway(
                bookingRepository, orderRepository, surveillancePlanRepository, followUpSchedulingQueue,
                ZoneId.of("Europe/Madrid"));
    }

    @Bean
    public ProcedureEventPublisher procedureEventPublisher(OrderStatusEventBridge orderStatusEventBridge,
                                                           AdmissionsExecutionEventBridge admissionsExecutionEventBridge) {
        return event -> {
            orderStatusEventBridge.onExecutionRecorded(event);
            admissionsExecutionEventBridge.onExecutionRecorded(event);
        };
    }

    @Bean
    public ProcedureExecutionService procedureExecutionService(ExecutionRepository executionRepository,
                                                               ScheduledProcedureGateway scheduledProcedureGateway,
                                                               AccessControlService accessControlService,
                                                               AuditService auditService,
                                                               ProcedureEventPublisher procedureEventPublisher) {
        return new ProcedureExecutionServiceImpl(executionRepository, scheduledProcedureGateway, accessControlService,
                auditService, procedureEventPublisher);
    }

    @Bean
    public ReportRepository reportRepository() {
        return new InMemoryReportRepository();
    }

    @Bean
    public PacsGateway pacsGateway() {
        return new InMemoryPacsGateway();
    }

    @Bean
    public FhirDiagnosticReportGateway fhirDiagnosticReportGateway() {
        return new NoOpFhirDiagnosticReportGateway();
    }

    @Bean
    public ReportEventPublisher reportEventPublisher(NotificationService notificationService,
                                                     OrderStatusEventBridge orderStatusEventBridge) {
        return event -> {
            notificationService.handleReportAvailable(event);
            // UC-PHY-03: the order in C4 becomes REPORTED.
            orderStatusEventBridge.onReportAvailable(event);
        };
    }

    @Bean
    public DiagnosticReportingService diagnosticReportingService(ReportRepository reportRepository,
                                                                 ExecutionRepository executionRepository,
                                                                 PacsGateway pacsGateway,
                                                                 FhirDiagnosticReportGateway fhirGateway,
                                                                 ReportEventPublisher reportEventPublisher,
                                                                 AccessControlService accessControlService,
                                                                 AuditService auditService) {
        return new DiagnosticReportingServiceImpl(reportRepository, executionRepository, pacsGateway,
                fhirGateway, reportEventPublisher, accessControlService, auditService);
    }

    @Bean
    public EhrDiagnosticHistoryGateway ehrDiagnosticHistoryGateway() {
        return new NoOpEhrDiagnosticHistoryGateway();
    }

    @Bean
    public PatientHistoryService patientHistoryService(ExecutionRepository executionRepository,
                                                       ReportRepository reportRepository,
                                                       EhrDiagnosticHistoryGateway ehrGateway,
                                                       AccessControlService accessControlService,
                                                       AuditService auditService) {
        return new PatientHistoryServiceImpl(executionRepository, reportRepository, ehrGateway,
                accessControlService, auditService);
    }
}
