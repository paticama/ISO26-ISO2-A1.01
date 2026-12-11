package com.sescam.radiodiagnostics.client.communication;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sescam.radiodiagnostics.common.communication.SurveyProcedureDTO;
import com.sescam.radiodiagnostics.common.communication.SurveyQuestionnaireDTO;
import com.sescam.radiodiagnostics.common.communication.SurveyResponseDTO;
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
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

/** REST client for UC-PAT-06 (patient satisfaction surveys). */
@Component
public class PatientSurveyApiClient {

    static final String PATH = "/api/v1/patient-surveys";

    private final RestClient restClient;
    private final ObjectMapper objectMapper;

    public PatientSurveyApiClient(RestClient.Builder builder, ObjectMapper objectMapper,
                                  @Value("${sescam.server.base-url:http://localhost:8080}") String baseUrl) {
        this.restClient = builder.baseUrl(baseUrl).build();
        this.objectMapper = objectMapper;
    }

    public List<SurveyProcedureDTO> listPending(String actorId, String actorRole) {
        return call(() -> requireBody(restClient.get().uri(PATH)
                .headers(h -> actor(h, actorId, actorRole))
                .retrieve().onStatus(HttpStatusCode::isError, (req, res) -> { throw toException(res); })
                .body(new ParameterizedTypeReference<List<SurveyProcedureDTO>>() { })));
    }

    public SurveyQuestionnaireDTO questionnaire(String procedureId, String actorId, String actorRole) {
        return call(() -> requireBody(restClient.get().uri(PATH + "/{procedureId}/questionnaire", procedureId)
                .headers(h -> actor(h, actorId, actorRole))
                .retrieve().onStatus(HttpStatusCode::isError, (req, res) -> { throw toException(res); })
                .body(SurveyQuestionnaireDTO.class)));
    }

    public SurveyResponseDTO submit(SubmitSurveyPayload payload, String actorId, String actorRole) {
        return call(() -> requireBody(restClient.post().uri(PATH)
                .headers(h -> actor(h, actorId, actorRole))
                .contentType(MediaType.APPLICATION_JSON)
                .body(payload)
                .retrieve().onStatus(HttpStatusCode::isError, (req, res) -> { throw toException(res); })
                .body(SurveyResponseDTO.class)));
    }

    /** Actor identity is supplied only through the authenticated request headers. */
    public record SubmitSurveyPayload(String procedureId, Map<String, Integer> ratings, String comment) {
        public SubmitSurveyPayload {
            ratings = ratings == null ? Map.of() : Map.copyOf(ratings);
        }
    }

    private static void actor(HttpHeaders headers, String actorId, String actorRole) {
        headers.set("X-Actor-Id", actorId == null ? "" : actorId);
        headers.set("X-Actor-Role", actorRole == null ? "" : actorRole);
    }

    private static <T> T requireBody(T body) {
        if (body == null) {
            throw new PatientSurveyClientException(PatientSurveyClientException.Kind.FAILED,
                    "The server returned an empty response.", List.of());
        }
        return body;
    }

    private static <T> T call(Supplier<T> request) {
        try {
            return request.get();
        } catch (PatientSurveyClientException ex) {
            throw ex;
        } catch (ResourceAccessException ex) {
            throw new PatientSurveyClientException(PatientSurveyClientException.Kind.SERVER_UNREACHABLE,
                    "The server cannot be reached. Please try again.", List.of());
        } catch (RestClientException ex) {
            throw new PatientSurveyClientException(PatientSurveyClientException.Kind.FAILED,
                    "Unexpected response from the server.", List.of());
        }
    }

    private PatientSurveyClientException toException(ClientHttpResponse response) throws IOException {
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
                    if (root.hasNonNull("message")) {
                        message = root.get("message").asText();
                    }
                    if (root.has("invalidFields") && root.get("invalidFields").isArray()) {
                        invalidFields = objectMapper.convertValue(root.get("invalidFields"), new TypeReference<>() { });
                    }
                }
            } catch (Exception ignored) {
                // Unreadable body: treated as a generic failure below.
            }
        }
        PatientSurveyClientException.Kind kind;
        if (!readable) {
            kind = PatientSurveyClientException.Kind.FAILED;
        } else if (status == 400) {
            kind = PatientSurveyClientException.Kind.INVALID_ANSWERS;
        } else if (status == 403) {
            kind = PatientSurveyClientException.Kind.FORBIDDEN;
        } else if (status == 404) {
            kind = PatientSurveyClientException.Kind.NOT_AVAILABLE;
        } else if (status == 409) {
            kind = PatientSurveyClientException.Kind.ALREADY_SUBMITTED;
        } else {
            kind = PatientSurveyClientException.Kind.FAILED;
        }
        return new PatientSurveyClientException(kind, message, invalidFields);
    }
}
