package com.sescam.radiodiagnostics.analytics.service;

import com.sescam.radiodiagnostics.analytics.internal.CsvJsonReportExporter;
import com.sescam.radiodiagnostics.analytics.internal.DefaultReportScopePolicyGateway;
import com.sescam.radiodiagnostics.analytics.internal.OperationalMetricsCalculator;
import com.sescam.radiodiagnostics.analytics.internal.OperationalReportRules;
import com.sescam.radiodiagnostics.common.analytics.BookingOutcomeSnapshotDTO;
import com.sescam.radiodiagnostics.common.analytics.ExportedReportDTO;
import com.sescam.radiodiagnostics.common.analytics.InvalidReportFilterException;
import com.sescam.radiodiagnostics.common.analytics.OperationalDataGateway;
import com.sescam.radiodiagnostics.common.analytics.OperationalReportDTO;
import com.sescam.radiodiagnostics.common.analytics.OperationalReportRequestDTO;
import com.sescam.radiodiagnostics.common.analytics.OperationalReportType;
import com.sescam.radiodiagnostics.common.analytics.ReportDataQualityStatus;
import com.sescam.radiodiagnostics.common.analytics.ReportExportException;
import com.sescam.radiodiagnostics.common.analytics.ReportExportFormat;
import com.sescam.radiodiagnostics.common.analytics.ReportExporterGateway;
import com.sescam.radiodiagnostics.common.analytics.ReportingSourceUnavailableException;
import com.sescam.radiodiagnostics.common.analytics.ScheduleCapacitySnapshotDTO;
import com.sescam.radiodiagnostics.common.analytics.UnauthorizedReportAccessException;
import com.sescam.radiodiagnostics.common.analytics.WaitlistSnapshotEntryDTO;
import com.sescam.radiodiagnostics.common.analytics.WorklistSnapshotEntryDTO;
import com.sescam.radiodiagnostics.common.security.AccessControlService;
import com.sescam.radiodiagnostics.common.security.AuditEventDTO;
import com.sescam.radiodiagnostics.common.security.AuditService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.ArgumentCaptor;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class OperationalReportServiceImplTest {

    private static final Instant FIXED_NOW = Instant.parse("2026-12-03T12:00:00Z");
    private static final LocalDate FROM = LocalDate.of(2026, 12, 1);
    private static final LocalDate TO = LocalDate.of(2026, 12, 7);

    private OperationalDataGateway dataGateway;
    private DefaultReportScopePolicyGateway scopePolicy;
    private ReportExporterGateway exporter;
    private AccessControlService accessControl;
    private AuditService auditService;
    private OperationalReportServiceImpl service;

    @BeforeEach
    void setUp() {
        dataGateway = mock(OperationalDataGateway.class);
        scopePolicy = new DefaultReportScopePolicyGateway();
        exporter = new CsvJsonReportExporter(Clock.fixed(FIXED_NOW, ZoneOffset.UTC));
        accessControl = AccessControlService.standardRolesOnly(); // uses default canGenerateOperationalReports
        auditService = mock(AuditService.class);
        service = new OperationalReportServiceImpl(
                dataGateway, scopePolicy, exporter, accessControl, auditService,
                new OperationalReportRules(), new OperationalMetricsCalculator(),
                Clock.fixed(FIXED_NOW, ZoneOffset.UTC));

        when(dataGateway.readScheduleCapacity(any(), any(), any(), any(), any())).thenReturn(List.of(
                new ScheduleCapacitySnapshotDTO("SCH-1", "CT-1", "LOC-MAIN", "CT", FROM, 10, 7, 1, 2),
                new ScheduleCapacitySnapshotDTO("SCH-2", "MR-1", "LOC-MAIN", "MRI", FROM, 8, 4, 0, 4)
        ));
        when(dataGateway.readBookingOutcomes(any(), any(), any(), any(), any())).thenReturn(List.of(
                new BookingOutcomeSnapshotDTO("BKG-1", "ORD-1", "CT", "CT-1", "LOC-MAIN", FROM, "EXECUTED"),
                new BookingOutcomeSnapshotDTO("BKG-2", "ORD-2", "CT", "CT-1", "LOC-MAIN", FROM, "CANCELLED"),
                new BookingOutcomeSnapshotDTO("BKG-3", "ORD-3", "MRI", "MR-1", "LOC-MAIN", FROM, "BOOKED")
        ));
        when(dataGateway.readWaitlistEntries(any())).thenReturn(List.of(
                new WaitlistSnapshotEntryDTO("WAIT-1", "CT", "STAT_URGENT", FIXED_NOW.minusSeconds(3600 * 6), "WAITING"),
                new WaitlistSnapshotEntryDTO("WAIT-2", "MRI", "ROUTINE", FIXED_NOW.minusSeconds(3600 * 12), "WAITING")
        ));
        when(dataGateway.readWorklistEntries(any(), any(), any(), any())).thenReturn(List.of(
                new WorklistSnapshotEntryDTO("BKG-1", "CT", "CT-1", FROM, "COMPLETED"),
                new WorklistSnapshotEntryDTO("BKG-3", "MRI", "MR-1", FROM, "NO_SHOW")
        ));
    }

    @ParameterizedTest
    @EnumSource(OperationalReportType.class)
    void generatesAllReportTypesWithMetricsBreakdownAndAudit(OperationalReportType type) {
        OperationalReportDTO report = service.generateReport(new OperationalReportRequestDTO(
                type, FROM, TO, null, null, null, "adm-1", "ADMISSIONS_STAFF"));

        assertThat(report.reportId()).startsWith("OPR-");
        assertThat(report.reportType()).isEqualTo(type);
        assertThat(report.fromDate()).isEqualTo(FROM);
        assertThat(report.toDate()).isEqualTo(TO);
        assertThat(report.dataQualityStatus()).isEqualTo(ReportDataQualityStatus.COMPLETE);
        assertThat(report.scopeRestricted()).isFalse();
        assertThat(report.metrics()).isNotEmpty();
        assertThat(report.breakdown()).hasSize(2);
        verify(auditService, atLeastOnce()).recordEvent(any(AuditEventDTO.class));
    }

    @Test
    void returnsExplicitEmptyResultWhenNoDataMatchesA1() {
        when(dataGateway.readScheduleCapacity(any(), any(), any(), any(), any())).thenReturn(List.of());
        when(dataGateway.readBookingOutcomes(any(), any(), any(), any(), any())).thenReturn(List.of());
        when(dataGateway.readWaitlistEntries(any())).thenReturn(List.of());
        when(dataGateway.readWorklistEntries(any(), any(), any(), any())).thenReturn(List.of());

        OperationalReportDTO report = service.generateReport(new OperationalReportRequestDTO(
                OperationalReportType.OCCUPANCY, FROM, TO, "CT", "CT-1", "LOC-MAIN", "adm-1", "ADMISSIONS_STAFF"));

        assertThat(report.dataQualityStatus()).isEqualTo(ReportDataQualityStatus.EMPTY);
        assertThat(report.statusMessage()).contains("NO_DATA");
        assertThat(report.metrics()).isEmpty();
        assertThat(report.breakdown()).isEmpty();
        assertThat(report.modality()).isEqualTo("CT");
    }

    @Test
    void rejectsInvalidFiltersWithExplicitFieldListA2() {
        assertThatThrownBy(() -> service.generateReport(new OperationalReportRequestDTO(
                null, TO, FROM, "CT;DROP", null, null, "adm-1", "ADMISSIONS_STAFF")))
                .isInstanceOf(InvalidReportFilterException.class)
                .satisfies(ex -> {
                    InvalidReportFilterException ire = (InvalidReportFilterException) ex;
                    assertThat(ire.getInvalidFields()).contains("reportType", "toDate", "modality");
                });

        assertThatThrownBy(() -> service.generateReport(new OperationalReportRequestDTO(
                OperationalReportType.CAPACITY, LocalDate.of(2025, 1, 1), LocalDate.of(2026, 12, 31),
                null, null, null, "adm-1", "ADMISSIONS_STAFF")))
                .isInstanceOf(InvalidReportFilterException.class)
                .satisfies(ex -> assertThat(((InvalidReportFilterException) ex).getInvalidFields())
                        .contains("dateRange"));
    }

    @Test
    void restrictsScopeToAuthorizedLocationAndAuditsRestrictionA3() {
        scopePolicy = new DefaultReportScopePolicyGateway(Map.of("adm-branch", "LOC-NORTH"));
        service = new OperationalReportServiceImpl(
                dataGateway, scopePolicy, exporter, accessControl, auditService,
                new OperationalReportRules(), new OperationalMetricsCalculator(),
                Clock.fixed(FIXED_NOW, ZoneOffset.UTC));

        OperationalReportDTO report = service.generateReport(new OperationalReportRequestDTO(
                OperationalReportType.COMPREHENSIVE, FROM, TO, null, null, "LOC-SOUTH",
                "adm-branch", "ADMISSIONS_STAFF"));

        assertThat(report.scopeRestricted()).isTrue();
        assertThat(report.locationId()).isEqualTo("LOC-NORTH");
        assertThat(report.dataQualityStatus()).isEqualTo(ReportDataQualityStatus.RESTRICTED);
        assertThat(report.restrictionNotes()).anyMatch(note -> note.contains("LOC-NORTH"));

        ArgumentCaptor<AuditEventDTO> captor = ArgumentCaptor.forClass(AuditEventDTO.class);
        verify(auditService, atLeastOnce()).recordEvent(captor.capture());
        assertThat(captor.getAllValues()).extracting(AuditEventDTO::action)
                .contains("OPERATIONAL_REPORT_SCOPE_RESTRICTED", "OPERATIONAL_REPORT_GENERATED");
    }

    @Test
    void exportsCsvAndJsonAndReportsExportFailureA4() {
        OperationalReportRequestDTO req = new OperationalReportRequestDTO(
                OperationalReportType.COMPREHENSIVE, FROM, TO, null, null, null, "adm-1", "ADMISSIONS_STAFF");

        ExportedReportDTO csv = service.exportReport(req, ReportExportFormat.CSV);
        assertThat(csv.format()).isEqualTo(ReportExportFormat.CSV);
        assertThat(csv.fileName()).endsWith(".csv");
        assertThat(csv.content()).contains("section,key,label,value,unit").contains("occupancy_rate");

        ExportedReportDTO json = service.exportReport(req, ReportExportFormat.JSON);
        assertThat(json.format()).isEqualTo(ReportExportFormat.JSON);
        assertThat(json.fileName()).endsWith(".json");
        assertThat(json.content()).contains("\"reportType\":\"COMPREHENSIVE\"").contains("\"breakdown\":[");

        ReportExporterGateway brokenExporter = (report, format) -> {
            throw new IllegalStateException("disk full");
        };
        OperationalReportServiceImpl failingExportService = new OperationalReportServiceImpl(
                dataGateway, scopePolicy, brokenExporter, accessControl, auditService);
        assertThatThrownBy(() -> failingExportService.exportReport(req, ReportExportFormat.CSV))
                .isInstanceOf(ReportExportException.class);
    }

    @Test
    void returnsServiceUnavailableWhenSourceFailsA5() {
        when(dataGateway.readScheduleCapacity(any(), any(), any(), any(), any()))
                .thenThrow(new RuntimeException("C3 offline"));

        assertThatThrownBy(() -> service.generateReport(new OperationalReportRequestDTO(
                OperationalReportType.CAPACITY, FROM, TO, null, null, null, "adm-1", "ADMISSIONS_STAFF")))
                .isInstanceOf(ReportingSourceUnavailableException.class)
                .hasMessageContaining("unavailable");
    }

    @Test
    void refusesUnauthorizedRolesIncludingSystemAdministrator() {
        assertThatThrownBy(() -> service.generateReport(new OperationalReportRequestDTO(
                OperationalReportType.WORKLOAD, FROM, TO, null, null, null, "admin-1", "SYSTEM_ADMINISTRATOR")))
                .isInstanceOf(UnauthorizedReportAccessException.class);

        assertThatThrownBy(() -> service.exportReport(new OperationalReportRequestDTO(
                OperationalReportType.WORKLOAD, FROM, TO, null, null, null, "dr-1", "PHYSICIAN"),
                ReportExportFormat.CSV))
                .isInstanceOf(UnauthorizedReportAccessException.class);
    }
}
