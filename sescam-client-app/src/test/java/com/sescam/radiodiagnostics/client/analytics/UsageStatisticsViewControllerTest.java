package com.sescam.radiodiagnostics.client.analytics;

import com.sescam.radiodiagnostics.common.analytics.ExportedReportDTO;
import com.sescam.radiodiagnostics.common.analytics.OperationalMetricDTO;
import com.sescam.radiodiagnostics.common.analytics.ReportDataQualityStatus;
import com.sescam.radiodiagnostics.common.analytics.ReportExportFormat;
import com.sescam.radiodiagnostics.common.analytics.UsageBreakdownRowDTO;
import com.sescam.radiodiagnostics.common.analytics.UsageGrouping;
import com.sescam.radiodiagnostics.common.analytics.UsageModule;
import com.sescam.radiodiagnostics.common.analytics.UsageReportDTO;
import com.sescam.radiodiagnostics.common.analytics.UsageReportRequestDTO;
import com.sescam.radiodiagnostics.common.analytics.UsageReportType;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;

import com.sescam.radiodiagnostics.common.security.AccessControlService;
import org.mockito.Mockito;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

@WebMvcTest(UsageStatisticsViewController.class)
@TestPropertySource(properties = "sescam.client.zone=UTC")
class UsageStatisticsViewControllerTest {

    private static final String FAILED_TEXT = "The report could not be generated. No partial figures are shown.";

    @Autowired private MockMvc mockMvc;
    @MockitoBean private UsageStatisticsApiClient apiClient;

    private static LocalDate today() {
        return LocalDate.now(ZoneId.of("UTC"));
    }

    private static MockHttpServletRequestBuilder admin(MockHttpServletRequestBuilder builder) {
        return builder.header("X-Actor-Id", "admin-1").header("X-Actor-Role", "SYSTEM_ADMINISTRATOR");
    }

    private static MockHttpServletRequestBuilder validReport(String path) {
        return admin(get(path)).param("reportType", "SYSTEM_ACTIVITY").param("fromDate", "2026-12-01")
                .param("toDate", "2026-12-05").param("grouping", "MODULE").param("module", "SECURITY");
    }

    private static UsageReportDTO report(ReportDataQualityStatus status, String message, List<String> notes) {
        boolean empty = status == ReportDataQualityStatus.EMPTY;
        return new UsageReportDTO("R-1", UsageReportType.SYSTEM_ACTIVITY, LocalDate.of(2026, 12, 1),
                LocalDate.of(2026, 12, 5), UsageGrouping.MODULE, UsageModule.SECURITY, status, message, notes,
                empty ? List.of() : List.of(new OperationalMetricDTO("actions", "Audited actions", 42, "actions"),
                        new OperationalMetricDTO("rate", "Average per day", 8.4, "actions/day")),
                empty ? List.of() : List.of(new UsageBreakdownRowDTO("SECURITY", 42, 5, 3, 2)),
                Instant.parse("2026-12-07T10:00:00Z"), "admin-1");
    }

    @Test
    void nonAdministratorAndBlankActorAreRefusedWithoutCallingTheServer() throws Exception {
        for (String[] actor : new String[][] {{"STAFF-1", "RECEPTIONIST"}, {"STAFF-1", "ADMINISTRATOR_ASSISTANT"},
                {"", "ADMIN"}, {"admin-1", ""}}) {
            for (String path : new String[] {"/statistics/usage", "/statistics/usage/report", "/statistics/usage/export"}) {
                mockMvc.perform(get(path).header("X-Actor-Id", actor[0]).header("X-Actor-Role", actor[1])
                                .param("reportType", "SYSTEM_ACTIVITY").param("fromDate", "2026-12-01")
                                .param("toDate", "2026-12-05"))
                        .andExpect(status().isOk())
                        .andExpect(content().string(containsString(
                                "Global statistics are only available to system administrators.")))
                        .andExpect(content().string(not(containsString("id=\"usage-form\""))));
            }
        }
        mockMvc.perform(get("/statistics/usage")).andExpect(status().isOk())
                .andExpect(content().string(containsString("only available to system administrators")));
        verifyNoInteractions(apiClient);
    }

    @Test
    void administratorRoleNamesAreAcceptedTrimmedAndIgnoringCase() throws Exception {
        for (String role : new String[] {" system_administrator ", "Administrator", "ADMIN"}) {
            mockMvc.perform(get("/statistics/usage").header("X-Actor-Id", "a").header("X-Actor-Role", role))
                    .andExpect(content().string(containsString("id=\"usage-form\"")));
        }
        verifyNoInteractions(apiClient);
    }

    @Test
    void administratorSeesTheFormWithDefaultsAndOptions() throws Exception {
        LocalDate today = today();
        mockMvc.perform(admin(get("/statistics/usage")))
                .andExpect(status().isOk()).andExpect(view().name("statistics/usage"))
                .andExpect(content().string(containsString("id=\"usage-form\"")))
                .andExpect(content().string(containsString("for=\"reportType\"")))
                .andExpect(content().string(containsString("FAILED_OPERATIONS")))
                .andExpect(content().string(containsString("ACTION")))
                .andExpect(content().string(containsString("COMMUNICATION")))
                .andExpect(content().string(containsString("value=\"" + today + "\"")))
                .andExpect(content().string(containsString("value=\"" + today.minusDays(6) + "\"")))
                .andExpect(content().string(not(containsString("id=\"report\""))));
        verifyNoInteractions(apiClient);
    }

    @Test
    void mainFlowShowsPeriodFiltersMetricsAndBreakdown() throws Exception {
        when(apiClient.generate(any())).thenReturn(report(ReportDataQualityStatus.COMPLETE, "All days were read.", List.of()));
        mockMvc.perform(validReport("/statistics/usage/report"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("SYSTEM_ACTIVITY")))
                .andExpect(content().string(containsString("2026-12-01 to 2026-12-05")))
                .andExpect(content().string(containsString("id=\"report-grouping\">MODULE")))
                .andExpect(content().string(containsString("id=\"report-module\">SECURITY")))
                .andExpect(content().string(containsString("COMPLETE")))
                .andExpect(content().string(containsString("All days were read.")))
                .andExpect(content().string(containsString("id=\"metrics-table\"")))
                .andExpect(content().string(containsString("Audited actions")))
                .andExpect(content().string(containsString("<td>42</td>")))
                .andExpect(content().string(containsString("8.4")))
                .andExpect(content().string(containsString("id=\"breakdown-table\"")))
                .andExpect(content().string(containsString("Distinct users")))
                .andExpect(content().string(not(containsString("These figures are incomplete"))))
                .andExpect(content().string(containsString("id=\"export-csv\"")))
                .andExpect(content().string(containsString("id=\"export-json\"")))
                .andExpect(content().string(containsString("format=JSON")));
        ArgumentCaptor<UsageReportRequestDTO> captor = ArgumentCaptor.forClass(UsageReportRequestDTO.class);
        verify(apiClient).generate(captor.capture());
        UsageReportRequestDTO request = captor.getValue();
        assertThat(request.reportType()).isEqualTo(UsageReportType.SYSTEM_ACTIVITY);
        assertThat(request.grouping()).isEqualTo(UsageGrouping.MODULE);
        assertThat(request.module()).isEqualTo(UsageModule.SECURITY);
        assertThat(request.actorId()).isEqualTo("admin-1");
        assertThat(request.actorRole()).isEqualTo("SYSTEM_ADMINISTRATOR");
    }

    @Test
    void emptyReportShowsOnlyTheMessageAndNoTablesOrExports() throws Exception {
        when(apiClient.generate(any())).thenReturn(report(ReportDataQualityStatus.EMPTY,
                "No activity was recorded for the selected period and filters.", List.of()));
        mockMvc.perform(validReport("/statistics/usage/report"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("id=\"empty-message\"")))
                .andExpect(content().string(containsString("No activity was recorded for the selected period and filters.")))
                .andExpect(content().string(not(containsString("<table"))))
                .andExpect(content().string(not(containsString("id=\"exports\""))));
    }

    @Test
    void incompleteReportShowsWarningAndNotesAboveTheTables() throws Exception {
        when(apiClient.generate(any())).thenReturn(report(ReportDataQualityStatus.INCOMPLETE,
                "Some days could not be read.", List.of("2026-12-03: more than 500 audit events, not counted")));
        String html = mockMvc.perform(validReport("/statistics/usage/report"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("These figures are incomplete")))
                .andExpect(content().string(containsString("Some days could not be read.")))
                .andExpect(content().string(containsString("2026-12-03: more than 500 audit events, not counted")))
                .andExpect(content().string(containsString("id=\"metrics-table\"")))
                .andReturn().getResponse().getContentAsString();
        assertThat(html.indexOf("These figures are incomplete")).isLessThan(html.indexOf("id=\"metrics-table\""));
    }

    @Test
    void invalidRequestIsRejectedBeforeCallingTheServer() throws Exception {
        String future = today().plusDays(1).toString();
        mockMvc.perform(admin(get("/statistics/usage/report")).param("reportType", "SYSTEM_ACTIVITY")
                        .param("fromDate", "2026-12-01").param("toDate", future))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("The last day cannot be in the future.")))
                .andExpect(content().string(containsString(
                        "Choose a period of at most 31 days that does not end in the future, or filter by module.")))
                .andExpect(content().string(containsString("id=\"usage-form\"")))
                .andExpect(content().string(not(containsString("<table"))));
        mockMvc.perform(admin(get("/statistics/usage/report")))
                .andExpect(content().string(containsString("Select a report.")))
                .andExpect(content().string(containsString("Enter the first day of the period.")));
        verifyNoInteractions(apiClient);
    }

    @Test
    void serverInvalidRequestShowsFieldErrorsAndHint() throws Exception {
        when(apiClient.generate(any())).thenThrow(new StatisticsClientException(
                StatisticsClientException.Kind.INVALID_REQUEST, "Too broad", List.of("fromDate", "module")));
        mockMvc.perform(validReport("/statistics/usage/report"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Too broad")))
                .andExpect(content().string(containsString("This value was not accepted.")))
                .andExpect(content().string(containsString("id=\"hint\"")))
                .andExpect(content().string(not(containsString("<table"))));
    }

    @Test
    void unavailableSourceAndUnreachableServerShowFailureAndNoFigures() throws Exception {
        for (StatisticsClientException.Kind kind : List.of(StatisticsClientException.Kind.SOURCE_UNAVAILABLE,
                StatisticsClientException.Kind.SERVER_UNREACHABLE, StatisticsClientException.Kind.FAILED)) {
            doThrow(new StatisticsClientException(kind, "detail", List.of())).when(apiClient).generate(any());
            mockMvc.perform(validReport("/statistics/usage/report"))
                    .andExpect(status().isOk())
                    .andExpect(content().string(containsString(FAILED_TEXT)))
                    .andExpect(content().string(not(containsString("<table"))))
                    .andExpect(content().string(not(containsString("id=\"exports\""))))
                    .andExpect(content().string(containsString("id=\"usage-form\"")));
        }
    }

    @Test
    void nullReportFromTheClientIsShownAsFailure() throws Exception {
        when(apiClient.generate(any())).thenReturn(null);
        mockMvc.perform(validReport("/statistics/usage/report"))
                .andExpect(content().string(containsString(FAILED_TEXT)))
                .andExpect(content().string(not(containsString("<table"))));
    }

    @Test
    void forbiddenFromTheServerShowsAccessDenied() throws Exception {
        when(apiClient.generate(any())).thenThrow(new StatisticsClientException(
                StatisticsClientException.Kind.FORBIDDEN, "Denied", List.of()));
        mockMvc.perform(validReport("/statistics/usage/report"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Global statistics are only available to system administrators.")))
                .andExpect(content().string(not(containsString("<table"))));
    }

    @Test
    void exportCsvIsDownloadedWithServerNameAndContentType() throws Exception {
        when(apiClient.export(any(), eq(ReportExportFormat.CSV))).thenReturn(new ExportedReportDTO("R-1",
                ReportExportFormat.CSV, "usage-report-R-1.csv", "text/csv;charset=UTF-8", "group,actions\nSECURITY,42\n",
                Instant.parse("2026-12-07T10:00:00Z")));
        mockMvc.perform(validReport("/statistics/usage/export").param("format", "CSV"))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Disposition", containsString("attachment")))
                .andExpect(header().string("Content-Disposition", containsString("usage-report-R-1.csv")))
                .andExpect(header().string("Content-Type", containsString("text/csv")))
                .andExpect(content().string("group,actions\nSECURITY,42\n"));
    }

    @Test
    void exportWithoutFormatDefaultsToCsvAndMissingNamesFallBack() throws Exception {
        when(apiClient.export(any(), eq(ReportExportFormat.CSV))).thenReturn(new ExportedReportDTO("R-1",
                ReportExportFormat.CSV, null, null, "a", null));
        mockMvc.perform(validReport("/statistics/usage/export"))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Disposition", containsString("usage-report.csv")))
                .andExpect(header().string("Content-Type", containsString("text/csv")));
    }

    @Test
    void exportJsonUsesTheJsonFormat() throws Exception {
        when(apiClient.export(any(), eq(ReportExportFormat.JSON))).thenReturn(new ExportedReportDTO("R-1",
                ReportExportFormat.JSON, "usage.json", "application/json;charset=UTF-8", "{\"a\":1}", null));
        mockMvc.perform(validReport("/statistics/usage/export").param("format", "json"))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Type", containsString("application/json")))
                .andExpect(content().string("{\"a\":1}"));
    }

    @Test
    void exportFailureShowsThePageWithAMessageAndNoFile() throws Exception {
        when(apiClient.export(any(), any())).thenThrow(new StatisticsClientException(
                StatisticsClientException.Kind.EXPORT_FAILED, "boom", List.of()));
        mockMvc.perform(validReport("/statistics/usage/export").param("format", "CSV"))
                .andExpect(status().isOk()).andExpect(view().name("statistics/usage"))
                .andExpect(header().doesNotExist("Content-Disposition"))
                .andExpect(content().string(containsString("The report could not be exported. No file was produced.")))
                .andExpect(content().string(containsString("id=\"usage-form\"")));
    }

    @Test
    void exportErrorsFromTheServerAreShownAndEmptyContentIsNeverDownloaded() throws Exception {
        when(apiClient.export(any(), any())).thenThrow(new StatisticsClientException(
                StatisticsClientException.Kind.INVALID_REQUEST, "Too broad", List.of("toDate")));
        mockMvc.perform(validReport("/statistics/usage/export"))
                .andExpect(header().doesNotExist("Content-Disposition"))
                .andExpect(content().string(containsString("Too broad")));
        doThrow(new StatisticsClientException(
                StatisticsClientException.Kind.FORBIDDEN, "Denied", List.of())).when(apiClient).export(any(), any());
        mockMvc.perform(validReport("/statistics/usage/export"))
                .andExpect(content().string(containsString("only available to system administrators")));
        doReturn(new ExportedReportDTO("R-1", ReportExportFormat.CSV,
                "x.csv", "text/csv", "", null)).when(apiClient).export(any(), any());
        mockMvc.perform(validReport("/statistics/usage/export"))
                .andExpect(header().doesNotExist("Content-Disposition"))
                .andExpect(content().string(containsString("No file was produced.")));
    }

    @Test
    void exportValidatesParametersAndFormatBeforeCallingTheServer() throws Exception {
        mockMvc.perform(admin(get("/statistics/usage/export")).param("reportType", "SYSTEM_ACTIVITY")
                        .param("fromDate", "2026-10-01").param("toDate", "2026-12-05"))
                .andExpect(content().string(containsString("The period is longer than 31 days.")));
        mockMvc.perform(validReport("/statistics/usage/export").param("format", "PDF"))
                .andExpect(content().string(containsString("The export format is not available.")));
        verifyNoInteractions(apiClient);
    }

    @Test
    void clientRoleRuleMatchesTheC1Rule() {
        AccessControlService c1 = Mockito.mock(AccessControlService.class, Mockito.CALLS_REAL_METHODS);
        String[] roles = {"SYSTEM_ADMINISTRATOR", " administrator ", "Admin", "ADMINISTRATIVE_STAFF", "COMPLIANCE_REVIEWER",
                "PHYSICIAN", "PATIENT", "SYSTEM_ADMINISTRATOR_ASSISTANT", "", " "};
        for (String role : roles) {
            assertThat(UsageStatisticsViewController.isAdministrator("admin-1", role))
                    .as(role).isEqualTo(c1.canViewUsageStatistics("admin-1", role));
        }
        assertThat(UsageStatisticsViewController.isAdministrator(null, "ADMIN"))
                .isEqualTo(c1.canViewUsageStatistics(null, "ADMIN"));
        assertThat(UsageStatisticsViewController.isAdministrator("admin-1", null))
                .isEqualTo(c1.canViewUsageStatistics("admin-1", null));
    }
}
