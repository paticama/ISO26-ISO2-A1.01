package com.sescam.radiodiagnostics.communication.internal;

import com.sescam.radiodiagnostics.common.communication.SurveyQuestionDTO;
import com.sescam.radiodiagnostics.common.communication.SubmitSurveyDTO;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Validates required ratings, known question keys and configured rating ranges. */
public final class SurveyRules {
    public List<String> invalidFields(SubmitSurveyDTO request, List<SurveyQuestionDTO> questions) {
        List<String> invalid = new ArrayList<>();
        Map<String, Integer> ratings = request.ratings();
        for (SurveyQuestionDTO question : questions) {
            Integer rating = ratings.get(question.questionId());
            if (question.required() && rating == null) invalid.add("ratings." + question.questionId());
            if (rating != null && (rating < question.minRating() || rating > question.maxRating())) {
                invalid.add("ratings." + question.questionId());
            }
        }
        ratings.keySet().stream().filter(id -> questions.stream().noneMatch(q -> q.questionId().equals(id)))
                .sorted().forEach(id -> invalid.add("ratings." + id));
        if (request.comment() != null && request.comment().length() > 2000) invalid.add("comment");
        return List.copyOf(invalid);
    }
}
