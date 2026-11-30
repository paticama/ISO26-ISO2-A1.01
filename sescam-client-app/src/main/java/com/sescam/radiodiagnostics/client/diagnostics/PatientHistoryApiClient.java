package com.sescam.radiodiagnostics.client.diagnostics;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sescam.radiodiagnostics.common.catalogue.ModalityType;
import com.sescam.radiodiagnostics.common.diagnostics.DiagnosticHistoryResultDTO;
import com.sescam.radiodiagnostics.common.diagnostics.PatientProcedureDetailDTO;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.client.ClientHttpResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.function.Supplier;

/**
 * REST client for UC-PAT-02 (/api/v1/patient/diagnostics).
 */
@Component
public class PatientHistoryApiClient {

    static final String HISTORY_PATH = "/api/v1/patient/diagnostics";

    private final RestClient restClient;
    private final ObjectMapper objectMapper;

    public PatientHistoryApiClient(RestClient.Builder builder, ObjectMapper objectMapper,
                                   @Value("${sescam.server.base-url}") String baseUrl) {
        this.restClient = builder.baseUrl(baseUrl).build();
        this.objectMapper = objectMapper;
    }

    public DiagnosticHistoryResultDTO listMyHistory(LocalDate from, LocalDate to, ModalityType modality,
                                                    String actorId, String actorRole) {
        return call(() -> restClient.get()
                .uri(uriBuilder -> {
                    var builder = uriBuilder.path(HISTORY_PATH);
                    if (from != null) builder.queryParam("from", from.toString());
                    if (to != null) builder.queryParam("to", to.toString());
                    if (modality != null) builder.queryParam("modality", modality.name());
                    return builder.build();
                })
                .header("X-Actor-Id", nullToEmpty(actorId))
                .header("X-Actor-Role", nullToEmpty(actorRole))
                .retrieve()
                .onStatus(HttpStatusCode::isError, (req, res) -> { throw toException(res); })
                .body(DiagnosticHistoryResultDTO.class));
    }

    public PatientProcedureDetailDTO getProcedureDetail(String executionId, String actorId, String actorRole) {
        return call(() -> restClient.get()
                .uri(HISTORY_PATH + "/{executionId}", executionId)
                .header("X-Actor-Id", nullToEmpty(actorId))
                .header("X-Actor-Role", nullToEmpty(actorRole))
                .retrieve()
                .onStatus(HttpStatusCode::isError, (req, res) -> { throw toException(res); })
                .body(PatientProcedureDetailDTO.class));
    }

    private static <T> T call(Supplier<T> supplier) {
        try {
            return supplier.get();
        } catch (PatientHistoryClientException ex) {
            throw ex;
        } catch (ResourceAccessException ex) {
            throw new PatientHistoryClientException("SERVER_UNAVAILABLE", 503,
                    "Diagnostics server is unreachable.");
        } catch (RestClientException ex) {
            throw new PatientHistoryClientException("CLIENT_ERROR", 502,
                    "Unexpected response from diagnostics server.");
        }
    }

    private PatientHistoryClientException toException(ClientHttpResponse res) throws IOException {
        int status = res.getStatusCode().value();
        String body = new String(res.getBody().readAllBytes(), StandardCharsets.UTF_8);
        String code = "HISTORY_ERROR";
        String message = "Request failed with status " + status;
        if (!body.isBlank()) {
            try {
                JsonNode root = objectMapper.readTree(body);
                if (root.hasNonNull("code")) code = root.get("code").asText();
                if (root.hasNonNull("message")) message = root.get("message").asText();
            } catch (Exception ignored) {
                // Keep defaults.
            }
        }
        return new PatientHistoryClientException(code, status, message);
    }

    private static String nullToEmpty(String value) {
        return value == null ? "" : value;
    }
}
