package com.sescam.radiodiagnostics.client.admissions;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sescam.radiodiagnostics.common.admissions.BookingStatus;
import com.sescam.radiodiagnostics.common.admissions.WorklistItemDTO;
import com.sescam.radiodiagnostics.common.admissions.WorklistStatus;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class WorklistApiClientTest {

    private MockRestServiceServer server;
    private BookingApiClient client;
    private ObjectMapper mapper;

    @BeforeEach
    void setUp() {
        mapper = new ObjectMapper().findAndRegisterModules();
        RestClient.Builder builder = RestClient.builder();
        server = MockRestServiceServer.bindTo(builder).build();
        client = new BookingApiClient(builder, mapper, "http://localhost:8080");
    }

    @Test
    void fetchesDedicatedDateScopedWorklistEndpointWithWorklistStatusAndActorHeaders() throws Exception {
        LocalDate date = LocalDate.of(2026, 12, 1);
        WorklistItemDTO item = new WorklistItemDTO("WL-1", "BKG-1", "ORD-1", "PAT-1", "CT-1", "CT",
                date.atTime(9, 0), date.atTime(9, 30), BookingStatus.BOOKED,
                WorklistStatus.SCHEDULED, 1L, List.of());
        server.expect(requestTo("http://localhost:8080/api/v1/worklist?date=2026-12-01&resourceId=CT-1&modality=CT&status=SCHEDULED"))
                .andExpect(method(HttpMethod.GET))
                .andExpect(header("X-Actor-Id", "staff-1"))
                .andExpect(header("X-Actor-Role", "MEDICAL_STAFF"))
                .andRespond(withSuccess(mapper.writeValueAsString(List.of(item)), MediaType.APPLICATION_JSON));

        List<WorklistItemDTO> result = client.listWorklist(date, "CT-1", "CT", WorklistStatus.SCHEDULED,
                "staff-1", "MEDICAL_STAFF");

        assertEquals(List.of(item), result);
        server.verify();
    }

    @Test
    void updatesOperationalStatusThroughDedicatedApiWithOptimisticVersion() throws Exception {
        WorklistItemDTO updated = new WorklistItemDTO("WL-1", "BKG-1", "ORD-1", "PAT-1", "CT-1", "CT",
                LocalDate.of(2026, 12, 1).atTime(9, 0), LocalDate.of(2026, 12, 1).atTime(9, 30),
                BookingStatus.BOOKED, WorklistStatus.ARRIVED, 2L, List.of());
        server.expect(requestTo("http://localhost:8080/api/v1/worklist/BKG-1/status"))
                .andExpect(method(HttpMethod.PUT))
                .andExpect(header("X-Actor-Id", "adm-1"))
                .andExpect(header("X-Actor-Role", "ADMISSIONS_STAFF"))
                .andExpect(content().json("{\"status\":\"ARRIVED\",\"expectedVersion\":1,\"reason\":\"Patient present\"}"))
                .andRespond(withSuccess(mapper.writeValueAsString(updated), MediaType.APPLICATION_JSON));

        assertEquals(WorklistStatus.ARRIVED, client.updateWorklistStatus("BKG-1", WorklistStatus.ARRIVED,
                1L, "Patient present", "adm-1", "ADMISSIONS_STAFF").operationalStatus());
        server.verify();
    }
}
