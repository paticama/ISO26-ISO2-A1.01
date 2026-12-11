package com.sescam.radiodiagnostics.client.analytics;

import com.sescam.radiodiagnostics.common.analytics.ExportedReportDTO;
import com.sescam.radiodiagnostics.common.analytics.ReportDataQualityStatus;
import com.sescam.radiodiagnostics.common.analytics.ReportExportFormat;
import com.sescam.radiodiagnostics.common.analytics.UsageGrouping;
import com.sescam.radiodiagnostics.common.analytics.UsageModule;
import com.sescam.radiodiagnostics.common.analytics.UsageReportDTO;
import com.sescam.radiodiagnostics.common.analytics.UsageReportType;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.ui.ExtendedModelMap;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.servlet.ModelAndView;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/** Views and export for UC-ADM-05 (generate statistics and usage analytics). */
@Controller
@RequestMapping("/statistics/usage")
public class UsageStatisticsViewController {

    static final String VIEW = "statistics/usage";
    static final String ADMIN_ONLY_MESSAGE = "Global statistics are only available to system administrators.";
    static final String NOT_GENERATED_MESSAGE = "The report could not be generated. No partial figures are shown.";
    static final String EXPORT_FAILED_MESSAGE = "The report could not be exported. No file was produced.";
    static final String EMPTY_MESSAGE = "No activity was recorded for the selected period and filters.";
    static final String INCOMPLETE_WARNING = "These figures are incomplete";

    private final UsageStatisticsApiClient apiClient;
    private final Clock clock;

    @Autowired
    public UsageStatisticsViewController(UsageStatisticsApiClient apiClient,
                                         @Value("${sescam.client.zone}") String zone) {
        this(apiClient, Clock.system(ZoneId.of(zone)));
    }

    UsageStatisticsViewController(UsageStatisticsApiClient apiClient, Clock clock) {
        this.apiClient = apiClient;
        this.clock = clock;
    }

    @GetMapping
    public String page(@RequestHeader(value = "X-Actor-Id", defaultValue = "") String actorId,
                       @RequestHeader(value = "X-Actor-Role", defaultValue = "") String actorRole,
                       Model model) {
        if (!isAdministrator(actorId, actorRole)) {
            return refuse(model);
        }
        prepare(model, UsageStatisticsForm.defaults(LocalDate.now(clock)), Map.of());
        return VIEW;
    }

    @GetMapping("/report")
    public String report(@ModelAttribute("form") UsageStatisticsForm form,
                         @RequestHeader(value = "X-Actor-Id", defaultValue = "") String actorId,
                         @RequestHeader(value = "X-Actor-Role", defaultValue = "") String actorRole,
                         Model model) {
        if (!isAdministrator(actorId, actorRole)) {
            return refuse(model);
        }
        Map<String, String> errors = form.validate(LocalDate.now(clock));
        if (!errors.isEmpty()) {
            prepare(model, form, errors);
            model.addAttribute("hint", UsageStatisticsForm.PERIOD_HINT);
            return VIEW;
        }
        try {
            UsageReportDTO report = apiClient.generate(form.toRequest(actorId, actorRole));
            prepare(model, form, Map.of());
            if (report == null) {
                model.addAttribute("failure", NOT_GENERATED_MESSAGE);
                return VIEW;
            }
            model.addAttribute("report", report);
            model.addAttribute("empty", report.dataQualityStatus() == ReportDataQualityStatus.EMPTY);
            model.addAttribute("incomplete", report.dataQualityStatus() == ReportDataQualityStatus.INCOMPLETE);
            model.addAttribute("emptyMessage", EMPTY_MESSAGE);
            model.addAttribute("incompleteWarning", INCOMPLETE_WARNING);
            model.addAttribute("canExport", report.dataQualityStatus() != ReportDataQualityStatus.EMPTY);
        } catch (StatisticsClientException ex) {
            fail(model, form, ex, NOT_GENERATED_MESSAGE);
        }
        return VIEW;
    }

    @GetMapping("/export")
    public ResponseEntity<byte[]> export(@ModelAttribute("form") UsageStatisticsForm form,
                                         @RequestHeader(value = "X-Actor-Id", defaultValue = "") String actorId,
                                         @RequestHeader(value = "X-Actor-Role", defaultValue = "") String actorRole) {
        Model model = new ExtendedModelMap();
        if (!isAdministrator(actorId, actorRole)) {
            refuse(model);
            throw new ExportRefused(model);
        }
        Map<String, String> errors = new LinkedHashMap<>(form.validate(LocalDate.now(clock)));
        if (!form.hasValidFormat()) {
            errors.put("format", "The export format is not available.");
        }
        if (!errors.isEmpty()) {
            prepare(model, form, errors);
            model.addAttribute("hint", UsageStatisticsForm.PERIOD_HINT);
            throw new ExportRefused(model);
        }
        ReportExportFormat format = form.parseFormat().orElse(ReportExportFormat.CSV);
        try {
            ExportedReportDTO exported = apiClient.export(form.toRequest(actorId, actorRole), format);
            if (exported == null || exported.content() == null || exported.content().isEmpty()) {
                prepare(model, form, Map.of());
                model.addAttribute("failure", EXPORT_FAILED_MESSAGE);
                throw new ExportRefused(model);
            }
            return download(exported, format);
        } catch (StatisticsClientException ex) {
            fail(model, form, ex, EXPORT_FAILED_MESSAGE);
            throw new ExportRefused(model);
        }
    }

    /** An export that produced no file: the page is shown again with the reason, never an empty download. */
    @ExceptionHandler(ExportRefused.class)
    public ModelAndView exportRefused(ExportRefused refused) {
        return new ModelAndView(VIEW, refused.attributes);
    }

    static final class ExportRefused extends RuntimeException {
        private final transient Map<String, Object> attributes;

        ExportRefused(Model model) {
            super("Export refused", null, false, false);
            this.attributes = new LinkedHashMap<>(model.asMap());
        }
    }

    private static ResponseEntity<byte[]> download(ExportedReportDTO exported, ReportExportFormat format) {
        String contentType = exported.contentType() == null || exported.contentType().isBlank()
                ? format.contentType() : exported.contentType();
        String fileName = exported.fileName() == null || exported.fileName().isBlank()
                ? "usage-report." + format.extension() : exported.fileName();
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment().filename(fileName, StandardCharsets.UTF_8).build().toString())
                .contentType(MediaType.parseMediaType(contentType))
                .body(exported.content().getBytes(StandardCharsets.UTF_8));
    }

    private void fail(Model model, UsageStatisticsForm form, StatisticsClientException ex, String generic) {
        Map<String, String> errors = new LinkedHashMap<>();
        switch (ex.getKind()) {
            case FORBIDDEN -> {
                refuse(model);
                return;
            }
            case INVALID_REQUEST -> {
                for (String field : ex.getInvalidFields()) {
                    errors.put(field, "This value was not accepted.");
                }
                model.addAttribute("failure", ex.getMessage());
                model.addAttribute("hint", UsageStatisticsForm.PERIOD_HINT);
            }
            case EXPORT_FAILED -> model.addAttribute("failure", EXPORT_FAILED_MESSAGE);
            default -> model.addAttribute("failure", generic);
        }
        prepare(model, form, errors);
    }

    private String refuse(Model model) {
        model.addAttribute("failure", ADMIN_ONLY_MESSAGE);
        model.addAttribute("showForm", false);
        model.addAttribute("form", new UsageStatisticsForm());
        model.addAttribute("errors", Map.of());
        return VIEW;
    }

    private void prepare(Model model, UsageStatisticsForm form, Map<String, String> errors) {
        model.addAttribute("form", form);
        model.addAttribute("errors", errors);
        model.addAttribute("showForm", true);
        model.addAttribute("reportTypes", Arrays.asList(UsageReportType.values()));
        model.addAttribute("groupings", Arrays.asList(UsageGrouping.values()));
        model.addAttribute("modules", Arrays.asList(UsageModule.values()));
    }

    /**
     * Same rule as {@code AccessControlService.canViewUsageStatistics} (C1): the whole role name, trimmed, any case.
     * The client only uses it to avoid a useless call; the server check is the one that counts. The role list is
     * duplicated on purpose (the client has no {@code AccessControlService}); if C1 changes its administrator roles,
     * {@code UsageStatisticsViewControllerTest.clientRoleRuleMatchesTheC1Rule} fails until both are aligned.
     */
    static boolean isAdministrator(String actorId, String actorRole) {
        if (actorId == null || actorId.isBlank() || actorRole == null) {
            return false;
        }
        String role = actorRole.trim().toUpperCase(Locale.ROOT);
        return role.equals("SYSTEM_ADMINISTRATOR") || role.equals("ADMINISTRATOR") || role.equals("ADMIN");
    }
}
