package com.sescam.radiodiagnostics.client.communication;

import com.sescam.radiodiagnostics.client.communication.PatientSurveyApiClient.SubmitSurveyPayload;
import com.sescam.radiodiagnostics.common.communication.SurveyProcedureDTO;
import com.sescam.radiodiagnostics.common.communication.SurveyQuestionDTO;
import com.sescam.radiodiagnostics.common.communication.SurveyQuestionnaireDTO;
import com.sescam.radiodiagnostics.common.communication.SurveyResponseDTO;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

@WebMvcTest(PatientSurveyViewController.class)
class PatientSurveyViewControllerTest {

    @Autowired private MockMvc mockMvc;
    @MockitoBean private PatientSurveyApiClient apiClient;

    private static SurveyQuestionnaireDTO questionnaire() {
        return new SurveyQuestionnaireDTO(List.of(
                new SurveyQuestionDTO("care", "Care quality", true, 1, 5),
                new SurveyQuestionDTO("waiting", "Waiting time", false, 1, 10)), 30);
    }

    private static org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder patient(
            org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder builder) {
        return builder.header("X-Actor-Id", "PAT-1").header("X-Actor-Role", "PATIENT");
    }

    @Test
    void nonPatientCannotSeeOrSubmitSurvey() throws Exception {
        mockMvc.perform(get("/surveys").header("X-Actor-Id", "STAFF-1").header("X-Actor-Role", "STAFF"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Sign in as a patient")))
                .andExpect(content().string(not(containsString("id=\"survey-list\""))));
        mockMvc.perform(post("/surveys/EXE-1").header("X-Actor-Id", "STAFF-1").header("X-Actor-Role", "STAFF"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Sign in as a patient")));
        verifyNoInteractions(apiClient);
    }

    @Test
    void pendingListOffersSurveyAndExplainsEmptyState() throws Exception {
        when(apiClient.listPending("PAT-1", "PATIENT")).thenReturn(List.of(
                new SurveyProcedureDTO("EXE-1", Instant.parse("2026-11-30T10:00:00Z"))));
        mockMvc.perform(patient(get("/surveys")))
                .andExpect(status().isOk())
                .andExpect(view().name(PatientSurveyViewController.LIST_VIEW))
                .andExpect(content().string(containsString("EXE-1")))
                .andExpect(content().string(containsString("/surveys/EXE-1")));
        when(apiClient.listPending("PAT-1", "PATIENT")).thenReturn(List.of());
        mockMvc.perform(patient(get("/surveys")))
                .andExpect(content().string(containsString("You have no surveys to answer.")));
    }

    @Test
    void questionnaireShowsConfiguredQuestionsAndRanges() throws Exception {
        when(apiClient.questionnaire("EXE-1", "PAT-1", "PATIENT")).thenReturn(questionnaire());
        mockMvc.perform(patient(get("/surveys/EXE-1")))
                .andExpect(status().isOk())
                .andExpect(view().name(PatientSurveyViewController.QUESTIONNAIRE_VIEW))
                .andExpect(content().string(containsString("Care quality")))
                .andExpect(content().string(containsString("min=\"1\"")))
                .andExpect(content().string(containsString("max=\"5\"")))
                .andExpect(content().string(containsString("answer window is")));
    }

    @Test
    void requiredAnswerIsValidatedBeforeRestSubmission() throws Exception {
        when(apiClient.questionnaire("EXE-1", "PAT-1", "PATIENT")).thenReturn(questionnaire());
        mockMvc.perform(patient(post("/surveys/EXE-1")).param("ratings[waiting]", "3"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Answer this question.")));
        verify(apiClient, never()).submit(any(), anyString(), anyString());
    }

    @Test
    void validSurveySubmitsCommonPayloadAndShowsThankYou() throws Exception {
        when(apiClient.questionnaire("EXE-1", "PAT-1", "PATIENT")).thenReturn(questionnaire());
        when(apiClient.submit(any(), anyString(), anyString()))
                .thenReturn(new SurveyResponseDTO("SUR-1", "EXE-1", Instant.parse("2026-12-01T10:00:00Z")));
        mockMvc.perform(patient(post("/surveys/EXE-1")
                        .param("ratings[care]", "4").param("comment", "Good care")))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/surveys"))
                .andExpect(flash().attribute("success", "Thank you. Your survey response has been submitted."));
        org.mockito.ArgumentCaptor<SubmitSurveyPayload> captor = org.mockito.ArgumentCaptor.forClass(SubmitSurveyPayload.class);
        verify(apiClient).submit(captor.capture(), org.mockito.ArgumentMatchers.eq("PAT-1"),
                org.mockito.ArgumentMatchers.eq("PATIENT"));
        assertThat(captor.getValue().procedureId()).isEqualTo("EXE-1");
        assertThat(captor.getValue().ratings()).isEqualTo(Map.of("care", 4));
        assertThat(captor.getValue().comment()).isEqualTo("Good care");
    }

    @Test
    void alreadySubmittedAndExpiredSurveyAreExplainedWithoutForm() throws Exception {
        when(apiClient.questionnaire("EXE-1", "PAT-1", "PATIENT")).thenThrow(new PatientSurveyClientException(
                PatientSurveyClientException.Kind.ALREADY_SUBMITTED, "duplicate", List.of()));
        mockMvc.perform(patient(get("/surveys/EXE-1")))
                .andExpect(content().string(containsString("This survey has already been submitted.")))
                .andExpect(content().string(not(containsString("id=\"survey-form\""))));

        when(apiClient.questionnaire("EXE-2", "PAT-1", "PATIENT")).thenThrow(new PatientSurveyClientException(
                PatientSurveyClientException.Kind.NOT_AVAILABLE, "expired", List.of()));
        mockMvc.perform(patient(get("/surveys/EXE-2")))
                .andExpect(content().string(containsString("This survey is no longer available or its answer window has expired.")));
    }

    @Test
    void uncertainSubmissionDoesNotInviteImmediateResubmission() throws Exception {
        when(apiClient.questionnaire("EXE-1", "PAT-1", "PATIENT")).thenReturn(questionnaire());
        when(apiClient.submit(any(), anyString(), anyString())).thenThrow(new PatientSurveyClientException(
                PatientSurveyClientException.Kind.SERVER_UNREACHABLE, "offline", List.of()));
        mockMvc.perform(patient(post("/surveys/EXE-1").param("ratings[care]", "4")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("We could not confirm whether your survey was received.")))
                .andExpect(content().string(containsString("disabled=\"disabled\"")));
    }
}
