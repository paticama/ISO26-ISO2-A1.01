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
import com.sescam.radiodiagnostics.common.analytics.UsageEventSource;
import com.sescam.radiodiagnostics.common.analytics.UsageGrouping;
import com.sescam.radiodiagnostics.common.analytics.UsageReportDTO;
import com.sescam.radiodiagnostics.common.analytics.UsageReportRequestDTO;
import com.sescam.radiodiagnostics.common.analytics.UsageStatisticsService;
import com.sescam.radiodiagnostics.common.security.AccessControlService;
import com.sescam.radiodiagnostics.common.security.AuditEventDTO;
import com.sescam.radiodiagnostics.common.security.AuditService;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.TreeSet;
import java.util.UUID;

/**
 * Realization of UC-ADM-05: Generate Statistics and Usage Analytics (C10 sescam-analytics v1.1.0).
 *
 * <p>Read-only over the audit trail. The role is checked before anything is read; refusals are audited best effort
 * (NFR-11); the access that produces the figures is audited before they are returned, and if that audit fails
 * nothing is returned. A report that could not read part of the period is {@code INCOMPLETE}, never complete.</p>
 */
public class UsageStatisticsServiceImpl implements UsageStatisticsService {

    public static final ZoneId MADRID = ZoneId.of("Europe/Madrid");

    static final String ACTION_GENERATED = "USAGE_STATISTICS_GENERATED";
    static final String ACTION_EXPORTED = "USAGE_STATISTICS_EXPORTED";
    static final String ACTION_ACCESS_DENIED = "USAGE_STATISTICS_ACCESS_DENIED";
    static final String ACTION_REJECTED = "USAGE_STATISTICS_REJECTED";
    static final String ACTION_FAILED = "USAGE_STATISTICS_FAILED";
    static final String ACTION_EXPORT_FAILED = "USAGE_STATISTICS_EXPORT_FAILED";
    static final String RESOURCE = "usage-statistics";

    static final String EMPTY_MESSAGE = "No activity was recorded for the selected period and filters.";

    private final UsageEventSource eventSource;
    private final AccessControlService accessControlService;
    private final AuditService auditService;
    private final UsageStatisticsRules rules;
    private final UsageModuleClassifier classifier;
    private final UsageReportCalculator calculator;
    private final UsageReportExporter exporter;
    private final Clock clock;

    public UsageStatisticsServiceImpl(UsageEventSource eventSource,
                                      AccessControlService accessControlService,
                                      AuditService auditService) {
        this(eventSource, accessControlService, auditService, Clock.system(MADRID));
    }

    public UsageStatisticsServiceImpl(UsageEventSource eventSource,
                                      AccessControlService accessControlService,
                                      AuditService auditService,
                                      Clock clock) {
        this(eventSource, accessControlService, auditService, new UsageStatisticsRules(),
                new UsageModuleClassifier(), clock);
    }

    private UsageStatisticsServiceImpl(UsageEventSource eventSource,
                                       AccessControlService accessControlService,
                                       AuditService auditService,
                                       UsageStatisticsRules rules,
                                       UsageModuleClassifier classifier,
                                       Clock clock) {
        this(eventSource, accessControlService, auditService, rules, classifier,
                new UsageReportCalculator(classifier), new UsageReportExporter(clock), clock);
    }

    public UsageStatisticsServiceImpl(UsageEventSource eventSource,
                                      AccessControlService accessControlService,
                                      AuditService auditService,
                                      UsageStatisticsRules rules,
                                      UsageModuleClassifier classifier,
                                      UsageReportCalculator calculator,
                                      UsageReportExporter exporter,
                                      Clock clock) {
        this.eventSource = Objects.requireNonNull(eventSource, "eventSource must not be null");
        this.accessControlService = Objects.requireNonNull(accessControlService, "accessControlService must not be null");
        this.auditService = Objects.requireNonNull(auditService, "auditService must not be null");
        this.rules = Objects.requireNonNull(rules, "rules must not be null");
        this.classifier = Objects.requireNonNull(classifier, "classifier must not be null");
        this.calculator = Objects.requireNonNull(calculator, "calculator must not be null");
        this.exporter = Objects.requireNonNull(exporter, "exporter must not be null");
        this.clock = Objects.requireNonNull(clock, "clock must not be null");
    }

    @Override
    public UsageReportDTO generateUsageReport(UsageReportRequestDTO request) {
        Objects.requireNonNull(request, "request must not be null");
        authorize(request);
        UsageReportDTO report = buildReport(request);
        audit(ACTION_GENERATED, request.actorId(), report.reportId(), describe(report, null));
        return report;
    }

    @Override
    public ExportedReportDTO exportUsageReport(UsageReportRequestDTO request, ReportExportFormat format) {
        Objects.requireNonNull(request, "request must not be null");
        authorize(request);
        if (format == null) {
            auditBestEffort(ACTION_REJECTED, request.actorId(), null, "Missing export format");
            throw new InvalidReportFilterException("Export format is mandatory.", List.of("format"));
        }
        UsageReportDTO report = buildReport(request);
        ExportedReportDTO exported;
        try {
            exported = exporter.export(report, format);
        } catch (ReportExportException ex) {
            auditBestEffort(ACTION_EXPORT_FAILED, request.actorId(), report.reportId(),
                    "Export failed (" + format + "): " + ex.getMessage());
            throw ex;
        } catch (RuntimeException ex) {
            auditBestEffort(ACTION_EXPORT_FAILED, request.actorId(), report.reportId(),
                    "Export failed (" + format + "): " + ex.getClass().getSimpleName());
            throw new ReportExportException("Failed to export usage statistics in " + format + " format.", ex);
        }
        audit(ACTION_EXPORTED, request.actorId(), report.reportId(), describe(report, format));
        return exported;
    }

    private void authorize(UsageReportRequestDTO request) {
        String actorId = request.actorId();
        if (actorId == null || actorId.isBlank()
                || !accessControlService.canViewUsageStatistics(actorId, request.actorRole())) {
            auditBestEffort(ACTION_ACCESS_DENIED, actorId, null, "Role: " + request.actorRole());
            throw new UnauthorizedReportAccessException(
                    "Role '" + request.actorRole() + "' is not authorized to view usage statistics.");
        }
    }

    private UsageReportDTO buildReport(UsageReportRequestDTO request) {
        List<String> invalid = rules.invalidFields(request, LocalDate.now(clock));
        if (!invalid.isEmpty()) {
            auditBestEffort(ACTION_REJECTED, request.actorId(), null, "Invalid fields: " + invalid);
            throw new InvalidReportFilterException(rules.narrowingHint(invalid), invalid);
        }

        UsageEventBatchDTO batch;
        try {
            batch = eventSource.readEvents(request.fromDate(), request.toDate(),
                    request.actorId().trim(), request.actorRole());
        } catch (ReportingSourceUnavailableException ex) {
            auditBestEffort(ACTION_FAILED, request.actorId(), null, "Audit trail unavailable: " + ex.getMessage());
            throw ex;
        } catch (UnauthorizedReportAccessException ex) {
            auditBestEffort(ACTION_ACCESS_DENIED, request.actorId(), null, "Audit trail refused the requester");
            throw ex;
        } catch (RuntimeException ex) {
            auditBestEffort(ACTION_FAILED, request.actorId(), null,
                    "Audit trail unavailable: " + ex.getClass().getSimpleName());
            throw new ReportingSourceUnavailableException(
                    "The audit trail is currently unavailable. Incomplete statistics are not returned.", ex);
        }
        if (batch == null) {
            batch = new UsageEventBatchDTO(List.of(), List.of());
        }

        UsageGrouping grouping = request.grouping() == null ? UsageGrouping.DAY : request.grouping();
        UsageReportRequestDTO effective = new UsageReportRequestDTO(request.reportType(), request.fromDate(),
                request.toDate(), grouping, request.module(), request.actorId(), request.actorRole());
        UsageReportCalculator.Result result = calculator.calculate(batch, effective, MADRID);

        List<LocalDate> unread = new TreeSet<>(batch.unreadDays().stream()
                .filter(d -> d != null && !d.isBefore(request.fromDate()) && !d.isAfter(request.toDate()))
                .toList()).stream().toList();
        List<String> notes = new ArrayList<>();
        for (LocalDate day : unread) {
            notes.add(day + ": audit events could not be read completely; not counted");
        }

        ReportDataQualityStatus status;
        String message;
        if (!unread.isEmpty()) {
            status = ReportDataQualityStatus.INCOMPLETE;
            message = "The figures are incomplete: " + unread.size()
                    + " day(s) of the period could not be read completely and are not counted.";
        } else if (result.matchingEvents() == 0) {
            status = ReportDataQualityStatus.EMPTY;
            message = EMPTY_MESSAGE;
        } else {
            status = ReportDataQualityStatus.COMPLETE;
            message = "Usage statistics generated successfully.";
        }

        String reportId = "USG-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase(Locale.ROOT);
        return new UsageReportDTO(reportId, request.reportType(), request.fromDate(), request.toDate(), grouping,
                request.module(), status, message, notes, result.metrics(), result.breakdown(),
                clock.instant(), request.actorId().trim());
    }

    private static String describe(UsageReportDTO report, ReportExportFormat format) {
        return "type=" + report.reportType()
                + ", period=" + report.fromDate() + ".." + report.toDate()
                + ", grouping=" + report.grouping()
                + ", module=" + (report.module() == null ? "ALL" : report.module())
                + ", status=" + report.dataQualityStatus()
                + (format == null ? "" : ", format=" + format);
    }

    private void audit(String action, String actorId, String reportId, String details) {
        auditService.recordEvent(new AuditEventDTO(
                action, actorId == null ? null : actorId.trim(), RESOURCE, null, null,
                (reportId == null ? "" : "reportId=" + reportId + "; ") + details, clock.instant()));
    }

    private void auditBestEffort(String action, String actorId, String reportId, String details) {
        try {
            audit(action, actorId, reportId, details);
        } catch (RuntimeException ignored) {
            // A failing audit must not mask the business exception (NFR-11 best effort for refusals).
        }
    }
}
