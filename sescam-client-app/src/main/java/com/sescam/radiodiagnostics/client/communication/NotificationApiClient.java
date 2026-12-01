package com.sescam.radiodiagnostics.client.communication;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sescam.radiodiagnostics.common.communication.NotificationDTO;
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

/** REST client for UC-PAT-03 patient portal inbox and channel-issue endpoints. */
@Component
public class NotificationApiClient {

    static final String PATH = "/api/v1/notifications";

    private final RestClient restClient;
    private final ObjectMapper objectMapper;

    public NotificationApiClient(RestClient.Builder builder, ObjectMapper objectMapper,
                                 @Value("${sescam.server.base-url:http://localhost:8080}") String baseUrl) {
        this.restClient = builder.baseUrl(baseUrl).build();
        this.objectMapper = objectMapper;
    }

    public List<NotificationDTO> listMyNotifications(String actorId, String actorRole) {
        return call(() -> restClient.get().uri(PATH + "/my")
                .headers(h -> actor(h, actorId, actorRole))
                .retrieve().onStatus(HttpStatusCode::isError, (req, res) -> { throw toException(res); })
                .body(new ParameterizedTypeReference<List<NotificationDTO>>() { }));
    }

    public NotificationDTO getNotification(String notificationId, String actorId, String actorRole) {
        return call(() -> restClient.get().uri(PATH + "/my/{id}", notificationId)
                .headers(h -> actor(h, actorId, actorRole))
                .retrieve().onStatus(HttpStatusCode::isError, (req, res) -> { throw toException(res); })
                .body(NotificationDTO.class));
    }

    public NotificationDTO markAsRead(String notificationId, String actorId, String actorRole) {
        return call(() -> restClient.post().uri(PATH + "/my/{id}/read", notificationId)
                .headers(h -> actor(h, actorId, actorRole))
                .retrieve().onStatus(HttpStatusCode::isError, (req, res) -> { throw toException(res); })
                .body(NotificationDTO.class));
    }

    public List<NotificationDTO> listChannelIssues(String actorId, String actorRole) {
        return call(() -> restClient.get().uri(PATH + "/channel-issues")
                .headers(h -> actor(h, actorId, actorRole))
                .retrieve().onStatus(HttpStatusCode::isError, (req, res) -> { throw toException(res); })
                .body(new ParameterizedTypeReference<List<NotificationDTO>>() { }));
    }

    private static void actor(HttpHeaders headers, String actorId, String actorRole) {
        headers.set("X-Actor-Id", actorId == null ? "" : actorId);
        headers.set("X-Actor-Role", actorRole == null ? "" : actorRole);
    }

    private static <T> T call(Supplier<T> request) {
        try {
            return request.get();
        } catch (NotificationClientException ex) {
            throw ex;
        } catch (ResourceAccessException ex) {
            throw new NotificationClientException("SERVER_UNAVAILABLE", 503,
                    "Notification server is unreachable. Please try again.");
        } catch (RestClientException ex) {
            throw new NotificationClientException("CLIENT_ERROR", 502,
                    "Unexpected response from notification server.");
        }
    }

    private NotificationClientException toException(ClientHttpResponse response) throws IOException {
        int status = response.getStatusCode().value();
        String body = new String(response.getBody().readAllBytes(), StandardCharsets.UTF_8);
        String code = "NOTIFICATION_ERROR";
        String message = "Notification request failed with status " + status;
        if (!body.isBlank()) {
            try {
                JsonNode root = objectMapper.readTree(body);
                if (root.hasNonNull("code")) code = root.get("code").asText();
                if (root.hasNonNull("message")) message = root.get("message").asText();
            } catch (IOException ignored) {
                message = body;
            }
        }
        return new NotificationClientException(code, status, message);
    }
}
