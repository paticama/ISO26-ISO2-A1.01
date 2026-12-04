package com.sescam.radiodiagnostics.server.orders;

import com.jayway.jsonpath.JsonPath;
import com.sescam.radiodiagnostics.common.admissions.BookingConflictException;
import com.sescam.radiodiagnostics.common.admissions.BookingDTO;
import com.sescam.radiodiagnostics.common.admissions.BookingService;
import com.sescam.radiodiagnostics.common.admissions.CancelBookingRequestDTO;
import com.sescam.radiodiagnostics.common.orders.OrderStatusSync;
import com.sescam.radiodiagnostics.common.orders.PatientSafetyGateway;
import com.sescam.radiodiagnostics.common.schedules.OpenScheduleRequestDTO;
import com.sescam.radiodiagnostics.common.schedules.ScheduleService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@DirtiesContext(classMode = DirtiesContext.ClassMode.BEFORE_EACH_TEST_METHOD)
class OrderTrackingRestControllerTest {

    private static final String DOCTOR = "dr-1";
    private static final String ROLE = "PHYSICIAN";
    private static final LocalDateTime SLOT = LocalDateTime.of(2026, 12, 10, 9, 30);

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private OrderStatusSync orderStatusSync;

    @Autowired
    private ScheduleService scheduleService;

    @MockitoBean
    private PatientSafetyGateway safetyGateway;

    @MockitoBean
    private BookingService bookingService;

    @BeforeEach
    void noConstraints() {
        when(safetyGateway.getActiveConstraints(any())).thenReturn(List.of());
    }

    private String createOrder(String patient, String exam) throws Exception {
        String body = mockMvc.perform(post("/api/v1/orders").header("X-Actor-Id", DOCTOR).header("X-Actor-Role", ROLE)
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"patientId":"%s","examTypeCode":"%s","clinicalIndication":"cough",
                                 "clinicalJustification":"rule out pneumonia","priority":"ROUTINE"}
                                """.formatted(patient, exam)))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$.orderId");
    }

    private ResultActions asDoctor(org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder request)
            throws Exception {
        return mockMvc.perform(request.header("X-Actor-Id", DOCTOR).header("X-Actor-Role", ROLE));
    }

    @Test
    @DisplayName("GET /api/v1/orders lists the physician's orders with filters (steps 2-3)")
    void listsAndFilters() throws Exception {
        String xr = createOrder("PAT-1", "XR-CHEST");
        createOrder("PAT-2", "MR-BRAIN");
        orderStatusSync.onAppointmentAssigned(xr, "BK-1", "SL-1", SLOT, Instant.now());

        asDoctor(get("/api/v1/orders")).andExpect(status().isOk()).andExpect(jsonPath("$", hasSize(2)));
        asDoctor(get("/api/v1/orders").param("status", "SCHEDULED"))
                .andExpect(jsonPath("$", hasSize(1))).andExpect(jsonPath("$[0].orderId", is(xr)));
        asDoctor(get("/api/v1/orders").param("modality", "MRI").param("patientId", "PAT-2"))
                .andExpect(jsonPath("$", hasSize(1)));
        asDoctor(get("/api/v1/orders").param("from", LocalDate.now().plusDays(1).toString()))
                .andExpect(jsonPath("$", hasSize(0)));
        mockMvc.perform(get("/api/v1/orders").header("X-Actor-Id", "dr-2").header("X-Actor-Role", ROLE))
                .andExpect(jsonPath("$", hasSize(0)));
    }

    @Test
    @DisplayName("Bad filters are 400; other roles 403")
    void badRequests() throws Exception {
        asDoctor(get("/api/v1/orders").param("status", "NOPE")).andExpect(status().isBadRequest());
        asDoctor(get("/api/v1/orders").param("from", "2026-12-05").param("to", "2026-12-01"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.error", is("INVALID_DATA")));
        mockMvc.perform(get("/api/v1/orders").header("X-Actor-Id", "adm").header("X-Actor-Role", "ADMISSIONS_STAFF"))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("GET /{id} shows history and appointment; another physician gets 404")
    void tracking() throws Exception {
        String id = createOrder("PAT-1", "XR-CHEST");
        orderStatusSync.onAppointmentAssigned(id, "BK-1", "SL-1", SLOT, Instant.now());

        asDoctor(get("/api/v1/orders/" + id)).andExpect(status().isOk())
                .andExpect(jsonPath("$.order.status", is("SCHEDULED")))
                .andExpect(jsonPath("$.appointment.bookingId", is("BK-1")))
                .andExpect(jsonPath("$.history", hasSize(2)))
                .andExpect(jsonPath("$.modifiable", is(true)));
        mockMvc.perform(get("/api/v1/orders/" + id).header("X-Actor-Id", "dr-2").header("X-Actor-Role", ROLE))
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.error", is("ORDER_NOT_FOUND")));
    }

    @Test
    @DisplayName("PATCH modifies a pending order; a stale version is 409")
    void modify() throws Exception {
        String id = createOrder("PAT-1", "XR-CHEST");

        asDoctor(patch("/api/v1/orders/" + id).contentType(MediaType.APPLICATION_JSON)
                .content("{\"expectedVersion\":1,\"priority\":\"STAT_URGENT\",\"reason\":\"Worse\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.order.priority", is("STAT_URGENT")))
                .andExpect(jsonPath("$.order.version", is(2)));
        asDoctor(patch("/api/v1/orders/" + id).contentType(MediaType.APPLICATION_JSON)
                .content("{\"expectedVersion\":1,\"priority\":\"ROUTINE\",\"reason\":\"Back\"}"))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.error", is("CONCURRENT_MODIFICATION")));
        asDoctor(patch("/api/v1/orders/" + id).contentType(MediaType.APPLICATION_JSON).content("{\"reason\":\"x\"}"))
                .andExpect(status().isConflict());
        asDoctor(patch("/api/v1/orders/" + id).contentType(MediaType.APPLICATION_JSON).content("not json"))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("AC2: POST /{id}/cancel cancels the booking in admissions and the order")
    void cancelReleasesBooking() throws Exception {
        String id = createOrder("PAT-1", "XR-CHEST");
        orderStatusSync.onAppointmentAssigned(id, "BK-1", "SL-1", SLOT, Instant.now());
        BookingDTO booking = mock(BookingDTO.class);
        when(booking.version()).thenReturn(3L);
        when(bookingService.getBooking(eq("BK-1"), any(), any())).thenReturn(booking);

        asDoctor(post("/api/v1/orders/" + id + "/cancel").contentType(MediaType.APPLICATION_JSON)
                .content("{\"expectedVersion\":2,\"reason\":\"Not indicated\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.order.status", is("CANCELLED")))
                .andExpect(jsonPath("$.modifiable", is(false)));

        ArgumentCaptor<CancelBookingRequestDTO> captor = ArgumentCaptor.forClass(CancelBookingRequestDTO.class);
        verify(bookingService).cancelBooking(captor.capture());
        assertThat(captor.getValue().bookingId()).isEqualTo("BK-1");
        assertThat(captor.getValue().expectedBookingVersion()).isEqualTo(3L);
        assertThat(captor.getValue().reason()).contains("Not indicated");
    }

    @Test
    @DisplayName("Admissions refusing the cancellation is a 409 and the order stays scheduled")
    void releaseRefused() throws Exception {
        String id = createOrder("PAT-1", "XR-CHEST");
        orderStatusSync.onAppointmentAssigned(id, "BK-1", "SL-1", SLOT, Instant.now());
        when(bookingService.getBooking(any(), any(), any()))
                .thenThrow(new BookingConflictException("Booking cannot be cancelled within 24 hours of start."));

        asDoctor(post("/api/v1/orders/" + id + "/cancel").contentType(MediaType.APPLICATION_JSON)
                .content("{\"expectedVersion\":2,\"reason\":\"Not indicated\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error", is("APPOINTMENT_NOT_RELEASED")));
        asDoctor(get("/api/v1/orders/" + id)).andExpect(jsonPath("$.order.status", is("SCHEDULED")));
    }

    @Test
    @DisplayName("AC1: an executed order cannot be cancelled (409) and admissions is not called")
    void executedOrder() throws Exception {
        String id = createOrder("PAT-1", "XR-CHEST");
        orderStatusSync.onProcedureExecuted(id, true, null, Instant.now());

        asDoctor(post("/api/v1/orders/" + id + "/cancel").contentType(MediaType.APPLICATION_JSON)
                .content("{\"expectedVersion\":2,\"reason\":\"x\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error", is("ORDER_NOT_MODIFIABLE")))
                .andExpect(jsonPath("$.status", is("EXECUTED_PENDING_REPORT")));
        asDoctor(post("/api/v1/orders/" + id + "/cancel").contentType(MediaType.APPLICATION_JSON)
                .content("{\"expectedVersion\":2}"))
                .andExpect(status().isBadRequest());
        verify(bookingService, never()).cancelBooking(any());
    }

    @Test
    @DisplayName("GET /execution-schedules returns C3 availability for the physician (steps 4-5)")
    void executionSchedules() throws Exception {
        LocalDate day = LocalDate.now().plusDays(3);
        scheduleService.openSchedule(new OpenScheduleRequestDTO("ROOM-MR-1", "LOC-1", "MRI",
                day.atTime(8, 0), day.atTime(10, 0), 30, 2, "adm-1", "ADMISSIONS_STAFF"));

        asDoctor(get("/api/v1/orders/execution-schedules").param("from", day.toString()).param("to", day.toString())
                .param("modality", "MRI"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].resourceId", is("ROOM-MR-1")))
                .andExpect(jsonPath("$[0].freeCapacity", is(8)));
        asDoctor(get("/api/v1/orders/execution-schedules").param("from", day.toString())
                .param("to", day.plusDays(20).toString()))
                .andExpect(status().isBadRequest());
    }
}
