package com.sescam.radiodiagnostics.analytics.internal;

import com.sescam.radiodiagnostics.common.analytics.ExportedReportDTO;
import com.sescam.radiodiagnostics.common.analytics.OperationalBreakdownRowDTO;
import com.sescam.radiodiagnostics.common.analytics.OperationalMetricDTO;
import com.sescam.radiodiagnostics.common.analytics.OperationalReportDTO;
import com.sescam.radiodiagnostics.common.analytics.ReportExportException;
import com.sescam.radiodiagnostics.common.analytics.ReportExportFormat;
import com.sescam.radiodiagnostics.common.analytics.ReportExporterGateway;

import java.time.Clock;
import java.time.Instant;
import java.util.Locale;
import java.util.Objects;

/** Serializes operational reports to CSV or JSON without external dependencies (UC-AAD-06). */
public class CsvJsonReportExporter implements ReportExporterGateway {

    private final Clock clock;

    public CsvJsonReportExporter() {
        this(Clock.systemUTC());
    }

    public CsvJsonReportExporter(Clock clock) {
        this.clock = Objects.requireNonNull(clock, "clock must not be null");
    }

    @Override
    public ExportedReportDTO export(OperationalReportDTO report, ReportExportFormat format) {
        if (report == null || format == null) {
            throw new ReportExportException("Report and export format are mandatory.", null);
        }
        String content = switch (format) {
            case CSV -> toCsv(report);
            case JSON -> toJson(report);
        };
        String fileName = "operational-report-" + report.reportType().name().toLowerCase(Locale.ROOT)
                + "-" + report.fromDate() + "-to-" + report.toDate() + "." + format.extension();
        return new ExportedReportDTO(
                report.reportId(), format, fileName, format.contentType(), content, clock.instant());
    }

    private static String toCsv(OperationalReportDTO report) {
        StringBuilder sb = new StringBuilder();
        sb.append("section,key,label,value,unit\n");
        sb.append("META,reportId,Report ID,").append(csv(report.reportId())).append(",\n");
        sb.append("META,reportType,Report Type,").append(csv(report.reportType().name())).append(",\n");
        sb.append("META,period,Reporting Period,").append(csv(report.fromDate() + " to " + report.toDate())).append(",\n");
        sb.append("META,dataQualityStatus,Data Quality,").append(csv(report.dataQualityStatus().name())).append(",\n");
        for (OperationalMetricDTO metric : report.metrics()) {
            sb.append("METRIC,")
                    .append(csv(metric.key())).append(',')
                    .append(csv(metric.label())).append(',')
                    .append(metric.value()).append(',')
                    .append(csv(metric.unit())).append('\n');
        }
        if (!report.breakdown().isEmpty()) {
            sb.append("\ndimension,label,totalSlots,bookedCount,cancelledCount,executedCount,waitlistCount,occupancyRatePercent,averageWaitHours\n");
            for (OperationalBreakdownRowDTO row : report.breakdown()) {
                sb.append(csv(row.dimension())).append(',')
                        .append(csv(row.label())).append(',')
                        .append(row.totalSlots()).append(',')
                        .append(row.bookedCount()).append(',')
                        .append(row.cancelledCount()).append(',')
                        .append(row.executedCount()).append(',')
                        .append(row.waitlistCount()).append(',')
                        .append(row.occupancyRatePercent()).append(',')
                        .append(row.averageWaitHours()).append('\n');
            }
        }
        return sb.toString();
    }

    private static String toJson(OperationalReportDTO report) {
        StringBuilder sb = new StringBuilder();
        sb.append('{');
        sb.append("\"reportId\":").append(json(report.reportId())).append(',');
        sb.append("\"reportType\":").append(json(report.reportType().name())).append(',');
        sb.append("\"fromDate\":").append(json(report.fromDate().toString())).append(',');
        sb.append("\"toDate\":").append(json(report.toDate().toString())).append(',');
        sb.append("\"dataQualityStatus\":").append(json(report.dataQualityStatus().name())).append(',');
        sb.append("\"scopeRestricted\":").append(report.scopeRestricted()).append(',');
        sb.append("\"metrics\":[");
        for (int i = 0; i < report.metrics().size(); i++) {
            OperationalMetricDTO m = report.metrics().get(i);
            if (i > 0) sb.append(',');
            sb.append("{\"key\":").append(json(m.key()))
                    .append(",\"label\":").append(json(m.label()))
                    .append(",\"value\":").append(m.value())
                    .append(",\"unit\":").append(json(m.unit())).append('}');
        }
        sb.append("],\"breakdown\":[");
        for (int i = 0; i < report.breakdown().size(); i++) {
            OperationalBreakdownRowDTO r = report.breakdown().get(i);
            if (i > 0) sb.append(',');
            sb.append("{\"dimension\":").append(json(r.dimension()))
                    .append(",\"label\":").append(json(r.label()))
                    .append(",\"totalSlots\":").append(r.totalSlots())
                    .append(",\"bookedCount\":").append(r.bookedCount())
                    .append(",\"cancelledCount\":").append(r.cancelledCount())
                    .append(",\"executedCount\":").append(r.executedCount())
                    .append(",\"waitlistCount\":").append(r.waitlistCount())
                    .append(",\"occupancyRatePercent\":").append(r.occupancyRatePercent())
                    .append(",\"averageWaitHours\":").append(r.averageWaitHours()).append('}');
        }
        sb.append("]}");
        return sb.toString();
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
        return "\"" + value.replace("\\", "\\\\").replace("\"", "\\\"") + "\"";
    }
}
