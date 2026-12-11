package com.sescam.radiodiagnostics.client.analytics;

import com.sescam.radiodiagnostics.common.security.Permission;
import com.sescam.radiodiagnostics.common.security.StandardRoles;
import com.sescam.radiodiagnostics.common.analytics.ExportedReportDTO;
import com.sescam.radiodiagnostics.common.analytics.OperationalReportDTO;
import com.sescam.radiodiagnostics.common.analytics.OperationalReportType;
import com.sescam.radiodiagnostics.common.analytics.ReportExportFormat;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.Map;

/** Admissions Staff UI controller for UC-AAD-06: Generate and Export Operational Reports. */
@Controller
@RequestMapping("/operational-reports")
public class OperationalReportViewController {

    static final String VIEW_NAME = "reports/operational";
    private final OperationalReportApiClient apiClient;

    public OperationalReportViewController(OperationalReportApiClient apiClient) {
        this.apiClient = apiClient;
    }

    @GetMapping
    public String view(@ModelAttribute("form") OperationalReportForm form,
                       @RequestParam(value = "generate", defaultValue = "false") boolean generate,
                       @RequestHeader(value = "X-Actor-Id", defaultValue = "") String actorId,
                       @RequestHeader(value = "X-Actor-Role", defaultValue = "") String actorRole,
                       Model model) {
        populateDefaults(form, model);
        if (!canGenerateReports(actorId, actorRole)) {
            model.addAttribute("accessDenied", true);
            model.addAttribute("failureMessage",
                    "Only Admissions Staff roles are permitted to generate operational reports.");
            return VIEW_NAME;
        }
        if (!generate) {
            return VIEW_NAME;
        }
        Map<String, String> errors = form.validate();
        if (!errors.isEmpty()) {
            model.addAttribute("errors", errors);
            return VIEW_NAME;
        }
        try {
            OperationalReportDTO report = apiClient.generateReport(
                    form.parsedReportType(), form.getFromDate(), form.getToDate(),
                    form.getModality(), form.getResourceId(), form.getLocationId(),
                    actorId, actorRole);
            model.addAttribute("report", report);
        } catch (OperationalReportClientException ex) {
            model.addAttribute("failure", ex);
            model.addAttribute("failureMessage", ex.getMessage());
            model.addAttribute("serviceUnavailable", "SERVICE_UNAVAILABLE".equals(ex.getCode()));
        }
        return VIEW_NAME;
    }

    @GetMapping("/export")
    public Object export(@ModelAttribute("form") OperationalReportForm form,
                         @RequestParam(value = "format", defaultValue = "CSV") String format,
                         @RequestHeader(value = "X-Actor-Id", defaultValue = "") String actorId,
                         @RequestHeader(value = "X-Actor-Role", defaultValue = "") String actorRole,
                         Model model) {
        populateDefaults(form, model);
        if (!canGenerateReports(actorId, actorRole)) {
            model.addAttribute("accessDenied", true);
            model.addAttribute("failureMessage",
                    "Only Admissions Staff roles are permitted to export operational reports.");
            return VIEW_NAME;
        }
        Map<String, String> errors = form.validate();
        ReportExportFormat parsedFormat = parseFormat(format);
        if (parsedFormat == null) {
            errors.put("format", "Select a supported export format (CSV or JSON).");
        }
        if (!errors.isEmpty()) {
            model.addAttribute("errors", errors);
            return VIEW_NAME;
        }
        try {
            ExportedReportDTO exported = apiClient.exportReport(
                    form.parsedReportType(), form.getFromDate(), form.getToDate(),
                    form.getModality(), form.getResourceId(), form.getLocationId(),
                    parsedFormat, actorId, actorRole);
            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.parseMediaType(exported.contentType()));
            headers.setContentDisposition(ContentDisposition.attachment().filename(exported.fileName()).build());
            return ResponseEntity.ok()
                    .headers(headers)
                    .body(exported.content().getBytes(StandardCharsets.UTF_8));
        } catch (OperationalReportClientException ex) {
            // A4: Report export failure while preserving the on-screen report when possible
            model.addAttribute("exportError", ex.getMessage());
            try {
                OperationalReportDTO onScreen = apiClient.generateReport(
                        form.parsedReportType(), form.getFromDate(), form.getToDate(),
                        form.getModality(), form.getResourceId(), form.getLocationId(),
                        actorId, actorRole);
                model.addAttribute("report", onScreen);
            } catch (OperationalReportClientException ignored) {
                // On-screen report could not be reloaded
            }
            return VIEW_NAME;
        }
    }

    private static void populateDefaults(OperationalReportForm form, Model model) {
        if (form.getFromDate() == null) form.setFromDate(LocalDate.now().minusDays(7));
        if (form.getToDate() == null) form.setToDate(LocalDate.now());
        model.addAttribute("form", form);
        model.addAttribute("reportTypes", OperationalReportType.values());
        model.addAttribute("exportFormats", ReportExportFormat.values());
    }

    static boolean canGenerateReports(String actorId, String actorRole) {
        if (actorId == null || actorId.isBlank()) {
            return false;
        }
        return StandardRoles.grants(actorRole,
                Permission.GENERATE_OPERATIONAL_REPORTS);
    }

    private static ReportExportFormat parseFormat(String raw) {
        if (raw == null || raw.isBlank()) return null;
        try {
            return ReportExportFormat.valueOf(raw.trim().toUpperCase());
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }
}
