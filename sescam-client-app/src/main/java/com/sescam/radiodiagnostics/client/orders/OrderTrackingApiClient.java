package com.sescam.radiodiagnostics.client.orders;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sescam.radiodiagnostics.common.orders.ExecutionScheduleDTO;
import com.sescam.radiodiagnostics.common.orders.ExecutionScheduleQueryDTO;
import com.sescam.radiodiagnostics.common.orders.OrderFilterDTO;
import com.sescam.radiodiagnostics.common.orders.OrderResponseDTO;
import com.sescam.radiodiagnostics.common.orders.OrderTrackingDTO;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.client.ClientHttpResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.util.UriBuilder;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/**
 * REST client of the UC-PHY-03 server API ({@code /api/v1/orders}): the physician's orders, their tracking, the
 * modification and cancellation of pending orders (3a) and the execution schedules. Uses the DTOs of sescam-common.
 */
@Component
public class OrderTrackingApiClient {

    static final String ORDERS_PATH = "/api/v1/orders";

    private final RestClient restClient;
    private final ObjectMapper objectMapper;

    public OrderTrackingApiClient(RestClient.Builder builder, ObjectMapper objectMapper,
                                  @Value("${sescam.server.base-url}") String baseUrl) {
        this.restClient = builder.baseUrl(baseUrl).build();
        this.objectMapper = objectMapper;
    }

    /** Steps 1-3: the orders of the physician, filtered on the server. */
    public List<OrderResponseDTO> listOrders(OrderFilterDTO filter, String actorId, String actorRole) {
        OrderFilterDTO f = filter == null ? OrderFilterDTO.none() : filter;
        return call(() -> restClient.get()
                .uri(b -> {
                    b.path(ORDERS_PATH);
                    param(b, "status", f.status());
                    param(b, "from", f.from());
                    param(b, "to", f.to());
                    param(b, "patientId", f.patientId());
                    param(b, "modality", f.modality());
                    param(b, "priority", f.priority());
                    return b.build();
                })
                .header("X-Actor-Id", nullToEmpty(actorId))
                .header("X-Actor-Role", nullToEmpty(actorRole))
                .retrieve()
                .onStatus(HttpStatusCode::isError, (req, res) -> {
                    throw toException(res);
                })
                .body(new ParameterizedTypeReference<List<OrderResponseDTO>>() { }));
    }

    /** Step 3: one order with its history and assigned appointment. */
    public OrderTrackingDTO getTracking(String orderId, String actorId, String actorRole) {
        return call(() -> restClient.get()
                .uri(ORDERS_PATH + "/{orderId}", orderId)
                .header("X-Actor-Id", nullToEmpty(actorId))
                .header("X-Actor-Role", nullToEmpty(actorRole))
                .retrieve()
                .onStatus(HttpStatusCode::isError, (req, res) -> {
                    throw toException(res);
                })
                .body(OrderTrackingDTO.class));
    }

    /** 3a: modifies the priority or the clinical details of a pending order. */
    public OrderTrackingDTO updateOrder(String orderId, UpdatePayload payload, String actorId, String actorRole) {
        return call(() -> restClient.patch()
                .uri(ORDERS_PATH + "/{orderId}", orderId)
                .header("X-Actor-Id", nullToEmpty(actorId))
                .header("X-Actor-Role", nullToEmpty(actorRole))
                .contentType(MediaType.APPLICATION_JSON)
                .body(payload)
                .retrieve()
                .onStatus(HttpStatusCode::isError, (req, res) -> {
                    throw toException(res);
                })
                .body(OrderTrackingDTO.class));
    }

    /** 3a: cancels a pending order with its rationale; the server releases the appointment in admissions. */
    public OrderTrackingDTO cancelOrder(String orderId, CancelPayload payload, String actorId, String actorRole) {
        return call(() -> restClient.post()
                .uri(ORDERS_PATH + "/{orderId}/cancel", orderId)
                .header("X-Actor-Id", nullToEmpty(actorId))
                .header("X-Actor-Role", nullToEmpty(actorRole))
                .contentType(MediaType.APPLICATION_JSON)
                .body(payload)
                .retrieve()
                .onStatus(HttpStatusCode::isError, (req, res) -> {
                    throw toException(res);
                })
                .body(OrderTrackingDTO.class));
    }

    /** Steps 4-5: availability of the examination rooms per day. */
    public List<ExecutionScheduleDTO> listExecutionSchedules(ExecutionScheduleQueryDTO query, String actorId,
                                                             String actorRole) {
        return call(() -> restClient.get()
                .uri(b -> {
                    b.path(ORDERS_PATH + "/execution-schedules");
                    param(b, "from", query.from());
                    param(b, "to", query.to());
                    param(b, "modality", query.modality());
                    param(b, "locationId", query.locationId());
                    return b.build();
                })
                .header("X-Actor-Id", nullToEmpty(actorId))
                .header("X-Actor-Role", nullToEmpty(actorRole))
                .retrieve()
                .onStatus(HttpStatusCode::isError, (req, res) -> {
                    throw toException(res);
                })
                .body(new ParameterizedTypeReference<List<ExecutionScheduleDTO>>() { }));
    }

    /** Body of the modification; the actor travels in the headers. Null fields are left unchanged. */
    public record UpdatePayload(long expectedVersion, String priority, String clinicalIndication,
                                String clinicalJustification, String reason) {
    }

    /** Body of the cancellation; the actor travels in the headers. */
    public record CancelPayload(long expectedVersion, String reason) {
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
            throw new OrderTrackingClientException(OrderTrackingClientException.Kind.SERVER_UNREACHABLE,
                    "The server cannot be reached. Nothing has been changed. Please retry in a moment.",
                    List.of(), ex);
        }
    }

    OrderTrackingClientException toException(ClientHttpResponse response) throws IOException {
        int status = response.getStatusCode().value();
        JsonNode body = readBody(response);
        String error = text(body, "error");
        String message = text(body, "message");
        OrderTrackingClientException.Kind kind = switch (status) {
            case 401, 403 -> OrderTrackingClientException.Kind.FORBIDDEN;
            case 400 -> OrderTrackingClientException.Kind.INVALID_DATA;
            case 404 -> OrderTrackingClientException.Kind.NOT_FOUND;
            case 409 -> conflict(error);
            default -> OrderTrackingClientException.Kind.FAILED;
        };
        if (message == null) {
            message = switch (kind) {
                case FORBIDDEN -> "Only physicians can manage diagnostic orders.";
                case INVALID_DATA -> "The request is not valid. Check the highlighted fields.";
                case NOT_FOUND -> "The order does not exist or was not prescribed by you.";
                case NOT_MODIFIABLE -> "The order has already been executed, reported or cancelled.";
                case CONCURRENT_MODIFICATION -> "The order changed since you opened it. Reload it and try again.";
                case APPOINTMENT_NOT_RELEASED -> "Admissions could not release the appointment. "
                        + "The order is not cancelled.";
                case SCHEDULES_UNAVAILABLE -> "The execution schedules are not available right now.";
                default -> "The request could not be completed. Please retry.";
            };
        }
        List<String> invalidFields = kind == OrderTrackingClientException.Kind.INVALID_DATA
                ? strings(body, "invalidFields") : List.of();
        return new OrderTrackingClientException(kind, message, invalidFields, null);
    }

    private static OrderTrackingClientException.Kind conflict(String error) {
        if (error == null) {
            return OrderTrackingClientException.Kind.FAILED;
        }
        return switch (error) {
            case "ORDER_NOT_MODIFIABLE" -> OrderTrackingClientException.Kind.NOT_MODIFIABLE;
            case "CONCURRENT_MODIFICATION" -> OrderTrackingClientException.Kind.CONCURRENT_MODIFICATION;
            case "APPOINTMENT_NOT_RELEASED" -> OrderTrackingClientException.Kind.APPOINTMENT_NOT_RELEASED;
            case "SCHEDULES_UNAVAILABLE" -> OrderTrackingClientException.Kind.SCHEDULES_UNAVAILABLE;
            default -> OrderTrackingClientException.Kind.FAILED;
        };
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
