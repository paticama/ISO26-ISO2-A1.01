package com.sescam.radiodiagnostics.client.communication;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sescam.radiodiagnostics.common.communication.IncidentFormDataDTO;
import com.sescam.radiodiagnostics.common.communication.LinkedItemType;
import com.sescam.radiodiagnostics.common.communication.PatientIncidentCategory;
import com.sescam.radiodiagnostics.common.communication.PatientIncidentDTO;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.client.ClientHttpResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;
import java.util.function.Supplier;

/** REST client for UC-PAT-05 (patient incident reports). */
@Component
public class PatientIncidentApiClient {

    static final String PATH = "/api/v1/patient-incidents";

    private final RestClient restClient;
    private final ObjectMapper objectMapper;

    public PatientIncidentApiClient(RestClient.Builder builder, ObjectMapper objectMapper,
                                    @Value("${sescam.server.base-url:http://localhost:8080}") String baseUrl) {
        this.restClient = builder.baseUrl(baseUrl).build();
        this.objectMapper = objectMapper;
    }

    public IncidentFormDataDTO formData(String actorId, String actorRole) {
        return call(() -> restClient.get().uri(PATH + "/form-data")
                .headers(h -> actor(h, actorId, actorRole))
                .retrieve().onStatus(HttpStatusCode::isError, (req, res) -> { throw toException(res); })
                .body(IncidentFormDataDTO.class));
    }

    public PatientIncidentDTO submit(SubmitIncidentPayload payload, String actorId, String actorRole) {
        return call(() -> restClient.post().uri(PATH)
                .headers(h -> actor(h, actorId, actorRole))
                .contentType(MediaType.APPLICATION_JSON)
                .body(payload)
                .retrieve().onStatus(HttpStatusCode::isError, (req, res) -> { throw toException(res); })
                .body(PatientIncidentDTO.class));
    }

    public List<PatientIncidentDTO> listMine(String actorId, String actorRole) {
        return call(() -> restClient.get().uri(PATH + "/mine")
                .headers(h -> actor(h, actorId, actorRole))
                .retrieve().onStatus(HttpStatusCode::isError, (req, res) -> { throw toException(res); })
                .body(new ParameterizedTypeReference<List<PatientIncidentDTO>>() { }));
    }

    /** Request body; the actor travels only in the headers. */
    public record SubmitIncidentPayload(PatientIncidentCategory category, LocalDate occurredOn, String description,
                                        LinkedItemType linkedItemType, String linkedItemId,
                                        boolean emergencyNoticeAcknowledged) { }

    private static void actor(HttpHeaders headers, String actorId, String actorRole) {
        headers.set("X-Actor-Id", actorId == null ? "" : actorId);
        headers.set("X-Actor-Role", actorRole == null ? "" : actorRole);
    }

    private static <T> T call(Supplier<T> request) {
        try {
            return request.get();
        } catch (IncidentClientException ex) {
            throw ex;
        } catch (ResourceAccessException ex) {
            throw new IncidentClientException(IncidentClientException.Kind.SERVER_UNREACHABLE,
                    "The server cannot be reached. Please try again.", List.of());
        } catch (RestClientException ex) {
            throw new IncidentClientException(IncidentClientException.Kind.FAILED,
                    "Unexpected response from the server.", List.of());
        }
    }

    private IncidentClientException toException(ClientHttpResponse response) throws IOException {
        int status = response.getStatusCode().value();
        String body = new String(response.getBody().readAllBytes(), StandardCharsets.UTF_8);
        String message = "The request failed with status " + status + ".";
        List<String> invalidFields = List.of();
        boolean readable = false;
        if (!body.isBlank()) {
            try {
                JsonNode root = objectMapper.readTree(body);
                if (root != null && root.isObject()) {
                    readable = true;
                    if (root.hasNonNull("message")) message = root.get("message").asText();
                    if (root.has("invalidFields") && root.get("invalidFields").isArray()) {
                        invalidFields = objectMapper.convertValue(root.get("invalidFields"), new TypeReference<>() { });
                    }
                }
            } catch (Exception ignored) {
                // Unreadable body: treated as a generic failure below.
            }
        }
        IncidentClientException.Kind kind;
        if (!readable) {
            kind = IncidentClientException.Kind.FAILED;
        } else if (status == 403) {
            kind = invalidFields.contains("linkedItemId")
                    ? IncidentClientException.Kind.LINK_NOT_OWNED : IncidentClientException.Kind.FORBIDDEN;
        } else if (status == 400) {
            kind = IncidentClientException.Kind.INVALID_DATA;
        } else {
            kind = IncidentClientException.Kind.FAILED;
        }
        return new IncidentClientException(kind, message, invalidFields);
    }
}
