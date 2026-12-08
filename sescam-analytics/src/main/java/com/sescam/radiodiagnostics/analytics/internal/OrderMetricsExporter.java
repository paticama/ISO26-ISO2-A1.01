package com.sescam.radiodiagnostics.analytics.internal;

import com.sescam.radiodiagnostics.common.analytics.ExportedReportDTO;
import com.sescam.radiodiagnostics.common.analytics.FollowUpAdherenceDTO;
import com.sescam.radiodiagnostics.common.analytics.ModalityWorkloadDTO;
import com.sescam.radiodiagnostics.common.analytics.OperationalMetricsDTO;
import com.sescam.radiodiagnostics.common.analytics.ReportExportException;
import com.sescam.radiodiagnostics.common.analytics.ReportExportFormat;
import com.sescam.radiodiagnostics.common.analytics.ResourceUtilizationDTO;
import com.sescam.radiodiagnostics.common.analytics.WaitingTimeMetricDTO;

import java.time.Clock;
import java.util.List;
import java.util.Objects;

/**
 * Serializes the UC-PHY-06 metrics to a CSV or JSON summary for clinical audit meetings. Only aggregated values are
 * written: no patient, order or booking identifier leaves the server.
 */
public class OrderMetricsExporter {

    private final Clock clock;

    public OrderMetricsExporter() {
        this(Clock.systemUTC());
    }

    public OrderMetricsExporter(Clock clock) {
        this.clock = Objects.requireNonNull(clock, "clock must not be null");
    }

    public ExportedReportDTO export(OperationalMetricsDTO metrics, ReportExportFormat format) {
        if (metrics == null || format == null) {
            throw new ReportExportException("Metrics and export format are mandatory.", null);
        }
        String content = switch (format) {
            case CSV -> toCsv(metrics);
            case JSON -> toJson(metrics);
        };
        String fileName = "order-metrics-" + metrics.fromDate() + "-to-" + metrics.toDate() + "." + format.extension();
        return new ExportedReportDTO(metrics.metricsId(), format, fileName, format.contentType(), content,
                clock.instant());
    }

    private static List<WaitingTimeMetricDTO> waits(OperationalMetricsDTO m) {
        return List.of(m.prescriptionToExecution(), m.executionToReport(), m.prescriptionToReport());
    }

    private static String toCsv(OperationalMetricsDTO m) {
        StringBuilder sb = new StringBuilder();
        sb.append("section,key,value\n");
        row(sb, "META", "metricsId", m.metricsId());
        row(sb, "META", "period", m.fromDate() + " to " + m.toDate());
        row(sb, "META", "modality", m.modality() == null ? "ANY" : m.modality().name());
        row(sb, "META", "examTypeCode", m.examTypeCode() == null ? "ANY" : m.examTypeCode());
        row(sb, "META", "priority", m.priority() == null ? "ANY" : m.priority().name());
        row(sb, "META", "dataStatus", m.dataStatus().name());
        row(sb, "SUMMARY", "totalOrders", m.totalOrders());
        row(sb, "SUMMARY", "executedOrders", m.executedOrders());
        row(sb, "SUMMARY", "reportedOrders", m.reportedOrders());
        row(sb, "SUMMARY", "cancelledOrders", m.cancelledOrders());
        row(sb, "SUMMARY", "pendingReportBacklog", m.pendingReportBacklog());
        for (WaitingTimeMetricDTO w : waits(m)) {
            row(sb, "WAIT_HOURS", w.key() + ".sampleSize", w.sampleSize());
            row(sb, "WAIT_HOURS", w.key() + ".average", w.averageHours());
            row(sb, "WAIT_HOURS", w.key() + ".median", w.medianHours());
            row(sb, "WAIT_HOURS", w.key() + ".max", w.maxHours());
        }
        FollowUpAdherenceDTO a = m.followUpAdherence();
        row(sb, "ADHERENCE", "available", a.available());
        row(sb, "ADHERENCE", "due", a.due());
        row(sb, "ADHERENCE", "adhered", a.adhered());
        row(sb, "ADHERENCE", "missed", a.missed());
        row(sb, "ADHERENCE", "upcoming", a.upcoming());
        row(sb, "ADHERENCE", "adherencePercent", a.adherencePercent());
        if (!m.workloadByModality().isEmpty()) {
            sb.append("\nmodality,orders,executed,reported,cancelled,pendingReport,averagePrescriptionToReportHours\n");
            for (ModalityWorkloadDTO w : m.workloadByModality()) {
                sb.append(w.modality()).append(',').append(w.orders()).append(',').append(w.executed()).append(',')
                        .append(w.reported()).append(',').append(w.cancelled()).append(',')
                        .append(w.pendingReport()).append(',').append(w.averagePrescriptionToReportHours())
                        .append('\n');
            }
        }
        if (!m.resourceUtilization().isEmpty()) {
            sb.append("\nresourceId,locationId,modality,capacitySlots,bookedSlots,physicianAppointments,"
                    + "occupancyPercent,physicianSharePercent\n");
            for (ResourceUtilizationDTO r : m.resourceUtilization()) {
                sb.append(csv(r.resourceId())).append(',').append(csv(r.locationId())).append(',')
                        .append(csv(r.modality())).append(',').append(r.capacitySlots()).append(',')
                        .append(r.bookedSlots()).append(',').append(r.physicianAppointments()).append(',')
                        .append(r.occupancyPercent()).append(',').append(r.physicianSharePercent()).append('\n');
            }
        }
        return sb.toString();
    }

    private static String toJson(OperationalMetricsDTO m) {
        StringBuilder sb = new StringBuilder("{");
        sb.append("\"metricsId\":").append(json(m.metricsId()))
                .append(",\"fromDate\":").append(json(String.valueOf(m.fromDate())))
                .append(",\"toDate\":").append(json(String.valueOf(m.toDate())))
                .append(",\"modality\":").append(json(m.modality() == null ? null : m.modality().name()))
                .append(",\"examTypeCode\":").append(json(m.examTypeCode()))
                .append(",\"priority\":").append(json(m.priority() == null ? null : m.priority().name()))
                .append(",\"dataStatus\":").append(json(m.dataStatus().name()))
                .append(",\"totalOrders\":").append(m.totalOrders())
                .append(",\"executedOrders\":").append(m.executedOrders())
                .append(",\"reportedOrders\":").append(m.reportedOrders())
                .append(",\"cancelledOrders\":").append(m.cancelledOrders())
                .append(",\"pendingReportBacklog\":").append(m.pendingReportBacklog())
                .append(",\"waitingTimes\":[");
        List<WaitingTimeMetricDTO> waits = waits(m);
        for (int i = 0; i < waits.size(); i++) {
            WaitingTimeMetricDTO w = waits.get(i);
            if (i > 0) sb.append(',');
            sb.append("{\"key\":").append(json(w.key()))
                    .append(",\"sampleSize\":").append(w.sampleSize())
                    .append(",\"averageHours\":").append(w.averageHours())
                    .append(",\"medianHours\":").append(w.medianHours())
                    .append(",\"maxHours\":").append(w.maxHours()).append('}');
        }
        FollowUpAdherenceDTO a = m.followUpAdherence();
        sb.append("],\"followUpAdherence\":{\"available\":").append(a.available())
                .append(",\"due\":").append(a.due())
                .append(",\"adhered\":").append(a.adhered())
                .append(",\"missed\":").append(a.missed())
                .append(",\"upcoming\":").append(a.upcoming())
                .append(",\"adherencePercent\":").append(a.adherencePercent())
                .append(",\"toleranceDays\":").append(a.toleranceDays())
                .append("},\"workloadByModality\":[");
        for (int i = 0; i < m.workloadByModality().size(); i++) {
            ModalityWorkloadDTO w = m.workloadByModality().get(i);
            if (i > 0) sb.append(',');
            sb.append("{\"modality\":").append(json(w.modality().name()))
                    .append(",\"orders\":").append(w.orders())
                    .append(",\"executed\":").append(w.executed())
                    .append(",\"reported\":").append(w.reported())
                    .append(",\"cancelled\":").append(w.cancelled())
                    .append(",\"pendingReport\":").append(w.pendingReport())
                    .append(",\"averagePrescriptionToReportHours\":").append(w.averagePrescriptionToReportHours())
                    .append('}');
        }
        sb.append("],\"resourceUtilization\":[");
        for (int i = 0; i < m.resourceUtilization().size(); i++) {
            ResourceUtilizationDTO r = m.resourceUtilization().get(i);
            if (i > 0) sb.append(',');
            sb.append("{\"resourceId\":").append(json(r.resourceId()))
                    .append(",\"locationId\":").append(json(r.locationId()))
                    .append(",\"modality\":").append(json(r.modality()))
                    .append(",\"capacitySlots\":").append(r.capacitySlots())
                    .append(",\"bookedSlots\":").append(r.bookedSlots())
                    .append(",\"physicianAppointments\":").append(r.physicianAppointments())
                    .append(",\"occupancyPercent\":").append(r.occupancyPercent())
                    .append(",\"physicianSharePercent\":").append(r.physicianSharePercent()).append('}');
        }
        return sb.append("]}").toString();
    }

    private static void row(StringBuilder sb, String section, String key, Object value) {
        sb.append(section).append(',').append(key).append(',').append(csv(String.valueOf(value))).append('\n');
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
