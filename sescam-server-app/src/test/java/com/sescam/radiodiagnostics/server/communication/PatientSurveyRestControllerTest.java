package com.sescam.radiodiagnostics.server.communication;

import com.sescam.radiodiagnostics.common.communication.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import java.util.List;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(PatientSurveyRestController.class)
@Import(PatientSurveyExceptionHandler.class)
class PatientSurveyRestControllerTest {
    @Autowired MockMvc mvc;
    @MockBean SurveyService service;
    @Test void bindsProcedureIdAndReturnsQuestionnaire() throws Exception {
        when(service.getQuestionnaire("EXE-1", "PAT-1", "PATIENT"))
                .thenReturn(new SurveyQuestionnaireDTO(List.of(), 30));
        mvc.perform(get("/api/v1/patient-surveys/EXE-1/questionnaire")
                        .header("X-Actor-Id", "PAT-1").header("X-Actor-Role", "PATIENT"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.answerWindowDays").value(30));
    }
    @Test void listsPendingSurveysForActorHeader() throws Exception {
        when(service.listPendingSurveys("PAT-1", "PATIENT")).thenReturn(List.of());
        mvc.perform(get("/api/v1/patient-surveys").header("X-Actor-Id", "PAT-1").header("X-Actor-Role", "PATIENT"))
                .andExpect(status().isOk()).andExpect(content().json("[]"));
    }
    @Test void mapsMissingRequiredAnswerToExplicitClientError() throws Exception {
        when(service.submitSurvey(any())).thenThrow(new InvalidSurveyAnswersException("missing", List.of("ratings.q")));
        mvc.perform(post("/api/v1/patient-surveys").header("X-Actor-Id", "PAT-1").header("X-Actor-Role", "PATIENT")
                .contentType(MediaType.APPLICATION_JSON).content("{\"procedureId\":\"EXE-1\",\"ratings\":{}}"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.error").value("INVALID_SURVEY_ANSWERS"));
    }
    @Test void mapsDuplicateAndExpiredAlternatives() throws Exception {
        when(service.submitSurvey(any())).thenThrow(new SurveyAlreadySubmittedException("duplicate"));
        mvc.perform(post("/api/v1/patient-surveys").header("X-Actor-Id", "PAT-1").header("X-Actor-Role", "PATIENT")
                .contentType(MediaType.APPLICATION_JSON).content("{\"procedureId\":\"EXE-1\",\"ratings\":{\"q\":4}}"))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.error").value("SURVEY_ALREADY_SUBMITTED"));
        when(service.getQuestionnaire("EXE-OLD", "PAT-1", "PATIENT")).thenThrow(new SurveyNotAvailableException("expired"));
        mvc.perform(get("/api/v1/patient-surveys/EXE-OLD/questionnaire").header("X-Actor-Id", "PAT-1").header("X-Actor-Role", "PATIENT"))
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.error").value("SURVEY_NOT_AVAILABLE"));
    }
}
