package com.sescam.radiodiagnostics.client.admissions;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sescam.radiodiagnostics.common.admissions.WaitlistEntryDTO;
import com.sescam.radiodiagnostics.common.admissions.WaitlistSnapshotDTO;
import com.sescam.radiodiagnostics.common.admissions.WaitlistStatus;
import com.sescam.radiodiagnostics.common.orders.PriorityLevel;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.io.IOException;
import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withException;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class WaitlistApiClientTest {

    private static final String BASE = "http://localhost:8080/api/v1/waitlist";

    private MockRestServiceServer server;
    private WaitlistApiClient client;
    private ObjectMapper mapper;

    @BeforeEach
    void setUp() {
        mapper = new ObjectMapper().findAndRegisterModules();
        RestClient.Builder builder = RestClient.builder();
        server = MockRestServiceServer.bindTo(builder).build();
        client = new WaitlistApiClient(builder, mapper, "http://localhost:8080");
    }

    private static WaitlistEntryDTO entry(WaitlistStatus status) {
        return new WaitlistEntryDTO("WAIT-ORD-1", "ORD-1", "PAT-1", "CT-HEAD", "Head CT", "CT",
                PriorityLevel.ROUTINE, PriorityLevel.ROUTINE, Instant.parse("2026-11-20T09:00:00Z"),
                status, 1, 2L, List.of());
    }

    @Test
    void getsTheWaitlistWithModalityAndActorHeaders() throws Exception {
        WaitlistSnapshotDTO snapshot = new WaitlistSnapshotDTO(List.of(entry(WaitlistStatus.WAITING)), List.of());
        server.expect(requestTo(BASE + "?modality=CT"))
                .andExpect(method(HttpMethod.GET))
                .andExpect(header("X-Actor-Id", "adm-1"))
                .andExpect(header("X-Actor-Role", "ADMISSIONS_STAFF"))
                .andRespond(withSuccess(mapper.writeValueAsString(snapshot), MediaType.APPLICATION_JSON));

        assertEquals(snapshot, client.getWaitlist(" CT ", "adm-1", "ADMISSIONS_STAFF"));
        server.verify();
    }

    @Test
    void intakeIsAPostToTheIntakeEndpoint() {
        server.expect(requestTo(BASE + "/intake")).andExpect(method(HttpMethod.POST))
                .andExpect(header("X-Actor-Id", "adm-1"))
                .andRespond(withSuccess("{\"added\":2}", MediaType.APPLICATION_JSON));
        server.expect(requestTo(BASE + "/intake")).andRespond(withSuccess());

        assertEquals(2, client.receivePendingRequests("adm-1", "ADMISSIONS_STAFF"));
        assertEquals(0, client.receivePendingRequests("adm-1", "ADMISSIONS_STAFF"));
        server.verify();
    }

    @Test
    void getsTheWholeWaitlistWithoutModality() throws Exception {
        server.expect(requestTo(BASE)).andExpect(header("X-Actor-Id", ""))
                .andRespond(withSuccess(mapper.writeValueAsString(new WaitlistSnapshotDTO(List.of(), List.of())),
                        MediaType.APPLICATION_JSON));

        assertEquals(0, client.getWaitlist(null, null, "ADMISSIONS_STAFF").entries().size());
        server.verify();
    }

    @Test
    void postsEachActionToItsEndpointWithItsBody() throws Exception {
        String body = mapper.writeValueAsString(entry(WaitlistStatus.CONFIRMED));
        server.expect(requestTo(BASE + "/WAIT-ORD-1/confirm")).andExpect(method(HttpMethod.POST))
                .andExpect(content().json("{\"expectedVersion\":1}"))
                .andRespond(withSuccess(body, MediaType.APPLICATION_JSON));
        server.expect(requestTo(BASE + "/WAIT-ORD-1/priority-corrections"))
                .andExpect(content().json("{\"newPriority\":\"STAT_URGENT\",\"expectedVersion\":2,\"reason\":\"worse\"}"))
                .andRespond(withSuccess(body, MediaType.APPLICATION_JSON));
        server.expect(requestTo(BASE + "/WAIT-ORD-1/remove"))
                .andExpect(content().json("{\"expectedVersion\":3,\"reason\":\"moved\"}"))
                .andRespond(withSuccess(body, MediaType.APPLICATION_JSON));
        server.expect(requestTo(BASE + "/WAIT-ORD-1/transfer-to-booking"))
                .andExpect(content().json("{\"expectedVersion\":4}"))
                .andRespond(withSuccess(body, MediaType.APPLICATION_JSON));

        client.confirm("WAIT-ORD-1", 1L, "adm-1", "ADMISSIONS_STAFF");
        client.correctPriority("WAIT-ORD-1", new WaitlistApiClient.PriorityCorrectionPayload(
                PriorityLevel.STAT_URGENT, 2L, "worse"), "adm-1", "ADMISSIONS_STAFF");
        client.remove("WAIT-ORD-1", new WaitlistApiClient.RemovalPayload(3L, "moved"), "adm-1", "ADMISSIONS_STAFF");
        client.transferToBooking("WAIT-ORD-1", 4L, "adm-1", "ADMISSIONS_STAFF");
        server.verify();
    }

    @Test
    void serverErrorBecomesClientExceptionWithItsCode() {
        server.expect(requestTo(BASE + "/WAIT-ORD-1/transfer-to-booking"))
                .andRespond(withStatus(HttpStatus.CONFLICT).contentType(MediaType.APPLICATION_JSON)
                        .body("{\"code\":\"CAPACITY_UNAVAILABLE\",\"message\":\"No capacity\"}"));

        WaitlistClientException ex = assertThrows(WaitlistClientException.class,
                () -> client.transferToBooking("WAIT-ORD-1", 2L, "adm-1", "ADMISSIONS_STAFF"));

        assertEquals("CAPACITY_UNAVAILABLE", ex.getCode());
        assertEquals(409, ex.getStatusCode());
        assertEquals("No capacity", ex.getMessage());
    }

    @Test
    void nonJsonErrorKeepsDefaultCode() {
        server.expect(requestTo(BASE)).andRespond(withStatus(HttpStatus.FORBIDDEN).body("denied"));

        WaitlistClientException ex = assertThrows(WaitlistClientException.class,
                () -> client.getWaitlist(null, "phy-1", "PHYSICIAN"));

        assertEquals("WAITLIST_ERROR", ex.getCode());
        assertEquals(403, ex.getStatusCode());
    }

    @Test
    void unreachableServerIsReportedAsServerUnavailable() {
        server.expect(requestTo(BASE)).andRespond(withException(new IOException("connection refused")));

        WaitlistClientException ex = assertThrows(WaitlistClientException.class,
                () -> client.getWaitlist(null, "adm-1", "ADMISSIONS_STAFF"));

        assertEquals("SERVER_UNAVAILABLE", ex.getCode());
        assertEquals(503, ex.getStatusCode());
    }

    @Test
    void unreadableResponseIsReportedAsClientError() {
        server.expect(requestTo(BASE)).andRespond(withSuccess("not json", MediaType.APPLICATION_JSON));

        WaitlistClientException ex = assertThrows(WaitlistClientException.class,
                () -> client.getWaitlist(null, "adm-1", "ADMISSIONS_STAFF"));

        assertEquals("CLIENT_ERROR", ex.getCode());
    }
}
