package com.sescam.radiodiagnostics.client.analytics;

import com.sescam.radiodiagnostics.common.analytics.ExportedReportDTO;
import com.sescam.radiodiagnostics.common.analytics.OperationalMetricDTO;
import com.sescam.radiodiagnostics.common.analytics.OperationalReportDTO;
import com.sescam.radiodiagnostics.common.analytics.OperationalReportType;
import com.sescam.radiodiagnostics.common.analytics.ReportDataQualityStatus;
import com.sescam.radiodiagnostics.common.analytics.ReportExportFormat;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

@WebMvcTest(OperationalReportViewController.class)
class OperationalReportViewControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private OperationalReportApiClient apiClient;

    private static OperationalReportDTO sampleReport() {
        return new OperationalReportDTO(
                "OPR-100", OperationalReportType.OCCUPANCY,
                LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 7),
                "CT", null, null,
                ReportDataQualityStatus.COMPLETE, "Operational report generated successfully.",
                false, List.of(),
                List.of(new OperationalMetricDTO("occupancy_rate", "Slot Occupancy Rate", 75.0, "%")),
                List.of(), Instant.parse("2026-12-03T12:00:00Z"), "adm-1");
    }

    @Test
    void rendersGeneratedReportForAdmissionsStaff() throws Exception {
        when(apiClient.generateReport(any(), any(), any(), any(), any(), any(), any(), any()))
                .thenReturn(sampleReport());

        mockMvc.perform(get("/operational-reports")
                        .param("generate", "true")
                        .param("reportType", "OCCUPANCY")
                        .param("fromDate", "2026-12-01")
                        .param("toDate", "2026-12-07")
                        .header("X-Actor-Id", "adm-1")
                        .header("X-Actor-Role", "ADMISSIONS_STAFF"))
                .andExpect(status().isOk())
                .andExpect(view().name("reports/operational"))
                .andExpect(model().attributeExists("report"))
                .andExpect(content().string(containsString("OPR-100")));
    }

    @Test
    void blocksInvalidFiltersClientSideWithoutCallingServerA2() throws Exception {
        mockMvc.perform(get("/operational-reports")
                        .param("generate", "true")
                        .param("reportType", "OCCUPANCY")
                        .param("fromDate", "2026-12-10")
                        .param("toDate", "2026-12-01")
                        .header("X-Actor-Id", "adm-1")
                        .header("X-Actor-Role", "ADMISSIONS_STAFF"))
                .andExpect(status().isOk())
                .andExpect(model().attributeExists("errors"));

        verifyNoInteractions(apiClient);
    }

    @Test
    void deniesSystemAdministratorFromOperationalReportingView() throws Exception {
        mockMvc.perform(get("/operational-reports")
                        .header("X-Actor-Id", "admin-1")
                        .header("X-Actor-Role", "SYSTEM_ADMINISTRATOR"))
                .andExpect(status().isOk())
                .andExpect(model().attribute("accessDenied", true));

        verifyNoInteractions(apiClient);
    }

    @Test
    void downloadsExportAndPreservesOnScreenReportOnExportFailureA4() throws Exception {
        when(apiClient.exportReport(any(), any(), any(), any(), any(), any(), any(), any(), any()))
                .thenReturn(new ExportedReportDTO("OPR-100", ReportExportFormat.CSV,
                        "report.csv", "text/csv;charset=UTF-8", "section,key\n",
                        Instant.parse("2026-12-03T12:00:00Z")));

        mockMvc.perform(get("/operational-reports/export")
                        .param("reportType", "OCCUPANCY")
                        .param("fromDate", "2026-12-01")
                        .param("toDate", "2026-12-07")
                        .param("format", "CSV")
                        .header("X-Actor-Id", "adm-1")
                        .header("X-Actor-Role", "ADMISSIONS_STAFF"))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Disposition", containsString("report.csv")));

        // A4: Export failure preserves on-screen report
        when(apiClient.exportReport(any(), any(), any(), any(), any(), any(), any(), any(), any()))
                .thenThrow(new OperationalReportClientException(502, "REPORT_EXPORT_FAILED", "Export failed", List.of()));
        when(apiClient.generateReport(any(), any(), any(), any(), any(), any(), any(), any()))
                .thenReturn(sampleReport());

        mockMvc.perform(get("/operational-reports/export")
                        .param("reportType", "OCCUPANCY")
                        .param("fromDate", "2026-12-01")
                        .param("toDate", "2026-12-07")
                        .param("format", "CSV")
                        .header("X-Actor-Id", "adm-1")
                        .header("X-Actor-Role", "ADMISSIONS_STAFF"))
                .andExpect(status().isOk())
                .andExpect(view().name("reports/operational"))
                .andExpect(model().attributeExists("exportError", "report"));
    }
}
