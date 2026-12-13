package com.sescam.radiodiagnostics.client.analytics;

import com.sescam.radiodiagnostics.common.analytics.ExportedReportDTO;
import com.sescam.radiodiagnostics.common.analytics.ModalityWorkloadDTO;
import com.sescam.radiodiagnostics.common.analytics.OperationalMetricsDTO;
import com.sescam.radiodiagnostics.common.analytics.ReportExportFormat;
import com.sescam.radiodiagnostics.common.catalogue.ModalityType;
import com.sescam.radiodiagnostics.common.orders.PriorityLevel;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * View of UC-PHY-06 in the client app: the physician consults the operational metrics of their orders.
 *
 * <p>Flow: {@code GET /analytics/order-metrics} shows the filters (step 2; the last 30 days by default), and the
 * summary cards and charts returned by the server (steps 3-4), or the empty state (3a).
 * {@code GET /analytics/order-metrics/export} downloads the same summary as CSV or JSON. The actor comes from the
 * {@code X-Actor-Id}/{@code X-Actor-Role} headers until the client has login, as in the other views.
 */
@Controller
@RequestMapping("/analytics/order-metrics")
public class OperationalMetricsViewController {

    static final String VIEW = "analytics/order-metrics";

    private final OperationalMetricsApiClient apiClient;
    private final Clock clock;

    @Autowired
    public OperationalMetricsViewController(OperationalMetricsApiClient apiClient) {
        this(apiClient, Clock.systemDefaultZone());
    }

    OperationalMetricsViewController(OperationalMetricsApiClient apiClient, Clock clock) {
        this.apiClient = apiClient;
        this.clock = clock;
    }

    /** Steps 1-4: filters, then summary indicator cards and charts. */
    @GetMapping
    public String consult(@ModelAttribute("filter") OperationalMetricsForm filter, BindingResult binding, Model model,
                          @RequestHeader(value = "X-Actor-Id", defaultValue = "") String actorId,
                          @RequestHeader(value = "X-Actor-Role", defaultValue = "") String actorRole) {
        options(model);
        filter.applyDefaults(LocalDate.now(clock));
        Map<String, String> errors = filter.validate();
        unknownValues(binding, errors);
        if (!errors.isEmpty()) {
            model.addAttribute("errors", errors);
            return VIEW;
        }
        try {
            OperationalMetricsDTO metrics = apiClient.consult(filter.toFilter(actorId, actorRole));
            model.addAttribute("metrics", metrics);
            model.addAttribute("maxModalityOrders", metrics.workloadByModality().stream()
                    .mapToInt(ModalityWorkloadDTO::orders).max().orElse(0));
        } catch (OperationalMetricsClientException ex) {
            failed(ex, model);
        }
        return VIEW;
    }

    /** Download of the aggregated summary; on failure the page is shown again with the error. */
    @GetMapping("/export")
    public Object export(@ModelAttribute("filter") OperationalMetricsForm filter, BindingResult binding,
                         @RequestParam(value = "format", defaultValue = "CSV") String format, Model model,
                         @RequestHeader(value = "X-Actor-Id", defaultValue = "") String actorId,
                         @RequestHeader(value = "X-Actor-Role", defaultValue = "") String actorRole) {
        options(model);
        Map<String, String> errors = filter.validate();
        unknownValues(binding, errors);
        ReportExportFormat parsed = parseFormat(format);
        if (parsed == null) {
            errors.put("format", "Select CSV or JSON.");
        }
        if (!errors.isEmpty()) {
            model.addAttribute("errors", errors);
            return VIEW;
        }
        try {
            ExportedReportDTO exported = apiClient.export(filter.toFilter(actorId, actorRole), parsed);
            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.parseMediaType(exported.contentType()));
            headers.setContentDisposition(ContentDisposition.attachment().filename(exported.fileName()).build());
            return ResponseEntity.ok().headers(headers).body(exported.content().getBytes(StandardCharsets.UTF_8));
        } catch (OperationalMetricsClientException ex) {
            failed(ex, model);
            return VIEW;
        }
    }

    /**
     * A modality or priority that is not one of the listed values (an old or hand-typed link) fails the binding; it
     * is shown next to its field instead of a 400 error page (#281).
     */
    static void unknownValues(BindingResult binding, Map<String, String> errors) {
        binding.getFieldErrors().forEach(e -> errors.putIfAbsent(e.getField(), "Select one of the listed values."));
    }

    private static ReportExportFormat parseFormat(String raw) {
        try {
            return ReportExportFormat.valueOf(raw.trim().toUpperCase(Locale.ROOT));
        } catch (RuntimeException ex) {
            return null;
        }
    }

    private static void options(Model model) {
        model.addAttribute("modalities", ModalityType.values());
        model.addAttribute("priorities", PriorityLevel.values());
        model.addAttribute("formats", ReportExportFormat.values());
    }

    private static void failed(OperationalMetricsClientException ex, Model model) {
        model.addAttribute("failure", ex);
        if (ex.getKind() == OperationalMetricsClientException.Kind.INVALID_DATA) {
            Map<String, String> errors = new LinkedHashMap<>();
            List<String> fields = ex.getInvalidFields();
            fields.forEach(f -> errors.put("dateRange".equals(f) ? "toDate" : f, "This filter is not valid."));
            model.addAttribute("errors", errors);
        }
    }
}
