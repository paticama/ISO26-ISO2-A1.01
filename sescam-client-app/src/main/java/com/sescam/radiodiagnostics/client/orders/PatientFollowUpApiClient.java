package com.sescam.radiodiagnostics.client.orders;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sescam.radiodiagnostics.common.catalogue.ClinicalGuidelineDTO;
import com.sescam.radiodiagnostics.common.orders.PatientFollowUpDetailDTO;
import com.sescam.radiodiagnostics.common.orders.PatientFollowUpSummaryDTO;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.client.ClientHttpResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.function.Supplier;

/** REST client for UC-PAT-04 patient follow-ups and clinical guidelines endpoints. */
@Component
public class PatientFollowUpApiClient {

    static final String PATH = "/api/v1/my-follow-ups";

    private final RestClient restClient;
    private final ObjectMapper objectMapper;

    public PatientFollowUpApiClient(RestClient.Builder builder, ObjectMapper objectMapper,
                                    @Value("${sescam.server.base-url:http://localhost:8080}") String baseUrl) {
        this.restClient = builder.baseUrl(baseUrl).build();
        this.objectMapper = objectMapper;
    }

    public List<PatientFollowUpSummaryDTO> listMyFollowUps(String actorId, String actorRole) {
        return call(() -> restClient.get().uri(PATH)
                .headers(h -> actor(h, actorId, actorRole))
                .retrieve().onStatus(HttpStatusCode::isError, (req, res) -> { throw toException(res); })
                .body(new ParameterizedTypeReference<List<PatientFollowUpSummaryDTO>>() { }));
    }

    public PatientFollowUpDetailDTO getMyFollowUpDetail(String planId, String actorId, String actorRole) {
        return call(() -> restClient.get().uri(PATH + "/{planId}", planId)
                .headers(h -> actor(h, actorId, actorRole))
                .retrieve().onStatus(HttpStatusCode::isError, (req, res) -> { throw toException(res); })
                .body(PatientFollowUpDetailDTO.class));
    }

    public ClinicalGuidelineDTO getGuideline(String planId, String guidelineId, String actorId, String actorRole) {
        return call(() -> restClient.get().uri(PATH + "/{planId}/guidelines/{guidelineId}", planId, guidelineId)
                .headers(h -> actor(h, actorId, actorRole))
                .retrieve().onStatus(HttpStatusCode::isError, (req, res) -> { throw toException(res); })
                .body(ClinicalGuidelineDTO.class));
    }

    private static void actor(HttpHeaders headers, String actorId, String actorRole) {
        headers.set("X-Actor-Id", actorId == null ? "" : actorId);
        headers.set("X-Actor-Role", actorRole == null ? "" : actorRole);
    }

    private static <T> T call(Supplier<T> request) {
        try {
            return request.get();
        } catch (PatientFollowUpClientException ex) {
            throw ex;
        } catch (ResourceAccessException ex) {
            throw new PatientFollowUpClientException("SERVER_UNAVAILABLE", 503,
                    "Orders server is unreachable. Please try again.");
        } catch (RestClientException ex) {
            throw new PatientFollowUpClientException("CLIENT_ERROR", 502,
                    "Unexpected response from orders server.");
        }
    }

    private PatientFollowUpClientException toException(ClientHttpResponse response) throws IOException {
        int status = response.getStatusCode().value();
        String body = new String(response.getBody().readAllBytes(), StandardCharsets.UTF_8);
        String code = "FOLLOW_UP_ERROR";
        String message = "Follow-up request failed with status " + status;
        if (!body.isBlank()) {
            try {
                JsonNode root = objectMapper.readTree(body);
                if (root.hasNonNull("code")) code = root.get("code").asText();
                if (root.hasNonNull("message")) message = root.get("message").asText();
            } catch (IOException ignored) {
                message = body;
            }
        }
        return new PatientFollowUpClientException(code, status, message);
    }
}
