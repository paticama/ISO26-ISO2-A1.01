package com.sescam.radiodiagnostics.client.orders;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sescam.radiodiagnostics.common.catalogue.ExamTypeDTO;
import com.sescam.radiodiagnostics.common.orders.SafetyConstraintDTO;
import com.sescam.radiodiagnostics.common.orders.SurveillancePlanDTO;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.client.ClientHttpResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/**
 * REST client of the UC-PHY-02 server API ({@code /api/v1/orders/surveillance-plans}), using the DTOs of
 * sescam-common.
 */
@Component
public class SurveillanceApiClient {

    static final String PLANS_PATH = "/api/v1/orders/surveillance-plans";

    private final RestClient restClient;
    private final ObjectMapper objectMapper;

    public SurveillanceApiClient(RestClient.Builder builder, ObjectMapper objectMapper,
                                 @Value("${sescam.server.base-url}") String baseUrl) {
        this.restClient = builder.baseUrl(baseUrl).build();
        this.objectMapper = objectMapper;
    }

    /** Step 2: examination types eligible for periodic surveillance. */
    public List<ExamTypeDTO> listEligibleExamTypes(String actorId, String actorRole) {
        return call(() -> restClient.get()
                .uri(PLANS_PATH + "/eligible-exam-types")
                .header("X-Actor-Id", nullToEmpty(actorId))
                .header("X-Actor-Role", nullToEmpty(actorRole))
                .retrieve()
                .onStatus(HttpStatusCode::isError, (req, res) -> {
                    throw toException(res);
                })
                .body(new ParameterizedTypeReference<List<ExamTypeDTO>>() { }));
    }

    /**
     * Steps 6-8. A safety alert is thrown as a {@link SurveillanceClientException} of kind SAFETY_ALERT carrying the
     * constraints; 3a as kind INELIGIBLE_EXAM.
     */
    public SurveillancePlanDTO createPlan(PlanPayload payload, String actorId, String actorRole) {
        return call(() -> restClient.post()
                .uri(PLANS_PATH)
                .header("X-Actor-Id", nullToEmpty(actorId))
                .header("X-Actor-Role", nullToEmpty(actorRole))
                .contentType(MediaType.APPLICATION_JSON)
                .body(payload)
                .retrieve()
                .onStatus(HttpStatusCode::isError, (req, res) -> {
                    throw toException(res);
                })
                .body(SurveillancePlanDTO.class));
    }

    /** Step 8: one plan with its roadmap of follow-ups. */
    public SurveillancePlanDTO getPlan(String planId, String actorId, String actorRole) {
        return call(() -> restClient.get()
                .uri(PLANS_PATH + "/{planId}", planId)
                .header("X-Actor-Id", nullToEmpty(actorId))
                .header("X-Actor-Role", nullToEmpty(actorRole))
                .retrieve()
                .onStatus(HttpStatusCode::isError, (req, res) -> {
                    throw toException(res);
                })
                .body(SurveillancePlanDTO.class));
    }

    /** Request body of the server API; the actor travels in the headers. */
    public record PlanPayload(
            String patientId,
            String examTypeCode,
            String surveillanceProtocol,
            String clinicalIndication,
            String clinicalJustification,
            String priority,
            String recurrenceInterval,
            Integer occurrences,
            String sourceReportId,
            String baselineOrderId,
            String overrideJustification,
            List<String> acknowledgedConstraintIds
    ) {
    }

    private static <T> T call(Supplier<T> request) {
        try {
            return request.get();
        } catch (ResourceAccessException ex) {
            throw new SurveillanceClientException(SurveillanceClientException.Kind.SERVER_UNREACHABLE,
                    "The server cannot be reached. Nothing has been saved. Please retry in a moment.", ex);
        }
    }

    SurveillanceClientException toException(ClientHttpResponse response) throws IOException {
        int status = response.getStatusCode().value();
        JsonNode body = readBody(response);
        String error = text(body, "error");
        String message = text(body, "message");
        SurveillanceClientException.Kind kind = switch (status) {
            case 401, 403 -> SurveillanceClientException.Kind.FORBIDDEN;
            case 400 -> SurveillanceClientException.Kind.INVALID_DATA;
            case 404 -> SurveillanceClientException.Kind.NOT_FOUND;
            case 422 -> "INELIGIBLE_EXAM_TYPE".equals(error)
                    ? SurveillanceClientException.Kind.INELIGIBLE_EXAM
                    : SurveillanceClientException.Kind.SAFETY_ALERT;
            default -> SurveillanceClientException.Kind.FAILED;
        };
        if (message == null) {
            message = switch (kind) {
                case FORBIDDEN -> "Only physicians can prescribe surveillance plans.";
                case INVALID_DATA -> "The surveillance plan is not valid. Check the highlighted fields.";
                case NOT_FOUND -> "The examination type or the surveillance plan was not found.";
                case INELIGIBLE_EXAM -> "This examination type is not eligible for periodic surveillance.";
                case SAFETY_ALERT -> "The patient has safety constraints incompatible with this examination.";
                default -> "The surveillance plan could not be saved. Please retry.";
            };
        }
        List<SafetyConstraintDTO> constraints = kind == SurveillanceClientException.Kind.SAFETY_ALERT
                ? constraints(body) : List.of();
        List<String> invalidFields = kind == SurveillanceClientException.Kind.INVALID_DATA
                ? strings(body, "invalidFields") : List.of();
        return new SurveillanceClientException(kind, message, constraints, invalidFields, null);
    }

    private List<SafetyConstraintDTO> constraints(JsonNode body) {
        try {
            JsonNode node = body == null ? null : body.get("constraints");
            if (node == null || !node.isArray()) {
                return List.of();
            }
            return objectMapper.convertValue(node, new TypeReference<List<SafetyConstraintDTO>>() { });
        } catch (IllegalArgumentException ex) {
            return List.of();
        }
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
