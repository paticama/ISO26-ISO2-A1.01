package com.sescam.radiodiagnostics.analytics.service;

import com.sescam.radiodiagnostics.analytics.internal.MetricsFilterRules;
import com.sescam.radiodiagnostics.analytics.internal.OrderMetricsCalculator;
import com.sescam.radiodiagnostics.analytics.internal.OrderMetricsExporter;
import com.sescam.radiodiagnostics.common.analytics.ExportedReportDTO;
import com.sescam.radiodiagnostics.common.analytics.FollowUpSnapshotDTO;
import com.sescam.radiodiagnostics.common.analytics.InvalidReportFilterException;
import com.sescam.radiodiagnostics.common.analytics.MetricsFilterDTO;
import com.sescam.radiodiagnostics.common.analytics.OperationalDataGateway;
import com.sescam.radiodiagnostics.common.analytics.OperationalMetricsDTO;
import com.sescam.radiodiagnostics.common.analytics.OperationalMetricsService;
import com.sescam.radiodiagnostics.common.analytics.OrderMetricsDataGateway;
import com.sescam.radiodiagnostics.common.analytics.OrderMetricsSnapshotDTO;
import com.sescam.radiodiagnostics.common.analytics.ReportDataQualityStatus;
import com.sescam.radiodiagnostics.common.analytics.ReportExportException;
import com.sescam.radiodiagnostics.common.analytics.ReportExportFormat;
import com.sescam.radiodiagnostics.common.analytics.ReportingSourceUnavailableException;
import com.sescam.radiodiagnostics.common.analytics.ScheduleCapacitySnapshotDTO;
import com.sescam.radiodiagnostics.common.analytics.UnauthorizedReportAccessException;
import com.sescam.radiodiagnostics.common.security.AccessControlService;
import com.sescam.radiodiagnostics.common.security.AuditEventDTO;
import com.sescam.radiodiagnostics.common.security.AuditService;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.UUID;

/**
 * Realization of UC-PHY-06: Consult Operational Metrics on Orders (C10 sescam-analytics v1.2.0).
 *
 * <p>Read only: it never changes orders, plans, bookings or schedules. Checks the role before anything else (only
 * physicians, the same rule as ordering procedures), restricts the data to the physician's own orders and plans,
 * audits every consultation, refusal and export (NFR-11), and reports the empty case (3a) as
 * {@link ReportDataQualityStatus#EMPTY} instead of an error. If a source cannot be read no partial metrics are
 * returned.
 */
public class OperationalMetricsServiceImpl implements OperationalMetricsService {

    private final OrderMetricsDataGateway orderDataGateway;
    private final OperationalDataGateway capacityGateway;
    private final AccessControlService accessControlService;
    private final AuditService auditService;
    private final MetricsFilterRules rules;
    private final OrderMetricsCalculator calculator;
    private final OrderMetricsExporter exporter;
    private final Clock clock;

    public OperationalMetricsServiceImpl(OrderMetricsDataGateway orderDataGateway,
                                         OperationalDataGateway capacityGateway,
                                         AccessControlService accessControlService,
                                         AuditService auditService) {
        this(orderDataGateway, capacityGateway, accessControlService, auditService, new MetricsFilterRules(),
                new OrderMetricsCalculator(), new OrderMetricsExporter(), Clock.systemUTC());
    }

    public OperationalMetricsServiceImpl(OrderMetricsDataGateway orderDataGateway,
                                         OperationalDataGateway capacityGateway,
                                         AccessControlService accessControlService,
                                         AuditService auditService,
                                         MetricsFilterRules rules,
                                         OrderMetricsCalculator calculator,
                                         OrderMetricsExporter exporter,
                                         Clock clock) {
        this.orderDataGateway = Objects.requireNonNull(orderDataGateway, "orderDataGateway must not be null");
        this.capacityGateway = Objects.requireNonNull(capacityGateway, "capacityGateway must not be null");
        this.accessControlService = Objects.requireNonNull(accessControlService,
                "accessControlService must not be null");
        this.auditService = Objects.requireNonNull(auditService, "auditService must not be null");
        this.rules = Objects.requireNonNull(rules, "rules must not be null");
        this.calculator = Objects.requireNonNull(calculator, "calculator must not be null");
        this.exporter = Objects.requireNonNull(exporter, "exporter must not be null");
        this.clock = Objects.requireNonNull(clock, "clock must not be null");
    }

    @Override
    public OperationalMetricsDTO consultOrderMetrics(MetricsFilterDTO filter) {
        if (filter == null) {
            auditBestEffort("ORDER_METRICS_REJECTED", null, null, "Null metrics filter");
            throw new InvalidReportFilterException("Metrics filter is mandatory.", List.of("filter"));
        }
        String physicianId = authorize(filter.actorId(), filter.actorRole());

        List<String> invalid = rules.invalidFields(filter);
        if (!invalid.isEmpty()) {
            auditBestEffort("ORDER_METRICS_REJECTED", physicianId, null, "Invalid filters: " + invalid);
            throw new InvalidReportFilterException(
                    "Invalid operational metrics filter(s): " + String.join(", ", invalid) + ".", invalid);
        }
        String examTypeCode = rules.normalizeExamTypeCode(filter.examTypeCode());

        List<OrderMetricsSnapshotDTO> orders;
        List<FollowUpSnapshotDTO> followUps;
        List<ScheduleCapacitySnapshotDTO> capacity;
        boolean followUpBookingsTracked;
        try {
            orders = safe(orderDataGateway.readOrdersOf(physicianId));
            followUps = safe(orderDataGateway.readFollowUpsOf(physicianId));
            capacity = safe(capacityGateway.readScheduleCapacity(filter.fromDate(), filter.toDate(),
                    filter.modality() == null ? null : filter.modality().name(), null, null));
            followUpBookingsTracked = orderDataGateway.followUpBookingsTracked();
        } catch (RuntimeException ex) {
            auditBestEffort("ORDER_METRICS_SOURCE_UNAVAILABLE", physicianId, null,
                    "Metrics source unavailable: " + ex.getClass().getSimpleName());
            throw new ReportingSourceUnavailableException(
                    "Order data is not available right now. Metrics are not shown incomplete; please retry.", ex);
        }

        Instant now = clock.instant();
        LocalDate today = now.atZone(ZoneOffset.UTC).toLocalDate();
        OrderMetricsCalculator.Result r = calculator.calculate(
                new OrderMetricsCalculator.Criteria(filter.fromDate(), filter.toDate(), filter.modality(),
                        examTypeCode, filter.priority()),
                orders, followUps, capacity, today, followUpBookingsTracked);

        String metricsId = "OPM-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase(Locale.ROOT);
        ReportDataQualityStatus status = r.empty() ? ReportDataQualityStatus.EMPTY : ReportDataQualityStatus.COMPLETE;
        String message = r.empty()
                ? "NO_DATA: No order records match the selected period and filters."
                : "Operational metrics calculated for " + r.totalOrders() + " order(s).";

        audit("ORDER_METRICS_CONSULTED", physicianId, metricsId,
                "period=" + filter.fromDate() + ".." + filter.toDate()
                        + ", modality=" + filter.modality() + ", examType=" + examTypeCode
                        + ", priority=" + filter.priority() + ", orders=" + r.totalOrders() + ", status=" + status);

        return new OperationalMetricsDTO(
                metricsId, filter.fromDate(), filter.toDate(), filter.modality(), examTypeCode, filter.priority(),
                physicianId, status, message,
                r.totalOrders(), r.executedOrders(), r.reportedOrders(), r.cancelledOrders(),
                r.pendingReportBacklog(),
                r.prescriptionToExecution(), r.executionToReport(), r.prescriptionToReport(),
                r.workloadByModality(), r.resourceUtilization(), r.followUpAdherence(), now);
    }

    @Override
    public ExportedReportDTO exportOrderMetrics(MetricsFilterDTO filter, ReportExportFormat format) {
        if (filter == null) {
            auditBestEffort("ORDER_METRICS_REJECTED", null, null, "Null metrics filter");
            throw new InvalidReportFilterException("Metrics filter is mandatory.", List.of("filter"));
        }
        String physicianId = authorize(filter.actorId(), filter.actorRole());
        if (format == null) {
            auditBestEffort("ORDER_METRICS_REJECTED", physicianId, null, "Missing export format");
            throw new InvalidReportFilterException("Export format is mandatory.", List.of("format"));
        }
        OperationalMetricsDTO metrics = consultOrderMetrics(filter);
        try {
            ExportedReportDTO exported = exporter.export(metrics, format);
            audit("ORDER_METRICS_EXPORTED", physicianId, metrics.metricsId(),
                    "Exported order metrics " + metrics.metricsId() + " as " + format);
            return exported;
        } catch (ReportExportException ex) {
            auditBestEffort("ORDER_METRICS_EXPORT_FAILED", physicianId, metrics.metricsId(), ex.getMessage());
            throw ex;
        } catch (RuntimeException ex) {
            auditBestEffort("ORDER_METRICS_EXPORT_FAILED", physicianId, metrics.metricsId(),
                    ex.getClass().getSimpleName());
            throw new ReportExportException("Failed to export the order metrics as " + format + ".", ex);
        }
    }

    /** Only physicians (same rule as ordering procedures, UC-PHY-01); returns the trimmed physician id. */
    private String authorize(String actorId, String actorRole) {
        if (actorId == null || actorId.isBlank() || !accessControlService.canOrderProcedures(actorId, actorRole)) {
            auditBestEffort("ORDER_METRICS_ACCESS_DENIED", actorId, null, "Role: " + actorRole);
            throw new UnauthorizedReportAccessException(
                    "Only physicians can consult operational metrics on their orders.");
        }
        return actorId.trim();
    }

    private void audit(String action, String actorId, String resourceKey, String details) {
        auditService.recordEvent(new AuditEventDTO(action, actorId, resourceKey, null, null, details, clock.instant()));
    }

    private void auditBestEffort(String action, String actorId, String resourceKey, String details) {
        try {
            audit(action, actorId, resourceKey, details);
        } catch (RuntimeException ignored) {
            // an audit failure must not hide the refusal itself
        }
    }

    private static <T> List<T> safe(List<T> items) {
        return items == null ? List.of() : items;
    }
}
