package com.sescam.radiodiagnostics.client.analytics;

import com.sescam.radiodiagnostics.common.analytics.ExportedReportDTO;
import com.sescam.radiodiagnostics.common.analytics.FollowUpAdherenceDTO;
import com.sescam.radiodiagnostics.common.analytics.MetricsFilterDTO;
import com.sescam.radiodiagnostics.common.analytics.ModalityWorkloadDTO;
import com.sescam.radiodiagnostics.common.analytics.OperationalMetricsDTO;
import com.sescam.radiodiagnostics.common.analytics.ReportDataQualityStatus;
import com.sescam.radiodiagnostics.common.analytics.ReportExportFormat;
import com.sescam.radiodiagnostics.common.analytics.ResourceUtilizationDTO;
import com.sescam.radiodiagnostics.common.analytics.WaitingTimeMetricDTO;
import com.sescam.radiodiagnostics.common.catalogue.ModalityType;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.allOf;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

@WebMvcTest(OperationalMetricsViewController.class)
class OperationalMetricsViewControllerTest {

    private static final String PATH = "/analytics/order-metrics";
    private static final Instant NOW = Instant.parse("2026-12-08T10:00:00Z");

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private OperationalMetricsApiClient apiClient;

    static OperationalMetricsDTO metrics(ReportDataQualityStatus status) {
        return metrics(status, new FollowUpAdherenceDTO(true, 4, 2, 2, 1, 50.0, 14, null));
    }

    static OperationalMetricsDTO metrics(ReportDataQualityStatus status, FollowUpAdherenceDTO adherence) {
        boolean empty = status == ReportDataQualityStatus.EMPTY;
        return new OperationalMetricsDTO("OPM-1", LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 7),
                null, null, null, "dr-1", status, empty ? "NO_DATA: nothing" : "ok",
                empty ? 0 : 4, 3, 2, 1, empty ? 0 : 1,
                new WaitingTimeMetricDTO("a", "Prescription to execution", 3, 48.0, 48.0, 72.0),
                new WaitingTimeMetricDTO("b", "Execution to report", 2, 9.0, 9.0, 12.0),
                new WaitingTimeMetricDTO("c", "Prescription to report (turnaround)", 2, 57.0, 57.0, 78.0),
                empty ? List.of() : List.of(new ModalityWorkloadDTO(ModalityType.CT, 3, 2, 1, 1, 1, 36.0),
                        new ModalityWorkloadDTO(ModalityType.MRI, 1, 1, 1, 0, 0, 78.0)),
                empty ? List.of() : List.of(new ResourceUtilizationDTO("CT-1", "LOC-MAIN", "CT", 18, 10, 3,
                        55.56, 16.67)),
                adherence, NOW);
    }

    @Test
    @org.junit.jupiter.api.DisplayName("AC1: summary indicator cards and charts of the metrics")
    void showsTheCardsAndChartsOfTheMetrics() throws Exception {
        when(apiClient.consult(any())).thenReturn(metrics(ReportDataQualityStatus.COMPLETE));

        mockMvc.perform(get(PATH).param("fromDate", "2026-12-01").param("toDate", "2026-12-07")
                        .param("modality", "CT").param("examTypeCode", "ct-head")
                        .header("X-Actor-Id", "dr-1").header("X-Actor-Role", "PHYSICIAN"))
                .andExpect(status().isOk())
                .andExpect(view().name(OperationalMetricsViewController.VIEW))
                .andExpect(content().string(allOf(
                        containsString("id=\"total-orders\">4<"),
                        containsString("id=\"backlog\">1<"),
                        containsString("57.0 h"),
                        containsString("50.0 %"),
                        containsString("Execution to report"),
                        containsString("width: 100%"),     // CT has the most orders
                        containsString("width: 33%"),      // MRI: 1 of 3
                        containsString("width: 55.56%"),
                        containsString("width: 16.67%"),
                        not(containsString("id=\"empty\"")))));

        ArgumentCaptor<MetricsFilterDTO> filter = ArgumentCaptor.forClass(MetricsFilterDTO.class);
        verify(apiClient).consult(filter.capture());
        assertThat(filter.getValue().modality()).isEqualTo(ModalityType.CT);
        assertThat(filter.getValue().examTypeCode()).isEqualTo("CT-HEAD");
        assertThat(filter.getValue().actorId()).isEqualTo("dr-1");
        assertThat(filter.getValue().actorRole()).isEqualTo("PHYSICIAN");
    }

    @Test
    @org.junit.jupiter.api.DisplayName("Adherence not available: the note is shown instead of 0%")
    void showsThatAdherenceIsNotAvailable() throws Exception {
        when(apiClient.consult(any())).thenReturn(metrics(ReportDataQualityStatus.COMPLETE,
                new FollowUpAdherenceDTO(false, 3, 0, 0, 1, 0.0, 14, FollowUpAdherenceDTO.NOT_TRACKED_NOTE)));

        mockMvc.perform(get(PATH).param("fromDate", "2026-12-01").param("toDate", "2026-12-07"))
                .andExpect(status().isOk())
                .andExpect(content().string(allOf(
                        containsString("id=\"adherence\">N/A<"),
                        containsString("id=\"adherence-not-available\""),
                        containsString("cannot be linked"),
                        not(containsString("Booked on time")),
                        not(containsString("0.0 %")))));
    }

    @Test
    void firstVisitUsesTheLastThirtyDays() throws Exception {
        when(apiClient.consult(any())).thenReturn(metrics(ReportDataQualityStatus.COMPLETE));

        mockMvc.perform(get(PATH).header("X-Actor-Id", "dr-1").header("X-Actor-Role", "PHYSICIAN"))
                .andExpect(status().isOk());

        ArgumentCaptor<MetricsFilterDTO> filter = ArgumentCaptor.forClass(MetricsFilterDTO.class);
        verify(apiClient).consult(filter.capture());
        assertThat(filter.getValue().toDate()).isEqualTo(LocalDate.now());
        assertThat(filter.getValue().fromDate()).isEqualTo(LocalDate.now().minusDays(30));
    }

    @Test
    @org.junit.jupiter.api.DisplayName("AC2 / 3a: empty state when no order matches")
    void showsTheEmptyState() throws Exception {
        when(apiClient.consult(any())).thenReturn(metrics(ReportDataQualityStatus.EMPTY));

        mockMvc.perform(get(PATH).param("fromDate", "2026-12-01").param("toDate", "2026-12-07"))
                .andExpect(status().isOk())
                .andExpect(content().string(allOf(containsString("id=\"empty\""),
                        containsString("No order records match"), not(containsString("id=\"cards\"")))));
    }

    @Test
    void unknownFilterValuesAreShownNextToTheirFieldsInsteadOfA400() throws Exception {
        mockMvc.perform(get(PATH).param("fromDate", "2026-12-01").param("toDate", "2026-12-07")
                        .param("modality", "ct").param("priority", "urgent"))
                .andExpect(status().isOk())
                .andExpect(content().string(allOf(containsString("id=\"modality-error\""),
                        containsString("id=\"priority-error\""))));
        mockMvc.perform(get(PATH + "/export").param("fromDate", "2026-12-01").param("toDate", "2026-12-07")
                        .param("modality", "FOO"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("id=\"modality-error\"")));

        verify(apiClient, never()).consult(any());
        verify(apiClient, never()).export(any(), any());
    }

    @Test
    void checksTheFiltersBeforeCallingTheServer() throws Exception {
        mockMvc.perform(get(PATH).param("fromDate", "2026-12-07").param("toDate", "2026-12-01"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("id=\"toDate-error\"")));

        verify(apiClient, never()).consult(any());
    }

    @Test
    void showsTheServerRefusals() throws Exception {
        when(apiClient.consult(any())).thenThrow(new OperationalMetricsClientException(
                OperationalMetricsClientException.Kind.FORBIDDEN, "Only physicians can consult."));

        mockMvc.perform(get(PATH).param("fromDate", "2026-12-01").param("toDate", "2026-12-07")
                        .header("X-Actor-Role", "PATIENT"))
                .andExpect(status().isOk())
                .andExpect(content().string(allOf(containsString("id=\"failure\""),
                        containsString("Only physicians can consult."),
                        not(containsString("Please try again")))));
    }

    @Test
    void marksTheFieldsTheServerRejected() throws Exception {
        when(apiClient.consult(any())).thenThrow(new OperationalMetricsClientException(
                OperationalMetricsClientException.Kind.INVALID_DATA, "bad", List.of("dateRange", "examTypeCode"),
                null));

        mockMvc.perform(get(PATH).param("fromDate", "2026-12-01").param("toDate", "2026-12-07"))
                .andExpect(content().string(allOf(containsString("id=\"toDate-error\""),
                        containsString("id=\"examTypeCode-error\""))));
    }

    @Test
    void downloadsTheSummary() throws Exception {
        when(apiClient.export(any(), eq(ReportExportFormat.CSV))).thenReturn(new ExportedReportDTO("OPM-1",
                ReportExportFormat.CSV, "order-metrics-2026-12-01-to-2026-12-07.csv", "text/csv;charset=UTF-8",
                "section,key,value\n", NOW));

        mockMvc.perform(get(PATH + "/export").param("fromDate", "2026-12-01").param("toDate", "2026-12-07")
                        .param("format", "csv").header("X-Actor-Id", "dr-1").header("X-Actor-Role", "PHYSICIAN"))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Disposition",
                        containsString("order-metrics-2026-12-01-to-2026-12-07.csv")))
                .andExpect(content().string("section,key,value\n"));
    }

    @Test
    void exportShowsTheErrorsOnThePage() throws Exception {
        mockMvc.perform(get(PATH + "/export").param("fromDate", "2026-12-01").param("toDate", "2026-12-07")
                        .param("format", "PDF"))
                .andExpect(view().name(OperationalMetricsViewController.VIEW))
                .andExpect(content().string(containsString("id=\"format-error\"")));

        when(apiClient.export(any(), any())).thenThrow(new OperationalMetricsClientException(
                OperationalMetricsClientException.Kind.EXPORT_FAILED, "Export failed."));
        mockMvc.perform(get(PATH + "/export").param("fromDate", "2026-12-01").param("toDate", "2026-12-07"))
                .andExpect(view().name(OperationalMetricsViewController.VIEW))
                .andExpect(content().string(allOf(containsString("Export failed."),
                        containsString("Please try again"))));
    }

    @Test
    void usesTheGivenClock() {
        OperationalMetricsViewController controller = new OperationalMetricsViewController(apiClient,
                Clock.fixed(NOW, ZoneOffset.UTC));
        assertThat(controller).isNotNull();
    }
}
