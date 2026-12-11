package com.sescam.radiodiagnostics.client.communication;

import com.sescam.radiodiagnostics.client.communication.PatientSurveyApiClient.SubmitSurveyPayload;
import com.sescam.radiodiagnostics.common.communication.SurveyQuestionDTO;
import com.sescam.radiodiagnostics.common.communication.SurveyQuestionnaireDTO;

import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

/** Form backing the patient satisfaction questionnaire (UC-PAT-06). */
public class PatientSurveyForm {

    static final int MAX_COMMENT_LENGTH = 2000;

    private Map<String, String> ratings = new LinkedHashMap<>();
    private String comment;

    public Map<String, String> getRatings() {
        return ratings;
    }

    public void setRatings(Map<String, String> ratings) {
        this.ratings = ratings == null ? new LinkedHashMap<>() : new LinkedHashMap<>(ratings);
    }

    public String getComment() {
        return comment;
    }

    public void setComment(String comment) {
        this.comment = comment;
    }

    /** Checks all configured required answers and inclusive rating bounds before the REST call. */
    public Map<String, String> validate(SurveyQuestionnaireDTO questionnaire) {
        Map<String, String> errors = new LinkedHashMap<>();
        Set<String> questionIds = new LinkedHashSet<>();
        for (SurveyQuestionDTO question : questionnaire.questions()) {
            questionIds.add(question.questionId());
        }
        for (String submittedId : ratings.keySet()) {
            if (!questionIds.contains(submittedId)) {
                errors.put("ratings", "An answer does not match this questionnaire. Reload the survey and try again.");
                break;
            }
        }
        for (SurveyQuestionDTO question : questionnaire.questions()) {
            String value = ratings.get(question.questionId());
            if (value == null || value.isBlank()) {
                if (question.required()) {
                    errors.put(question.questionId(), "Answer this question.");
                }
                continue;
            }
            Integer rating = parseRating(value);
            if (rating == null) {
                errors.put(question.questionId(), "Enter a whole-number rating.");
            } else if (rating < question.minRating() || rating > question.maxRating()) {
                errors.put(question.questionId(), "Choose a rating from " + question.minRating()
                        + " to " + question.maxRating() + ".");
            }
        }
        if (comment != null && comment.trim().length() > MAX_COMMENT_LENGTH) {
            errors.put("comment", "The comment cannot exceed " + MAX_COMMENT_LENGTH + " characters.");
        }
        return errors;
    }

    /** Builds the REST body only after validation succeeds. */
    public SubmitSurveyPayload toPayload(String procedureId, SurveyQuestionnaireDTO questionnaire) {
        if (!validate(questionnaire).isEmpty()) {
            throw new IllegalStateException("Survey form must be valid before creating a request.");
        }
        Map<String, Integer> submittedRatings = new LinkedHashMap<>();
        for (SurveyQuestionDTO question : questionnaire.questions()) {
            String value = ratings.get(question.questionId());
            if (value != null && !value.isBlank()) {
                submittedRatings.put(question.questionId(), Integer.parseInt(value.trim()));
            }
        }
        String submittedComment = comment == null ? null : comment.trim();
        return new SubmitSurveyPayload(procedureId, submittedRatings,
                submittedComment == null || submittedComment.isEmpty() ? null : submittedComment);
    }

    private static Integer parseRating(String value) {
        try {
            return Integer.valueOf(value.trim());
        } catch (NumberFormatException ex) {
            return null;
        }
    }
}
