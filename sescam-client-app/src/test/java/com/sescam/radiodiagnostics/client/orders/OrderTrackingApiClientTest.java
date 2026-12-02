package com.sescam.radiodiagnostics.client.orders;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.sescam.radiodiagnostics.common.catalogue.ModalityType;
import com.sescam.radiodiagnostics.common.orders.ExecutionScheduleDTO;
import com.sescam.radiodiagnostics.common.orders.ExecutionScheduleQueryDTO;
import com.sescam.radiodiagnostics.common.orders.OrderFilterDTO;
import com.sescam.radiodiagnostics.common.orders.OrderResponseDTO;
import com.sescam.radiodiagnostics.common.orders.OrderStatus;
import com.sescam.radiodiagnostics.common.orders.OrderTrackingDTO;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.converter.json.MappingJackson2HttpMessageConverter;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withException;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class OrderTrackingApiClientTest {

    private static final String BASE = "http://server";

    static final String ORDER_JSON = """
            {"orderId":"ORD-1","orderNumber":"PHY-2026-AB12CD34","patientId":"PAT-1","examTypeCode":"MR-BRAIN",
             "examTypeName":"Brain MRI","modality":"MRI","clinicalIndication":"i","clinicalJustification":"j",
             "priority":"ROUTINE","status":"SCHEDULED","requiresContrast":false,"consent":null,
             "overrideApproved":false,"overrideJustification":null,"orderedBy":"dr-1",
             "orderedAt":"2026-11-25T10:15:30Z","version":3}
            """;

    static final String TRACKING_JSON = """
            {"order":%s,
             "appointment":{"bookingId":"BK-1","slotId":"SLOT-1","scheduledStart":"2026-12-10T08:30:00"},
             "history":[{"at":"2026-11-25T10:15:30Z","event":"CREATED","fromStatus":null,
                         "toStatus":"PENDING_SCHEDULING","actorId":"dr-1","detail":null}],
             "modifiable":true}
            """.formatted(ORDER_JSON);

    private MockRestServiceServer server;
    private OrderTrackingApiClient client;

    @BeforeEach
    void setUp() {
        ObjectMapper mapper = new ObjectMapper().registerModule(new JavaTimeModule());
        RestClient.Builder builder = RestClient.builder()
                .messageConverters(c -> c.add(0, new MappingJackson2HttpMessageConverter(mapper)));
        server = MockRestServiceServer.bindTo(builder).build();
        client = new OrderTrackingApiClient(builder, mapper, BASE);
    }

    @Test
    void listSendsOnlyTheFiltersThatAreSet() {
        server.expect(requestTo(BASE + "/api/v1/orders?status=SCHEDULED&from=2026-11-01&patientId=PAT-1&modality=MRI"))
                .andExpect(method(HttpMethod.GET)).andExpect(header("X-Actor-Id", "dr-1"))
                .andRespond(withSuccess("[" + ORDER_JSON + "]", MediaType.APPLICATION_JSON));

        List<OrderResponseDTO> orders = client.listOrders(new OrderFilterDTO(OrderStatus.SCHEDULED,
                LocalDate.of(2026, 11, 1), null, " PAT-1 ", ModalityType.MRI, null), "dr-1", "PHYSICIAN");

        assertThat(orders).singleElement().satisfies(o -> assertThat(o.version()).isEqualTo(3));
        server.verify();
    }

    @Test
    void listWithoutFiltersAndActor() {
        server.expect(requestTo(BASE + "/api/v1/orders")).andExpect(header("X-Actor-Id", ""))
                .andRespond(withSuccess("[]", MediaType.APPLICATION_JSON));

        assertThat(client.listOrders(null, null, null)).isEmpty();
        server.verify();
    }

    @Test
    void trackingReadsHistoryAndAppointment() {
        server.expect(requestTo(BASE + "/api/v1/orders/ORD-1")).andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess(TRACKING_JSON, MediaType.APPLICATION_JSON));

        OrderTrackingDTO tracking = client.getTracking("ORD-1", "dr-1", "PHYSICIAN");

        assertThat(tracking.modifiable()).isTrue();
        assertThat(tracking.appointment().scheduledStart()).isEqualTo(LocalDateTime.of(2026, 12, 10, 8, 30));
        assertThat(tracking.history()).singleElement().satisfies(h -> assertThat(h.event()).isEqualTo("CREATED"));
        server.verify();
    }

    @Test
    void updateSendsAPatchWithTheVersion() {
        server.expect(requestTo(BASE + "/api/v1/orders/ORD-1")).andExpect(method(HttpMethod.PATCH))
                .andExpect(header("X-Actor-Role", "PHYSICIAN"))
                .andExpect(jsonPath("$.expectedVersion").value(3))
                .andExpect(jsonPath("$.priority").value("STAT_URGENT"))
                .andExpect(jsonPath("$.reason").value("worse"))
                .andRespond(withSuccess(TRACKING_JSON, MediaType.APPLICATION_JSON));

        client.updateOrder("ORD-1", new OrderTrackingApiClient.UpdatePayload(3, "STAT_URGENT", null, null, "worse"),
                "dr-1", "PHYSICIAN");
        server.verify();
    }

    @Test
    void cancelPostsTheRationale() {
        server.expect(requestTo(BASE + "/api/v1/orders/ORD-1/cancel")).andExpect(method(HttpMethod.POST))
                .andExpect(jsonPath("$.expectedVersion").value(3)).andExpect(jsonPath("$.reason").value("not needed"))
                .andRespond(withSuccess(TRACKING_JSON, MediaType.APPLICATION_JSON));

        client.cancelOrder("ORD-1", new OrderTrackingApiClient.CancelPayload(3, "not needed"), "dr-1", "PHYSICIAN");
        server.verify();
    }

    @Test
    void schedulesSendTheRange() {
        server.expect(requestTo(BASE + "/api/v1/orders/execution-schedules?from=2026-12-01&to=2026-12-07&modality=MRI"))
                .andRespond(withSuccess("""
                        [{"date":"2026-12-01","scheduleId":"SCH-1","resourceId":"ROOM-MR-1","locationId":"LOC-1",
                          "modality":"MRI","start":"2026-12-01T08:00:00","end":"2026-12-01T10:00:00","status":"OPEN",
                          "totalCapacity":8,"bookedCount":3,"freeCapacity":5}]
                        """, MediaType.APPLICATION_JSON));

        List<ExecutionScheduleDTO> schedules = client.listExecutionSchedules(new ExecutionScheduleQueryDTO(
                LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 7), "MRI", null), "dr-1", "PHYSICIAN");

        assertThat(schedules).singleElement().satisfies(s -> assertThat(s.freeCapacity()).isEqualTo(5));
        server.verify();
    }

    @Test
    void conflictsAreTranslatedByTheirErrorCode() {
        expectConflict("ORDER_NOT_MODIFIABLE", OrderTrackingClientException.Kind.NOT_MODIFIABLE, true, false);
        expectConflict("CONCURRENT_MODIFICATION", OrderTrackingClientException.Kind.CONCURRENT_MODIFICATION, true,
                false);
        expectConflict("APPOINTMENT_NOT_RELEASED", OrderTrackingClientException.Kind.APPOINTMENT_NOT_RELEASED, false,
                true);
        expectConflict("SCHEDULES_UNAVAILABLE", OrderTrackingClientException.Kind.SCHEDULES_UNAVAILABLE, false, true);
        expectConflict("SOMETHING_ELSE", OrderTrackingClientException.Kind.FAILED, false, true);
    }

    private void expectConflict(String error, OrderTrackingClientException.Kind kind, boolean reload, boolean retry) {
        server.reset();
        server.expect(requestTo(BASE + "/api/v1/orders/ORD-1/cancel"))
                .andRespond(withStatus(HttpStatus.CONFLICT).contentType(MediaType.APPLICATION_JSON)
                        .body("{\"error\":\"" + error + "\",\"message\":\"Refused.\"}"));
        assertThatThrownBy(() -> client.cancelOrder("ORD-1", new OrderTrackingApiClient.CancelPayload(1, "r"),
                "dr-1", "PHYSICIAN"))
                .isInstanceOfSatisfying(OrderTrackingClientException.class, ex -> {
                    assertThat(ex.getKind()).isEqualTo(kind);
                    assertThat(ex.getMessage()).isEqualTo("Refused.");
                    assertThat(ex.needsReload()).isEqualTo(reload);
                    assertThat(ex.canRetry()).isEqualTo(retry);
                });
    }

    @Test
    void invalidDataCarriesTheFieldsAndOtherErrorsUseDefaultMessages() {
        server.expect(requestTo(BASE + "/api/v1/orders/ORD-1"))
                .andRespond(withStatus(HttpStatus.BAD_REQUEST).contentType(MediaType.APPLICATION_JSON)
                        .body("{\"error\":\"INVALID_DATA\",\"message\":\"Missing.\",\"invalidFields\":[\"reason\"]}"));
        assertThatThrownBy(() -> client.updateOrder("ORD-1",
                new OrderTrackingApiClient.UpdatePayload(1, null, null, null, ""), "dr-1", "PHYSICIAN"))
                .isInstanceOfSatisfying(OrderTrackingClientException.class, ex -> {
                    assertThat(ex.getKind()).isEqualTo(OrderTrackingClientException.Kind.INVALID_DATA);
                    assertThat(ex.getInvalidFields()).containsExactly("reason");
                });

        server.reset();
        server.expect(requestTo(BASE + "/api/v1/orders/ORD-9")).andRespond(withStatus(HttpStatus.NOT_FOUND));
        assertThatThrownBy(() -> client.getTracking("ORD-9", "dr-1", "PHYSICIAN"))
                .isInstanceOfSatisfying(OrderTrackingClientException.class, ex -> {
                    assertThat(ex.getKind()).isEqualTo(OrderTrackingClientException.Kind.NOT_FOUND);
                    assertThat(ex.getMessage()).contains("not prescribed by you");
                    assertThat(ex.getInvalidFields()).isEmpty();
                });

        server.reset();
        server.expect(requestTo(BASE + "/api/v1/orders")).andRespond(withStatus(HttpStatus.FORBIDDEN).body("nope"));
        assertThatThrownBy(() -> client.listOrders(OrderFilterDTO.none(), "adm-1", "ADMISSIONS_STAFF"))
                .isInstanceOfSatisfying(OrderTrackingClientException.class, ex -> {
                    assertThat(ex.getKind()).isEqualTo(OrderTrackingClientException.Kind.FORBIDDEN);
                    assertThat(ex.getMessage()).contains("Only physicians");
                });

        server.reset();
        server.expect(requestTo(BASE + "/api/v1/orders/ORD-1/cancel")).andRespond(withStatus(HttpStatus.CONFLICT));
        assertThatThrownBy(() -> client.cancelOrder("ORD-1", new OrderTrackingApiClient.CancelPayload(1, "r"),
                "dr-1", "PHYSICIAN"))
                .isInstanceOfSatisfying(OrderTrackingClientException.class,
                        ex -> assertThat(ex.getKind()).isEqualTo(OrderTrackingClientException.Kind.FAILED));

        server.reset();
        server.expect(requestTo(BASE + "/api/v1/orders/ORD-1")).andRespond(withStatus(HttpStatus.INTERNAL_SERVER_ERROR));
        assertThatThrownBy(() -> client.getTracking("ORD-1", "dr-1", "PHYSICIAN"))
                .isInstanceOfSatisfying(OrderTrackingClientException.class, ex -> {
                    assertThat(ex.getKind()).isEqualTo(OrderTrackingClientException.Kind.FAILED);
                    assertThat(ex.canRetry()).isTrue();
                });
    }

    @Test
    void defaultMessagesForConflictsWithoutABody() {
        for (String error : List.of("ORDER_NOT_MODIFIABLE", "CONCURRENT_MODIFICATION", "APPOINTMENT_NOT_RELEASED",
                "SCHEDULES_UNAVAILABLE")) {
            server.reset();
            server.expect(requestTo(BASE + "/api/v1/orders/ORD-1/cancel"))
                    .andRespond(withStatus(HttpStatus.CONFLICT).contentType(MediaType.APPLICATION_JSON)
                            .body("{\"error\":\"" + error + "\"}"));
            assertThatThrownBy(() -> client.cancelOrder("ORD-1", new OrderTrackingApiClient.CancelPayload(1, "r"),
                    "dr-1", "PHYSICIAN")).hasMessageNotContaining("null").message().isNotBlank();
        }
        server.reset();
        server.expect(requestTo(BASE + "/api/v1/orders/ORD-1")).andRespond(withStatus(HttpStatus.BAD_REQUEST));
        assertThatThrownBy(() -> client.getTracking("ORD-1", "dr-1", "PHYSICIAN")).hasMessageContaining("not valid");
    }

    @Test
    void unreachableServerSaysNothingChanged() {
        server.expect(requestTo(BASE + "/api/v1/orders/ORD-1/cancel"))
                .andRespond(withException(new java.net.ConnectException("refused")));

        assertThatThrownBy(() -> client.cancelOrder("ORD-1", new OrderTrackingApiClient.CancelPayload(1, "r"),
                "dr-1", "PHYSICIAN"))
                .isInstanceOfSatisfying(OrderTrackingClientException.class, ex -> {
                    assertThat(ex.getKind()).isEqualTo(OrderTrackingClientException.Kind.SERVER_UNREACHABLE);
                    assertThat(ex.getMessage()).contains("Nothing has been changed");
                    assertThat(ex.canRetry()).isTrue();
                    assertThat(ex).hasCauseInstanceOf(ResourceAccessException.class);
                });
    }
}
