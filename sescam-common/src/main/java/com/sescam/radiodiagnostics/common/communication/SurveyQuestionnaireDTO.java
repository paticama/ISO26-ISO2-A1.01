package com.sescam.radiodiagnostics.common.communication;

import java.util.List;

/** Public questionnaire contract; contains no patient or response data. */
public record SurveyQuestionnaireDTO(List<SurveyQuestionDTO> questions, int answerWindowDays) {
    public SurveyQuestionnaireDTO {
        questions = questions == null ? List.of() : List.copyOf(questions);
    }
}
