package com.sescam.radiodiagnostics.client.analytics;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sescam.radiodiagnostics.common.analytics.ExportedReportDTO;
import com.sescam.radiodiagnostics.common.analytics.OperationalReportDTO;
import com.sescam.radiodiagnostics.common.analytics.OperationalReportType;
import com.sescam.radiodiagnostics.common.analytics.ReportExportFormat;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.util.UriComponentsBuilder;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/** HTTP REST client for UC-AAD-06 operational reporting endpoints. */
@Component
public class HttpOperationalReportApiClient implements OperationalReportApiClient {

    private final RestClient restClient;
    private final ObjectMapper objectMapper;

    @Autowired
    public HttpOperationalReportApiClient(RestClient.Builder builder,
                                          @Value("${sescam.server.base-url:http://localhost:8080}") String baseUrl,
                                          ObjectMapper objectMapper) {
        this(builder.baseUrl(baseUrl).build(), objectMapper);
    }

    public HttpOperationalReportApiClient(RestClient restClient, ObjectMapper objectMapper) {
        this.restClient = restClient;
        this.objectMapper = objectMapper;
    }

    @Override
    public OperationalReportDTO generateReport(OperationalReportType reportType, LocalDate fromDate, LocalDate toDate,
                                               String modality, String resourceId, String locationId,
                                               String actorId, String actorRole) {
        String uri = buildUri("/api/v1/reports/operational", reportType, fromDate, toDate,
                modality, resourceId, locationId, null);
        return execute(uri, actorId, actorRole, OperationalReportDTO.class);
    }

    @Override
    public ExportedReportDTO exportReport(OperationalReportType reportType, LocalDate fromDate, LocalDate toDate,
                                          String modality, String resourceId, String locationId,
                                          ReportExportFormat format, String actorId, String actorRole) {
        String uri = buildUri("/api/v1/reports/operational/export", reportType, fromDate, toDate,
                modality, resourceId, locationId, format);
        return execute(uri, actorId, actorRole, ExportedReportDTO.class);
    }

    private <T> T execute(String uri, String actorId, String actorRole, Class<T> responseType) {
        try {
            return restClient.get()
                    .uri(uri)
                    .header("X-Actor-Id", actorId == null ? "" : actorId)
                    .header("X-Actor-Role", actorRole == null ? "" : actorRole)
                    .retrieve()
                    .body(responseType);
        } catch (RestClientResponseException ex) {
            throw translate(ex);
        } catch (RestClientException ex) {
            throw new OperationalReportClientException(503, "SERVICE_UNAVAILABLE",
                    "Operational reporting server is currently unreachable.", List.of());
        }
    }

    private static String buildUri(String path, OperationalReportType reportType, LocalDate fromDate, LocalDate toDate,
                                   String modality, String resourceId, String locationId, ReportExportFormat format) {
        UriComponentsBuilder builder = UriComponentsBuilder.fromPath(path);
        if (reportType != null) builder.queryParam("reportType", reportType.name());
        if (fromDate != null) builder.queryParam("fromDate", fromDate.toString());
        if (toDate != null) builder.queryParam("toDate", toDate.toString());
        if (modality != null && !modality.isBlank()) builder.queryParam("modality", modality.trim());
        if (resourceId != null && !resourceId.isBlank()) builder.queryParam("resourceId", resourceId.trim());
        if (locationId != null && !locationId.isBlank()) builder.queryParam("locationId", locationId.trim());
        if (format != null) builder.queryParam("format", format.name());
        return builder.toUriString();
    }

    private OperationalReportClientException translate(RestClientResponseException ex) {
        String code = "REPORTING_ERROR";
        String message = ex.getStatusText();
        List<String> invalidFields = new ArrayList<>();
        try {
            JsonNode node = objectMapper.readTree(ex.getResponseBodyAsString());
            if (node.hasNonNull("code")) code = node.get("code").asText();
            if (node.hasNonNull("message")) message = node.get("message").asText();
            if (node.has("invalidFields") && node.get("invalidFields").isArray()) {
                node.get("invalidFields").forEach(f -> invalidFields.add(f.asText()));
            }
        } catch (Exception ignored) {
            // Keep default HTTP status message when response body is not JSON
        }
        return new OperationalReportClientException(ex.getStatusCode().value(), code, message, invalidFields);
    }
}
