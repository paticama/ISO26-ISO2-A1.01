package com.sescam.radiodiagnostics.client.analytics;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.sescam.radiodiagnostics.common.analytics.ExportedReportDTO;
import com.sescam.radiodiagnostics.common.analytics.MetricsFilterDTO;
import com.sescam.radiodiagnostics.common.analytics.OperationalMetricsDTO;
import com.sescam.radiodiagnostics.common.analytics.ReportDataQualityStatus;
import com.sescam.radiodiagnostics.common.analytics.ReportExportFormat;
import com.sescam.radiodiagnostics.common.catalogue.ModalityType;
import com.sescam.radiodiagnostics.common.orders.PriorityLevel;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.converter.json.MappingJackson2HttpMessageConverter;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.io.IOException;
import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withException;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class OperationalMetricsApiClientTest {

    private static final String BASE = "http://server";

    static final String METRICS_JSON = """
            {"metricsId":"OPM-1","fromDate":"2026-12-01","toDate":"2026-12-07","modality":"CT",
             "examTypeCode":null,"priority":null,"physicianId":"dr-1","dataStatus":"COMPLETE",
             "statusMessage":"ok","totalOrders":4,"executedOrders":3,"reportedOrders":2,"cancelledOrders":1,
             "pendingReportBacklog":1,
             "prescriptionToExecution":{"key":"a","label":"Prescription to execution","sampleSize":3,
                "averageHours":48.0,"medianHours":48.0,"maxHours":72.0},
             "executionToReport":{"key":"b","label":"Execution to report","sampleSize":2,
                "averageHours":9.0,"medianHours":9.0,"maxHours":12.0},
             "prescriptionToReport":{"key":"c","label":"Prescription to report","sampleSize":2,
                "averageHours":57.0,"medianHours":57.0,"maxHours":78.0},
             "workloadByModality":[{"modality":"CT","orders":3,"executed":2,"reported":1,"cancelled":1,
                "pendingReport":1,"averagePrescriptionToReportHours":36.0}],
             "resourceUtilization":[{"resourceId":"CT-1","locationId":"LOC-MAIN","modality":"CT",
                "capacitySlots":18,"bookedSlots":10,"physicianAppointments":3,"occupancyPercent":55.56,
                "physicianSharePercent":16.67}],
             "followUpAdherence":{"available":true,"due":4,"adhered":2,"missed":2,"upcoming":0,"adherencePercent":50.0,
                "toleranceDays":14,"note":null},
             "generatedAt":"2026-12-08T10:00:00Z"}
            """;

    private MockRestServiceServer server;
    private OperationalMetricsApiClient client;

    @BeforeEach
    void setUp() {
        ObjectMapper mapper = new ObjectMapper().registerModule(new JavaTimeModule());
        RestClient.Builder builder = RestClient.builder()
                .messageConverters(c -> c.add(0, new MappingJackson2HttpMessageConverter(mapper)));
        server = MockRestServiceServer.bindTo(builder).build();
        client = new OperationalMetricsApiClient(builder, mapper, BASE);
    }

    private static MetricsFilterDTO filter() {
        return new MetricsFilterDTO(LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 7), ModalityType.CT,
                null, PriorityLevel.ROUTINE, "dr-1", "PHYSICIAN");
    }

    @Test
    void consultSendsTheFiltersAndTheActor() {
        server.expect(requestTo(BASE + "/api/v1/analytics/order-metrics?fromDate=2026-12-01&toDate=2026-12-07"
                        + "&modality=CT&priority=ROUTINE"))
                .andExpect(method(HttpMethod.GET))
                .andExpect(header("X-Actor-Id", "dr-1")).andExpect(header("X-Actor-Role", "PHYSICIAN"))
                .andRespond(withSuccess(METRICS_JSON, MediaType.APPLICATION_JSON));

        OperationalMetricsDTO metrics = client.consult(filter());

        assertThat(metrics.dataStatus()).isEqualTo(ReportDataQualityStatus.COMPLETE);
        assertThat(metrics.totalOrders()).isEqualTo(4);
        assertThat(metrics.prescriptionToReport().averageHours()).isEqualTo(57.0);
        assertThat(metrics.resourceUtilization()).hasSize(1);
        assertThat(metrics.followUpAdherence().adherencePercent()).isEqualTo(50.0);
        assertThat(metrics.followUpAdherence().available()).isTrue();
        server.verify();
    }

    @Test
    void exportAsksForTheFormat() {
        server.expect(requestTo(BASE + "/api/v1/analytics/order-metrics/export?fromDate=2026-12-01"
                        + "&toDate=2026-12-07&modality=CT&priority=ROUTINE&format=JSON"))
                .andRespond(withSuccess("""
                        {"reportId":"OPM-1","format":"JSON","fileName":"order-metrics.json",
                         "contentType":"application/json","content":"{}","exportedAt":"2026-12-08T10:00:00Z"}
                        """, MediaType.APPLICATION_JSON));

        ExportedReportDTO exported = client.export(filter(), ReportExportFormat.JSON);

        assertThat(exported.fileName()).isEqualTo("order-metrics.json");
        server.verify();
    }

    @Test
    void translatesTheServerErrors() {
        server.expect(requestTo(org.hamcrest.Matchers.startsWith(BASE)))
                .andRespond(withStatus(HttpStatus.FORBIDDEN).contentType(MediaType.APPLICATION_JSON)
                        .body("{\"code\":\"UNAUTHORIZED_REPORT_ACCESS\",\"message\":\"Only physicians.\"}"));
        assertThatThrownBy(() -> client.consult(filter()))
                .isInstanceOfSatisfying(OperationalMetricsClientException.class, ex -> {
                    assertThat(ex.getKind()).isEqualTo(OperationalMetricsClientException.Kind.FORBIDDEN);
                    assertThat(ex.getMessage()).isEqualTo("Only physicians.");
                    assertThat(ex.canRetry()).isFalse();
                });
    }

    @Test
    void keepsTheInvalidFields() {
        server.expect(requestTo(org.hamcrest.Matchers.startsWith(BASE)))
                .andRespond(withStatus(HttpStatus.BAD_REQUEST).contentType(MediaType.APPLICATION_JSON)
                        .body("{\"code\":\"INVALID_REPORT_FILTER\",\"message\":\"bad\",\"invalidFields\":[\"toDate\"]}"));
        assertThatThrownBy(() -> client.consult(filter()))
                .isInstanceOfSatisfying(OperationalMetricsClientException.class, ex -> {
                    assertThat(ex.getKind()).isEqualTo(OperationalMetricsClientException.Kind.INVALID_DATA);
                    assertThat(ex.getInvalidFields()).containsExactly("toDate");
                });
    }

    @Test
    void usesDefaultMessagesWhenTheBodyIsNotJson() {
        server.expect(requestTo(org.hamcrest.Matchers.startsWith(BASE)))
                .andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE).body("down"));
        assertThatThrownBy(() -> client.consult(filter()))
                .isInstanceOfSatisfying(OperationalMetricsClientException.class, ex -> {
                    assertThat(ex.getKind()).isEqualTo(OperationalMetricsClientException.Kind.SOURCE_UNAVAILABLE);
                    assertThat(ex.getMessage()).contains("not available");
                    assertThat(ex.canRetry()).isTrue();
                });
    }

    @Test
    void mapsExportAndOtherFailures() {
        server.expect(requestTo(org.hamcrest.Matchers.startsWith(BASE)))
                .andRespond(withStatus(HttpStatus.BAD_GATEWAY));
        assertThatThrownBy(() -> client.export(filter(), ReportExportFormat.CSV))
                .isInstanceOfSatisfying(OperationalMetricsClientException.class,
                        ex -> assertThat(ex.getKind()).isEqualTo(OperationalMetricsClientException.Kind.EXPORT_FAILED));
        server.reset();
        server.expect(requestTo(org.hamcrest.Matchers.startsWith(BASE)))
                .andRespond(withStatus(HttpStatus.INTERNAL_SERVER_ERROR));
        assertThatThrownBy(() -> client.consult(filter()))
                .isInstanceOfSatisfying(OperationalMetricsClientException.class,
                        ex -> assertThat(ex.getKind()).isEqualTo(OperationalMetricsClientException.Kind.FAILED));
    }

    @Test
    void reportsAnUnreachableServer() {
        server.expect(requestTo(org.hamcrest.Matchers.startsWith(BASE)))
                .andRespond(withException(new IOException("refused")));
        assertThatThrownBy(() -> client.consult(filter()))
                .isInstanceOfSatisfying(OperationalMetricsClientException.class, ex ->
                        assertThat(ex.getKind()).isEqualTo(OperationalMetricsClientException.Kind.SERVER_UNREACHABLE));
    }
}
