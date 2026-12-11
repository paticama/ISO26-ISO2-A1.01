package com.sescam.radiodiagnostics.analytics.internal;

import com.sescam.radiodiagnostics.common.analytics.ExportedReportDTO;
import com.sescam.radiodiagnostics.common.analytics.OperationalMetricDTO;
import com.sescam.radiodiagnostics.common.analytics.ReportExportException;
import com.sescam.radiodiagnostics.common.analytics.ReportExportFormat;
import com.sescam.radiodiagnostics.common.analytics.UsageBreakdownRowDTO;
import com.sescam.radiodiagnostics.common.analytics.UsageReportDTO;

import java.time.Clock;
import java.util.Objects;

/** Serializes usage reports to CSV or JSON without external dependencies (UC-ADM-05). */
public class UsageReportExporter {

    private final Clock clock;

    public UsageReportExporter() {
        this(Clock.systemUTC());
    }

    public UsageReportExporter(Clock clock) {
        this.clock = Objects.requireNonNull(clock, "clock must not be null");
    }

    public ExportedReportDTO export(UsageReportDTO report, ReportExportFormat format) {
        if (report == null || format == null) {
            throw new ReportExportException("Report and export format are mandatory.", null);
        }
        String content = switch (format) {
            case CSV -> toCsv(report);
            case JSON -> toJson(report);
        };
        String fileName = "usage-statistics-" + report.fromDate() + "-" + report.toDate() + "." + format.extension();
        return new ExportedReportDTO(
                report.reportId(), format, fileName, format.contentType(), content, clock.instant());
    }

    private static String toCsv(UsageReportDTO r) {
        StringBuilder sb = new StringBuilder();
        sb.append("reportId,").append(csv(r.reportId())).append('\n');
        sb.append("reportType,").append(csv(String.valueOf(r.reportType()))).append('\n');
        sb.append("period,").append(csv(r.fromDate() + " to " + r.toDate())).append('\n');
        sb.append("grouping,").append(csv(String.valueOf(r.grouping()))).append('\n');
        sb.append("module,").append(r.module() == null ? "ALL" : r.module().name()).append('\n');
        sb.append("dataQualityStatus,").append(csv(String.valueOf(r.dataQualityStatus()))).append('\n');
        sb.append("statusMessage,").append(csv(r.statusMessage())).append('\n');
        for (String note : r.coverageNotes()) {
            sb.append("coverageNote,").append(csv(note)).append('\n');
        }
        for (OperationalMetricDTO m : r.metrics()) {
            sb.append("metric,").append(csv(m.label())).append(',').append(formatValue(m.value())).append(',')
                    .append(csv(m.unit())).append('\n');
        }
        sb.append("\ngroup,actions,distinct_users,access_denials,failures\n");
        for (UsageBreakdownRowDTO row : r.breakdown()) {
            sb.append(csv(row.group())).append(',').append(row.actions()).append(',')
                    .append(row.distinctUsers()).append(',').append(row.accessDenials()).append(',')
                    .append(row.failures()).append('\n');
        }
        return sb.toString();
    }

    private static String toJson(UsageReportDTO r) {
        StringBuilder sb = new StringBuilder("{");
        sb.append("\"reportId\":").append(json(r.reportId())).append(',');
        sb.append("\"reportType\":").append(json(String.valueOf(r.reportType()))).append(',');
        sb.append("\"fromDate\":").append(json(String.valueOf(r.fromDate()))).append(',');
        sb.append("\"toDate\":").append(json(String.valueOf(r.toDate()))).append(',');
        sb.append("\"grouping\":").append(json(String.valueOf(r.grouping()))).append(',');
        sb.append("\"module\":").append(r.module() == null ? "null" : json(r.module().name())).append(',');
        sb.append("\"dataQualityStatus\":").append(json(String.valueOf(r.dataQualityStatus()))).append(',');
        sb.append("\"statusMessage\":").append(json(r.statusMessage())).append(',');
        sb.append("\"coverageNotes\":[");
        for (int i = 0; i < r.coverageNotes().size(); i++) {
            if (i > 0) sb.append(',');
            sb.append(json(r.coverageNotes().get(i)));
        }
        sb.append("],\"metrics\":[");
        for (int i = 0; i < r.metrics().size(); i++) {
            OperationalMetricDTO m = r.metrics().get(i);
            if (i > 0) sb.append(',');
            sb.append("{\"key\":").append(json(m.key()))
                    .append(",\"label\":").append(json(m.label()))
                    .append(",\"value\":").append(formatValue(m.value()))
                    .append(",\"unit\":").append(json(m.unit())).append('}');
        }
        sb.append("],\"breakdown\":[");
        for (int i = 0; i < r.breakdown().size(); i++) {
            UsageBreakdownRowDTO row = r.breakdown().get(i);
            if (i > 0) sb.append(',');
            sb.append("{\"group\":").append(json(row.group()))
                    .append(",\"actions\":").append(row.actions())
                    .append(",\"distinctUsers\":").append(row.distinctUsers())
                    .append(",\"accessDenials\":").append(row.accessDenials())
                    .append(",\"failures\":").append(row.failures()).append('}');
        }
        sb.append("]}");
        return sb.toString();
    }

    private static String formatValue(double value) {
        return value == Math.rint(value) ? String.valueOf((long) value) : String.valueOf(value);
    }

    private static String csv(String value) {
        if (value == null) return "";
        if (value.contains(",") || value.contains("\"") || value.contains("\n") || value.contains("\r")) {
            return "\"" + value.replace("\"", "\"\"") + "\"";
        }
        return value;
    }

    private static String json(String value) {
        if (value == null) return "null";
        return "\"" + value.replace("\\", "\\\\").replace("\"", "\\\"")
                .replace("\n", "\\n").replace("\r", "\\r").replace("\t", "\\t") + "\"";
    }
}
