package com.sescam.radiodiagnostics.server.analytics;

import com.sescam.radiodiagnostics.common.analytics.ExportedReportDTO;
import com.sescam.radiodiagnostics.common.analytics.InvalidReportFilterException;
import com.sescam.radiodiagnostics.common.analytics.ReportExportFormat;
import com.sescam.radiodiagnostics.common.analytics.UsageGrouping;
import com.sescam.radiodiagnostics.common.analytics.UsageModule;
import com.sescam.radiodiagnostics.common.analytics.UsageReportDTO;
import com.sescam.radiodiagnostics.common.analytics.UsageReportRequestDTO;
import com.sescam.radiodiagnostics.common.analytics.UsageReportType;
import com.sescam.radiodiagnostics.common.analytics.UsageStatisticsService;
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

/** REST endpoints for UC-ADM-05: Generate Statistics and Usage Analytics (C10 v1.1.0). */
@RestController
@RequestMapping("/api/v1/usage-statistics")
public class UsageStatisticsRestController {

    private final UsageStatisticsService usageStatisticsService;

    public UsageStatisticsRestController(UsageStatisticsService usageStatisticsService) {
        this.usageStatisticsService = usageStatisticsService;
    }

    @GetMapping
    public ResponseEntity<UsageReportDTO> generate(
            @RequestParam(value = "reportType", required = false) String reportType,
            @RequestParam(value = "fromDate", required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fromDate,
            @RequestParam(value = "toDate", required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate toDate,
            @RequestParam(value = "grouping", required = false) String grouping,
            @RequestParam(value = "module", required = false) String module,
            @RequestHeader(value = "X-Actor-Id", defaultValue = "") String actorId,
            @RequestHeader(value = "X-Actor-Role", defaultValue = "") String actorRole) {
        return ResponseEntity.ok(usageStatisticsService.generateUsageReport(
                toRequest(reportType, fromDate, toDate, grouping, module, actorId, actorRole)));
    }

    @GetMapping("/export")
    public ResponseEntity<ExportedReportDTO> export(
            @RequestParam(value = "reportType", required = false) String reportType,
            @RequestParam(value = "fromDate", required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fromDate,
            @RequestParam(value = "toDate", required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate toDate,
            @RequestParam(value = "grouping", required = false) String grouping,
            @RequestParam(value = "module", required = false) String module,
            @RequestParam(value = "format", defaultValue = "CSV") String format,
            @RequestHeader(value = "X-Actor-Id", defaultValue = "") String actorId,
            @RequestHeader(value = "X-Actor-Role", defaultValue = "") String actorRole) {
        UsageReportRequestDTO request = toRequest(reportType, fromDate, toDate, grouping, module, actorId, actorRole);
        ReportExportFormat parsedFormat = parse(ReportExportFormat.class, format, "format");
        return ResponseEntity.ok(usageStatisticsService.exportUsageReport(request, parsedFormat));
    }

    private static UsageReportRequestDTO toRequest(String reportType, LocalDate fromDate, LocalDate toDate,
                                                   String grouping, String module, String actorId,
                                                   String actorRole) {
        return new UsageReportRequestDTO(
                parse(UsageReportType.class, reportType, "reportType"), fromDate, toDate,
                parse(UsageGrouping.class, grouping, "grouping"),
                parse(UsageModule.class, module, "module"), actorId, actorRole);
    }

    private static <E extends Enum<E>> E parse(Class<E> type, String raw, String field) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        try {
            return Enum.valueOf(type, raw.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            throw new InvalidReportFilterException("Unsupported " + field + " '" + raw + "'.", List.of(field));
        }
    }
}
