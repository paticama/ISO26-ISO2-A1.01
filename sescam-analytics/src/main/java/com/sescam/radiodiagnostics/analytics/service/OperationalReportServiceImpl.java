package com.sescam.radiodiagnostics.analytics.service;

import com.sescam.radiodiagnostics.analytics.internal.OperationalMetricsCalculator;
import com.sescam.radiodiagnostics.analytics.internal.OperationalReportRules;
import com.sescam.radiodiagnostics.common.analytics.BookingOutcomeSnapshotDTO;
import com.sescam.radiodiagnostics.common.analytics.ExportedReportDTO;
import com.sescam.radiodiagnostics.common.analytics.InvalidReportFilterException;
import com.sescam.radiodiagnostics.common.analytics.OperationalDataGateway;
import com.sescam.radiodiagnostics.common.analytics.OperationalReportDTO;
import com.sescam.radiodiagnostics.common.analytics.OperationalReportRequestDTO;
import com.sescam.radiodiagnostics.common.analytics.OperationalReportService;
import com.sescam.radiodiagnostics.common.analytics.ReportDataQualityStatus;
import com.sescam.radiodiagnostics.common.analytics.ReportExportException;
import com.sescam.radiodiagnostics.common.analytics.ReportExportFormat;
import com.sescam.radiodiagnostics.common.analytics.ReportExporterGateway;
import com.sescam.radiodiagnostics.common.analytics.ReportScopePolicyGateway;
import com.sescam.radiodiagnostics.common.analytics.ReportingSourceUnavailableException;
import com.sescam.radiodiagnostics.common.analytics.ScheduleCapacitySnapshotDTO;
import com.sescam.radiodiagnostics.common.analytics.UnauthorizedReportAccessException;
import com.sescam.radiodiagnostics.common.analytics.WaitlistSnapshotEntryDTO;
import com.sescam.radiodiagnostics.common.analytics.WorklistSnapshotEntryDTO;
import com.sescam.radiodiagnostics.common.security.AccessControlService;
import com.sescam.radiodiagnostics.common.security.AuditEventDTO;
import com.sescam.radiodiagnostics.common.security.AuditService;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * Realization of UC-AAD-06: Generate Operational Reports (C10 sescam-analytics v1.0.0).
 *
 * <p>Read-only: never mutates schedules, bookings, waitlist entries, or worklists.
 * Enforces RBAC before filter validation, records audit entries for every access/refusal/export (NFR-11),
 * and reports empty (A1), invalid (A2), restricted (A3), export-failed (A4), and source-unavailable (A5)
 * outcomes explicitly.
 */
public class OperationalReportServiceImpl implements OperationalReportService {

    private final OperationalDataGateway dataGateway;
    private final ReportScopePolicyGateway scopePolicyGateway;
    private final ReportExporterGateway exporterGateway;
    private final AccessControlService accessControlService;
    private final AuditService auditService;
    private final OperationalReportRules rules;
    private final OperationalMetricsCalculator calculator;
    private final Clock clock;

    public OperationalReportServiceImpl(OperationalDataGateway dataGateway,
                                        ReportScopePolicyGateway scopePolicyGateway,
                                        ReportExporterGateway exporterGateway,
                                        AccessControlService accessControlService,
                                        AuditService auditService) {
        this(dataGateway, scopePolicyGateway, exporterGateway, accessControlService, auditService,
                new OperationalReportRules(), new OperationalMetricsCalculator(), Clock.systemUTC());
    }

    public OperationalReportServiceImpl(OperationalDataGateway dataGateway,
                                        ReportScopePolicyGateway scopePolicyGateway,
                                        ReportExporterGateway exporterGateway,
                                        AccessControlService accessControlService,
                                        AuditService auditService,
                                        OperationalReportRules rules,
                                        OperationalMetricsCalculator calculator,
                                        Clock clock) {
        this.dataGateway = Objects.requireNonNull(dataGateway, "dataGateway must not be null");
        this.scopePolicyGateway = Objects.requireNonNull(scopePolicyGateway, "scopePolicyGateway must not be null");
        this.exporterGateway = Objects.requireNonNull(exporterGateway, "exporterGateway must not be null");
        this.accessControlService = Objects.requireNonNull(accessControlService, "accessControlService must not be null");
        this.auditService = Objects.requireNonNull(auditService, "auditService must not be null");
        this.rules = Objects.requireNonNull(rules, "rules must not be null");
        this.calculator = Objects.requireNonNull(calculator, "calculator must not be null");
        this.clock = Objects.requireNonNull(clock, "clock must not be null");
    }

    @Override
    public OperationalReportDTO generateReport(OperationalReportRequestDTO request) {
        if (request == null) {
            auditBestEffort("OPERATIONAL_REPORT_REJECTED", null, null, "Null report request");
            throw new InvalidReportFilterException("Report request is mandatory.", List.of("request"));
        }
        authorize(request.actorId(), request.actorRole());

        List<String> invalid = rules.invalidFields(request);
        if (!invalid.isEmpty()) {
            auditBestEffort("OPERATIONAL_REPORT_REJECTED", request.actorId(), null,
                    "Invalid filters: " + invalid);
            throw new InvalidReportFilterException(
                    "Invalid operational report filter(s): " + String.join(", ", invalid) + ".", invalid);
        }

        String modality = rules.normalizeUpper(request.modality());
        String resourceId = rules.normalizeTrim(request.resourceId());
        String requestedLocation = rules.normalizeTrim(request.locationId());

        // A3: Restrict scope to actor's authorized location when a policy restriction applies
        List<String> restrictionNotes = new ArrayList<>();
        boolean scopeRestricted = false;
        String effectiveLocation = requestedLocation;
        Optional<String> allowedLocation = scopePolicyGateway.authorizedLocationFor(
                request.actorId(), request.actorRole());
        if (allowedLocation.isPresent()) {
            String permitted = allowedLocation.get();
            if (requestedLocation == null || !permitted.equalsIgnoreCase(requestedLocation)) {
                effectiveLocation = permitted;
                scopeRestricted = true;
                restrictionNotes.add("RESTRICTED_SCOPE: Result limited to authorized location '" + permitted + "'.");
                audit("OPERATIONAL_REPORT_SCOPE_RESTRICTED", request.actorId(), permitted,
                        "Requested location '" + requestedLocation + "' restricted to '" + permitted + "'");
            }
        }

        // A5: Read operational snapshots; never present incomplete results as complete if a source fails
        List<ScheduleCapacitySnapshotDTO> schedules;
        List<BookingOutcomeSnapshotDTO> bookings;
        List<WaitlistSnapshotEntryDTO> waitlist;
        List<WorklistSnapshotEntryDTO> worklist;
        try {
            schedules = safeList(dataGateway.readScheduleCapacity(
                    request.fromDate(), request.toDate(), modality, resourceId, effectiveLocation));
            bookings = safeList(dataGateway.readBookingOutcomes(
                    request.fromDate(), request.toDate(), modality, resourceId, effectiveLocation));
            waitlist = safeList(dataGateway.readWaitlistEntries(modality));
            worklist = safeList(dataGateway.readWorklistEntries(
                    request.fromDate(), request.toDate(), modality, resourceId));
        } catch (RuntimeException ex) {
            auditBestEffort("OPERATIONAL_REPORT_SOURCE_UNAVAILABLE", request.actorId(), null,
                    "Reporting source unavailable: " + ex.getClass().getSimpleName());
            throw new ReportingSourceUnavailableException(
                    "Operational reporting data source is currently unavailable. Incomplete reports are not returned.",
                    ex);
        }

        Instant now = clock.instant();
        String reportId = "OPR-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase(Locale.ROOT);
        boolean empty = schedules.isEmpty() && bookings.isEmpty() && waitlist.isEmpty() && worklist.isEmpty();

        OperationalMetricsCalculator.CalculationResult calculated = empty
                ? new OperationalMetricsCalculator.CalculationResult(List.of(), List.of())
                : calculator.calculate(request.reportType(), schedules, bookings, waitlist, worklist, now);

        ReportDataQualityStatus qualityStatus;
        String statusMessage;
        if (empty) {
            qualityStatus = ReportDataQualityStatus.EMPTY;
            statusMessage = "NO_DATA: No operational records matched the selected period and filters.";
        } else if (scopeRestricted) {
            qualityStatus = ReportDataQualityStatus.RESTRICTED;
            statusMessage = "RESTRICTED_SCOPE: Report limited to authorized location '" + effectiveLocation + "'.";
        } else {
            qualityStatus = ReportDataQualityStatus.COMPLETE;
            statusMessage = "Operational report generated successfully.";
        }

        String summary = "type=" + request.reportType()
                + ", period=" + request.fromDate() + ".." + request.toDate()
                + ", modality=" + modality + ", resource=" + resourceId + ", location=" + effectiveLocation
                + ", quality=" + qualityStatus;
        audit("OPERATIONAL_REPORT_GENERATED", request.actorId(), reportId, summary);

        return new OperationalReportDTO(
                reportId,
                request.reportType(),
                request.fromDate(),
                request.toDate(),
                modality,
                resourceId,
                effectiveLocation,
                qualityStatus,
                statusMessage,
                scopeRestricted,
                restrictionNotes,
                calculated.metrics(),
                calculated.breakdown(),
                now,
                request.actorId().trim()
        );
    }

    @Override
    public ExportedReportDTO exportReport(OperationalReportRequestDTO request, ReportExportFormat format) {
        if (request == null) {
            auditBestEffort("OPERATIONAL_REPORT_REJECTED", null, null, "Null export request");
            throw new InvalidReportFilterException("Report request is mandatory.", List.of("request"));
        }
        authorize(request.actorId(), request.actorRole());
        if (format == null) {
            auditBestEffort("OPERATIONAL_REPORT_REJECTED", request.actorId(), null, "Missing export format");
            throw new InvalidReportFilterException("Export format is mandatory.", List.of("format"));
        }

        OperationalReportDTO report = generateReport(request);
        try {
            ExportedReportDTO exported = exporterGateway.export(report, format);
            audit("OPERATIONAL_REPORT_EXPORTED", request.actorId(), report.reportId(),
                    "Exported report " + report.reportId() + " as " + format);
            return exported;
        } catch (ReportExportException ex) {
            auditBestEffort("OPERATIONAL_REPORT_EXPORT_FAILED", request.actorId(), report.reportId(),
                    "Export failed (" + format + "): " + ex.getMessage());
            throw ex;
        } catch (RuntimeException ex) {
            auditBestEffort("OPERATIONAL_REPORT_EXPORT_FAILED", request.actorId(), report.reportId(),
                    "Export failed (" + format + "): " + ex.getClass().getSimpleName());
            throw new ReportExportException("Failed to export operational report in " + format + " format.", ex);
        }
    }

    private void authorize(String actorId, String actorRole) {
        if (actorId == null || actorId.isBlank()
                || !accessControlService.canGenerateOperationalReports(actorId, actorRole)) {
            auditBestEffort("OPERATIONAL_REPORT_ACCESS_DENIED", actorId, null, "Role: " + actorRole);
            throw new UnauthorizedReportAccessException(
                    "Role '" + actorRole + "' is not authorized to generate operational reports.");
        }
    }

    private void audit(String action, String actorId, String resourceId, String details) {
        auditService.recordEvent(new AuditEventDTO(
                action, actorId, resourceId, null, null, details, clock.instant()));
    }

    private void auditBestEffort(String action, String actorId, String resourceId, String details) {
        try {
            audit(action, actorId, resourceId, details);
        } catch (RuntimeException ignored) {
            // Do not mask business/authorization exceptions with audit failure
        }
    }

    private static <T> List<T> safeList(List<T> items) {
        return items == null ? List.of() : items;
    }
}
