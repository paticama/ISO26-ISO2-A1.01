package com.sescam.radiodiagnostics.common.communication;

import java.util.Map;

/** Aggregated-only survey report. It intentionally contains no patient, procedure, or response identifiers. */
public record SurveyAggregateDTO(long responseCount, Map<String, QuestionAggregateDTO> questions,
                                 long commentsCount) {
    public SurveyAggregateDTO {
        questions = questions == null ? Map.of() : Map.copyOf(questions);
    }

    public record QuestionAggregateDTO(long answerCount, double averageRating) { }
}
