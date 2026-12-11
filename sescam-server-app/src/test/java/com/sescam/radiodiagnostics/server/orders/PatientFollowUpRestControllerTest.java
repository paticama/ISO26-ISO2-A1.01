package com.sescam.radiodiagnostics.server.orders;

import com.jayway.jsonpath.JsonPath;
import com.sescam.radiodiagnostics.common.catalogue.ModalityType;
import com.sescam.radiodiagnostics.common.orders.PriorityLevel;
import com.sescam.radiodiagnostics.common.orders.RecurrenceInterval;
import com.sescam.radiodiagnostics.common.patients.CreatePatientRequestDTO;
import com.sescam.radiodiagnostics.common.patients.Gender;
import com.sescam.radiodiagnostics.common.patients.PatientDTO;
import com.sescam.radiodiagnostics.common.patients.PatientService;
import com.sescam.radiodiagnostics.common.patients.PreferredNotificationChannel;
import com.sescam.radiodiagnostics.common.schedules.OpenScheduleRequestDTO;
import com.sescam.radiodiagnostics.common.schedules.ScheduleService;
import com.sescam.radiodiagnostics.common.schedules.SlotDTO;
import com.sescam.radiodiagnostics.orders.domain.FollowUpOccurrence;
import com.sescam.radiodiagnostics.orders.domain.SurveillancePlan;
import com.sescam.radiodiagnostics.orders.repository.SurveillancePlanRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@DirtiesContext(classMode = DirtiesContext.ClassMode.BEFORE_EACH_TEST_METHOD)
class PatientFollowUpRestControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private SurveillancePlanRepository planRepository;

    @Autowired
    private PatientService patientService;

    @Autowired
    private ScheduleService scheduleService;

    @Test
    void listsOwnFollowUpsShowsPublishedGuidelineAndRejectsUnauthorizedOrWithdrawn() throws Exception {
        Instant now = Instant.parse("2026-12-07T10:00:00Z");
        SurveillancePlan.Details details = new SurveillancePlan.Details(
                "PAT-FUP-1", "XR-CHEST", "Chest X-Ray", ModalityType.X_RAY,
                "Pulmonary nodule surveillance", "Nodule check", "6-month interval",
                PriorityLevel.ROUTINE, RecurrenceInterval.SIX_MONTHS, false,
                null, null, null, null);
        planRepository.save(new SurveillancePlan(
                "SVP-PAT4-1", "SVP-2026-PAT4", details, "dr-1", now,
                LocalDate.of(2026, 12, 1), List.of(new FollowUpOccurrence(1, LocalDate.of(2027, 6, 1)))));

        // Steps 1-3: list own follow-ups (linkedBookingId is null until C4-C5 follow-up booking link is agreed)
        mockMvc.perform(get("/api/v1/my-follow-ups")
                        .header("X-Actor-Id", "PAT-FUP-1")
                        .header("X-Actor-Role", "PATIENT"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].planId").value("SVP-PAT4-1"))
                .andExpect(jsonPath("$[0].status").value("PLANNED"))
                .andExpect(jsonPath("$[0].linkedBookingId").value(nullValue()));

        // Steps 4-6: detail includes current v2.0 published guideline only; linkedAppointment is null
        mockMvc.perform(get("/api/v1/my-follow-ups/SVP-PAT4-1")
                        .header("X-Actor-Id", "PAT-FUP-1")
                        .header("X-Actor-Role", "PATIENT"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.linkedAppointment").value(nullValue()))
                .andExpect(jsonPath("$.guidelines.length()").value(1))
                .andExpect(jsonPath("$.guidelines[0].guidelineId").value("GL-PN-2"))
                .andExpect(jsonPath("$.guidelines[0].version").value("2.0"));

        // Steps 7-9: open published guideline
        mockMvc.perform(get("/api/v1/my-follow-ups/SVP-PAT4-1/guidelines/GL-PN-2")
                        .header("X-Actor-Id", "PAT-FUP-1")
                        .header("X-Actor-Role", "PATIENT"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.version").value("2.0"))
                .andExpect(jsonPath("$.publishedDate").value("2026-09-15"));

        // A4: withdrawn guideline -> 404 GUIDELINE_NOT_FOUND
        mockMvc.perform(get("/api/v1/my-follow-ups/SVP-PAT4-1/guidelines/GL-PN-OLD")
                        .header("X-Actor-Id", "PAT-FUP-1")
                        .header("X-Actor-Role", "PATIENT"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("GUIDELINE_NOT_FOUND"));

        // A5: other patient denied -> 403 ACCESS_DENIED
        mockMvc.perform(get("/api/v1/my-follow-ups/SVP-PAT4-1")
                        .header("X-Actor-Id", "PAT-OTHER")
                        .header("X-Actor-Role", "PATIENT"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ACCESS_DENIED"));

        // Missing follow-up -> 404 FOLLOW_UP_NOT_FOUND
        mockMvc.perform(get("/api/v1/my-follow-ups/SVP-UNKNOWN")
                        .header("X-Actor-Id", "PAT-FUP-1")
                        .header("X-Actor-Role", "PATIENT"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("FOLLOW_UP_NOT_FOUND"));
    }

    @Test
    void bookedSurveillanceFollowUpLinksToRealAdmissionsAppointmentAndPatientPortal() throws Exception {
        PatientDTO patient = patientService.registerPatient(new CreatePatientRequestDTO(
                "CIP-PAT4-BOOK", "77665544B", "Carlos", "Ruiz", LocalDate.of(1985, 3, 20),
                Gender.MALE, "600222333", "carlos@example.com",
                null, PreferredNotificationChannel.EMAIL, null, null, "adm-1", "ADMISSIONS_STAFF"));

        // 1. UC-PHY-02: Physician creates a surveillance plan -> SurveillanceEventPublisher queues follow-up in C5
        String planJson = mockMvc.perform(post("/api/v1/orders/surveillance-plans")
                        .header("X-Actor-Id", "dr-1")
                        .header("X-Actor-Role", "PHYSICIAN")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "patientId": "%s",
                                  "examTypeCode": "XR-CHEST",
                                  "surveillanceProtocol": "Pulmonary nodule surveillance",
                                  "clinicalIndication": "6 mm nodule",
                                  "clinicalJustification": "Fleischner follow-up",
                                  "priority": "ROUTINE",
                                  "recurrenceInterval": "SIX_MONTHS",
                                  "occurrences": 1
                                }
                                """.formatted(patient.id())))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        String planId = JsonPath.read(planJson, "$.planId");
        String followUpRequestId = planId + "-F1";

        // 2. UC-AAD-05: Admissions sees the queued follow-up in pending orders and books a slot
        mockMvc.perform(get("/api/v1/bookings/pending-orders")
                        .header("X-Actor-Id", "adm-1")
                        .header("X-Actor-Role", "ADMISSIONS_STAFF"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].orderId", hasItem(followUpRequestId)));

        LocalDate day = LocalDate.now().plusDays(5);
        SlotDTO slot = scheduleService.openSchedule(new OpenScheduleRequestDTO(
                "XR-ROOM-PAT4", "LOC-MAIN", "X_RAY", day.atTime(9, 0), day.atTime(9, 20),
                20, 1, "adm-1", "ADMISSIONS_STAFF")).schedule().slots().get(0);

        String bookingJson = mockMvc.perform(post("/api/v1/bookings")
                        .header("X-Actor-Id", "adm-1")
                        .header("X-Actor-Role", "ADMISSIONS_STAFF")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"orderId":"%s","slotId":"%s","expectedSlotVersion":%d}
                                """.formatted(followUpRequestId, slot.slotId(), slot.version())))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        String bookingId = JsonPath.read(bookingJson, "$.bookingId");

        // 3. UC-PAT-04 (A2): Follow-up list and detail now link to the real C5 appointment
        mockMvc.perform(get("/api/v1/my-follow-ups")
                        .header("X-Actor-Id", patient.id())
                        .header("X-Actor-Role", "PATIENT"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].planId").value(planId))
                .andExpect(jsonPath("$[0].status").value("BOOKED"))
                .andExpect(jsonPath("$[0].linkedBookingId").value(bookingId));

        mockMvc.perform(get("/api/v1/my-follow-ups/" + planId)
                        .header("X-Actor-Id", patient.id())
                        .header("X-Actor-Role", "PATIENT"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("BOOKED"))
                .andExpect(jsonPath("$.linkedAppointment.bookingId").value(bookingId))
                .andExpect(jsonPath("$.linkedAppointment.bookingStatus").value("BOOKED"))
                .andExpect(jsonPath("$.linkedAppointment.locationId").value("LOC-MAIN"))
                .andExpect(jsonPath("$.linkedAppointment.resourceId").value("XR-ROOM-PAT4"));

        // 4. UC-PAT-01: Following the link opens the appointment with full examination metadata
        mockMvc.perform(get("/api/v1/my-appointments/" + bookingId)
                        .header("X-Actor-Id", patient.id())
                        .header("X-Actor-Role", "PATIENT"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.summary.bookingId").value(bookingId))
                .andExpect(jsonPath("$.examTypeCode").value("XR-CHEST"))
                .andExpect(jsonPath("$.summary.examTypeName").value("Chest X-ray"));
    }
}
