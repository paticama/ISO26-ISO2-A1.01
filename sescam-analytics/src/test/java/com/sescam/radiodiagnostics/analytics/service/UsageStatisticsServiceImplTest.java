package com.sescam.radiodiagnostics.analytics.service;

import com.sescam.radiodiagnostics.analytics.internal.UsageModuleClassifier;
import com.sescam.radiodiagnostics.analytics.internal.UsageReportCalculator;
import com.sescam.radiodiagnostics.analytics.internal.UsageReportExporter;
import com.sescam.radiodiagnostics.analytics.internal.UsageStatisticsRules;
import com.sescam.radiodiagnostics.common.analytics.ExportedReportDTO;
import com.sescam.radiodiagnostics.common.analytics.InvalidReportFilterException;
import com.sescam.radiodiagnostics.common.analytics.ReportDataQualityStatus;
import com.sescam.radiodiagnostics.common.analytics.ReportExportException;
import com.sescam.radiodiagnostics.common.analytics.ReportExportFormat;
import com.sescam.radiodiagnostics.common.analytics.ReportingSourceUnavailableException;
import com.sescam.radiodiagnostics.common.analytics.UnauthorizedReportAccessException;
import com.sescam.radiodiagnostics.common.analytics.UsageEventBatchDTO;
import com.sescam.radiodiagnostics.common.analytics.UsageEventDTO;
import com.sescam.radiodiagnostics.common.analytics.UsageEventSource;
import com.sescam.radiodiagnostics.common.analytics.UsageGrouping;
import com.sescam.radiodiagnostics.common.analytics.UsageModule;
import com.sescam.radiodiagnostics.common.analytics.UsageReportDTO;
import com.sescam.radiodiagnostics.common.analytics.UsageReportRequestDTO;
import com.sescam.radiodiagnostics.common.analytics.UsageReportType;
import com.sescam.radiodiagnostics.common.security.AccessControlService;
import com.sescam.radiodiagnostics.common.security.AuditEventDTO;
import com.sescam.radiodiagnostics.common.security.AuditService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class UsageStatisticsServiceImplTest {

    private static final Instant NOW = Instant.parse("2026-12-08T10:00:00Z");
    private static final LocalDate FROM = LocalDate.of(2026, 12, 1);
    private static final LocalDate TO = LocalDate.of(2026, 12, 3);
    private static final String ADMIN = "SYSTEM_ADMINISTRATOR";

    private UsageEventSource source;
    private AccessControlService access;
    private AuditService audit;
    private Clock clock;
    private UsageStatisticsServiceImpl service;

    @BeforeEach
    void setUp() {
        source = mock(UsageEventSource.class);
        access = mock(AccessControlService.class);
        audit = mock(AuditService.class);
        clock = Clock.fixed(NOW, ZoneOffset.UTC);
        when(access.canViewUsageStatistics(anyString(), anyString())).thenAnswer(i ->
                ADMIN.equals(i.getArgument(1)));
        UsageModuleClassifier classifier = new UsageModuleClassifier();
        service = new UsageStatisticsServiceImpl(source, access, audit, new UsageStatisticsRules(), classifier,
                new UsageReportCalculator(classifier), new UsageReportExporter(clock), clock);
    }

    private static UsageReportRequestDTO req(UsageReportType type, UsageGrouping grouping, UsageModule module) {
        return new UsageReportRequestDTO(type, FROM, TO, grouping, module, " admin-1 ", ADMIN);
    }

    private static UsageEventDTO ev(String ts, String actor, String action) {
        return new UsageEventDTO(Instant.parse(ts), actor, action);
    }

    private void stubEvents(List<LocalDate> unread, UsageEventDTO... events) {
        when(source.readEvents(any(), any(), any(), any())).thenReturn(new UsageEventBatchDTO(List.of(events), unread));
    }

    private void stubStandardEvents() {
        stubEvents(List.of(),
                ev("2026-12-01T09:00:00Z", "u1", "ORDER_CREATED"),
                ev("2026-12-01T10:00:00Z", "u2", "ORDER_ACCESS_DENIED"),
                ev("2026-12-03T09:00:00Z", "u1", "BOOKING_CREATION_FAILED"));
    }

    private List<AuditEventDTO> audits() {
        ArgumentCaptor<AuditEventDTO> captor = ArgumentCaptor.forClass(AuditEventDTO.class);
        verify(audit, org.mockito.Mockito.atLeast(0)).recordEvent(captor.capture());
        return captor.getAllValues();
    }

    // ---- main flow

    @Test
    void generatesCompleteReportAndAuditsItBeforeReturning() {
        stubStandardEvents();

        UsageReportDTO r = service.generateUsageReport(req(UsageReportType.SYSTEM_ACTIVITY, UsageGrouping.DAY, null));

        assertThat(r.reportId()).matches("USG-[0-9A-F]{8}");
        assertThat(r.dataQualityStatus()).isEqualTo(ReportDataQualityStatus.COMPLETE);
        assertThat(r.generatedBy()).isEqualTo("admin-1");
        assertThat(r.generatedAt()).isEqualTo(NOW);
        assertThat(r.metrics()).hasSize(4);
        assertThat(r.metrics().get(0).value()).isEqualTo(3);
        assertThat(r.breakdown()).hasSize(3);
        assertThat(r.coverageNotes()).isEmpty();
        verify(source).readEvents(FROM, TO, "admin-1", ADMIN);

        List<AuditEventDTO> events = audits();
        assertThat(events).hasSize(1);
        AuditEventDTO e = events.get(0);
        assertThat(e.action()).isEqualTo("USAGE_STATISTICS_GENERATED");
        assertThat(e.actorId()).isEqualTo("admin-1");
        assertThat(e.resourceKey()).isEqualTo("usage-statistics");
        assertThat(e.details()).contains(r.reportId(), "type=SYSTEM_ACTIVITY", "period=2026-12-01..2026-12-03",
                "grouping=DAY", "module=ALL", "status=COMPLETE");
    }

    @Test
    void nullGroupingDefaultsToDayAndModuleGroupingAndFilterWork() {
        stubStandardEvents();
        assertThat(service.generateUsageReport(req(UsageReportType.SYSTEM_ACTIVITY, null, null)).grouping())
                .isEqualTo(UsageGrouping.DAY);

        UsageReportDTO byModule = service.generateUsageReport(
                req(UsageReportType.SYSTEM_ACTIVITY, UsageGrouping.MODULE, null));
        assertThat(byModule.breakdown()).hasSize(2);

        UsageReportDTO filtered = service.generateUsageReport(
                req(UsageReportType.SYSTEM_ACTIVITY, UsageGrouping.ACTION, UsageModule.ADMISSIONS));
        assertThat(filtered.module()).isEqualTo(UsageModule.ADMISSIONS);
        assertThat(filtered.breakdown()).extracting("group").containsExactly("BOOKING_CREATION_FAILED");
    }

    @Test
    void accessDenialsAndFailedOperationsReportsFilterByType() {
        stubStandardEvents();

        UsageReportDTO denials = service.generateUsageReport(
                req(UsageReportType.ACCESS_DENIALS, UsageGrouping.ACTION, null));
        assertThat(denials.metrics().get(0).value()).isEqualTo(1);

        UsageReportDTO failures = service.generateUsageReport(
                req(UsageReportType.FAILED_OPERATIONS, UsageGrouping.ACTION, null));
        assertThat(failures.breakdown()).extracting("group").containsExactly("BOOKING_CREATION_FAILED");
    }

    // ---- A1

    @Test
    void nonAdministratorIsRefusedWithoutReadingAndDenialIsAudited() {
        for (String role : List.of("ADMISSIONS_STAFF", "COMPLIANCE_REVIEWER")) {
            UsageReportRequestDTO request = new UsageReportRequestDTO(UsageReportType.SYSTEM_ACTIVITY, FROM, TO,
                    null, null, "u-1", role);
            assertThatThrownBy(() -> service.generateUsageReport(request))
                    .isInstanceOf(UnauthorizedReportAccessException.class);
        }
        verifyNoInteractions(source);
        assertThat(audits()).hasSize(2).allSatisfy(e -> {
            assertThat(e.action()).isEqualTo("USAGE_STATISTICS_ACCESS_DENIED");
            assertThat(e.actorId()).isEqualTo("u-1");
        });
    }

    @Test
    void blankActorIsRefused() {
        UsageReportRequestDTO request = new UsageReportRequestDTO(UsageReportType.SYSTEM_ACTIVITY, FROM, TO,
                null, null, "  ", ADMIN);
        assertThatThrownBy(() -> service.generateUsageReport(request))
                .isInstanceOf(UnauthorizedReportAccessException.class);
        verifyNoInteractions(source);
        verify(access, never()).canViewUsageStatistics(any(), any());
    }

    @Test
    void failingDenialAuditStillGivesForbidden() {
        doThrow(new IllegalStateException("audit down")).when(audit).recordEvent(any());
        UsageReportRequestDTO request = new UsageReportRequestDTO(UsageReportType.SYSTEM_ACTIVITY, FROM, TO,
                null, null, "u-1", "ADMISSIONS_STAFF");
        assertThatThrownBy(() -> service.generateUsageReport(request))
                .isInstanceOf(UnauthorizedReportAccessException.class);
    }

    @Test
    void nullRequestIsRejected() {
        assertThatThrownBy(() -> service.generateUsageReport(null)).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> service.exportUsageReport(null, ReportExportFormat.CSV))
                .isInstanceOf(NullPointerException.class);
    }

    @Test
    void sourceRefusalIsMappedToForbiddenAndAudited() {
        when(source.readEvents(any(), any(), any(), any()))
                .thenThrow(new UnauthorizedReportAccessException("no"));
        assertThatThrownBy(() -> service.generateUsageReport(req(UsageReportType.SYSTEM_ACTIVITY, null, null)))
                .isInstanceOf(UnauthorizedReportAccessException.class);
        assertThat(audits()).extracting(AuditEventDTO::action).containsExactly("USAGE_STATISTICS_ACCESS_DENIED");
    }

    // ---- A2

    @Test
    void periodWithoutActivityIsEmptyWithoutZeros() {
        stubEvents(List.of());

        UsageReportDTO r = service.generateUsageReport(req(UsageReportType.SYSTEM_ACTIVITY, UsageGrouping.DAY, null));

        assertThat(r.dataQualityStatus()).isEqualTo(ReportDataQualityStatus.EMPTY);
        assertThat(r.statusMessage()).isEqualTo("No activity was recorded for the selected period and filters.");
        assertThat(r.metrics()).isEmpty();
        assertThat(r.breakdown()).isEmpty();
        assertThat(audits().get(0).details()).contains("status=EMPTY");
    }

    @Test
    void nullBatchIsTreatedAsEmpty() {
        when(source.readEvents(any(), any(), any(), any())).thenReturn(null);
        assertThat(service.generateUsageReport(req(UsageReportType.SYSTEM_ACTIVITY, null, null))
                .dataQualityStatus()).isEqualTo(ReportDataQualityStatus.EMPTY);
    }

    @Test
    void unreadDayMakesTheReportIncompleteWithCoverageNote() {
        stubEvents(List.of(LocalDate.of(2026, 12, 2)), ev("2026-12-01T09:00:00Z", "u1", "ORDER_CREATED"));

        UsageReportDTO r = service.generateUsageReport(req(UsageReportType.SYSTEM_ACTIVITY, UsageGrouping.DAY, null));

        assertThat(r.dataQualityStatus()).isEqualTo(ReportDataQualityStatus.INCOMPLETE);
        assertThat(r.coverageNotes())
                .containsExactly("2026-12-02: audit events could not be read completely; not counted");
        assertThat(r.statusMessage()).contains("incomplete");
        assertThat(r.metrics().get(0).value()).isEqualTo(1);
        assertThat(audits().get(0).details()).contains("status=INCOMPLETE");
    }

    @Test
    void allDaysUnreadIsIncompleteNotEmpty() {
        stubEvents(List.of(FROM.plusDays(2), FROM, FROM.plusDays(1), FROM.minusDays(5)));

        UsageReportDTO r = service.generateUsageReport(req(UsageReportType.SYSTEM_ACTIVITY, UsageGrouping.DAY, null));

        assertThat(r.dataQualityStatus()).isEqualTo(ReportDataQualityStatus.INCOMPLETE);
        assertThat(r.coverageNotes()).hasSize(3);
        assertThat(r.coverageNotes().get(0)).startsWith("2026-12-01");
        assertThat(r.metrics()).isEmpty();
        assertThat(r.breakdown()).isEmpty();
    }

    // ---- A3

    @Test
    void invalidFiltersAreRejectedWithHintAndAuditedWithoutReading() {
        UsageReportRequestDTO noType = new UsageReportRequestDTO(null, FROM, TO, null, null, "a", ADMIN);
        UsageReportRequestDTO noFrom = new UsageReportRequestDTO(UsageReportType.SYSTEM_ACTIVITY, null, TO,
                null, null, "a", ADMIN);
        UsageReportRequestDTO noTo = new UsageReportRequestDTO(UsageReportType.SYSTEM_ACTIVITY, FROM, null,
                null, null, "a", ADMIN);
        UsageReportRequestDTO reversed = new UsageReportRequestDTO(UsageReportType.SYSTEM_ACTIVITY, TO, FROM,
                null, null, "a", ADMIN);
        UsageReportRequestDTO future = new UsageReportRequestDTO(UsageReportType.SYSTEM_ACTIVITY, FROM,
                LocalDate.of(2026, 12, 9), null, null, "a", ADMIN);
        UsageReportRequestDTO tooLong = new UsageReportRequestDTO(UsageReportType.SYSTEM_ACTIVITY,
                LocalDate.of(2026, 11, 1), LocalDate.of(2026, 12, 8), null, null, "a", ADMIN);

        assertInvalid(noType, "reportType");
        assertInvalid(noFrom, "fromDate");
        assertInvalid(noTo, "toDate");
        assertInvalid(reversed, "fromDate", "toDate");
        assertInvalid(future, "toDate");
        assertInvalid(tooLong, "fromDate", "toDate");
        verifyNoInteractions(source);
        assertThat(audits()).hasSize(6).allSatisfy(e -> assertThat(e.action()).isEqualTo("USAGE_STATISTICS_REJECTED"));
    }

    private void assertInvalid(UsageReportRequestDTO request, String... fields) {
        assertThatThrownBy(() -> service.generateUsageReport(request))
                .isInstanceOfSatisfying(InvalidReportFilterException.class, ex -> {
                    assertThat(ex.getInvalidFields()).containsExactly(fields);
                    assertThat(ex.getMessage()).contains("at most 31 days").contains("filter by module");
                });
    }

    // ---- A4

    @Test
    void sourceUnavailableGivesServiceUnavailableAndAuditsFailure() {
        when(source.readEvents(any(), any(), any(), any()))
                .thenThrow(new ReportingSourceUnavailableException("audit down", null));

        assertThatThrownBy(() -> service.generateUsageReport(req(UsageReportType.SYSTEM_ACTIVITY, null, null)))
                .isInstanceOf(ReportingSourceUnavailableException.class);
        assertThat(audits()).extracting(AuditEventDTO::action).containsExactly("USAGE_STATISTICS_FAILED");
    }

    @Test
    void genericSourceFailureIsWrapped() {
        RuntimeException boom = new IllegalStateException("boom");
        when(source.readEvents(any(), any(), any(), any())).thenThrow(boom);

        assertThatThrownBy(() -> service.generateUsageReport(req(UsageReportType.SYSTEM_ACTIVITY, null, null)))
                .isInstanceOf(ReportingSourceUnavailableException.class).hasCause(boom);
        assertThat(audits()).extracting(AuditEventDTO::action).containsExactly("USAGE_STATISTICS_FAILED");
    }

    @Test
    void failingFailureAuditDoesNotMaskTheUnavailableError() {
        when(source.readEvents(any(), any(), any(), any())).thenThrow(new IllegalStateException("boom"));
        doThrow(new IllegalStateException("audit down")).when(audit).recordEvent(any());

        assertThatThrownBy(() -> service.generateUsageReport(req(UsageReportType.SYSTEM_ACTIVITY, null, null)))
                .isInstanceOf(ReportingSourceUnavailableException.class);
    }

    @Test
    void mandatoryAuditFailureMeansNoReport() {
        stubStandardEvents();
        doThrow(new IllegalStateException("audit down")).when(audit).recordEvent(any());

        assertThatThrownBy(() -> service.generateUsageReport(req(UsageReportType.SYSTEM_ACTIVITY, null, null)))
                .isInstanceOf(IllegalStateException.class).hasMessage("audit down");
    }

    // ---- export

    @Test
    void exportsCsvAndJsonAndAuditsTheExport() {
        stubStandardEvents();

        ExportedReportDTO csv = service.exportUsageReport(
                req(UsageReportType.SYSTEM_ACTIVITY, UsageGrouping.DAY, null), ReportExportFormat.CSV);
        ExportedReportDTO json = service.exportUsageReport(
                req(UsageReportType.SYSTEM_ACTIVITY, UsageGrouping.DAY, null), ReportExportFormat.JSON);

        assertThat(csv.fileName()).isEqualTo("usage-statistics-2026-12-01-2026-12-03.csv");
        assertThat(csv.content()).contains("group,actions,distinct_users,access_denials,failures")
                .contains("2026-12-01,2,2,1,0");
        assertThat(json.content()).startsWith("{").contains("\"breakdown\"");
        assertThat(audits()).extracting(AuditEventDTO::action)
                .containsExactly("USAGE_STATISTICS_EXPORTED", "USAGE_STATISTICS_EXPORTED");
        assertThat(audits().get(0).details()).contains("format=CSV");
    }

    @Test
    void exportWithoutFormatIsRejectedAfterTheRoleCheck() {
        assertThatThrownBy(() -> service.exportUsageReport(
                req(UsageReportType.SYSTEM_ACTIVITY, null, null), null))
                .isInstanceOfSatisfying(InvalidReportFilterException.class,
                        ex -> assertThat(ex.getInvalidFields()).containsExactly("format"));
        verifyNoInteractions(source);

        UsageReportRequestDTO other = new UsageReportRequestDTO(UsageReportType.SYSTEM_ACTIVITY, FROM, TO,
                null, null, "u", "COMPLIANCE_REVIEWER");
        assertThatThrownBy(() -> service.exportUsageReport(other, null))
                .isInstanceOf(UnauthorizedReportAccessException.class);
    }

    @Test
    void exportOfInvalidRequestIsRejected() {
        UsageReportRequestDTO bad = new UsageReportRequestDTO(null, FROM, TO, null, null, "a", ADMIN);
        assertThatThrownBy(() -> service.exportUsageReport(bad, ReportExportFormat.CSV))
                .isInstanceOf(InvalidReportFilterException.class);
    }

    @Test
    void failingExporterGivesExportFailureAndAudit() {
        stubStandardEvents();
        UsageReportExporter failing = new UsageReportExporter(clock) {
            @Override
            public ExportedReportDTO export(UsageReportDTO report, ReportExportFormat format) {
                throw new IllegalStateException("disk full");
            }
        };
        UsageModuleClassifier classifier = new UsageModuleClassifier();
        UsageStatisticsServiceImpl s = new UsageStatisticsServiceImpl(source, access, audit,
                new UsageStatisticsRules(), classifier, new UsageReportCalculator(classifier), failing, clock);

        assertThatThrownBy(() -> s.exportUsageReport(req(UsageReportType.SYSTEM_ACTIVITY, null, null),
                ReportExportFormat.CSV)).isInstanceOf(ReportExportException.class);
        assertThat(audits()).extracting(AuditEventDTO::action).containsExactly("USAGE_STATISTICS_EXPORT_FAILED");
    }

    @Test
    void exporterThrowingReportExportExceptionIsRethrown() {
        stubStandardEvents();
        ReportExportException original = new ReportExportException("cannot", null);
        UsageReportExporter failing = new UsageReportExporter(clock) {
            @Override
            public ExportedReportDTO export(UsageReportDTO report, ReportExportFormat format) {
                throw original;
            }
        };
        UsageModuleClassifier classifier = new UsageModuleClassifier();
        UsageStatisticsServiceImpl s = new UsageStatisticsServiceImpl(source, access, audit,
                new UsageStatisticsRules(), classifier, new UsageReportCalculator(classifier), failing, clock);

        assertThatThrownBy(() -> s.exportUsageReport(req(UsageReportType.SYSTEM_ACTIVITY, null, null),
                ReportExportFormat.JSON)).isSameAs(original);
        assertThat(audits()).extracting(AuditEventDTO::action).containsExactly("USAGE_STATISTICS_EXPORT_FAILED");
    }

    @Test
    void exportAuditFailureMeansNoFile() {
        stubStandardEvents();
        doThrow(new IllegalStateException("audit down")).when(audit).recordEvent(any());
        assertThatThrownBy(() -> service.exportUsageReport(
                req(UsageReportType.SYSTEM_ACTIVITY, null, null), ReportExportFormat.CSV))
                .isInstanceOf(IllegalStateException.class);
    }

    // ---- construction

    @Test
    void convenienceConstructorsWorkAndNullsAreRejected() {
        stubStandardEvents();
        UsageStatisticsServiceImpl madrid = new UsageStatisticsServiceImpl(source, access, audit);
        assertThat(madrid).isNotNull();
        assertThatThrownBy(() -> new UsageStatisticsServiceImpl(null, access, audit, clock))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> new UsageStatisticsServiceImpl(source, access, audit, null))
                .isInstanceOf(NullPointerException.class);
        // The Madrid-clock service refuses a period ending in the future, so use a past period.
        UsageStatisticsServiceImpl withClock = new UsageStatisticsServiceImpl(source, access, audit, clock);
        assertThat(withClock.generateUsageReport(req(UsageReportType.SYSTEM_ACTIVITY, null, null)).reportId())
                .startsWith("USG-");
    }
}
