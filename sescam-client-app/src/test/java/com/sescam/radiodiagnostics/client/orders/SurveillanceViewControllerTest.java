package com.sescam.radiodiagnostics.client.orders;

import com.sescam.radiodiagnostics.common.catalogue.ExamTypeDTO;
import com.sescam.radiodiagnostics.common.catalogue.ModalityType;
import com.sescam.radiodiagnostics.common.orders.ConstraintType;
import com.sescam.radiodiagnostics.common.orders.FollowUpOccurrenceDTO;
import com.sescam.radiodiagnostics.common.orders.FollowUpStatus;
import com.sescam.radiodiagnostics.common.orders.PriorityLevel;
import com.sescam.radiodiagnostics.common.orders.RecurrenceInterval;
import com.sescam.radiodiagnostics.common.orders.SafetyConstraintDTO;
import com.sescam.radiodiagnostics.common.orders.SurveillancePlanDTO;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

@WebMvcTest(SurveillanceViewController.class)
class SurveillanceViewControllerTest {

    private static final ExamTypeDTO XR = new ExamTypeDTO("XR-CHEST", "Chest X-ray", ModalityType.X_RAY, 10,
            null, false, false, false, null, true);
    private static final SurveillancePlanDTO PLAN = new SurveillancePlanDTO("SVP-1", "SVP-2026-AB12CD34", "PAT-1",
            "XR-CHEST", "Chest X-ray", ModalityType.X_RAY, "Pulmonary nodule surveillance", "6 mm nodule",
            "Fleischner", PriorityLevel.ROUTINE, RecurrenceInterval.SIX_MONTHS, false, null, false, null, "REP-9",
            null, "dr-1", Instant.parse("2026-12-02T09:00:00Z"), LocalDate.of(2026, 12, 2),
            List.of(new FollowUpOccurrenceDTO(1, LocalDate.of(2027, 6, 2), FollowUpStatus.QUEUED),
                    new FollowUpOccurrenceDTO(2, LocalDate.of(2027, 12, 2), FollowUpStatus.QUEUED)), 1);

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private SurveillanceApiClient apiClient;

    @BeforeEach
    void eligible() {
        when(apiClient.listEligibleExamTypes(any(), any())).thenReturn(List.of(XR));
    }

    private static MockHttpServletRequestBuilder submit(String exam, String occurrences) {
        return post("/orders/surveillance")
                .param("patientId", "PAT-1").param("examTypeCode", exam)
                .param("surveillanceProtocol", "Pulmonary nodule surveillance")
                .param("clinicalIndication", "6 mm nodule").param("clinicalJustification", "Fleischner")
                .param("priority", "ROUTINE").param("recurrenceInterval", "SIX_MONTHS")
                .param("occurrences", occurrences).param("sourceReportId", "REP-9")
                .header("X-Actor-Id", "dr-1").header("X-Actor-Role", "PHYSICIAN");
    }

    @Test
    void newFormListsOnlyEligibleTypesAndPrefillsFromAReport() throws Exception {
        mockMvc.perform(get("/orders/surveillance/new").param("patientId", "PAT-1")
                        .param("examTypeCode", "XR-CHEST").param("sourceReportId", "REP-9")
                        .header("X-Actor-Id", "dr-1").header("X-Actor-Role", "PHYSICIAN"))
                .andExpect(status().isOk())
                .andExpect(view().name(SurveillanceViewController.VIEW))
                .andExpect(content().string(containsString("Chest X-ray")))
                .andExpect(content().string(containsString("id=\"source-report\"")))
                .andExpect(content().string(not(containsString("id=\"ineligible\""))));
        verify(apiClient).listEligibleExamTypes("dr-1", "PHYSICIAN");
    }

    @Test
    void ineligibleExamFromAReportDisablesRecurrenceAndLinksToSingleOrder() throws Exception {
        mockMvc.perform(get("/orders/surveillance/new").param("examTypeCode", "MR-KNEE-C"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("id=\"ineligible\"")))
                .andExpect(content().string(containsString("href=\"/orders/new\"")))
                .andExpect(content().string(containsString("disabled")));
    }

    @Test
    void submitShowsTheRoadmap() throws Exception {
        when(apiClient.createPlan(any(), eq("dr-1"), eq("PHYSICIAN"))).thenReturn(PLAN);

        mockMvc.perform(submit("XR-CHEST", "2"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("SVP-2026-AB12CD34")))
                .andExpect(content().string(containsString("2027-06-02")))
                .andExpect(content().string(containsString("2027-12-02")))
                .andExpect(content().string(not(containsString("id=\"surveillance-form\""))));
        verify(apiClient).createPlan(argThat(p -> p.occurrences() == 2 && "REP-9".equals(p.sourceReportId())
                && "SIX_MONTHS".equals(p.recurrenceInterval())), eq("dr-1"), eq("PHYSICIAN"));
    }

    @Test
    void clientValidationStopsBeforeTheServer() throws Exception {
        mockMvc.perform(submit("XR-CHEST", "9"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("id=\"occurrences-error\"")));
        verify(apiClient, never()).createPlan(any(), any(), any());
    }

    @Test
    void forgedIneligibleExamIsStoppedOnTheClient() throws Exception {
        mockMvc.perform(submit("MR-KNEE-C", "2"))
                .andExpect(content().string(containsString("id=\"ineligible\"")));
        verify(apiClient, never()).createPlan(any(), any(), any());
    }

    @Test
    void ineligibleAnswerFromTheServerIsShownAs3a() throws Exception {
        when(apiClient.createPlan(any(), any(), any())).thenThrow(new SurveillanceClientException(
                SurveillanceClientException.Kind.INELIGIBLE_EXAM, "Not eligible.", List.of(), List.of(), null));

        mockMvc.perform(submit("XR-CHEST", "2"))
                .andExpect(content().string(containsString("id=\"ineligible\"")))
                .andExpect(content().string(not(containsString("id=\"failure\""))));
    }

    @Test
    void safetyAlertOffersOverrideAndCancel() throws Exception {
        when(apiClient.createPlan(any(), any(), any())).thenThrow(new SurveillanceClientException(
                SurveillanceClientException.Kind.SAFETY_ALERT, "Incompatible.",
                List.of(new SafetyConstraintDTO("c-1", ConstraintType.CONTRAST_ALLERGY, true, "Iodine")),
                List.of(), null));

        mockMvc.perform(submit("XR-CHEST", "2"))
                .andExpect(content().string(containsString("id=\"safety-alert\"")))
                .andExpect(content().string(containsString("Iodine")))
                .andExpect(content().string(containsString("value=\"c-1\"")))
                .andExpect(content().string(containsString("Send with override")))
                .andExpect(content().string(containsString("Cancel plan")));
    }

    @Test
    void serverFieldErrorsAndOtherFailuresAreShown() throws Exception {
        when(apiClient.createPlan(any(), any(), any())).thenThrow(new SurveillanceClientException(
                SurveillanceClientException.Kind.INVALID_DATA, "Invalid.", List.of(), List.of("patientId"), null));
        mockMvc.perform(submit("XR-CHEST", "2"))
                .andExpect(content().string(containsString("id=\"patientId-error\"")))
                .andExpect(content().string(containsString("id=\"failure\"")));
    }

    @Test
    void unreachableCatalogueIsReported() throws Exception {
        when(apiClient.listEligibleExamTypes(any(), any())).thenThrow(new SurveillanceClientException(
                SurveillanceClientException.Kind.SERVER_UNREACHABLE, "Server down.", null));
        mockMvc.perform(get("/orders/surveillance/new"))
                .andExpect(content().string(containsString("id=\"catalogue-failure\"")));
    }

    @Test
    void cancelDiscardsTheForm() throws Exception {
        mockMvc.perform(post("/orders/surveillance/cancel"))
                .andExpect(content().string(containsString("id=\"cancelled\"")));
        verify(apiClient, never()).createPlan(any(), any(), any());
    }

    @Test
    void detailShowsThePlanOrTheFailure() throws Exception {
        when(apiClient.getPlan("SVP-1", "dr-1", "PHYSICIAN")).thenReturn(PLAN);
        mockMvc.perform(get("/orders/surveillance/SVP-1").header("X-Actor-Id", "dr-1").header("X-Actor-Role", "PHYSICIAN"))
                .andExpect(view().name(SurveillanceViewController.DETAIL_VIEW))
                .andExpect(content().string(containsString("2027-12-02")))
                .andExpect(content().string(containsString("REP-9")));

        when(apiClient.getPlan(eq("SVP-X"), any(), any())).thenThrow(new SurveillanceClientException(
                SurveillanceClientException.Kind.NOT_FOUND, "Plan not found.", null));
        mockMvc.perform(get("/orders/surveillance/SVP-X"))
                .andExpect(content().string(containsString("Plan not found.")));
    }
}
