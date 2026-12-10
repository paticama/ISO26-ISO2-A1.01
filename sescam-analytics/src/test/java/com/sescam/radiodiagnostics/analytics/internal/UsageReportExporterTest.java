package com.sescam.radiodiagnostics.analytics.internal;

import com.sescam.radiodiagnostics.common.analytics.ExportedReportDTO;
import com.sescam.radiodiagnostics.common.analytics.OperationalMetricDTO;
import com.sescam.radiodiagnostics.common.analytics.ReportDataQualityStatus;
import com.sescam.radiodiagnostics.common.analytics.ReportExportException;
import com.sescam.radiodiagnostics.common.analytics.ReportExportFormat;
import com.sescam.radiodiagnostics.common.analytics.UsageBreakdownRowDTO;
import com.sescam.radiodiagnostics.common.analytics.UsageGrouping;
import com.sescam.radiodiagnostics.common.analytics.UsageModule;
import com.sescam.radiodiagnostics.common.analytics.UsageReportDTO;
import com.sescam.radiodiagnostics.common.analytics.UsageReportType;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class UsageReportExporterTest {

    private static final Instant NOW = Instant.parse("2026-12-08T10:00:00Z");
    private final UsageReportExporter exporter = new UsageReportExporter(Clock.fixed(NOW, ZoneOffset.UTC));

    private static UsageReportDTO report(UsageModule module, List<String> notes, List<UsageBreakdownRowDTO> rows) {
        return new UsageReportDTO("USG-ABC12345", UsageReportType.SYSTEM_ACTIVITY,
                LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 3), UsageGrouping.ACTION, module,
                notes.isEmpty() ? ReportDataQualityStatus.COMPLETE : ReportDataQualityStatus.INCOMPLETE,
                "Status, with \"quotes\"", notes,
                List.of(new OperationalMetricDTO("total_actions", "Audited actions", 3, "actions"),
                        new OperationalMetricDTO("ratio", "Ratio", 1.5, "x")),
                rows, NOW, "admin-1");
    }

    @Test
    void csvHasHeaderLinesCoverageNotesAndTable() {
        ExportedReportDTO out = exporter.export(report(UsageModule.ORDERS,
                List.of("2026-12-02: audit events could not be read completely; not counted"),
                List.of(new UsageBreakdownRowDTO("ORDER_CREATED", 3, 2, 1, 0),
                        new UsageBreakdownRowDTO("odd,\"name\"", 1, 1, 0, 0))), ReportExportFormat.CSV);

        assertThat(out.fileName()).isEqualTo("usage-statistics-2026-12-01-2026-12-03.csv");
        assertThat(out.format()).isEqualTo(ReportExportFormat.CSV);
        assertThat(out.contentType()).contains("text/csv");
        assertThat(out.exportedAt()).isEqualTo(NOW);
        assertThat(out.reportId()).isEqualTo("USG-ABC12345");
        assertThat(out.content())
                .contains("reportType,SYSTEM_ACTIVITY\n")
                .contains("period,2026-12-01 to 2026-12-03\n")
                .contains("grouping,ACTION\n")
                .contains("module,ORDERS\n")
                .contains("dataQualityStatus,INCOMPLETE\n")
                .contains("statusMessage,\"Status, with \"\"quotes\"\"\"\n")
                .contains("coverageNote,2026-12-02: audit events could not be read completely; not counted\n")
                .contains("metric,Audited actions,3,actions\n")
                .contains("metric,Ratio,1.5,x\n")
                .contains("group,actions,distinct_users,access_denials,failures\n")
                .contains("ORDER_CREATED,3,2,1,0\n")
                .contains("\"odd,\"\"name\"\"\",1,1,0,0\n");
    }

    @Test
    void csvWithoutModuleSaysAll() {
        ExportedReportDTO out = exporter.export(report(null, List.of(), List.of()), ReportExportFormat.CSV);
        assertThat(out.content()).contains("module,ALL\n");
    }

    @Test
    void jsonContainsMetricsBreakdownAndEscapes() {
        ExportedReportDTO out = exporter.export(report(null,
                List.of("note \"x\"\nline"), List.of(new UsageBreakdownRowDTO("ORDER_CREATED", 3, 2, 1, 0))),
                ReportExportFormat.JSON);

        assertThat(out.fileName()).isEqualTo("usage-statistics-2026-12-01-2026-12-03.json");
        assertThat(out.contentType()).contains("application/json");
        assertThat(out.content())
                .startsWith("{\"reportId\":\"USG-ABC12345\"")
                .contains("\"module\":null")
                .contains("\"statusMessage\":\"Status, with \\\"quotes\\\"\"")
                .contains("\"coverageNotes\":[\"note \\\"x\\\"\\nline\"]")
                .contains("{\"key\":\"total_actions\",\"label\":\"Audited actions\",\"value\":3,\"unit\":\"actions\"}")
                .contains("\"value\":1.5")
                .contains("{\"group\":\"ORDER_CREATED\",\"actions\":3,\"distinctUsers\":2,\"accessDenials\":1,\"failures\":0}")
                .endsWith("]}");
    }

    @Test
    void jsonWithModuleAndEmptyLists() {
        UsageReportDTO empty = new UsageReportDTO("USG-1", UsageReportType.ACCESS_DENIALS,
                LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 3), UsageGrouping.DAY, UsageModule.SECURITY,
                ReportDataQualityStatus.EMPTY, null, null, null, null, NOW, "admin-1");
        ExportedReportDTO out = exporter.export(empty, ReportExportFormat.JSON);

        assertThat(out.content()).contains("\"module\":\"SECURITY\"").contains("\"statusMessage\":null")
                .contains("\"metrics\":[],\"breakdown\":[]");
    }

    @Test
    void nullReportOrFormatFails() {
        assertThatThrownBy(() -> exporter.export(null, ReportExportFormat.CSV))
                .isInstanceOf(ReportExportException.class);
        assertThatThrownBy(() -> exporter.export(report(null, List.of(), List.of()), null))
                .isInstanceOf(ReportExportException.class);
    }

    @Test
    void defaultConstructorUsesTheSystemClock() {
        ExportedReportDTO out = new UsageReportExporter().export(report(null, List.of(), List.of()),
                ReportExportFormat.CSV);
        assertThat(out.exportedAt()).isNotNull();
    }
}
