package com.sescam.radiodiagnostics.analytics.internal;

import com.sescam.radiodiagnostics.common.analytics.ExportedReportDTO;
import com.sescam.radiodiagnostics.common.analytics.FollowUpAdherenceDTO;
import com.sescam.radiodiagnostics.common.analytics.ModalityWorkloadDTO;
import com.sescam.radiodiagnostics.common.analytics.OperationalMetricsDTO;
import com.sescam.radiodiagnostics.common.analytics.ReportDataQualityStatus;
import com.sescam.radiodiagnostics.common.analytics.ReportExportException;
import com.sescam.radiodiagnostics.common.analytics.ReportExportFormat;
import com.sescam.radiodiagnostics.common.analytics.ResourceUtilizationDTO;
import com.sescam.radiodiagnostics.common.analytics.WaitingTimeMetricDTO;
import com.sescam.radiodiagnostics.common.catalogue.ModalityType;
import com.sescam.radiodiagnostics.common.orders.PriorityLevel;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class OrderMetricsExporterTest {

    private static final Instant NOW = Instant.parse("2026-12-08T10:00:00Z");
    private final OrderMetricsExporter exporter = new OrderMetricsExporter(Clock.fixed(NOW, ZoneOffset.UTC));

    static OperationalMetricsDTO metrics(ModalityType modality, PriorityLevel priority) {
        return new OperationalMetricsDTO("OPM-1", LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 7),
                modality, null, priority, "phy-1", ReportDataQualityStatus.COMPLETE, "ok",
                4, 3, 2, 1, 1,
                new WaitingTimeMetricDTO("prescription_to_execution", "P-E", 3, 48.0, 48.0, 72.0),
                new WaitingTimeMetricDTO("execution_to_report", "E-R", 2, 9.0, 9.0, 12.0),
                new WaitingTimeMetricDTO("prescription_to_report", "P-R", 2, 57.0, 57.0, 78.0),
                List.of(new ModalityWorkloadDTO(ModalityType.CT, 3, 2, 1, 1, 1, 36.0)),
                List.of(new ResourceUtilizationDTO("CT-1", "LOC, MAIN", "CT", 18, 10, 3, 55.56, 16.67)),
                new FollowUpAdherenceDTO(true, 4, 2, 2, 0, 50.0, 14, null), NOW);
    }

    @Test
    void exportsCsvSummaryWithoutIdentifiers() {
        ExportedReportDTO csv = exporter.export(metrics(null, null), ReportExportFormat.CSV);

        assertThat(csv.fileName()).isEqualTo("order-metrics-2026-12-01-to-2026-12-07.csv");
        assertThat(csv.contentType()).contains("text/csv");
        assertThat(csv.exportedAt()).isEqualTo(NOW);
        assertThat(csv.content())
                .contains("META,modality,ANY")
                .contains("SUMMARY,pendingReportBacklog,1")
                .contains("WAIT_HOURS,prescription_to_report.average,57.0")
                .contains("ADHERENCE,available,true")
                .contains("ADHERENCE,adherencePercent,50.0")
                .contains("CT,3,2,1,1,1,36.0")
                .contains("CT-1,\"LOC, MAIN\",CT,18,10,3,55.56,16.67")
                .doesNotContain("phy-1");
    }

    @Test
    void exportsJsonSummary() {
        ExportedReportDTO json = exporter.export(metrics(ModalityType.CT, PriorityLevel.ROUTINE),
                ReportExportFormat.JSON);

        assertThat(json.fileName()).endsWith(".json");
        assertThat(json.content())
                .startsWith("{\"metricsId\":\"OPM-1\"")
                .contains("\"modality\":\"CT\"")
                .contains("\"priority\":\"ROUTINE\"")
                .contains("\"examTypeCode\":null")
                .contains("\"available\":true")
                .contains("\"adherencePercent\":50.0")
                .contains("\"resourceId\":\"CT-1\"")
                .endsWith("]}");
    }

    @Test
    void refusesMissingArguments() {
        assertThatThrownBy(() -> exporter.export(null, ReportExportFormat.CSV))
                .isInstanceOf(ReportExportException.class);
        assertThatThrownBy(() -> exporter.export(metrics(null, null), null))
                .isInstanceOf(ReportExportException.class);
    }
}
