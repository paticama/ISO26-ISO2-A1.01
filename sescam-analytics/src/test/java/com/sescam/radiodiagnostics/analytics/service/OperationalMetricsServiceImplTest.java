package com.sescam.radiodiagnostics.analytics.service;

import com.sescam.radiodiagnostics.analytics.internal.MetricsFilterRules;
import com.sescam.radiodiagnostics.analytics.internal.OrderMetricsCalculator;
import com.sescam.radiodiagnostics.analytics.internal.OrderMetricsExporter;
import com.sescam.radiodiagnostics.common.analytics.ExportedReportDTO;
import com.sescam.radiodiagnostics.common.analytics.InvalidReportFilterException;
import com.sescam.radiodiagnostics.common.analytics.MetricsFilterDTO;
import com.sescam.radiodiagnostics.common.analytics.OperationalDataGateway;
import com.sescam.radiodiagnostics.common.analytics.OperationalMetricsDTO;
import com.sescam.radiodiagnostics.common.analytics.OrderMetricsDataGateway;
import com.sescam.radiodiagnostics.common.analytics.OrderMetricsSnapshotDTO;
import com.sescam.radiodiagnostics.common.analytics.ReportDataQualityStatus;
import com.sescam.radiodiagnostics.common.analytics.ReportExportException;
import com.sescam.radiodiagnostics.common.analytics.ReportExportFormat;
import com.sescam.radiodiagnostics.common.analytics.ReportingSourceUnavailableException;
import com.sescam.radiodiagnostics.common.analytics.ScheduleCapacitySnapshotDTO;
import com.sescam.radiodiagnostics.common.analytics.UnauthorizedReportAccessException;
import com.sescam.radiodiagnostics.common.catalogue.ModalityType;
import com.sescam.radiodiagnostics.common.orders.OrderStatus;
import com.sescam.radiodiagnostics.common.orders.PriorityLevel;
import com.sescam.radiodiagnostics.common.security.AccessControlService;
import com.sescam.radiodiagnostics.common.security.AuditEventDTO;
import com.sescam.radiodiagnostics.common.security.AuditService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class OperationalMetricsServiceImplTest {

    private static final Instant NOW = Instant.parse("2026-12-10T12:00:00Z");
    private static final LocalDate FROM = LocalDate.of(2026, 12, 1);
    private static final LocalDate TO = LocalDate.of(2026, 12, 7);

    private OrderMetricsDataGateway orderData;
    private OperationalDataGateway capacity;
    private AuditService audit;
    private OrderMetricsExporter exporter;
    private OperationalMetricsServiceImpl service;

    @BeforeEach
    void setUp() {
        orderData = mock(OrderMetricsDataGateway.class);
        capacity = mock(OperationalDataGateway.class);
        audit = mock(AuditService.class);
        exporter = spy(new OrderMetricsExporter(Clock.fixed(NOW, ZoneOffset.UTC)));
        AccessControlService access = AccessControlService.standardRolesOnly(); // default canOrderProcedures: role PHYSICIAN
        service = new OperationalMetricsServiceImpl(orderData, capacity, access, audit, new MetricsFilterRules(),
                new OrderMetricsCalculator(), exporter, Clock.fixed(NOW, ZoneOffset.UTC));

        when(orderData.readOrdersOf("phy-1")).thenReturn(List.of(
                new OrderMetricsSnapshotDTO("O1", "CT-HEAD", ModalityType.CT, PriorityLevel.ROUTINE,
                        OrderStatus.REPORTED, Instant.parse("2026-12-01T08:00:00Z"),
                        Instant.parse("2026-12-02T08:00:00Z"), Instant.parse("2026-12-02T20:00:00Z"),
                        LocalDateTime.of(2026, 12, 2, 8, 0), "CT-1", "LOC-MAIN")));
        when(orderData.readFollowUpsOf("phy-1")).thenReturn(List.of());
        when(orderData.followUpBookingsTracked()).thenReturn(true);
        when(capacity.readScheduleCapacity(any(), any(), any(), any(), any())).thenReturn(List.of(
                new ScheduleCapacitySnapshotDTO("S1", "CT-1", "LOC-MAIN", "CT", FROM, 10, 5, 0, 5)));
    }

    private static MetricsFilterDTO filter(ModalityType modality, String role) {
        return new MetricsFilterDTO(FROM, TO, modality, null, null, " phy-1 ", role);
    }

    private List<AuditEventDTO> audited() {
        ArgumentCaptor<AuditEventDTO> captor = ArgumentCaptor.forClass(AuditEventDTO.class);
        verify(audit, atLeastOnce()).recordEvent(captor.capture());
        return captor.getAllValues();
    }

    @Test
    @DisplayName("Main flow: metrics of the physician's own orders, audited")
    void consultsTheMetricsOfThePhysiciansOrders() {
        OperationalMetricsDTO m = service.consultOrderMetrics(filter(null, "PHYSICIAN"));

        assertThat(m.dataStatus()).isEqualTo(ReportDataQualityStatus.COMPLETE);
        assertThat(m.hasNoData()).isFalse();
        assertThat(m.physicianId()).isEqualTo("phy-1");
        assertThat(m.metricsId()).startsWith("OPM-");
        assertThat(m.totalOrders()).isEqualTo(1);
        assertThat(m.prescriptionToReport().averageHours()).isEqualTo(36.0);
        assertThat(m.resourceUtilization()).singleElement()
                .satisfies(r -> assertThat(r.physicianSharePercent()).isEqualTo(10.0));
        assertThat(m.generatedAt()).isEqualTo(NOW);
        verify(orderData).readOrdersOf("phy-1");
        verify(capacity).readScheduleCapacity(eq(FROM), eq(TO), isNull(), isNull(), isNull());
        assertThat(audited()).singleElement().satisfies(e -> {
            assertThat(e.action()).isEqualTo("ORDER_METRICS_CONSULTED");
            assertThat(e.actorId()).isEqualTo("phy-1");
            assertThat(e.resourceKey()).isEqualTo(m.metricsId());
        });
    }

    @Test
    @DisplayName("Adherence is reported as not available while the source cannot track follow-up bookings")
    void adherenceNotAvailableWhenTheSourceCannotTrackBookings() {
        when(orderData.followUpBookingsTracked()).thenReturn(false);

        OperationalMetricsDTO m = service.consultOrderMetrics(filter(null, "PHYSICIAN"));

        assertThat(m.followUpAdherence().available()).isFalse();
        assertThat(m.followUpAdherence().note()).isNotBlank();
    }

    @Test
    @DisplayName("The modality filter is passed to the capacity source")
    void passesTheModalityToTheCapacitySource() {
        service.consultOrderMetrics(new MetricsFilterDTO(FROM, TO, ModalityType.MRI, " mr-knee ",
                PriorityLevel.ROUTINE, "phy-1", "PHYSICIAN"));

        verify(capacity).readScheduleCapacity(FROM, TO, "MRI", null, null);
    }

    @Test
    @DisplayName("AC2 / 3a: no order matches, empty state instead of an error")
    void returnsAnEmptyStateWhenNothingMatches() {
        OperationalMetricsDTO m = service.consultOrderMetrics(filter(ModalityType.ULTRASOUND, "PHYSICIAN"));

        assertThat(m.dataStatus()).isEqualTo(ReportDataQualityStatus.EMPTY);
        assertThat(m.hasNoData()).isTrue();
        assertThat(m.statusMessage()).startsWith("NO_DATA:");
        assertThat(m.totalOrders()).isZero();
        assertThat(audited()).extracting(AuditEventDTO::action).containsExactly("ORDER_METRICS_CONSULTED");
    }

    @ParameterizedTest
    @ValueSource(strings = {"PATIENT", "ADMISSIONS_STAFF", "SYSTEM_ADMINISTRATOR", ""})
    @DisplayName("Only physicians may consult the metrics; the refusal is audited")
    void refusesNonPhysicians(String role) {
        assertThatThrownBy(() -> service.consultOrderMetrics(filter(null, role)))
                .isInstanceOf(UnauthorizedReportAccessException.class);

        verifyNoInteractions(orderData, capacity);
        assertThat(audited()).extracting(AuditEventDTO::action).containsExactly("ORDER_METRICS_ACCESS_DENIED");
    }

    @Test
    void refusesAMissingActor() {
        assertThatThrownBy(() -> service.consultOrderMetrics(
                new MetricsFilterDTO(FROM, TO, null, null, null, " ", "PHYSICIAN")))
                .isInstanceOf(UnauthorizedReportAccessException.class);
    }

    @Test
    @DisplayName("Invalid filters are refused before reading any data, and audited")
    void refusesInvalidFilters() {
        assertThatThrownBy(() -> service.consultOrderMetrics(
                new MetricsFilterDTO(TO, FROM, null, "bad code", null, "phy-1", "PHYSICIAN")))
                .isInstanceOfSatisfying(InvalidReportFilterException.class,
                        ex -> assertThat(ex.getInvalidFields()).containsExactly("toDate", "examTypeCode"));

        verifyNoInteractions(orderData, capacity);
        assertThat(audited()).extracting(AuditEventDTO::action).containsExactly("ORDER_METRICS_REJECTED");
    }

    @Test
    void refusesANullFilter() {
        assertThatThrownBy(() -> service.consultOrderMetrics(null))
                .isInstanceOf(InvalidReportFilterException.class);
        assertThatThrownBy(() -> service.exportOrderMetrics(null, ReportExportFormat.CSV))
                .isInstanceOf(InvalidReportFilterException.class);
    }

    @Test
    @DisplayName("A source that cannot be read gives no partial metrics")
    void failsWhenASourceIsUnavailable() {
        when(capacity.readScheduleCapacity(any(), any(), any(), any(), any()))
                .thenThrow(new IllegalStateException("schedules down"));

        assertThatThrownBy(() -> service.consultOrderMetrics(filter(null, "PHYSICIAN")))
                .isInstanceOf(ReportingSourceUnavailableException.class);
        assertThat(audited()).extracting(AuditEventDTO::action)
                .containsExactly("ORDER_METRICS_SOURCE_UNAVAILABLE");
    }

    @Test
    void nullSourcesCountAsNoData() {
        when(orderData.readOrdersOf("phy-1")).thenReturn(null);
        when(orderData.readFollowUpsOf("phy-1")).thenReturn(null);
        when(capacity.readScheduleCapacity(any(), any(), any(), any(), any())).thenReturn(null);

        assertThat(service.consultOrderMetrics(filter(null, "PHYSICIAN")).hasNoData()).isTrue();
    }

    @Test
    @DisplayName("A refusal is not hidden by a failing audit")
    void auditFailureDoesNotHideTheRefusal() {
        doThrow(new IllegalStateException("audit down")).when(audit).recordEvent(any());

        assertThatThrownBy(() -> service.consultOrderMetrics(filter(null, "PATIENT")))
                .isInstanceOf(UnauthorizedReportAccessException.class);
    }

    @Test
    @DisplayName("Export of the aggregated summary is audited")
    void exportsTheSummary() {
        ExportedReportDTO exported = service.exportOrderMetrics(filter(null, "PHYSICIAN"), ReportExportFormat.CSV);

        assertThat(exported.format()).isEqualTo(ReportExportFormat.CSV);
        assertThat(exported.content()).contains("SUMMARY,totalOrders,1");
        assertThat(audited()).extracting(AuditEventDTO::action)
                .containsExactly("ORDER_METRICS_CONSULTED", "ORDER_METRICS_EXPORTED");
    }

    @Test
    void exportNeedsAPhysicianAndAFormat() {
        assertThatThrownBy(() -> service.exportOrderMetrics(filter(null, "PATIENT"), ReportExportFormat.CSV))
                .isInstanceOf(UnauthorizedReportAccessException.class);
        assertThatThrownBy(() -> service.exportOrderMetrics(filter(null, "PHYSICIAN"), null))
                .isInstanceOfSatisfying(InvalidReportFilterException.class,
                        ex -> assertThat(ex.getInvalidFields()).containsExactly("format"));
        verify(exporter, never()).export(any(), any());
    }

    @Test
    void exportFailuresAreAuditedAndReported() {
        doThrow(new IllegalStateException("disk")).when(exporter).export(any(), eq(ReportExportFormat.JSON));
        assertThatThrownBy(() -> service.exportOrderMetrics(filter(null, "PHYSICIAN"), ReportExportFormat.JSON))
                .isInstanceOf(ReportExportException.class);

        doThrow(new ReportExportException("broken", null)).when(exporter).export(any(), eq(ReportExportFormat.CSV));
        assertThatThrownBy(() -> service.exportOrderMetrics(filter(null, "PHYSICIAN"), ReportExportFormat.CSV))
                .isInstanceOf(ReportExportException.class).hasMessage("broken");

        assertThat(audited()).extracting(AuditEventDTO::action)
                .contains("ORDER_METRICS_EXPORT_FAILED");
    }

    @Test
    void requiresItsCollaborators() {
        AccessControlService access = AccessControlService.standardRolesOnly();
        assertThatThrownBy(() -> new OperationalMetricsServiceImpl(null, capacity, access, audit))
                .isInstanceOf(NullPointerException.class);
        assertThat(new OperationalMetricsServiceImpl(orderData, capacity, access, audit)).isNotNull();
    }
}
