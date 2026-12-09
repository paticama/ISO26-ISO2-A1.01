package com.sescam.radiodiagnostics.server.orders;

import com.sescam.radiodiagnostics.common.catalogue.ModalityType;
import com.sescam.radiodiagnostics.common.orders.PriorityLevel;
import com.sescam.radiodiagnostics.common.orders.RecurrenceInterval;
import com.sescam.radiodiagnostics.orders.domain.FollowUpOccurrence;
import com.sescam.radiodiagnostics.orders.domain.SurveillancePlan;
import com.sescam.radiodiagnostics.orders.repository.SurveillancePlanRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class PatientFollowUpRestControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private SurveillancePlanRepository planRepository;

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
}
