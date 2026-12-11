package com.sescam.radiodiagnostics.common.communication;

/** One configured rating item. Ratings are inclusive between minRating and maxRating. */
public record SurveyQuestionDTO(String questionId, String prompt, boolean required,
                                int minRating, int maxRating) { }
