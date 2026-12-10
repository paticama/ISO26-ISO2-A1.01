package com.sescam.radiodiagnostics.client.analytics;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sescam.radiodiagnostics.common.analytics.ExportedReportDTO;
import com.sescam.radiodiagnostics.common.analytics.ReportExportFormat;
import com.sescam.radiodiagnostics.common.analytics.UsageReportDTO;
import com.sescam.radiodiagnostics.common.analytics.UsageReportRequestDTO;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.client.ClientHttpResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.util.UriBuilder;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.function.Supplier;

/** REST client for UC-ADM-05 (usage statistics and analytics). The actor travels only in the headers. */
@Component
public class UsageStatisticsApiClient {

    static final String PATH = "/api/v1/usage-statistics";
    static final String EXPORT_PATH = PATH + "/export";

    private final RestClient restClient;
    private final ObjectMapper objectMapper;

    public UsageStatisticsApiClient(RestClient.Builder builder, ObjectMapper objectMapper,
                                    @Value("${sescam.server.base-url:http://localhost:8080}") String baseUrl) {
        this.restClient = builder.baseUrl(baseUrl).build();
        this.objectMapper = objectMapper;
    }

    /** Generates the report; the actor is taken from the request. */
    public UsageReportDTO generate(UsageReportRequestDTO request) {
        return call(() -> restClient.get()
                .uri(uri -> query(uri.path(PATH), request).build())
                .headers(h -> actor(h, request.actorId(), request.actorRole()))
                .retrieve().onStatus(HttpStatusCode::isError, (req, res) -> { throw toException(res); })
                .body(UsageReportDTO.class));
    }

    /** Exports the report in the given format. */
    public ExportedReportDTO export(UsageReportRequestDTO request, ReportExportFormat format) {
        return call(() -> restClient.get()
                .uri(uri -> query(uri.path(EXPORT_PATH), request)
                        .queryParam("format", format == null ? ReportExportFormat.CSV.name() : format.name()).build())
                .headers(h -> actor(h, request.actorId(), request.actorRole()))
                .retrieve().onStatus(HttpStatusCode::isError, (req, res) -> { throw toException(res); })
                .body(ExportedReportDTO.class));
    }

    private static UriBuilder query(UriBuilder uri, UsageReportRequestDTO request) {
        if (request.reportType() != null) uri.queryParam("reportType", request.reportType().name());
        if (request.fromDate() != null) uri.queryParam("fromDate", request.fromDate().toString());
        if (request.toDate() != null) uri.queryParam("toDate", request.toDate().toString());
        if (request.grouping() != null) uri.queryParam("grouping", request.grouping().name());
        if (request.module() != null) uri.queryParam("module", request.module().name());
        return uri;
    }

    private static void actor(HttpHeaders headers, String actorId, String actorRole) {
        headers.set("X-Actor-Id", actorId == null ? "" : actorId);
        headers.set("X-Actor-Role", actorRole == null ? "" : actorRole);
    }

    private static <T> T call(Supplier<T> request) {
        try {
            return request.get();
        } catch (StatisticsClientException ex) {
            throw ex;
        } catch (ResourceAccessException ex) {
            throw new StatisticsClientException(StatisticsClientException.Kind.SERVER_UNREACHABLE,
                    "The server cannot be reached. Please try again.", List.of());
        } catch (RestClientException ex) {
            throw new StatisticsClientException(StatisticsClientException.Kind.FAILED,
                    "Unexpected response from the server.", List.of());
        }
    }

    private StatisticsClientException toException(ClientHttpResponse response) throws IOException {
        int status = response.getStatusCode().value();
        String body = new String(response.getBody().readAllBytes(), StandardCharsets.UTF_8);
        String message = "The request failed with status " + status + ".";
        String error = null;
        List<String> invalidFields = List.of();
        if (!body.isBlank()) {
            try {
                JsonNode root = objectMapper.readTree(body);
                if (root != null && root.isObject()) {
                    if (root.hasNonNull("message") && !root.get("message").asText().isBlank()) {
                        message = root.get("message").asText();
                    }
                    if (root.hasNonNull("error")) error = root.get("error").asText();
                    if (root.has("invalidFields") && root.get("invalidFields").isArray()) {
                        invalidFields = objectMapper.convertValue(root.get("invalidFields"), new TypeReference<>() { });
                    }
                }
            } catch (Exception ignored) {
                // Unreadable body: treated as a generic failure below.
            }
        }
        StatisticsClientException.Kind kind;
        if (status == 403) {
            kind = StatisticsClientException.Kind.FORBIDDEN;
        } else if (status == 400) {
            kind = StatisticsClientException.Kind.INVALID_REQUEST;
        } else if (status == 503) {
            kind = StatisticsClientException.Kind.SOURCE_UNAVAILABLE;
        } else if (status == 500 && "REPORT_EXPORT_FAILED".equals(error)) {
            kind = StatisticsClientException.Kind.EXPORT_FAILED;
        } else {
            kind = StatisticsClientException.Kind.FAILED;
        }
        return new StatisticsClientException(kind, message, invalidFields);
    }
}
