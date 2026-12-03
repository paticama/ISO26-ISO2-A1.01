package com.sescam.radiodiagnostics.server.analytics;

import com.sescam.radiodiagnostics.common.analytics.ExportedReportDTO;
import com.sescam.radiodiagnostics.common.analytics.InvalidReportFilterException;
import com.sescam.radiodiagnostics.common.analytics.OperationalReportDTO;
import com.sescam.radiodiagnostics.common.analytics.OperationalReportRequestDTO;
import com.sescam.radiodiagnostics.common.analytics.OperationalReportService;
import com.sescam.radiodiagnostics.common.analytics.OperationalReportType;
import com.sescam.radiodiagnostics.common.analytics.ReportExportFormat;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;
import java.util.Locale;

/** REST endpoints for UC-AAD-06: Generate and Export Operational Reports (C10 v1.0.0). */
@RestController
@RequestMapping("/api/v1/reports/operational")
public class OperationalReportRestController {

    private final OperationalReportService reportService;

    public OperationalReportRestController(OperationalReportService reportService) {
        this.reportService = reportService;
    }

    @GetMapping
    public ResponseEntity<OperationalReportDTO> generate(
            @RequestParam(value = "reportType", required = false) String reportType,
            @RequestParam(value = "fromDate", required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fromDate,
            @RequestParam(value = "toDate", required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate toDate,
            @RequestParam(value = "modality", required = false) String modality,
            @RequestParam(value = "resourceId", required = false) String resourceId,
            @RequestParam(value = "locationId", required = false) String locationId,
            @RequestHeader(value = "X-Actor-Id", defaultValue = "") String actorId,
            @RequestHeader(value = "X-Actor-Role", defaultValue = "") String actorRole) {
        OperationalReportType parsedType = parseReportType(reportType);
        OperationalReportRequestDTO request = new OperationalReportRequestDTO(
                parsedType, fromDate, toDate, modality, resourceId, locationId, actorId, actorRole);
        return ResponseEntity.ok(reportService.generateReport(request));
    }

    @GetMapping("/export")
    public ResponseEntity<ExportedReportDTO> export(
            @RequestParam(value = "reportType", required = false) String reportType,
            @RequestParam(value = "fromDate", required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fromDate,
            @RequestParam(value = "toDate", required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate toDate,
            @RequestParam(value = "modality", required = false) String modality,
            @RequestParam(value = "resourceId", required = false) String resourceId,
            @RequestParam(value = "locationId", required = false) String locationId,
            @RequestParam(value = "format", defaultValue = "CSV") String format,
            @RequestHeader(value = "X-Actor-Id", defaultValue = "") String actorId,
            @RequestHeader(value = "X-Actor-Role", defaultValue = "") String actorRole) {
        OperationalReportType parsedType = parseReportType(reportType);
        ReportExportFormat parsedFormat = parseFormat(format);
        OperationalReportRequestDTO request = new OperationalReportRequestDTO(
                parsedType, fromDate, toDate, modality, resourceId, locationId, actorId, actorRole);
        return ResponseEntity.ok(reportService.exportReport(request, parsedFormat));
    }

    private static OperationalReportType parseReportType(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        try {
            return OperationalReportType.valueOf(raw.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            throw new InvalidReportFilterException(
                    "Unsupported reportType '" + raw + "'.", List.of("reportType"));
        }
    }

    private static ReportExportFormat parseFormat(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        try {
            return ReportExportFormat.valueOf(raw.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            throw new InvalidReportFilterException(
                    "Unsupported export format '" + raw + "'.", List.of("format"));
        }
    }
}
