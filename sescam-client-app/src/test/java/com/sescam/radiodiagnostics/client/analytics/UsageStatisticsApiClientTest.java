package com.sescam.radiodiagnostics.client.analytics;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.databind.json.JsonMapper;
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
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.converter.json.MappingJackson2HttpMessageConverter;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.io.IOException;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class UsageStatisticsApiClientTest {

    private static final String BASE = "http://localhost:8080/api/v1/usage-statistics";
    private static final String QUERY = "?reportType=SYSTEM_ACTIVITY&fromDate=2026-12-01&toDate=2026-12-07"
            + "&grouping=MODULE&module=SECURITY";

    private MockRestServiceServer server;
    private UsageStatisticsApiClient client;
    private ObjectMapper mapper;

    @BeforeEach
    void setUp() {
        mapper = JsonMapper.builder().findAndAddModules()
                .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS).build();
        RestClient.Builder builder = RestClient.builder();
        builder.messageConverters(converters -> converters.stream()
                .filter(MappingJackson2HttpMessageConverter.class::isInstance)
                .map(MappingJackson2HttpMessageConverter.class::cast)
                .forEach(c -> c.setObjectMapper(mapper)));
        server = MockRestServiceServer.bindTo(builder).build();
        client = new UsageStatisticsApiClient(builder, mapper, "http://localhost:8080");
    }

    private static UsageReportRequestDTO request() {
        return new UsageReportRequestDTO(UsageReportType.SYSTEM_ACTIVITY, LocalDate.of(2026, 12, 1),
                LocalDate.of(2026, 12, 7), UsageGrouping.MODULE, UsageModule.SECURITY, "admin-1", "SYSTEM_ADMINISTRATOR");
    }

    private static UsageReportDTO report() {
        return new UsageReportDTO("R-1", UsageReportType.SYSTEM_ACTIVITY, LocalDate.of(2026, 12, 1),
                LocalDate.of(2026, 12, 7), UsageGrouping.MODULE, UsageModule.SECURITY, ReportDataQualityStatus.COMPLETE,
                "Complete.", List.of(), List.of(new OperationalMetricDTO("actions", "Actions", 12, "actions")),
                List.of(new UsageBreakdownRowDTO("SECURITY", 12, 3, 1, 2)), Instant.parse("2026-12-07T10:00:00Z"), "admin-1");
    }

    private StatisticsClientException generateFailure() {
        return catchThrowableOfType(StatisticsClientException.class, () -> client.generate(request()));
    }

    private void respondError(HttpStatus status, String body) {
        server.expect(requestTo(BASE + QUERY)).andRespond(withStatus(status)
                .contentType(MediaType.APPLICATION_JSON).body(body));
    }

    @Test
    void generateSendsQueryAndActorHeadersAndReadsReport() throws Exception {
        server.expect(requestTo(BASE + QUERY)).andExpect(method(HttpMethod.GET))
                .andExpect(header("X-Actor-Id", "admin-1")).andExpect(header("X-Actor-Role", "SYSTEM_ADMINISTRATOR"))
                .andRespond(withSuccess(mapper.writeValueAsString(report()), MediaType.APPLICATION_JSON));
        UsageReportDTO result = client.generate(request());
        assertThat(result.metrics()).hasSize(1);
        assertThat(result.breakdown()).extracting(UsageBreakdownRowDTO::group).containsExactly("SECURITY");
        assertThat(result.dataQualityStatus()).isEqualTo(ReportDataQualityStatus.COMPLETE);
        server.verify();
    }

    @Test
    void generateOmitsEmptyOptionalParametersAndSendsEmptyHeadersForNullActor() throws Exception {
        UsageReportRequestDTO noOptional = new UsageReportRequestDTO(UsageReportType.ACCESS_DENIALS,
                LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 7), null, null, null, null);
        server.expect(requestTo(BASE + "?reportType=ACCESS_DENIALS&fromDate=2026-12-01&toDate=2026-12-07"))
                .andExpect(header("X-Actor-Id", "")).andExpect(header("X-Actor-Role", ""))
                .andRespond(withSuccess(mapper.writeValueAsString(report()), MediaType.APPLICATION_JSON));
        assertThat(client.generate(noOptional)).isNotNull();
        server.verify();
    }

    @Test
    void exportSendsFormatAndReturnsFile() throws Exception {
        ExportedReportDTO file = new ExportedReportDTO("R-1", ReportExportFormat.CSV, "usage.csv",
                "text/csv;charset=UTF-8", "a,b\n1,2\n", Instant.parse("2026-12-07T10:00:00Z"));
        server.expect(requestTo(BASE + "/export" + QUERY + "&format=CSV")).andExpect(method(HttpMethod.GET))
                .andExpect(header("X-Actor-Id", "admin-1"))
                .andRespond(withSuccess(mapper.writeValueAsString(file), MediaType.APPLICATION_JSON));
        ExportedReportDTO result = client.export(request(), ReportExportFormat.CSV);
        assertThat(result.fileName()).isEqualTo("usage.csv");
        assertThat(result.content()).isEqualTo("a,b\n1,2\n");
        server.verify();
    }

    @Test
    void exportWithoutFormatDefaultsToCsv() throws Exception {
        server.expect(requestTo(BASE + "/export" + QUERY + "&format=CSV"))
                .andRespond(withSuccess("{\"reportId\":\"R-1\",\"content\":\"x\"}", MediaType.APPLICATION_JSON));
        assertThat(client.export(request(), null).content()).isEqualTo("x");
    }

    @Test
    void status403BecomesForbidden() {
        respondError(HttpStatus.FORBIDDEN, "{\"error\":\"ACCESS_DENIED\",\"message\":\"Not allowed\",\"invalidFields\":[]}");
        StatisticsClientException ex = generateFailure();
        assertThat(ex.getKind()).isEqualTo(StatisticsClientException.Kind.FORBIDDEN);
        assertThat(ex.getMessage()).isEqualTo("Not allowed");
    }

    @Test
    void status400BecomesInvalidRequestWithFields() {
        respondError(HttpStatus.BAD_REQUEST, "{\"error\":\"INVALID_STATISTICS_REQUEST\",\"message\":\"Too broad\","
                + "\"invalidFields\":[\"fromDate\",\"toDate\"]}");
        StatisticsClientException ex = generateFailure();
        assertThat(ex.getKind()).isEqualTo(StatisticsClientException.Kind.INVALID_REQUEST);
        assertThat(ex.getInvalidFields()).containsExactly("fromDate", "toDate");
        assertThat(ex.getMessage()).isEqualTo("Too broad");
    }

    @Test
    void status503BecomesSourceUnavailable() {
        respondError(HttpStatus.SERVICE_UNAVAILABLE, "{\"error\":\"SERVICE_UNAVAILABLE\",\"message\":\"Audit down\",\"invalidFields\":[]}");
        assertThat(generateFailure().getKind()).isEqualTo(StatisticsClientException.Kind.SOURCE_UNAVAILABLE);
    }

    @Test
    void status500ExportFailedBecomesExportFailed() {
        server.expect(requestTo(BASE + "/export" + QUERY + "&format=JSON")).andRespond(withStatus(HttpStatus.INTERNAL_SERVER_ERROR)
                .contentType(MediaType.APPLICATION_JSON)
                .body("{\"error\":\"REPORT_EXPORT_FAILED\",\"message\":\"No file\",\"invalidFields\":[]}"));
        StatisticsClientException ex = catchThrowableOfType(StatisticsClientException.class,
                () -> client.export(request(), ReportExportFormat.JSON));
        assertThat(ex.getKind()).isEqualTo(StatisticsClientException.Kind.EXPORT_FAILED);
    }

    @Test
    void otherServerErrorsBecomeFailed() {
        respondError(HttpStatus.INTERNAL_SERVER_ERROR, "{\"error\":\"X\",\"message\":\"Boom\",\"invalidFields\":[]}");
        assertThat(generateFailure().getKind()).isEqualTo(StatisticsClientException.Kind.FAILED);
    }

    @Test
    void unreadableOrMissingErrorBodyDoesNotCrash() {
        respondError(HttpStatus.BAD_GATEWAY, "<html>oops</html>");
        assertThat(generateFailure().getKind()).isEqualTo(StatisticsClientException.Kind.FAILED);
        server.reset();
        server.expect(requestTo(BASE + QUERY)).andRespond(withStatus(HttpStatus.FORBIDDEN));
        StatisticsClientException ex = generateFailure();
        assertThat(ex.getKind()).isEqualTo(StatisticsClientException.Kind.FORBIDDEN);
        assertThat(ex.getMessage()).contains("403");
        assertThat(ex.getInvalidFields()).isEmpty();
    }

    @Test
    void errorBodyWithoutMessageOrObjectUsesGenericMessage() {
        respondError(HttpStatus.SERVICE_UNAVAILABLE, "[1,2]");
        assertThat(generateFailure().getMessage()).contains("503");
        server.reset();
        respondError(HttpStatus.SERVICE_UNAVAILABLE, "{\"error\":\"SERVICE_UNAVAILABLE\",\"message\":\" \"}");
        assertThat(generateFailure().getMessage()).contains("503");
    }

    @Test
    void connectionFailureBecomesServerUnreachable() {
        server.expect(requestTo(BASE + QUERY)).andRespond(request -> { throw new IOException("connection refused"); });
        assertThat(generateFailure().getKind()).isEqualTo(StatisticsClientException.Kind.SERVER_UNREACHABLE);
    }

    @Test
    void undecodableSuccessBodyBecomesFailed() {
        server.expect(requestTo(BASE + QUERY)).andRespond(withSuccess("not json", MediaType.APPLICATION_JSON));
        assertThat(generateFailure().getKind()).isEqualTo(StatisticsClientException.Kind.FAILED);
    }
}
