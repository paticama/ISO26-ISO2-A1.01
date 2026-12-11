package com.sescam.radiodiagnostics.client.analytics;

import com.sescam.radiodiagnostics.common.analytics.ReportExportFormat;
import com.sescam.radiodiagnostics.common.analytics.UsageGrouping;
import com.sescam.radiodiagnostics.common.analytics.UsageModule;
import com.sescam.radiodiagnostics.common.analytics.UsageReportRequestDTO;
import com.sescam.radiodiagnostics.common.analytics.UsageReportType;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/** Form of the usage statistics page (UC-ADM-05). Fields hold the text typed in the browser. */
public class UsageStatisticsForm {

    /** Hint shown when the period is too broad or ends in the future (A3). */
    public static final String PERIOD_HINT =
            "Choose a period of at most 31 days that does not end in the future, or filter by module.";

    static final int DEFAULT_DAYS = 7;

    private String reportType;
    private String fromDate;
    private String toDate;
    private String grouping;
    private String module;
    private String format;

    public UsageStatisticsForm() {
    }

    /** Fresh form: system activity of the last 7 days ending today, grouped by day. */
    public static UsageStatisticsForm defaults(LocalDate today) {
        UsageStatisticsForm form = new UsageStatisticsForm();
        form.reportType = UsageReportType.SYSTEM_ACTIVITY.name();
        form.fromDate = today.minusDays(DEFAULT_DAYS - 1L).toString();
        form.toDate = today.toString();
        form.grouping = UsageGrouping.DAY.name();
        return form;
    }

    /** Validates before calling the server (A3); the keys are the field names. */
    public Map<String, String> validate(LocalDate today) {
        Map<String, String> errors = new LinkedHashMap<>();
        if (isBlank(reportType)) {
            errors.put("reportType", "Select a report.");
        } else if (parseReportType().isEmpty()) {
            errors.put("reportType", "The selected report is not available.");
        }
        LocalDate from = parse(fromDate);
        LocalDate to = parse(toDate);
        if (isBlank(fromDate)) {
            errors.put("fromDate", "Enter the first day of the period.");
        } else if (from == null) {
            errors.put("fromDate", "Enter the date as yyyy-MM-dd.");
        }
        if (isBlank(toDate)) {
            errors.put("toDate", "Enter the last day of the period.");
        } else if (to == null) {
            errors.put("toDate", "Enter the date as yyyy-MM-dd.");
        }
        if (from != null && to != null) {
            if (from.isAfter(to)) {
                errors.put("fromDate", "The first day cannot be after the last day.");
            } else if (to.isAfter(today)) {
                errors.put("toDate", "The last day cannot be in the future. " + PERIOD_HINT);
            } else if (ChronoUnit.DAYS.between(from, to) + 1 > UsageReportRequestDTO.MAX_PERIOD_DAYS) {
                String message = "The period is longer than " + UsageReportRequestDTO.MAX_PERIOD_DAYS
                        + " days. " + PERIOD_HINT;
                errors.put("fromDate", message);
                errors.put("toDate", message);
            }
        } else if (to != null && to.isAfter(today)) {
            errors.put("toDate", "The last day cannot be in the future. " + PERIOD_HINT);
        }
        if (!isBlank(grouping) && parseGrouping().isEmpty()) {
            errors.put("grouping", "The selected grouping is not available.");
        }
        if (!isBlank(module) && parseModule().isEmpty()) {
            errors.put("module", "The selected module is not available.");
        }
        return errors;
    }

    /** Validates the export format (blank means CSV). */
    public boolean hasValidFormat() {
        return isBlank(format) || parseFormat().isPresent();
    }

    public Optional<UsageReportType> parseReportType() {
        return parseEnum(UsageReportType.class, reportType);
    }

    public Optional<UsageGrouping> parseGrouping() {
        return parseEnum(UsageGrouping.class, grouping);
    }

    public Optional<UsageModule> parseModule() {
        return parseEnum(UsageModule.class, module);
    }

    /** Blank means CSV. */
    public Optional<ReportExportFormat> parseFormat() {
        return isBlank(format) ? Optional.of(ReportExportFormat.CSV) : parseEnum(ReportExportFormat.class, format);
    }

    public LocalDate parseFromDate() {
        return parse(fromDate);
    }

    public LocalDate parseToDate() {
        return parse(toDate);
    }

    /** Builds the request of a validated form. */
    public UsageReportRequestDTO toRequest(String actorId, String actorRole) {
        return new UsageReportRequestDTO(parseReportType().orElse(null), parseFromDate(), parseToDate(),
                parseGrouping().orElse(null), parseModule().orElse(null), actorId, actorRole);
    }

    private static <E extends Enum<E>> Optional<E> parseEnum(Class<E> type, String raw) {
        if (isBlank(raw)) {
            return Optional.empty();
        }
        try {
            return Optional.of(Enum.valueOf(type, raw.trim().toUpperCase(Locale.ROOT)));
        } catch (IllegalArgumentException ex) {
            return Optional.empty();
        }
    }

    private static LocalDate parse(String raw) {
        if (isBlank(raw)) {
            return null;
        }
        try {
            return LocalDate.parse(raw.trim());
        } catch (DateTimeParseException ex) {
            return null;
        }
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    public String getReportType() { return reportType; }
    public void setReportType(String reportType) { this.reportType = reportType; }
    public String getFromDate() { return fromDate; }
    public void setFromDate(String fromDate) { this.fromDate = fromDate; }
    public String getToDate() { return toDate; }
    public void setToDate(String toDate) { this.toDate = toDate; }
    public String getGrouping() { return grouping; }
    public void setGrouping(String grouping) { this.grouping = grouping; }
    public String getModule() { return module; }
    public void setModule(String module) { this.module = module; }
    public String getFormat() { return format; }
    public void setFormat(String format) { this.format = format; }
}
