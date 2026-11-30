package com.sescam.radiodiagnostics.client.admissions;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sescam.radiodiagnostics.common.admissions.BookingStatus;
import com.sescam.radiodiagnostics.common.admissions.WorklistItemDTO;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;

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
    void fetchesDateScopedWorklistUsingSharedDtoAndActorHeaders() throws Exception {
        LocalDate date = LocalDate.of(2026, 12, 1);
        WorklistItemDTO item = new WorklistItemDTO("WL-1", "BKG-1", "ORD-1", "PAT-1", "CT-1", "CT",
                date.atTime(9, 0), date.atTime(9, 30), BookingStatus.BOOKED);
        server.expect(requestTo("http://localhost:8080/api/v1/bookings/worklist?date=2026-12-01"))
                .andExpect(method(org.springframework.http.HttpMethod.GET))
                .andExpect(header("X-Actor-Id", "staff-1"))
                .andExpect(header("X-Actor-Role", "MEDICAL_STAFF"))
                .andRespond(withSuccess(mapper.writeValueAsString(List.of(item)), MediaType.APPLICATION_JSON));

        List<WorklistItemDTO> result = client.listWorklist(date, "staff-1", "MEDICAL_STAFF");

        assertEquals(List.of(item), result);
        server.verify();
    }
}
