package com.sescam.radiodiagnostics.client.analytics;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sescam.radiodiagnostics.common.analytics.ExportedReportDTO;
import com.sescam.radiodiagnostics.common.analytics.MetricsFilterDTO;
import com.sescam.radiodiagnostics.common.analytics.OperationalMetricsDTO;
import com.sescam.radiodiagnostics.common.analytics.ReportExportFormat;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.client.ClientHttpResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.util.UriBuilder;

import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/**
 * REST client of the UC-PHY-06 server API ({@code /api/v1/analytics/order-metrics}): the physician's operational
 * metrics and their CSV/JSON export. Uses the DTOs of sescam-common; the actor travels in the headers.
 */
@Component
public class OperationalMetricsApiClient {

    static final String METRICS_PATH = "/api/v1/analytics/order-metrics";

    private final RestClient restClient;
    private final ObjectMapper objectMapper;

    public OperationalMetricsApiClient(RestClient.Builder builder, ObjectMapper objectMapper,
                                       @Value("${sescam.server.base-url}") String baseUrl) {
        this.restClient = builder.baseUrl(baseUrl).build();
        this.objectMapper = objectMapper;
    }

    /** Steps 2-4: metrics of the physician's orders; EMPTY status when nothing matches (3a). */
    public OperationalMetricsDTO consult(MetricsFilterDTO filter) {
        return call(() -> restClient.get()
                .uri(b -> uri(b, METRICS_PATH, filter, null))
                .header("X-Actor-Id", nullToEmpty(filter.actorId()))
                .header("X-Actor-Role", nullToEmpty(filter.actorRole()))
                .retrieve()
                .onStatus(HttpStatusCode::isError, (req, res) -> {
                    throw toException(res);
                })
                .body(OperationalMetricsDTO.class));
    }

    /** Aggregated summary for clinical audit meetings. */
    public ExportedReportDTO export(MetricsFilterDTO filter, ReportExportFormat format) {
        return call(() -> restClient.get()
                .uri(b -> uri(b, METRICS_PATH + "/export", filter, format))
                .header("X-Actor-Id", nullToEmpty(filter.actorId()))
                .header("X-Actor-Role", nullToEmpty(filter.actorRole()))
                .retrieve()
                .onStatus(HttpStatusCode::isError, (req, res) -> {
                    throw toException(res);
                })
                .body(ExportedReportDTO.class));
    }

    private static URI uri(UriBuilder b, String path, MetricsFilterDTO f, ReportExportFormat format) {
        b.path(path);
        param(b, "fromDate", f.fromDate());
        param(b, "toDate", f.toDate());
        param(b, "modality", f.modality());
        param(b, "examTypeCode", f.examTypeCode());
        param(b, "priority", f.priority());
        param(b, "format", format);
        return b.build();
    }

    private static void param(UriBuilder builder, String name, Object value) {
        if (value != null && !value.toString().isBlank()) {
            builder.queryParam(name, value.toString().trim());
        }
    }

    private static <T> T call(Supplier<T> request) {
        try {
            return request.get();
        } catch (ResourceAccessException ex) {
            throw new OperationalMetricsClientException(OperationalMetricsClientException.Kind.SERVER_UNREACHABLE,
                    "The server cannot be reached. Please retry in a moment.", List.of(), ex);
        }
    }

    OperationalMetricsClientException toException(ClientHttpResponse response) throws IOException {
        int status = response.getStatusCode().value();
        JsonNode body = readBody(response);
        String message = text(body, "message");
        OperationalMetricsClientException.Kind kind = switch (status) {
            case 401, 403 -> OperationalMetricsClientException.Kind.FORBIDDEN;
            case 400 -> OperationalMetricsClientException.Kind.INVALID_DATA;
            case 502 -> OperationalMetricsClientException.Kind.EXPORT_FAILED;
            case 503 -> OperationalMetricsClientException.Kind.SOURCE_UNAVAILABLE;
            default -> OperationalMetricsClientException.Kind.FAILED;
        };
        if (message == null) {
            message = switch (kind) {
                case FORBIDDEN -> "Only physicians can consult operational metrics on their orders.";
                case INVALID_DATA -> "The filters are not valid. Check the highlighted fields.";
                case EXPORT_FAILED -> "The summary could not be exported. Please retry.";
                case SOURCE_UNAVAILABLE -> "Order data is not available right now. Please retry.";
                default -> "The metrics could not be calculated. Please retry.";
            };
        }
        List<String> invalidFields = kind == OperationalMetricsClientException.Kind.INVALID_DATA
                ? strings(body, "invalidFields") : List.of();
        return new OperationalMetricsClientException(kind, message, invalidFields, null);
    }

    private static List<String> strings(JsonNode body, String field) {
        List<String> values = new ArrayList<>();
        JsonNode node = body == null ? null : body.get(field);
        if (node != null && node.isArray()) {
            node.forEach(n -> values.add(n.asText()));
        }
        return values;
    }

    private JsonNode readBody(ClientHttpResponse response) {
        try {
            return objectMapper.readTree(new String(response.getBody().readAllBytes(), StandardCharsets.UTF_8));
        } catch (IOException | RuntimeException ex) {
            return null;
        }
    }

    private static String text(JsonNode body, String field) {
        JsonNode node = body == null ? null : body.get(field);
        return node == null || node.isNull() ? null : node.asText();
    }

    private static String nullToEmpty(String value) {
        return value == null ? "" : value;
    }
}
