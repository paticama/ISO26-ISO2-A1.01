package com.sescam.radiodiagnostics.client.analytics;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.sescam.radiodiagnostics.common.analytics.ExportedReportDTO;
import com.sescam.radiodiagnostics.common.analytics.OperationalReportDTO;
import com.sescam.radiodiagnostics.common.analytics.OperationalReportType;
import com.sescam.radiodiagnostics.common.analytics.ReportDataQualityStatus;
import com.sescam.radiodiagnostics.common.analytics.ReportExportFormat;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withBadRequest;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class HttpOperationalReportApiClientTest {

    private MockRestServiceServer server;
    private HttpOperationalReportApiClient client;

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder().baseUrl("http://localhost:8080");
        server = MockRestServiceServer.bindTo(builder).build();
        ObjectMapper mapper = new ObjectMapper().registerModule(new JavaTimeModule());
        client = new HttpOperationalReportApiClient(builder.build(), mapper);
    }

    @Test
    void fetchesGeneratedAndExportedReports() {
        server.expect(requestTo("http://localhost:8080/api/v1/reports/operational?reportType=OCCUPANCY&fromDate=2026-12-01&toDate=2026-12-07&modality=CT"))
                .andExpect(method(HttpMethod.GET))
                .andExpect(header("X-Actor-Id", "adm-1"))
                .andExpect(header("X-Actor-Role", "ADMISSIONS_STAFF"))
                .andRespond(withSuccess("""
                        {"reportId":"OPR-1","reportType":"OCCUPANCY","fromDate":"2026-12-01","toDate":"2026-12-07",
                         "modality":"CT","dataQualityStatus":"COMPLETE","statusMessage":"OK",
                         "scopeRestricted":false,"restrictionNotes":[],"metrics":[],"breakdown":[],
                         "generatedAt":"2026-12-03T12:00:00Z","generatedBy":"adm-1"}
                        """, MediaType.APPLICATION_JSON));

        OperationalReportDTO dto = client.generateReport(
                OperationalReportType.OCCUPANCY, LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 7),
                "CT", null, null, "adm-1", "ADMISSIONS_STAFF");
        assertThat(dto.reportId()).isEqualTo("OPR-1");
        assertThat(dto.dataQualityStatus()).isEqualTo(ReportDataQualityStatus.COMPLETE);
        server.verify();
        server.reset();

        server.expect(requestTo("http://localhost:8080/api/v1/reports/operational/export?reportType=OCCUPANCY&fromDate=2026-12-01&toDate=2026-12-07&format=CSV"))
                .andRespond(withSuccess("""
                        {"reportId":"OPR-1","format":"CSV","fileName":"report.csv",
                         "contentType":"text/csv;charset=UTF-8","content":"section,key\\n",
                         "exportedAt":"2026-12-03T12:00:00Z"}
                        """, MediaType.APPLICATION_JSON));

        ExportedReportDTO exported = client.exportReport(
                OperationalReportType.OCCUPANCY, LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 7),
                null, null, null, ReportExportFormat.CSV, "adm-1", "ADMISSIONS_STAFF");
        assertThat(exported.fileName()).isEqualTo("report.csv");
        server.verify();
    }

    @Test
    void translates400And5xxErrorsCleanly() {
        server.expect(requestTo("http://localhost:8080/api/v1/reports/operational?reportType=WORKLOAD&fromDate=2026-12-10&toDate=2026-12-01"))
                .andRespond(withBadRequest()
                        .contentType(MediaType.APPLICATION_JSON)
                        .body("{\"code\":\"INVALID_REPORT_FILTER\",\"message\":\"Bad dates\",\"invalidFields\":[\"toDate\"]}"));

        assertThatThrownBy(() -> client.generateReport(
                OperationalReportType.WORKLOAD, LocalDate.of(2026, 12, 10), LocalDate.of(2026, 12, 1),
                null, null, null, "adm-1", "ADMISSIONS_STAFF"))
                .isInstanceOf(OperationalReportClientException.class)
                .satisfies(ex -> {
                    OperationalReportClientException ce = (OperationalReportClientException) ex;
                    assertThat(ce.getStatus()).isEqualTo(400);
                    assertThat(ce.getCode()).isEqualTo("INVALID_REPORT_FILTER");
                    assertThat(ce.getInvalidFields()).containsExactly("toDate");
                });
        server.verify();
        server.reset();

        server.expect(requestTo("http://localhost:8080/api/v1/reports/operational?reportType=WORKLOAD&fromDate=2026-12-01&toDate=2026-12-07"))
                .andRespond(withServerError());

        assertThatThrownBy(() -> client.generateReport(
                OperationalReportType.WORKLOAD, LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 7),
                null, null, null, "adm-1", "ADMISSIONS_STAFF"))
                .isInstanceOf(OperationalReportClientException.class)
                .satisfies(ex -> assertThat(((OperationalReportClientException) ex).getStatus()).isEqualTo(500));
    }
}
