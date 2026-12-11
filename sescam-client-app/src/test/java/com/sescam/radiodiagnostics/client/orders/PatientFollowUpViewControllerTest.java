package com.sescam.radiodiagnostics.client.orders;

import com.sescam.radiodiagnostics.common.admissions.BookingStatus;
import com.sescam.radiodiagnostics.common.catalogue.ClinicalGuidelineDTO;
import com.sescam.radiodiagnostics.common.catalogue.ClinicalGuidelineSummaryDTO;
import com.sescam.radiodiagnostics.common.catalogue.ModalityType;
import com.sescam.radiodiagnostics.common.orders.FollowUpOccurrenceDTO;
import com.sescam.radiodiagnostics.common.orders.FollowUpStatus;
import com.sescam.radiodiagnostics.common.orders.LinkedAppointmentDTO;
import com.sescam.radiodiagnostics.common.orders.PatientFollowUpDetailDTO;
import com.sescam.radiodiagnostics.common.orders.PatientFollowUpStatus;
import com.sescam.radiodiagnostics.common.orders.PatientFollowUpSummaryDTO;
import com.sescam.radiodiagnostics.common.orders.RecurrenceInterval;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import static org.hamcrest.Matchers.containsString;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

@WebMvcTest(PatientFollowUpViewController.class)
class PatientFollowUpViewControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private PatientFollowUpApiClient apiClient;

    @Test
    void listShowsFollowUpsAndLinksBookedAppointment() throws Exception {
        PatientFollowUpSummaryDTO summary = new PatientFollowUpSummaryDTO(
                "SVP-1", "SVP-2026-1", "Pulmonary nodule surveillance", "XR-CHEST", "Chest X-Ray",
                ModalityType.X_RAY, RecurrenceInterval.SIX_MONTHS, LocalDate.of(2027, 6, 1),
                PatientFollowUpStatus.BOOKED, "BKG-1");
        when(apiClient.listMyFollowUps("PAT-1", "PATIENT")).thenReturn(List.of(summary));

        mockMvc.perform(get("/follow-ups")
                        .header("X-Actor-Id", "PAT-1")
                        .header("X-Actor-Role", "PATIENT"))
                .andExpect(status().isOk())
                .andExpect(view().name(PatientFollowUpViewController.LIST_VIEW))
                .andExpect(content().string(containsString("Pulmonary nodule surveillance")))
                .andExpect(content().string(containsString("/follow-ups/SVP-1")))
                .andExpect(content().string(containsString("/appointments/BKG-1")));
    }

    @Test
    void a1EmptyFollowUpsShowsEmptyState() throws Exception {
        when(apiClient.listMyFollowUps("PAT-1", "PATIENT")).thenReturn(List.of());
        mockMvc.perform(get("/follow-ups")
                        .header("X-Actor-Id", "PAT-1")
                        .header("X-Actor-Role", "PATIENT"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("No periodic follow-up is currently planned")));
    }

    @Test
    void a2AndA3DetailShowsLinkedAppointmentAndHandlesMissingGuidelines() throws Exception {
        PatientFollowUpDetailDTO detail = new PatientFollowUpDetailDTO(
                "SVP-1", "SVP-2026-1", "Custom protocol", "XR-CHEST", "Chest X-Ray",
                ModalityType.X_RAY, RecurrenceInterval.THREE_MONTHS, LocalDate.of(2026, 12, 1),
                LocalDate.of(2027, 3, 1), PatientFollowUpStatus.BOOKED, null,
                List.of(new FollowUpOccurrenceDTO(1, LocalDate.of(2027, 3, 1), FollowUpStatus.SCHEDULED)),
                new LinkedAppointmentDTO("BKG-9", LocalDateTime.of(2027, 3, 1, 10, 0), "LOC-1", "R1", BookingStatus.BOOKED),
                List.of());
        when(apiClient.getMyFollowUpDetail("SVP-1", "PAT-1", "PATIENT")).thenReturn(detail);

        mockMvc.perform(get("/follow-ups/SVP-1")
                        .header("X-Actor-Id", "PAT-1")
                        .header("X-Actor-Role", "PATIENT"))
                .andExpect(status().isOk())
                .andExpect(view().name(PatientFollowUpViewController.DETAIL_VIEW))
                .andExpect(content().string(containsString("/appointments/BKG-9")))
                .andExpect(content().string(containsString("No clinical guideline is currently available")));
    }

    @Test
    void detailWithPublishedGuidelinesAndGuidelineViewDisplayVersionAndDate() throws Exception {
        PatientFollowUpDetailDTO detail = new PatientFollowUpDetailDTO(
                "SVP-2", "SVP-2026-2", "Pulmonary nodule surveillance", "XR-CHEST", "Chest X-Ray",
                ModalityType.X_RAY, RecurrenceInterval.SIX_MONTHS, LocalDate.of(2026, 12, 1),
                LocalDate.of(2027, 6, 1), PatientFollowUpStatus.PLANNED, null,
                List.of(new FollowUpOccurrenceDTO(1, LocalDate.of(2027, 6, 1), FollowUpStatus.QUEUED)),
                null,
                List.of(new ClinicalGuidelineSummaryDTO("GL-PN-2", "Pulmonary nodule surveillance",
                        "Patient Guide to Pulmonary Nodule Follow-up", "2.0", LocalDate.of(2026, 9, 15))));
        when(apiClient.getMyFollowUpDetail("SVP-2", "PAT-1", "PATIENT")).thenReturn(detail);

        mockMvc.perform(get("/follow-ups/SVP-2")
                        .header("X-Actor-Id", "PAT-1")
                        .header("X-Actor-Role", "PATIENT"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("/follow-ups/SVP-2/guidelines/GL-PN-2")));

        ClinicalGuidelineDTO gl = new ClinicalGuidelineDTO(
                "GL-PN-2", "Pulmonary nodule surveillance", "Patient Guide to Pulmonary Nodule Follow-up",
                "2.0", LocalDate.of(2026, 9, 15), "Bring prior studies.", "Informational only.");
        when(apiClient.getGuideline("SVP-2", "GL-PN-2", "PAT-1", "PATIENT")).thenReturn(gl);

        mockMvc.perform(get("/follow-ups/SVP-2/guidelines/GL-PN-2")
                        .header("X-Actor-Id", "PAT-1")
                        .header("X-Actor-Role", "PATIENT"))
                .andExpect(status().isOk())
                .andExpect(view().name(PatientFollowUpViewController.GUIDELINE_VIEW))
                .andExpect(content().string(containsString("2.0")))
                .andExpect(content().string(containsString("2026-09-15")))
                .andExpect(content().string(containsString("Bring prior studies.")));
    }

    @Test
    void a5NonPatientBlockedBeforeCallingApiAndServerErrorsShownCleanly() throws Exception {
        mockMvc.perform(get("/follow-ups")
                        .header("X-Actor-Id", "dr-1")
                        .header("X-Actor-Role", "PHYSICIAN"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Sign in as a patient")));
        verifyNoInteractions(apiClient);

        when(apiClient.getGuideline("SVP-2", "GL-OLD", "PAT-1", "PATIENT"))
                .thenThrow(new PatientFollowUpClientException("GUIDELINE_NOT_FOUND", 404, "Withdrawn guideline"));
        mockMvc.perform(get("/follow-ups/SVP-2/guidelines/GL-OLD")
                        .header("X-Actor-Id", "PAT-1")
                        .header("X-Actor-Role", "PATIENT"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Withdrawn guideline")));
    }
}
