package com.sescam.radiodiagnostics.server;

import com.jayway.jsonpath.JsonPath;
import com.sescam.radiodiagnostics.common.admissions.BookingDTO;
import com.sescam.radiodiagnostics.common.admissions.BookingService;
import com.sescam.radiodiagnostics.common.admissions.BookingStatus;
import com.sescam.radiodiagnostics.common.admissions.PendingExamRequestDTO;
import com.sescam.radiodiagnostics.common.admissions.PendingOrderGateway;
import com.sescam.radiodiagnostics.common.orders.PriorityLevel;
import com.sescam.radiodiagnostics.common.patients.CreatePatientRequestDTO;
import com.sescam.radiodiagnostics.common.patients.Gender;
import com.sescam.radiodiagnostics.common.patients.PatientDTO;
import com.sescam.radiodiagnostics.common.patients.PatientService;
import com.sescam.radiodiagnostics.common.patients.PreferredNotificationChannel;
import com.sescam.radiodiagnostics.common.schedules.OpenScheduleRequestDTO;
import com.sescam.radiodiagnostics.common.schedules.ScheduleService;
import com.sescam.radiodiagnostics.common.schedules.SlotDTO;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * End-to-end integration test verifying real cross-module wiring across C4 (sescam-orders),
 * C5 (sescam-admissions) and C7 (sescam-diagnostics) without stand-in gateways or no-op publishers.
 */
@SpringBootTest
@AutoConfigureMockMvc
@DirtiesContext(classMode = DirtiesContext.ClassMode.BEFORE_EACH_TEST_METHOD)
class ClinicalWorkflowIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private PatientService patientService;

    @Autowired
    private ScheduleService scheduleService;

    @Autowired
    private BookingService bookingService;

    @Autowired
    private PendingOrderGateway pendingOrderGateway;

    private PatientDTO registerPatient(String suffix) {
        return patientService.registerPatient(new CreatePatientRequestDTO(
                "CIP-E2E-" + suffix, "8877665" + suffix + "Z", "Lucia", "Gomez",
                LocalDate.of(1992, 6, 15), Gender.FEMALE, "600999888", "lucia@example.com",
                null, PreferredNotificationChannel.EMAIL, null, null, "adm-1", "ADMISSIONS_STAFF"));
    }

    @Test
    @DisplayName("Full C4 -> C5 -> C7 -> C4/C5 lifecycle: order -> booking -> execution -> report")
    void fullOrderToReportWorkflow() throws Exception {
        PatientDTO patient = registerPatient("1");

        // 1. C4: Physician creates a CT order
        String orderResponse = mockMvc.perform(post("/api/v1/orders")
                        .header("X-Actor-Id", "dr-1").header("X-Actor-Role", "PHYSICIAN")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"patientId":"%s","examTypeCode":"CT-ABD-C",
                                 "clinicalIndication":"Abdominal pain",
                                 "clinicalJustification":"Rule out appendicitis",
                                 "priority":"PREFERENTIAL"}
                                """.formatted(patient.id())))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status", is("PENDING_SCHEDULING")))
                .andReturn().getResponse().getContentAsString();
        String orderId = JsonPath.read(orderResponse, "$.orderId");

        // 2. C5: Admissions sees the C4 order in pending orders
        mockMvc.perform(get("/api/v1/bookings/pending-orders")
                        .header("X-Actor-Id", "adm-1").header("X-Actor-Role", "ADMISSIONS_STAFF"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].orderId", hasItem(orderId)));

        // Waitlist priority transfer is preserved by the C4-backed PendingOrderGateway
        pendingOrderGateway.transferToBooking(orderId, PriorityLevel.STAT_URGENT);
        PendingExamRequestDTO updatedPending = pendingOrderGateway.findByOrderId(orderId).orElseThrow();
        assertThat(updatedPending.priority()).isEqualTo(PriorityLevel.STAT_URGENT);

        // 3. C5: Admissions books a CT slot for the order
        LocalDate day = LocalDate.now().plusDays(4);
        SlotDTO slot = scheduleService.openSchedule(new OpenScheduleRequestDTO(
                "CT-ROOM-E2E", "LOC-MAIN", "CT", day.atTime(9, 0), day.atTime(9, 30),
                30, 1, "adm-1", "ADMISSIONS_STAFF")).schedule().slots().get(0);

        String bookingResponse = mockMvc.perform(post("/api/v1/bookings")
                        .header("X-Actor-Id", "adm-1").header("X-Actor-Role", "ADMISSIONS_STAFF")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"orderId":"%s","slotId":"%s","expectedSlotVersion":%d}
                                """.formatted(orderId, slot.slotId(), slot.version())))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status", is("BOOKED")))
                .andReturn().getResponse().getContentAsString();
        String bookingId = JsonPath.read(bookingResponse, "$.bookingId");

        // C4 order status synchronized to SCHEDULED
        mockMvc.perform(get("/api/v1/orders/" + orderId)
                        .header("X-Actor-Id", "dr-1").header("X-Actor-Role", "PHYSICIAN"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.order.status", is("SCHEDULED")))
                .andExpect(jsonPath("$.appointment.bookingId", is(bookingId)));

        // 4. C7: Diagnostics sees the booked procedure from C5 + C4 metadata
        mockMvc.perform(get("/api/v1/executions/pending")
                        .header("X-Actor-Id", "tech-1").header("X-Actor-Role", "RADIOLOGY_TECHNICIAN"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].orderId", hasItem(orderId)))
                .andExpect(jsonPath("$[?(@.orderId == '" + orderId + "')].requiresContrast", hasItem(true)))
                .andExpect(jsonPath("$[?(@.orderId == '" + orderId + "')].requiresInformedConsent", hasItem(true)));

        // 5. C7: Technician records execution
        String execResponse = mockMvc.perform(post("/api/v1/executions")
                        .header("X-Actor-Id", "tech-1").header("X-Actor-Role", "RADIOLOGY_TECHNICIAN")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"orderId":"%s","startedAt":"2026-11-26T09:05:00Z",
                                 "endedAt":"2026-11-26T09:30:00Z","roomEquipmentId":"CT-ROOM-E2E",
                                 "contrastBatch":"IOP-99","contrastVolumeMl":85,
                                 "doseDlp":480,"doseCtdiVol":12.5,"informedConsentVerified":true}
                                """.formatted(orderId)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status", is("EXECUTED_PENDING_REPORT")))
                .andReturn().getResponse().getContentAsString();
        String executionId = JsonPath.read(execResponse, "$.executionId");

        // C4 order status synchronized to EXECUTED_PENDING_REPORT
        mockMvc.perform(get("/api/v1/orders/" + orderId)
                        .header("X-Actor-Id", "dr-1").header("X-Actor-Role", "PHYSICIAN"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.order.status", is("EXECUTED_PENDING_REPORT")));

        // C5 booking synchronized to EXECUTED
        BookingDTO executedBooking = bookingService.getBooking(bookingId, "adm-1", "ADMISSIONS_STAFF");
        assertThat(executedBooking.status()).isEqualTo(BookingStatus.EXECUTED);

        // 6. C7: Radiologist drafts and finalizes the report -> C4 order becomes REPORTED
        mockMvc.perform(put("/api/v1/reports/draft")
                        .header("X-Actor-Id", "rad-1").header("X-Actor-Role", "RADIOLOGIST")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"executionId":"%s","findings":"Normal appendix",
                                 "conclusion":"No acute appendicitis",
                                 "criticalAlert":false,"followUpRecommended":false}
                                """.formatted(executionId)))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/v1/reports/finalize")
                        .header("X-Actor-Id", "rad-1").header("X-Actor-Role", "RADIOLOGIST")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"executionId":"%s","findings":"Normal appendix",
                                 "conclusion":"No acute appendicitis",
                                 "criticalAlert":false,"followUpRecommended":false,
                                 "digitalSignature":"SIG-RAD1","expectedVersion":1}
                                """.formatted(executionId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status", is("FINALIZED")));

        mockMvc.perform(get("/api/v1/orders/" + orderId)
                        .header("X-Actor-Id", "dr-1").header("X-Actor-Role", "PHYSICIAN"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.order.status", is("REPORTED")));
    }

    @Test
    @DisplayName("UC-PHY-05 2b: aborted execution updates C4 to INCOMPLETE_INCIDENT and returns order to C5 for rescheduling")
    void abortedExecutionReturnsOrderToAdmissionsForRescheduling() throws Exception {
        PatientDTO patient = registerPatient("2");

        String orderResponse = mockMvc.perform(post("/api/v1/orders")
                        .header("X-Actor-Id", "dr-1").header("X-Actor-Role", "PHYSICIAN")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"patientId":"%s","examTypeCode":"CT-ABD-C",
                                 "clinicalIndication":"Flank pain",
                                 "clinicalJustification":"Rule out renal stone",
                                 "priority":"ROUTINE"}
                                """.formatted(patient.id())))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        String orderId = JsonPath.read(orderResponse, "$.orderId");

        LocalDate day = LocalDate.now().plusDays(4);
        List<SlotDTO> slots = scheduleService.openSchedule(new OpenScheduleRequestDTO(
                "CT-ROOM-ABORT", "LOC-MAIN", "CT", day.atTime(9, 0), day.atTime(10, 0),
                30, 1, "adm-1", "ADMISSIONS_STAFF")).schedule().slots();
        SlotDTO firstSlot = slots.get(0);
        SlotDTO secondSlot = slots.get(1);

        String bookingResponse = mockMvc.perform(post("/api/v1/bookings")
                        .header("X-Actor-Id", "adm-1").header("X-Actor-Role", "ADMISSIONS_STAFF")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"orderId":"%s","slotId":"%s","expectedSlotVersion":%d}
                                """.formatted(orderId, firstSlot.slotId(), firstSlot.version())))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        String firstBookingId = JsonPath.read(bookingResponse, "$.bookingId");

        // Order is no longer in pending list while booked
        mockMvc.perform(get("/api/v1/bookings/pending-orders")
                        .header("X-Actor-Id", "adm-1").header("X-Actor-Role", "ADMISSIONS_STAFF"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].orderId", not(hasItem(orderId))));

        // C7: Procedure is aborted due to contrast reaction
        mockMvc.perform(post("/api/v1/executions")
                        .header("X-Actor-Id", "dr-1").header("X-Actor-Role", "PHYSICIAN")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"orderId":"%s","startedAt":"2026-11-26T09:05:00Z",
                                 "endedAt":"2026-11-26T09:15:00Z","roomEquipmentId":"CT-ROOM-ABORT",
                                 "informedConsentVerified":true,"aborted":true,
                                 "abortReason":"Severe contrast reaction",
                                 "incidents":[{"type":"ADVERSE_CONTRAST_REACTION","severity":"SEVERE",
                                               "description":"Hives and bronchospasm","treatmentGiven":"Adrenaline"}]}
                                """.formatted(orderId)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status", is("INCOMPLETE_INCIDENT")));

        // C4 order status is INCOMPLETE_INCIDENT
        mockMvc.perform(get("/api/v1/orders/" + orderId)
                        .header("X-Actor-Id", "dr-1").header("X-Actor-Role", "PHYSICIAN"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.order.status", is("INCOMPLETE_INCIDENT")));

        // C5 first booking is CANCELLED and order is back in pending orders for rescheduling
        BookingDTO cancelled = bookingService.getBooking(firstBookingId, "adm-1", "ADMISSIONS_STAFF");
        assertThat(cancelled.status()).isEqualTo(BookingStatus.CANCELLED);

        mockMvc.perform(get("/api/v1/bookings/pending-orders")
                        .header("X-Actor-Id", "adm-1").header("X-Actor-Role", "ADMISSIONS_STAFF"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].orderId", hasItem(orderId)));

        // Admissions can immediately book a new slot for the aborted order
        mockMvc.perform(post("/api/v1/bookings")
                        .header("X-Actor-Id", "adm-1").header("X-Actor-Role", "ADMISSIONS_STAFF")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"orderId":"%s","slotId":"%s","expectedSlotVersion":%d}
                                """.formatted(orderId, secondSlot.slotId(), secondSlot.version())))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status", is("BOOKED")));
    }

    @Test
    @DisplayName("Full surveillance lifecycle: PHY-02 -> AAD-03 waitlist -> AAD-05 booking -> PAT-04 link -> PAT-01 confirm -> PHY-05 execution")
    void fullSurveillanceFollowUpToExecutionWorkflow() throws Exception {
        PatientDTO patient = registerPatient("3");

        // 1. C4 (UC-PHY-02): Physician creates a 2-occurrence CT surveillance plan
        String planResponse = mockMvc.perform(post("/api/v1/orders/surveillance-plans")
                        .header("X-Actor-Id", "dr-1").header("X-Actor-Role", "PHYSICIAN")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "patientId": "%s",
                                  "examTypeCode": "CT-ABD-C",
                                  "surveillanceProtocol": "Oncological restaging",
                                  "clinicalIndication": "Post-resection surveillance",
                                  "clinicalJustification": "6-month CT restaging protocol",
                                  "priority": "ROUTINE",
                                  "recurrenceInterval": "SIX_MONTHS",
                                  "occurrences": 2
                                }
                                """.formatted(patient.id())))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        String planId = JsonPath.read(planResponse, "$.planId");
        String firstRequestId = planId + "-F1";
        String secondRequestId = planId + "-F2";

        // 2. C5 (UC-AAD-03): Waitlist intake picks up only occurrence #1 without false duplicate rejections
        LocalDate day = LocalDate.now().plusDays(5);
        List<SlotDTO> slots = scheduleService.openSchedule(new OpenScheduleRequestDTO(
                "CT-ROOM-SVP", "LOC-MAIN", "CT", day.atTime(9, 0), day.atTime(10, 0),
                30, 1, "adm-1", "ADMISSIONS_STAFF")).schedule().slots();
        SlotDTO firstSlot = slots.get(0);
        SlotDTO secondSlot = slots.get(1);

        mockMvc.perform(post("/api/v1/waitlist/intake")
                        .header("X-Actor-Id", "adm-1").header("X-Actor-Role", "ADMISSIONS_STAFF"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.added", is(1)));

        mockMvc.perform(get("/api/v1/waitlist")
                        .header("X-Actor-Id", "adm-1").header("X-Actor-Role", "ADMISSIONS_STAFF"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.entries[0].orderId", is(firstRequestId)))
                .andExpect(jsonPath("$.intakeIssues.length()", is(0)));

        String entryId = "WAIT-" + firstRequestId;
        mockMvc.perform(post("/api/v1/waitlist/" + entryId + "/confirm")
                        .header("X-Actor-Id", "adm-1").header("X-Actor-Role", "ADMISSIONS_STAFF")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"expectedVersion\":1}"))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/v1/waitlist/" + entryId + "/transfer-to-booking")
                        .header("X-Actor-Id", "adm-1").header("X-Actor-Role", "ADMISSIONS_STAFF")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"expectedVersion\":2}"))
                .andExpect(status().isOk());

        // 3. C5 (UC-AAD-05): Admissions books occurrence #1
        String firstBookingJson = mockMvc.perform(post("/api/v1/bookings")
                        .header("X-Actor-Id", "adm-1").header("X-Actor-Role", "ADMISSIONS_STAFF")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"orderId":"%s","slotId":"%s","expectedSlotVersion":%d}
                                """.formatted(firstRequestId, firstSlot.slotId(), firstSlot.version())))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        String firstBookingId = JsonPath.read(firstBookingJson, "$.bookingId");

        // 4. C4 (UC-PAT-04): Patient sees the linked appointment
        mockMvc.perform(get("/api/v1/my-follow-ups/" + planId)
                        .header("X-Actor-Id", patient.id()).header("X-Actor-Role", "PATIENT"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status", is("BOOKED")))
                .andExpect(jsonPath("$.linkedAppointment.bookingId", is(firstBookingId)));

        // 5. C5 (UC-PAT-01): Patient confirms the linked follow-up appointment
        mockMvc.perform(post("/api/v1/my-appointments/" + firstBookingId + "/confirm")
                        .header("X-Actor-Id", patient.id()).header("X-Actor-Role", "PATIENT")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"expectedBookingVersion\":1}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.summary.status", is("CONFIRMED")));

        mockMvc.perform(get("/api/v1/my-follow-ups/" + planId)
                        .header("X-Actor-Id", patient.id()).header("X-Actor-Role", "PATIENT"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.linkedAppointment.bookingStatus", is("CONFIRMED")));

        // 6. C7 (UC-PHY-05): Diagnostics sees contrast & consent metadata enriched from SurveillancePlan and executes #1
        mockMvc.perform(get("/api/v1/executions/pending")
                        .header("X-Actor-Id", "tech-1").header("X-Actor-Role", "RADIOLOGY_TECHNICIAN"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.orderId == '" + firstRequestId + "')].requiresContrast", hasItem(true)))
                .andExpect(jsonPath("$[?(@.orderId == '" + firstRequestId + "')].requiresInformedConsent", hasItem(true)));

        mockMvc.perform(post("/api/v1/executions")
                        .header("X-Actor-Id", "tech-1").header("X-Actor-Role", "RADIOLOGY_TECHNICIAN")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"orderId":"%s","startedAt":"2026-12-11T09:05:00Z",
                                 "endedAt":"2026-12-11T09:30:00Z","roomEquipmentId":"CT-ROOM-SVP",
                                 "contrastBatch":"IOP-55","contrastVolumeMl":80,
                                 "doseDlp":410,"doseCtdiVol":11.0,"informedConsentVerified":true}
                                """.formatted(firstRequestId)))
                .andExpect(status().isCreated());

        // Occurrence #2 is now pending; plan is NOT prematurely marked COMPLETED while #2 is still unbooked
        mockMvc.perform(get("/api/v1/bookings/pending-orders")
                        .header("X-Actor-Id", "adm-1").header("X-Actor-Role", "ADMISSIONS_STAFF"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].orderId", hasItem(secondRequestId)));

        mockMvc.perform(get("/api/v1/my-follow-ups/" + planId)
                        .header("X-Actor-Id", patient.id()).header("X-Actor-Role", "PATIENT"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status", is("PLANNED")))
                .andExpect(jsonPath("$.linkedAppointment", nullValue()));

        // 7. Book and then cancel occurrence #2 -> link appears, then disappears upon cancellation
        String secondBookingJson = mockMvc.perform(post("/api/v1/bookings")
                        .header("X-Actor-Id", "adm-1").header("X-Actor-Role", "ADMISSIONS_STAFF")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"orderId":"%s","slotId":"%s","expectedSlotVersion":%d}
                                """.formatted(secondRequestId, secondSlot.slotId(), secondSlot.version())))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        String secondBookingId = JsonPath.read(secondBookingJson, "$.bookingId");

        mockMvc.perform(get("/api/v1/my-follow-ups/" + planId)
                        .header("X-Actor-Id", patient.id()).header("X-Actor-Role", "PATIENT"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status", is("BOOKED")))
                .andExpect(jsonPath("$.linkedAppointment.bookingId", is(secondBookingId)));

        mockMvc.perform(post("/api/v1/bookings/" + secondBookingId + "/cancel")
                        .header("X-Actor-Id", "adm-1").header("X-Actor-Role", "ADMISSIONS_STAFF")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"expectedBookingVersion\":1,\"reason\":\"Reschedule requested\"}"))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/v1/my-follow-ups/" + planId)
                        .header("X-Actor-Id", patient.id()).header("X-Actor-Role", "PATIENT"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.linkedAppointment", nullValue()));
    }
}
