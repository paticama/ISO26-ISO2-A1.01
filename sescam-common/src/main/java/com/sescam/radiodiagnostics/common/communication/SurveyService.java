package com.sescam.radiodiagnostics.common.communication;

import java.util.List;

/** Contract for UC-PAT-06. Individual responses are never exposed to analytics consumers. */
public interface SurveyService {
    List<SurveyProcedureDTO> listPendingSurveys(String actorId, String actorRole);
    SurveyQuestionnaireDTO getQuestionnaire(String procedureId, String actorId, String actorRole);
    SurveyResponseDTO submitSurvey(SubmitSurveyDTO request);
    SurveyAggregateDTO getAggregatedResults(String actorId, String actorRole);
}
