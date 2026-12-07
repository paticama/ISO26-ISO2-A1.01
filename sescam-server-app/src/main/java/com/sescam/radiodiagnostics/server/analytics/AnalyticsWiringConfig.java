package com.sescam.radiodiagnostics.server.analytics;

import com.sescam.radiodiagnostics.admissions.repository.BookingRepository;
import com.sescam.radiodiagnostics.admissions.repository.WaitlistRepository;
import com.sescam.radiodiagnostics.admissions.repository.WorklistRepository;
import com.sescam.radiodiagnostics.analytics.internal.CsvJsonReportExporter;
import com.sescam.radiodiagnostics.analytics.internal.DefaultReportScopePolicyGateway;
import com.sescam.radiodiagnostics.analytics.service.OperationalReportServiceImpl;
import com.sescam.radiodiagnostics.common.analytics.OperationalDataGateway;
import com.sescam.radiodiagnostics.common.analytics.OperationalReportService;
import com.sescam.radiodiagnostics.common.analytics.ReportExporterGateway;
import com.sescam.radiodiagnostics.common.analytics.ReportScopePolicyGateway;
import com.sescam.radiodiagnostics.common.security.AccessControlService;
import com.sescam.radiodiagnostics.common.security.AuditService;
import com.sescam.radiodiagnostics.schedules.repository.ScheduleRepository;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Spring configuration wiring module C10 (sescam-analytics) into the server application (UC-AAD-06). */
@Configuration
public class AnalyticsWiringConfig {

    @Bean
    public OperationalDataGateway operationalDataGateway(ScheduleRepository scheduleRepository,
                                                         BookingRepository bookingRepository,
                                                         WaitlistRepository waitlistRepository,
                                                         WorklistRepository worklistRepository) {
        return new OperationalReportingDataAdapter(
                scheduleRepository, bookingRepository, waitlistRepository, worklistRepository);
    }

    @Bean
    public ReportScopePolicyGateway reportScopePolicyGateway() {
        return new DefaultReportScopePolicyGateway();
    }

    @Bean
    public ReportExporterGateway reportExporterGateway() {
        return new CsvJsonReportExporter();
    }

    @Bean
    public OperationalReportService operationalReportService(OperationalDataGateway operationalDataGateway,
                                                             ReportScopePolicyGateway reportScopePolicyGateway,
                                                             ReportExporterGateway reportExporterGateway,
                                                             AccessControlService accessControlService,
                                                             AuditService auditService) {
        return new OperationalReportServiceImpl(
                operationalDataGateway, reportScopePolicyGateway, reportExporterGateway,
                accessControlService, auditService);
    }
}
