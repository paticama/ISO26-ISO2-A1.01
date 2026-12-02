package com.sescam.radiodiagnostics.client.admissions;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sescam.radiodiagnostics.common.admissions.WaitlistEntryDTO;
import com.sescam.radiodiagnostics.common.admissions.WaitlistSnapshotDTO;
import com.sescam.radiodiagnostics.common.orders.PriorityLevel;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.client.ClientHttpResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.function.Supplier;

/**
 * REST client of the UC-AAD-03 waitlist API (/api/v1/waitlist in sescam-server-app).
 * It sends the actor in the X-Actor-Id / X-Actor-Role headers and turns server errors into
 * {@link WaitlistClientException} with the server error code.
 */
@Component
public class WaitlistApiClient {

    static final String WAITLIST_PATH = "/api/v1/waitlist";

    private final RestClient restClient;
    private final ObjectMapper objectMapper;

    public WaitlistApiClient(RestClient.Builder builder, ObjectMapper objectMapper,
                             @Value("${sescam.server.base-url}") String baseUrl) {
        this.restClient = builder.baseUrl(baseUrl).build();
        this.objectMapper = objectMapper;
    }

    /** Step 2: asks the server to receive the new pending requests (POST, the server GET never changes data). */
    public int receivePendingRequests(String actorId, String actorRole) {
        IntakeResult result = call(() -> restClient.post()
                .uri(WAITLIST_PATH + "/intake")
                .header("X-Actor-Id", nullToEmpty(actorId))
                .header("X-Actor-Role", nullToEmpty(actorRole))
                .retrieve()
                .onStatus(HttpStatusCode::isError, (req, res) -> { throw toException(res); })
                .body(IntakeResult.class));
        return result == null ? 0 : result.added();
    }

    /** Steps 1 and 3 (read-only): active entries in queue order and the requests that could not enter (A1). */
    public WaitlistSnapshotDTO getWaitlist(String modality, String actorId, String actorRole) {
        return call(() -> restClient.get()
                .uri(uriBuilder -> {
                    var builder = uriBuilder.path(WAITLIST_PATH);
                    if (modality != null && !modality.isBlank()) builder.queryParam("modality", modality.trim());
                    return builder.build();
                })
                .header("X-Actor-Id", nullToEmpty(actorId))
                .header("X-Actor-Role", nullToEmpty(actorRole))
                .retrieve()
                .onStatus(HttpStatusCode::isError, (req, res) -> { throw toException(res); })
                .body(WaitlistSnapshotDTO.class));
    }

    /** Step 4: confirm a WAITING entry. */
    public WaitlistEntryDTO confirm(String entryId, long expectedVersion, String actorId, String actorRole) {
        return post(entryId, "/confirm", new VersionPayload(expectedVersion), actorId, actorRole);
    }

    /** A3: priority correction with a reason. */
    public WaitlistEntryDTO correctPriority(String entryId, PriorityCorrectionPayload payload,
                                            String actorId, String actorRole) {
        return post(entryId, "/priority-corrections", payload, actorId, actorRole);
    }

    /** Removal with a reason. */
    public WaitlistEntryDTO remove(String entryId, RemovalPayload payload, String actorId, String actorRole) {
        return post(entryId, "/remove", payload, actorId, actorRole);
    }

    /** Steps 6-7: transfer a CONFIRMED entry to booking (UC-AAD-05). */
    public WaitlistEntryDTO transferToBooking(String entryId, long expectedVersion, String actorId, String actorRole) {
        return post(entryId, "/transfer-to-booking", new VersionPayload(expectedVersion), actorId, actorRole);
    }

    /** JSON answer of the intake: how many new entries were added. */
    public record IntakeResult(int added) { }

    /** JSON body of confirm and transfer. */
    public record VersionPayload(long expectedVersion) { }

    /** JSON body of a priority correction (A3). */
    public record PriorityCorrectionPayload(PriorityLevel newPriority, long expectedVersion, String reason) { }

    /** JSON body of a removal. */
    public record RemovalPayload(long expectedVersion, String reason) { }

    private WaitlistEntryDTO post(String entryId, String action, Object payload, String actorId, String actorRole) {
        return call(() -> restClient.post()
                .uri(WAITLIST_PATH + "/{entryId}" + action, entryId)
                .header("X-Actor-Id", nullToEmpty(actorId))
                .header("X-Actor-Role", nullToEmpty(actorRole))
                .contentType(MediaType.APPLICATION_JSON)
                .body(payload)
                .retrieve()
                .onStatus(HttpStatusCode::isError, (req, res) -> { throw toException(res); })
                .body(WaitlistEntryDTO.class));
    }

    /** Same connection-error handling as BookingApiClient. */
    private static <T> T call(Supplier<T> supplier) {
        try {
            return supplier.get();
        } catch (WaitlistClientException ex) {
            throw ex;
        } catch (ResourceAccessException ex) {
            throw new WaitlistClientException("SERVER_UNAVAILABLE", 503, "Admissions server is unreachable.");
        } catch (RestClientException ex) {
            throw new WaitlistClientException("CLIENT_ERROR", 502, "Unexpected response from admissions server.");
        }
    }

    /** Reads {code, message} from the error body written by WaitlistExceptionHandler. */
    private WaitlistClientException toException(ClientHttpResponse res) throws IOException {
        int status = res.getStatusCode().value();
        String body = new String(res.getBody().readAllBytes(), StandardCharsets.UTF_8);
        String code = "WAITLIST_ERROR";
        String message = "Request failed with status " + status;
        if (!body.isBlank()) {
            try {
                JsonNode root = objectMapper.readTree(body);
                if (root.hasNonNull("code")) code = root.get("code").asText();
                if (root.hasNonNull("message")) message = root.get("message").asText();
            } catch (IOException ignored) {
                // Keep the defaults when the server does not answer with JSON.
            }
        }
        return new WaitlistClientException(code, status, message);
    }

    private static String nullToEmpty(String value) {
        return value == null ? "" : value;
    }
}
