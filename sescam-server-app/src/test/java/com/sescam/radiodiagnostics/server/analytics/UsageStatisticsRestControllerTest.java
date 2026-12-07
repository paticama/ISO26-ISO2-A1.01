package com.sescam.radiodiagnostics.server.analytics;

import com.sescam.radiodiagnostics.common.analytics.ExportedReportDTO;
import com.sescam.radiodiagnostics.common.analytics.InvalidReportFilterException;
import com.sescam.radiodiagnostics.common.analytics.OperationalMetricDTO;
import com.sescam.radiodiagnostics.common.analytics.ReportDataQualityStatus;
import com.sescam.radiodiagnostics.common.analytics.ReportExportException;
import com.sescam.radiodiagnostics.common.analytics.ReportExportFormat;
import com.sescam.radiodiagnostics.common.analytics.ReportingSourceUnavailableException;
import com.sescam.radiodiagnostics.common.analytics.UnauthorizedReportAccessException;
import com.sescam.radiodiagnostics.common.analytics.UsageBreakdownRowDTO;
import com.sescam.radiodiagnostics.common.analytics.UsageGrouping;
import com.sescam.radiodiagnostics.common.analytics.UsageModule;
import com.sescam.radiodiagnostics.common.analytics.UsageReportDTO;
import com.sescam.radiodiagnostics.common.analytics.UsageReportRequestDTO;
import com.sescam.radiodiagnostics.common.analytics.UsageReportType;
import com.sescam.radiodiagnostics.common.analytics.UsageStatisticsService;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(UsageStatisticsRestController.class)
@Import(UsageStatisticsExceptionHandler.class)
class UsageStatisticsRestControllerTest {

    @Autowired private MockMvc mockMvc;
    @MockBean private UsageStatisticsService service;

    private static UsageReportDTO report() {
        return new UsageReportDTO("USG-ABCD1234", UsageReportType.SYSTEM_ACTIVITY,
                LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 3), UsageGrouping.MODULE, UsageModule.ORDERS,
                ReportDataQualityStatus.COMPLETE, "ok", List.of(),
                List.of(new OperationalMetricDTO("total_actions", "Audited actions", 3, "actions")),
                List.of(new UsageBreakdownRowDTO("ORDERS", 3, 2, 1, 0)),
                Instant.parse("2026-12-08T10:00:00Z"), "admin-1");
    }

    private static org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder base(String url) {
        return get(url).param("reportType", "system_activity").param("fromDate", "2026-12-01")
                .param("toDate", "2026-12-03").header("X-Actor-Id", "admin-1")
                .header("X-Actor-Role", "SYSTEM_ADMINISTRATOR");
    }

    @Test
    void generatesTheReportWithParsedRequestAndActor() throws Exception {
        when(service.generateUsageReport(any())).thenReturn(report());

        mockMvc.perform(base("/api/v1/usage-statistics").param("grouping", "module").param("module", "orders"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.reportId").value("USG-ABCD1234"))
                .andExpect(jsonPath("$.dataQualityStatus").value("COMPLETE"))
                .andExpect(jsonPath("$.metrics[0].key").value("total_actions"))
                .andExpect(jsonPath("$.breakdown[0].group").value("ORDERS"));

        ArgumentCaptor<UsageReportRequestDTO> c = ArgumentCaptor.forClass(UsageReportRequestDTO.class);
        verify(service).generateUsageReport(c.capture());
        assertThat(c.getValue().reportType()).isEqualTo(UsageReportType.SYSTEM_ACTIVITY);
        assertThat(c.getValue().fromDate()).isEqualTo(LocalDate.of(2026, 12, 1));
        assertThat(c.getValue().toDate()).isEqualTo(LocalDate.of(2026, 12, 3));
        assertThat(c.getValue().grouping()).isEqualTo(UsageGrouping.MODULE);
        assertThat(c.getValue().module()).isEqualTo(UsageModule.ORDERS);
        assertThat(c.getValue().actorId()).isEqualTo("admin-1");
        assertThat(c.getValue().actorRole()).isEqualTo("SYSTEM_ADMINISTRATOR");
    }

    @Test
    void missingOptionalParametersAreNull() throws Exception {
        when(service.generateUsageReport(any())).thenReturn(report());

        mockMvc.perform(get("/api/v1/usage-statistics")).andExpect(status().isOk());

        ArgumentCaptor<UsageReportRequestDTO> c = ArgumentCaptor.forClass(UsageReportRequestDTO.class);
        verify(service).generateUsageReport(c.capture());
        assertThat(c.getValue().reportType()).isNull();
        assertThat(c.getValue().grouping()).isNull();
        assertThat(c.getValue().actorId()).isEmpty();
    }

    @Test
    void forbiddenWhenTheRoleIsNotAllowed() throws Exception {
        when(service.generateUsageReport(any())).thenThrow(new UnauthorizedReportAccessException("not allowed"));

        mockMvc.perform(base("/api/v1/usage-statistics"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error").value("ACCESS_DENIED"))
                .andExpect(jsonPath("$.message").value("not allowed"));
    }

    @Test
    void badRequestCarriesInvalidFieldsAndHint() throws Exception {
        when(service.generateUsageReport(any())).thenThrow(new InvalidReportFilterException(
                "Choose a period of at most 31 days", List.of("fromDate", "toDate")));

        mockMvc.perform(base("/api/v1/usage-statistics"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("INVALID_STATISTICS_REQUEST"))
                .andExpect(jsonPath("$.invalidFields[0]").value("fromDate"))
                .andExpect(jsonPath("$.invalidFields[1]").value("toDate"))
                .andExpect(jsonPath("$.message").value("Choose a period of at most 31 days"));
    }

    @Test
    void unknownGroupingReportTypeAndModuleAreBadRequests() throws Exception {
        mockMvc.perform(base("/api/v1/usage-statistics").param("grouping", "WEEK"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("INVALID_STATISTICS_REQUEST"))
                .andExpect(jsonPath("$.invalidFields[0]").value("grouping"));
        mockMvc.perform(base("/api/v1/usage-statistics").param("module", "nothing"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.invalidFields[0]").value("module"));
        mockMvc.perform(get("/api/v1/usage-statistics").param("reportType", "bogus"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.invalidFields[0]").value("reportType"));
        verifyNoInteractions(service);
    }

    @Test
    void malformedDateIsBadRequestNamingTheParameter() throws Exception {
        mockMvc.perform(get("/api/v1/usage-statistics").param("reportType", "SYSTEM_ACTIVITY")
                        .param("fromDate", "01/12/2026"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("INVALID_STATISTICS_REQUEST"))
                .andExpect(jsonPath("$.invalidFields[0]").value("fromDate"));
        verify(service, never()).generateUsageReport(any());
    }

    @Test
    void serviceUnavailableWhenTheAuditTrailCannotBeRead() throws Exception {
        when(service.generateUsageReport(any()))
                .thenThrow(new ReportingSourceUnavailableException("audit down", null));

        mockMvc.perform(base("/api/v1/usage-statistics"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.error").value("SERVICE_UNAVAILABLE"));
    }

    @Test
    void exportsCsvByDefault() throws Exception {
        ExportedReportDTO exported = new ExportedReportDTO("USG-ABCD1234", ReportExportFormat.CSV,
                "usage-statistics-2026-12-01-2026-12-03.csv", "text/csv;charset=UTF-8", "a,b\n",
                Instant.parse("2026-12-08T10:00:00Z"));
        when(service.exportUsageReport(any(), eq(ReportExportFormat.CSV))).thenReturn(exported);

        mockMvc.perform(base("/api/v1/usage-statistics/export"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.format").value("CSV"))
                .andExpect(jsonPath("$.fileName").value("usage-statistics-2026-12-01-2026-12-03.csv"))
                .andExpect(jsonPath("$.content").value("a,b\n"));
    }

    @Test
    void exportsJsonWhenAsked() throws Exception {
        when(service.exportUsageReport(any(), eq(ReportExportFormat.JSON))).thenReturn(new ExportedReportDTO(
                "USG-1", ReportExportFormat.JSON, "f.json", "application/json", "{}", Instant.now()));

        mockMvc.perform(base("/api/v1/usage-statistics/export").param("format", "json"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.format").value("JSON"));
    }

    @Test
    void unknownExportFormatIsBadRequest() throws Exception {
        mockMvc.perform(base("/api/v1/usage-statistics/export").param("format", "xml"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.invalidFields[0]").value("format"));
    }

    @Test
    void exportFailureIsAServerError() throws Exception {
        when(service.exportUsageReport(any(), any())).thenThrow(new ReportExportException("cannot export", null));

        mockMvc.perform(base("/api/v1/usage-statistics/export"))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.error").value("REPORT_EXPORT_FAILED"));
    }
}
