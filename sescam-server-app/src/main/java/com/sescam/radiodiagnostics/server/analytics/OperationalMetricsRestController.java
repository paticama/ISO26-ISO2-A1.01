package com.sescam.radiodiagnostics.server.analytics;

import com.sescam.radiodiagnostics.common.analytics.ExportedReportDTO;
import com.sescam.radiodiagnostics.common.analytics.InvalidReportFilterException;
import com.sescam.radiodiagnostics.common.analytics.MetricsFilterDTO;
import com.sescam.radiodiagnostics.common.analytics.OperationalMetricsDTO;
import com.sescam.radiodiagnostics.common.analytics.OperationalMetricsService;
import com.sescam.radiodiagnostics.common.analytics.ReportExportFormat;
import com.sescam.radiodiagnostics.common.catalogue.ModalityType;
import com.sescam.radiodiagnostics.common.orders.PriorityLevel;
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

/**
 * REST endpoints of UC-PHY-06: Consult Operational Metrics on Orders (C10 v1.2.0). The physician comes from the
 * {@code X-Actor-Id}/{@code X-Actor-Role} headers, as in the other endpoints.
 */
@RestController
@RequestMapping("/api/v1/analytics/order-metrics")
public class OperationalMetricsRestController {

    private final OperationalMetricsService metricsService;

    public OperationalMetricsRestController(OperationalMetricsService metricsService) {
        this.metricsService = metricsService;
    }

    /** Steps 2-4: metrics of the physician's orders; 200 with status EMPTY when nothing matches (3a). */
    @GetMapping
    public ResponseEntity<OperationalMetricsDTO> consult(
            @RequestParam(value = "fromDate", required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fromDate,
            @RequestParam(value = "toDate", required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate toDate,
            @RequestParam(value = "modality", required = false) String modality,
            @RequestParam(value = "examTypeCode", required = false) String examTypeCode,
            @RequestParam(value = "priority", required = false) String priority,
            @RequestHeader(value = "X-Actor-Id", defaultValue = "") String actorId,
            @RequestHeader(value = "X-Actor-Role", defaultValue = "") String actorRole) {
        return ResponseEntity.ok(metricsService.consultOrderMetrics(
                filter(fromDate, toDate, modality, examTypeCode, priority, actorId, actorRole)));
    }

    /** Aggregated summary as CSV or JSON for clinical audit meetings. */
    @GetMapping("/export")
    public ResponseEntity<ExportedReportDTO> export(
            @RequestParam(value = "fromDate", required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fromDate,
            @RequestParam(value = "toDate", required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate toDate,
            @RequestParam(value = "modality", required = false) String modality,
            @RequestParam(value = "examTypeCode", required = false) String examTypeCode,
            @RequestParam(value = "priority", required = false) String priority,
            @RequestParam(value = "format", defaultValue = "CSV") String format,
            @RequestHeader(value = "X-Actor-Id", defaultValue = "") String actorId,
            @RequestHeader(value = "X-Actor-Role", defaultValue = "") String actorRole) {
        MetricsFilterDTO filter = filter(fromDate, toDate, modality, examTypeCode, priority, actorId, actorRole);
        return ResponseEntity.ok(metricsService.exportOrderMetrics(filter,
                parse(ReportExportFormat.class, format, "format")));
    }

    private static MetricsFilterDTO filter(LocalDate fromDate, LocalDate toDate, String modality, String examTypeCode,
                                           String priority, String actorId, String actorRole) {
        return new MetricsFilterDTO(fromDate, toDate, parse(ModalityType.class, modality, "modality"), examTypeCode,
                parse(PriorityLevel.class, priority, "priority"), actorId, actorRole);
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
